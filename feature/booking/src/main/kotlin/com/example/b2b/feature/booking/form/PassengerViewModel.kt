package com.example.b2b.feature.booking.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.NOT_SENT_WRITE_MESSAGE
import com.example.b2b.feature.booking.data.BaggageRouteDto
import com.example.b2b.feature.booking.data.BookingRepository
import com.example.b2b.feature.booking.data.CreateResult
import com.example.b2b.feature.booking.data.FormConfigDto
import com.example.b2b.feature.booking.data.PassengerDraftStore
import com.example.b2b.feature.booking.data.SessionExpiredException
import com.example.b2b.feature.booking.data.SessionInfoDto
import com.example.b2b.feature.booking.data.VoucherDto
import com.example.b2b.feature.booking.data.VoucherOptionDto
import com.example.b2b.feature.booking.domain.Booking
import com.example.b2b.feature.booking.domain.BookingDraft
import com.example.b2b.feature.booking.domain.ContactDraft
import com.example.b2b.feature.booking.domain.NameFormat
import com.example.b2b.feature.booking.domain.PaxDraft

sealed interface Load {
    data object Loading : Load

    data object Ready : Load

    data object Network : Load

    data object Expired : Load

    /** 403 — thiếu `FLIGHT_BOOKING` (khuôn không có quyền tại chỗ, `ARCHITECTURE.md §6`). */
    data class Forbidden(val functionCode: String?) : Load
}

sealed interface VoucherState {
    data object Idle : VoucherState

    data object Checking : VoucherState

    data class Applied(val dto: VoucherDto) : VoucherState

    data class Invalid(val message: String) : VoucherState
}

data class PassengerUi(
    val load: Load = Load.Loading,
    val info: SessionInfoDto? = null,
    val config: FormConfigDto = BookingRepository.FALLBACK,
    val routes: List<BaggageRouteDto> = emptyList(),
    val vouchers: List<VoucherOptionDto> = emptyList(),
    val draft: BookingDraft = BookingDraft(),
    val voucherCode: String = "",
    val voucher: VoucherState = VoucherState.Idle,
    /** Khách đang mở (khách 1 mở sẵn). */
    val expanded: Set<Int> = setOf(1),
    val errors: Map<String, String> = emptyMap(),
    val submitting: Boolean = false,
    val submitError: String? = null,
    /** `create-order` timeout / mất mạng: chưa rõ đơn đã tạo — nút đáy đổi thành "Thử lại" (AC-3). */
    val uncertain: Boolean = false,
    val duplicateOrderId: Long? = null,
    /** Tăng mỗi lần bấm "Tiếp tục" có lỗi → màn cuộn tới lỗi đầu. */
    val scrollTick: Int = 0,
    /** Nháp lưu đĩa của đúng chuyến này (lần trước force-stop / rời màn) — hỏi "Tiếp tục nháp?" (vòng 8 AC-2). */
    val resumeOffer: BookingDraft? = null,
) {
    val appliedVoucher: VoucherDto? get() = (voucher as? VoucherState.Applied)?.dto

    val pricing: Booking.Pricing? get() = info?.let { Booking.pricing(it, Booking.baggageTotal(draft, routes), appliedVoucher) }

    val currency: String get() = info?.price?.currency ?: "VND"

    val firstErrorKey: String? get() = errors.keys.firstOrNull()

    val lastFlightDate: LocalDate?
        get() = info?.items?.mapNotNull { runCatching { LocalDate.parse(it.depDateTime.take(10)) }.getOrNull() }?.maxOrNull()
}

sealed interface PassengerEvent {
    data class OrderCreated(val orderId: Long, val holdFailed: Boolean = false) : PassengerEvent
}

/** S15 (AC-1, AC-2, AC-3). Bản nháp sống trong `SavedStateHandle` — qua xoay màn hình, 401, process death. */
@HiltViewModel
class PassengerViewModel @Inject constructor(
    private val repo: BookingRepository,
    private val drafts: PassengerDraftStore,
    private val saved: SavedStateHandle,
) : ViewModel() {
    /** Khoá nháp đĩa của chuyến đang đặt; chỉ biết sau khi tải `session-info`. */
    private var flightKey: String? = null

    val sessionId: Long = checkNotNull(saved.get<Long>("sessionId"))
    val currency: String = saved.get<String>("currency") ?: "VND"
    val item: String = checkNotNull(saved.get<String>("item"))
    private val carried: BookingDraft? = saved.get<String>("carriedDraft")?.takeIf { it.isNotBlank() }?.let {
        runCatching { ApiJson.decodeFromString(BookingDraft.serializer(), it) }.getOrNull()
    }

    private val _ui = MutableStateFlow(PassengerUi(draft = restoreDraft() ?: BookingDraft(), voucher = restoreVoucher()))
    val ui: StateFlow<PassengerUi> = _ui.asStateFlow()

    private val _events = Channel<PassengerEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    init {
        load()
    }

    fun load() {
        _ui.update { it.copy(load = Load.Loading) }
        viewModelScope.launch {
            try {
                // coroutineScope: lỗi của một nhánh song song rơi vào catch bên dưới, không làm sập tiến trình.
                val (i, cfg, routes, list) = coroutineScope {
                    val info = async { repo.sessionInfo(sessionId, currency, item) }
                    val config = async { repo.formConfig() }
                    val bags = async { repo.baggages(sessionId, currency, item) }
                    val vouchers = async { repo.vouchers(sessionId, currency, item) }
                    Loaded(info.await(), config.await(), bags.await(), vouchers.await())
                }
                if (saved.get<Long>(KEY_LOADED_AT) == null) saved[KEY_LOADED_AT] = System.currentTimeMillis()
                val restored = _ui.value.draft.takeIf { it.passengers.isNotEmpty() }
                val draft = restored ?: Booking.newDraft(i, carried)
                flightKey = Booking.flightKey(i, currency)
                // Nháp đĩa chỉ được đề nghị khi form mở mới tinh (không phải xoay màn / quay lại / "Tìm lại" mang khách).
                val offer = if (restored == null && carried == null) {
                    flightKey?.let { drafts.load(it) }?.takeIf { it.hasContent() && it.counts() == draft.counts() }
                } else {
                    null
                }
                _ui.update {
                    it.copy(
                        load = Load.Ready,
                        info = i,
                        config = cfg,
                        routes = routes,
                        vouchers = list,
                        draft = draft,
                        resumeOffer = it.resumeOffer ?: offer,
                    )
                }
                persist()
            } catch (e: SessionExpiredException) {
                _ui.update { it.copy(load = Load.Expired) }
            } catch (e: ApiException.Forbidden) {
                _ui.update { it.copy(load = Load.Forbidden(e.functionCode)) }
            } catch (e: ApiException.Unauthorized) {
                // Lớp phủ đăng nhập lo; đăng nhập lại xong màn gọi load() lại.
                _ui.update { it.copy(load = Load.Network) }
            } catch (e: ApiException) {
                _ui.update { it.copy(load = Load.Network) }
            }
        }
    }

    /** Hết `TimeOut` giây (mặc định 600) kể từ lúc tải `session-info` → phiên hết hạn (`ARCHITECTURE.md §6`). */
    fun checkTimeout(now: Long = System.currentTimeMillis()) {
        val s = _ui.value
        val loadedAt = saved.get<Long>(KEY_LOADED_AT) ?: return
        val limit = (s.info?.timeOut?.takeIf { it > 0 } ?: DEFAULT_TIMEOUT) * 1000L
        if (s.load == Load.Ready && !s.submitting && now - loadedAt > limit) _ui.update { it.copy(load = Load.Expired) }
    }

    /** Bản nháp mang qua "Tìm lại" (chỉ khách + liên hệ). */
    fun carryJson(): String = ApiJson.encodeToString(BookingDraft.serializer(), _ui.value.draft.carry())

    // ── sửa form ──────────────────────────────────────────────────────────────

    fun toggleExpanded(index: Int) = _ui.update {
        it.copy(
            expanded = if (index in it.expanded) it.expanded - index else it.expanded + index
        )
    }

    fun updatePax(index: Int, field: String, change: (PaxDraft) -> PaxDraft) {
        editDraft(clear = "p$index.$field") { d -> d.copy(passengers = d.passengers.map { if (it.index == index) change(it) else it }) }
    }

    fun setLastName(index: Int, v: String) = updatePax(index, "lastName") { it.copy(lastName = NameFormat.passengerName(v)) }

    fun setFirstName(index: Int, v: String) = updatePax(index, "firstName") { it.copy(firstName = NameFormat.passengerName(v)) }

    fun setGender(index: Int, v: String) = updatePax(index, "gender") { it.copy(gender = v) }

    fun setBirthday(index: Int, v: String) = updatePax(index, "birthday") { it.copy(birthday = Booking.formatDateInput(v)) }

    fun setDocumentType(index: Int, v: String) = updatePax(index, "documentType") { it.copy(documentType = v) }

    fun setDocumentNumber(index: Int, v: String) = updatePax(index, "documentNumber") { it.copy(documentNumber = NameFormat.document(v)) }

    fun setNationality(index: Int, v: String) = updatePax(index, "nationality") { it.copy(nationality = v) }

    fun setDocumentCountry(index: Int, v: String) = updatePax(index, "documentCountry") { it.copy(documentCountry = v) }

    fun setDocumentExpired(index: Int, v: String) = updatePax(index, "documentExpired") {
        it.copy(documentExpired = Booking.formatDateInput(v))
    }

    fun setContact(field: String, change: (ContactDraft) -> ContactDraft) = editDraft(clear = "c.$field") {
        it.copy(contact = change(it.contact))
    }

    fun setAcceptTerms(v: Boolean) = editDraft(clear = "terms") { it.copy(acceptTerms = v) }

    /** `optionKey = null` → 0 KG mặc định. */
    fun setBaggage(paxIndex: Int, routeKey: String, optionKey: String?) = editDraft(clear = null) {
        val k = "$paxIndex|$routeKey"
        it.copy(baggages = if (optionKey == null) it.baggages - k else it.baggages + (k to optionKey))
    }

    private fun editDraft(clear: String?, change: (BookingDraft) -> BookingDraft) {
        if (_ui.value.submitting) return
        _ui.update { it.copy(draft = change(it.draft), errors = if (clear != null) it.errors - clear else it.errors, submitError = null) }
        persist()
    }

    // ── voucher ───────────────────────────────────────────────────────────────

    fun setVoucherCode(v: String) {
        val code = v.uppercase().filter { !it.isWhitespace() }.take(30)
        _ui.update {
            // Gõ mã khác sau khi đã áp → mã cũ vẫn giữ tới khi áp mã mới (ARCHITECTURE §6).
            it.copy(voucherCode = code, voucher = if (it.voucher is VoucherState.Invalid) VoucherState.Idle else it.voucher)
        }
    }

    fun pickVoucher(code: String) {
        setVoucherCode(code)
        applyVoucher()
    }

    fun applyVoucher() {
        val s = _ui.value
        val code = s.voucherCode
        if (code.isBlank() || s.voucher is VoucherState.Checking || s.submitting) return
        if (s.appliedVoucher?.voucher.equals(code, ignoreCase = true)) return
        _ui.update { it.copy(voucher = VoucherState.Checking) }
        viewModelScope.launch {
            val next = try {
                val r = repo.checkVoucher(sessionId, currency, item, code)
                if (r.isValid) {
                    VoucherState.Applied(r.copy(voucher = r.voucher?.takeIf { it.isNotBlank() } ?: code))
                } else {
                    VoucherState.Invalid(invalidMessage(r.message))
                }
            } catch (e: ApiException.Business) {
                VoucherState.Invalid(invalidMessage(e.message))
            } catch (e: ApiException) {
                VoucherState.Invalid("Rất tiếc! Hệ thống không thể kiểm tra mã lúc này, vui lòng thử lại sau.")
            }
            _ui.update { it.copy(voucher = next) }
            persist()
        }
    }

    fun removeVoucher() {
        if (_ui.value.submitting) return
        _ui.update { it.copy(voucher = VoucherState.Idle, voucherCode = "") }
        persist()
    }

    // ── gửi ───────────────────────────────────────────────────────────────────

    fun submit() {
        val s = _ui.value
        val info = s.info ?: return
        if (s.submitting || s.load != Load.Ready) return // chặn bấm hai lần tạo hai đơn
        val errors = Booking.validate(s.draft, info.isVJ, info.flightType, s.lastFlightDate)
        if (errors.isNotEmpty()) {
            val errPax = errors.keys.mapNotNull { k ->
                k.takeIf {
                    it.startsWith(
                        "p"
                    )
                }?.substringBefore('.')?.drop(1)?.toIntOrNull()
            }.toSet()
            _ui.update { it.copy(errors = errors, expanded = it.expanded + errPax, scrollTick = it.scrollTick + 1, submitError = null) }
            return
        }
        _ui.update { it.copy(submitting = true, submitError = null, errors = emptyMap(), uncertain = false) }
        viewModelScope.launch {
            val body = Booking.request(sessionId, currency, item, s.draft, info, s.routes, s.appliedVoucher)
            when (val r = repo.createOrder(body)) {
                is CreateResult.Created -> {
                    // Giữ `submitting = true` tới khi rời S15: mở khoá sớm thì chạm dồn trong khe chuyển màn
                    // tạo đơn thứ hai (dogfood rushed vòng 3).
                    clearDraft()
                    _events.send(PassengerEvent.OrderCreated(r.orderId, r.holdFailed))
                }
                is CreateResult.Duplicate -> _ui.update { it.copy(submitting = false, duplicateOrderId = r.orderId) }
                CreateResult.SessionExpired -> _ui.update { it.copy(submitting = false, load = Load.Expired) }
                // Chắc chắn chưa rời máy: nói thẳng "không có kết nối mạng", bấm lại là gửi mới, không đổi nút thành "Thử lại" mơ hồ.
                CreateResult.NotSent -> _ui.update { it.copy(submitting = false, uncertain = false, submitError = NOT_SENT_WRITE_MESSAGE) }
                CreateResult.Uncertain -> _ui.update {
                    it.copy(
                        submitting = false,
                        uncertain = true,
                        submitError = "Chưa rõ đơn đã được tạo hay chưa. Bấm Thử lại — nếu đơn đã có, hệ thống sẽ mở lại đơn đó."
                    )
                }
                is CreateResult.Forbidden -> _ui.update { it.copy(submitting = false, load = Load.Forbidden(r.functionCode)) }
                is CreateResult.Failed -> _ui.update { it.copy(submitting = false, submitError = r.message) }
            }
        }
    }

    fun dismissDuplicate() = _ui.update { it.copy(duplicateOrderId = null) }

    fun openDuplicate() {
        val id = _ui.value.duplicateOrderId ?: return
        _ui.update { it.copy(duplicateOrderId = null) }
        viewModelScope.launch { _events.send(PassengerEvent.OrderCreated(id)) }
    }

    // ── lưu nháp ──────────────────────────────────────────────────────────────

    private fun persist() {
        val s = _ui.value
        saved[KEY_DRAFT] = ApiJson.encodeToString(BookingDraft.serializer(), s.draft)
        saved[KEY_VOUCHER] = s.appliedVoucher?.let { ApiJson.encodeToString(VoucherDto.serializer(), it) }
        // Lưu đĩa — nhưng chưa ghi đè nháp cũ khi còn đang hỏi "Tiếp tục nháp?" (form mới tinh sẽ xoá mất nó).
        val key = flightKey
        if (key != null && s.resumeOffer == null && s.draft.hasContent()) drafts.save(key, s.draft)
    }

    private fun clearDraft() {
        saved[KEY_DRAFT] = null
        saved[KEY_VOUCHER] = null
        flightKey?.let { drafts.clear(it) }
    }

    /** "Tiếp tục nháp": điền lại khách + liên hệ từ nháp đĩa (khớp số khách từng loại, giữ cận ngày mới của `session-info`). */
    fun resumeDraft() {
        val s = _ui.value
        val offer = s.resumeOffer ?: return
        val info = s.info ?: return
        _ui.update { it.copy(draft = Booking.newDraft(info, offer), resumeOffer = null) }
        persist()
    }

    /** "Bỏ nháp": xoá nháp đĩa, giữ form trống. */
    fun discardDraft() {
        flightKey?.let { drafts.clear(it) }
        _ui.update { it.copy(resumeOffer = null) }
    }

    private fun restoreDraft(): BookingDraft? = saved.get<String>(KEY_DRAFT)?.let {
        runCatching { ApiJson.decodeFromString(BookingDraft.serializer(), it) }.getOrNull()
    }

    private fun restoreVoucher(): VoucherState = saved.get<String>(KEY_VOUCHER)
        ?.let { runCatching { ApiJson.decodeFromString(VoucherDto.serializer(), it) }.getOrNull() }
        ?.let { VoucherState.Applied(it) } ?: VoucherState.Idle

    private fun invalidMessage(m: String?): String {
        val t = m?.trim().orEmpty()
        return if (t.isEmpty() || t.equals("Voucher_Invalid", true) || t.equals("error", true) || t.startsWith("Có lỗi")) {
            "Rất tiếc! Mã giảm giá không hợp lệ hoặc không áp dụng cho chuyến bay này."
        } else {
            "Rất tiếc! $t"
        }
    }

    private companion object {
        const val KEY_DRAFT = "booking_draft"
        const val KEY_VOUCHER = "booking_voucher"
        const val KEY_LOADED_AT = "session_loaded_at"
        const val DEFAULT_TIMEOUT = 600
    }
}

private data class Loaded(
    val info: SessionInfoDto,
    val config: FormConfigDto,
    val routes: List<BaggageRouteDto>,
    val vouchers: List<VoucherOptionDto>,
)
