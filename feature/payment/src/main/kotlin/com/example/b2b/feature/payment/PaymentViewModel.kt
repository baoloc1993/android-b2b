package com.example.b2b.feature.payment

import android.util.Base64
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.example.b2b.core.model.OrderLabels
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.NOT_SENT_WRITE_MESSAGE
import com.example.b2b.feature.payment.data.BalanceDto
import com.example.b2b.feature.payment.data.BankGroupDto
import com.example.b2b.feature.payment.data.ExchangeItemDto
import com.example.b2b.feature.payment.data.MethodDto
import com.example.b2b.feature.payment.data.OfficeDto
import com.example.b2b.feature.payment.data.PayOrderDto
import com.example.b2b.feature.payment.data.PaymentRepository
import com.example.b2b.feature.payment.domain.PaymentRules

/** `NETWORK` = mất mạng; `SERVER` = máy chủ lỗi (5xx / nghiệp vụ không rõ) — hai khuôn khác nhau (AC-6). */
enum class PayLoad { LOADING, READY, NOT_FOUND, NETWORK, SERVER, FORBIDDEN }

/** Giữ chỗ: đang chờ · quá 120 giây · 3 lần lỗi mạng · hãng báo lỗi. */
enum class HoldState { NONE, WAITING, SLOW, NETWORK, FAILED }

enum class QrStatus { WAITING, PAID, EXPIRED }

data class QrState(
    val reference: String,
    val url: String,
    val expiresAt: Long,
    val image: ByteArray? = null,
    val imageFailed: Boolean = false,
    val status: QrStatus = QrStatus.WAITING,
    val netErrors: Int = 0,
) {
    val pollBroken: Boolean get() = netErrors >= 3

    override fun equals(other: Any?): Boolean =
        other is QrState && other.reference == reference && other.status == status && other.netErrors == netErrors &&
            other.image === image && other.imageFailed == imageFailed && other.expiresAt == expiresAt

    override fun hashCode(): Int = reference.hashCode()
}

data class PaymentUi(
    val load: PayLoad = PayLoad.LOADING,
    val order: PayOrderDto? = null,
    val methods: List<MethodDto> = emptyList(),
    val methodsError: Boolean = false,
    val balance: BalanceDto? = null,
    val selected: String? = null,
    val card: String? = null,
    val issuer: String? = null,
    val terms: Boolean = false,
    val fieldErrors: Map<String, String> = emptyMap(),
    val hold: HoldState = HoldState.NONE,
    val banks: List<BankGroupDto>? = null,
    val offices: List<OfficeDto>? = null,
    val infoError: Boolean = false,
    val submitting: Boolean = false,
    val submitError: String? = null,
    val confirmCredit: Boolean = false,
    val notice: String? = null,
    val exchangeOpen: Boolean = false,
    val exchanges: List<ExchangeItemDto>? = null,
    val exchangeError: String? = null,
    /** Tiền tệ chọn để **xem** quy đổi ở "Chi tiết giá"; null = tiền tệ gốc. Không ghi xuống đơn (DECISIONS 2026-10-17). */
    val displayCurrency: String? = null,
    val qr: QrState? = null,
    val qrCreating: Boolean = false,
    val countdownOver: Boolean = false,
    /** Ảnh QR chuyển khoản đã tải (url → bytes; null = lỗi). */
    val images: Map<String, ByteArray?> = emptyMap(),
) {
    val method: MethodDto? get() = methods.firstOrNull { it.id == selected }

    val currency: String get() = method?.currency ?: order?.price?.currency ?: "VND"

    /** Tỉ lệ quy đổi tham khảo; null = hiện số gốc. */
    val displayRate: Double? get() = PaymentRules.exchangeRate(exchanges, currency, displayCurrency)

    /** Tiền tệ đang hiện ở chip / tấm chọn. */
    val viewCurrency: String get() = if (displayRate != null) displayCurrency!! else currency

    val expired: Boolean get() = countdownOver || order?.let { PaymentRules.expired(it) } == true
}

sealed interface PaymentEvent {
    data object Confirmation : PaymentEvent

    data class OnePay(val url: String) : PaymentEvent
}

/** S16 Thanh toán (AC-4, AC-5, AC-6 phần gửi). Đơn luôn đọc lại từ BE; không tự gửi lại `process`. */
@HiltViewModel
class PaymentViewModel @Inject constructor(
    private val repo: PaymentRepository,
    saved: SavedStateHandle,
) : ViewModel() {
    val orderId: Long = checkNotNull(saved.get<Long>("orderId"))

    private val _ui = MutableStateFlow(PaymentUi())
    val ui: StateFlow<PaymentUi> = _ui.asStateFlow()

    private val _events = Channel<PaymentEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var visible = false
    private var holdJob: Job? = null
    private var holdStartedAt = 0L

    /** `waiting-hold` đã trả DONE: BE coi là đã giữ (có PNR) dù `SeatStatus` chưa kịp đổi — không poll lại vô hạn. */
    private var holdDone = false
    private var qrJob: Job? = null

    init {
        load()
    }

    // ── tải đơn ───────────────────────────────────────────────────────────────

    fun load() {
        if (_ui.value.load != PayLoad.READY) _ui.update { it.copy(load = PayLoad.LOADING) }
        viewModelScope.launch {
            try {
                val o = repo.order(orderId)
                applyOrder(o)
            } catch (e: ApiException.Business) {
                _ui.update { it.copy(load = if (e.status == 404 || e.status == 400) PayLoad.NOT_FOUND else PayLoad.SERVER) }
            } catch (e: ApiException.Forbidden) {
                _ui.update { it.copy(load = PayLoad.FORBIDDEN) }
            } catch (e: ApiException.Network) {
                _ui.update { it.copy(load = PayLoad.NETWORK) }
            } catch (e: ApiException) {
                _ui.update { it.copy(load = PayLoad.SERVER) }
            }
        }
    }

    private suspend fun applyOrder(o: PayOrderDto) {
        if (PaymentRules.goConfirmation(o)) {
            stopPolls()
            _events.send(PaymentEvent.Confirmation)
            _ui.update { it.copy(order = o, load = PayLoad.READY) }
            return
        }
        val hold = !holdDone && PaymentRules.needsHold(o) && !PaymentRules.expired(o)
        _ui.update {
            it.copy(
                load = PayLoad.READY,
                order = o,
                hold = if (hold) (if (it.hold == HoldState.NONE) HoldState.WAITING else it.hold) else HoldState.NONE,
            )
        }
        if (hold) {
            startHold()
        } else if (!PaymentRules.expired(o)) {
            loadMethods()
        }
    }

    private suspend fun loadMethods() {
        try {
            val (list, bal) = coroutineScope {
                val methods = async { repo.methods(orderId) }
                val balance = async { repo.balance() }
                methods.await() to balance.await()
            }
            _ui.update { s ->
                // Dòng đang chọn / mặc định không được là dòng bị khoá (CREDIT khi đơn không phải VND / thiếu số dư) — dogfood picky vòng 3.
                fun usable(m: MethodDto) = m.id != PaymentRules.CREDIT || PaymentRules.creditLock(m, bal) == null
                val keep = s.selected?.let { id -> list.firstOrNull { it.id == id } }?.takeIf(::usable)?.id
                s.copy(
                    methods = list,
                    balance = bal,
                    selected = keep ?: (list.firstOrNull(::usable) ?: list.firstOrNull())?.id,
                    methodsError = false
                )
            }
            _ui.value.selected?.let { loadInfoFor(it) }
        } catch (e: ApiException) {
            _ui.update { it.copy(methodsError = true) }
        }
    }

    fun retryMethods() {
        viewModelScope.launch { loadMethods() }
    }

    // ── giữ chỗ ───────────────────────────────────────────────────────────────

    private fun startHold() {
        if (!visible || holdJob?.isActive == true) return
        if (_ui.value.hold == HoldState.FAILED) return
        if (holdStartedAt == 0L) holdStartedAt = System.currentTimeMillis()
        _ui.update { it.copy(hold = HoldState.WAITING) }
        holdJob = viewModelScope.launch {
            var netErrors = 0
            while (isActive) {
                if (System.currentTimeMillis() - holdStartedAt > HOLD_LIMIT_MS) {
                    _ui.update { it.copy(hold = HoldState.SLOW) }
                    return@launch
                }
                try {
                    val r = repo.hold(orderId)
                    netErrors = 0
                    when (r.status?.uppercase()) {
                        "DONE", "SUCCESS" -> {
                            _ui.update { it.copy(hold = HoldState.NONE) }
                            holdStartedAt = 0L
                            holdDone = true
                            applyOrder(repo.order(orderId))
                            return@launch
                        }
                        "ERROR", "FAILED" -> {
                            _ui.update { it.copy(hold = HoldState.FAILED) }
                            return@launch
                        }
                    }
                } catch (e: ApiException.Network) {
                    if (++netErrors >= 3) {
                        _ui.update { it.copy(hold = HoldState.NETWORK) }
                        return@launch
                    }
                } catch (e: ApiException) {
                    if (++netErrors >= 3) {
                        _ui.update { it.copy(hold = HoldState.NETWORK) }
                        return@launch
                    }
                }
                delay(HOLD_INTERVAL_MS)
            }
        }
    }

    fun retryHold() {
        holdStartedAt = 0L
        _ui.update { it.copy(hold = HoldState.WAITING) }
        startHold()
    }

    // ── chọn phương thức ──────────────────────────────────────────────────────

    fun select(id: String) {
        val s = _ui.value
        if (s.submitting || s.qrCreating) return
        // Chạm dòng Số dư bị khoá: giữ lựa chọn hiện tại (dogfood breaker vòng 3); chỉ tải lại số dư nếu chưa có.
        val m = s.methods.firstOrNull { it.id == id }
        if (m != null && id == PaymentRules.CREDIT && PaymentRules.creditLock(m, s.balance) != null) {
            if (s.balance == null) viewModelScope.launch { refreshBalance() }
            return
        }
        // Đổi phương thức: dừng poll QR; quay lại dòng QR còn hạn thì poll tiếp QR cũ.
        _ui.update { it.copy(selected = id, submitError = null, fieldErrors = emptyMap(), notice = null) }
        if (id == PaymentRules.QR_MB) resumeQr() else qrJob?.cancel()
        if (id == PaymentRules.CREDIT && s.balance == null) viewModelScope.launch { refreshBalance() }
        loadInfoFor(id)
    }

    private fun loadInfoFor(id: String) {
        val s = _ui.value
        if (id == PaymentRules.BANK && s.banks == null || id == PaymentRules.OFFICE && s.offices == null) {
            viewModelScope.launch {
                try {
                    if (id == PaymentRules.BANK) _ui.update { it.copy(banks = repo.banks(orderId), infoError = false) }
                    if (id == PaymentRules.OFFICE) _ui.update { it.copy(offices = repo.offices(orderId), infoError = false) }
                } catch (e: ApiException) {
                    _ui.update { it.copy(infoError = true) }
                }
            }
        }
    }

    fun retryInfo() {
        _ui.value.selected?.let(::loadInfoFor)
    }

    fun setCard(v: String) = _ui.update { it.copy(card = v, fieldErrors = it.fieldErrors - "card") }

    fun setIssuer(v: String) = _ui.update { it.copy(issuer = v, fieldErrors = it.fieldErrors - "issuer") }

    fun setTerms(v: Boolean) = _ui.update { it.copy(terms = v, fieldErrors = it.fieldErrors - "terms") }

    /**
     * Đồng hồ máy về 0: không khoá ngay (máy lệch giờ sẽ chặn nhầm đơn còn hạn) — đọc lại đơn, chỉ khoá khi BE xác nhận hết hạn
     * (`isTimeoutTimeLimit`) hoặc không đọc được (vòng 8, rà UX S16). Web chỉ ẩn theo cờ BE.
     */
    fun onCountdownOver() {
        if (_ui.value.countdownOver || countdownChecking) return
        countdownChecking = true
        qrJob?.cancel()
        viewModelScope.launch {
            val o = runCatching { repo.order(orderId) }.getOrNull()
            countdownChecking = false
            if (o != null && PaymentRules.goConfirmation(o)) {
                stopPolls()
                _events.send(PaymentEvent.Confirmation)
                _ui.update { it.copy(order = o) }
            } else if (o == null || PaymentRules.expired(o)) {
                _ui.update { it.copy(order = o ?: it.order, countdownOver = true) }
            } else {
                // BE còn hạn: giữ phương thức, cập nhật đơn.
                _ui.update { it.copy(order = o) }
            }
        }
    }

    private var countdownChecking = false

    // ── xác nhận ──────────────────────────────────────────────────────────────

    fun confirm() {
        val s = _ui.value
        if (s.submitting || s.expired) return
        val m = s.method ?: run {
            _ui.update { it.copy(submitError = "Vui lòng chọn phương thức thanh toán.") }
            return
        }
        val errors = LinkedHashMap<String, String>()
        if (m.id == PaymentRules.CARD_VN && m.isMultiFee) {
            if (s.card == null) errors["card"] = "Vui lòng chọn loại thẻ."
            if (s.issuer == null) errors["issuer"] = "Vui lòng chọn nơi phát hành thẻ."
        }
        if (m.id in PaymentRules.ONEPAY && !s.terms) errors["terms"] = "Vui lòng đồng ý với điều khoản đặt vé và thanh toán."
        if (errors.isNotEmpty()) {
            _ui.update { it.copy(fieldErrors = errors) }
            return
        }
        when (m.id) {
            PaymentRules.CREDIT -> if (PaymentRules.creditLock(m, s.balance) == null) _ui.update { it.copy(confirmCredit = true) }
            PaymentRules.QR_MB -> createQr()
            else -> process(m)
        }
    }

    fun dismissCredit() = _ui.update { it.copy(confirmCredit = false) }

    fun confirmCredit() {
        val m = _ui.value.method ?: return
        _ui.update { it.copy(confirmCredit = false) }
        process(m)
    }

    private fun process(m: MethodDto) {
        val s = _ui.value
        if (s.submitting) return
        _ui.update { it.copy(submitting = true, submitError = null, notice = null) }
        viewModelScope.launch {
            // Bước ĐỌC trước khi gửi: lỗi ở đây thì `process` chưa hề được gửi → câu "không có kết nối mạng" / "máy chủ lỗi",
            // mở khoá, gửi lại được. Chỉ lỗi của chính lệnh `process` mới được nói "chưa rõ đã ghi nhận" (AC-6).
            val fresh = try {
                repo.order(orderId)
            } catch (e: ApiException.Network) {
                _ui.update { it.copy(submitting = false, submitError = NOT_SENT_WRITE_MESSAGE) }
                return@launch
            } catch (e: ApiException) {
                _ui.update { it.copy(submitting = false, submitError = e.message ?: FAILED) }
                return@launch
            }
            try {
                // Đọc lại đơn ngay trước khi gửi: hết hạn / đã trả thì không gửi `process` (dogfood edge vòng 3).
                if (PaymentRules.goConfirmation(fresh)) {
                    // Giữ khoá: sắp rời màn — mở khoá ở đây từng để lọt lệnh chạm dồn (dogfood rushed vòng 4).
                    _ui.update { it.copy(order = fresh) }
                    _events.send(PaymentEvent.Confirmation)
                    return@launch
                }
                if (PaymentRules.expired(fresh)) {
                    _ui.update { it.copy(submitting = false, order = fresh) }
                    return@launch
                }
                val r = repo.process(PaymentRules.process(orderId, m, s.card, s.issuer))
                val url = r.redirectUrl.orEmpty()
                // `process` chỉ được gửi một lần: chỉ mở khoá khi còn ở lại S16. Sang S18 / OnePay thì giữ khoá —
                // mở khoá trước khi màn đổi từng để lần chạm dồn thứ ba gửi `process` lần hai (dogfood rushed vòng 4).
                when {
                    r.isDirectConfirmation || PaymentRules.isConfirmationUrl(url) -> _events.send(PaymentEvent.Confirmation)
                    url.startsWith("http") -> _events.send(PaymentEvent.OnePay(url))
                    else -> _ui.update { it.copy(submitting = false, submitError = FAILED) }
                }
            } catch (e: ApiException.Business) {
                if (e.status == 402) {
                    _ui.update {
                        it.copy(
                            submitting = false,
                            submitError = "Số dư không đủ. Vui lòng nạp thêm hoặc chọn phương thức thanh toán khác."
                        )
                    }
                    refreshBalance()
                } else {
                    _ui.update { it.copy(submitting = false, submitError = e.message?.takeIf { it.isNotBlank() } ?: FAILED) }
                }
            } catch (e: ApiException.Network) {
                if (e.sent) {
                    // Không mở khoá ngay: đọc lại đơn trước — có thể BE đã trừ tiền (DECISIONS 2026-09-30).
                    recheckAfterUncertain()
                } else {
                    // Chưa có byte nào rời máy (ConnectException / UnknownHost): chắc chắn chưa trừ tiền — gửi lại được.
                    _ui.update { it.copy(submitting = false, submitError = NOT_SENT_WRITE_MESSAGE) }
                }
            } catch (e: ApiException.Server) {
                val d = e.detail.orEmpty()
                if (m.id == PaymentRules.CREDIT && !d.contains("hoàn", true)) {
                    // 5xx ở lệnh trừ số dư: BE có thể đã trừ trước khi lỗi — đọc lại đơn rồi mới kết luận (vòng 13 bug-hunter #5).
                    recheckAfterUncertain()
                    refreshBalance()
                    return@launch
                }
                _ui.update { it.copy(submitting = false, submitError = if (d.contains("hoàn", true)) d else FAILED) }
                if (m.id == PaymentRules.CREDIT) refreshBalance()
            } catch (e: ApiException) {
                _ui.update { it.copy(submitting = false, submitError = e.message ?: FAILED) }
            }
        }
    }

    /** Không bao giờ ném: 401 đã có lớp phủ đăng nhập lo. */
    private suspend fun refreshBalance() {
        val b = runCatching { repo.balance() }.getOrNull()
        _ui.update { it.copy(balance = b) }
    }

    private suspend fun recheckAfterUncertain() {
        try {
            val o = repo.order(orderId)
            if (OrderLabels.isPaid(o.order?.paymentStatus)) {
                _ui.update { it.copy(submitting = false) }
                _events.send(PaymentEvent.Confirmation)
                return
            }
            _ui.update { it.copy(submitting = false, order = o, submitError = "Thanh toán chưa được ghi nhận. Bạn có thể thử lại.") }
        } catch (e: ApiException) {
            // Vẫn không có mạng: giữ khoá thêm một nhịp, người dùng bấm lại sẽ đi qua đúng đường này.
            _ui.update {
                it.copy(
                    submitting = false,
                    submitError = "Chưa rõ thanh toán đã được ghi nhận hay chưa. " +
                        "Khi có mạng, bấm lại — hệ thống kiểm tra đơn trước khi gửi."
                )
            }
        }
    }

    /** Về từ S17: [failed] = OnePay trả về trang thất bại; luôn đọc lại đơn (đã trả → S18). */
    fun onReturnFromOnePay(failed: Boolean) {
        // Khoá giữ từ lúc gửi `process` (sang S17) — về lại S16 thì mở.
        _ui.update { it.copy(submitting = false) }
        if (failed) _ui.update { it.copy(submitError = "Thanh toán chưa hoàn tất. Vui lòng thử lại hoặc chọn phương thức khác.") }
        load()
    }

    // ── QR MB ─────────────────────────────────────────────────────────────────

    fun createQr() {
        val s = _ui.value
        val m = s.methods.firstOrNull { it.id == PaymentRules.QR_MB } ?: return
        if (s.qrCreating || s.submitting) return
        qrJob?.cancel()
        _ui.update { it.copy(qrCreating = true, submitError = null, qr = null) }
        viewModelScope.launch {
            try {
                // Tạo lại QR có thể là sau khi khách đã chuyển khoản sát giây cuối: đọc lại đơn trước, đã trả thì sang xác nhận
                // (không vứt mã cũ rồi bắt trả lần hai — vòng 13 bug-hunter #2).
                val paid = runCatching { repo.order(orderId) }.getOrNull()?.let { OrderLabels.isPaid(it.order?.paymentStatus) } == true
                if (paid) {
                    _ui.update { it.copy(qrCreating = false) }
                    _events.send(PaymentEvent.Confirmation)
                    return@launch
                }
                val (amount, fee) = PaymentRules.qrAmount(m)
                val r = repo.createQr(orderId, amount, fee)
                val ref = r.orderReference.orEmpty()
                val url = r.qrUrl.orEmpty()
                if (ref.isBlank() || url.isBlank()) {
                    _ui.update { it.copy(qrCreating = false, submitError = "Không tạo được mã QR. Vui lòng thử lại.") }
                    return@launch
                }
                val seconds = r.expireTime?.takeIf { it > 0 } ?: QR_DEFAULT_SECONDS
                _ui.update { it.copy(qrCreating = false, qr = QrState(ref, url, System.currentTimeMillis() + seconds * 1000L)) }
                loadQrImage(url)
                resumeQr()
            } catch (e: ApiException.Network) {
                // `create-qr-mb` ghi một mã mới trên BE: chưa gửi → nói "không có mạng"; có thể đã gửi → "chưa rõ" (AC-6).
                val msg = if (e.sent) {
                    "Chưa rõ mã QR đã được tạo hay chưa. Khi có mạng, bấm \"Tạo lại QR\" để lấy mã mới."
                } else {
                    NOT_SENT_WRITE_MESSAGE
                }
                _ui.update { it.copy(qrCreating = false, submitError = msg) }
            } catch (e: ApiException) {
                _ui.update { it.copy(qrCreating = false, submitError = e.message ?: "Không tạo được mã QR. Vui lòng thử lại.") }
            }
        }
    }

    private fun loadQrImage(url: String) {
        viewModelScope.launch {
            val bytes = try {
                if (url.startsWith("data:")) Base64.decode(url.substringAfter(","), Base64.DEFAULT) else repo.image(url)
            } catch (e: Exception) {
                null
            }
            _ui.update { s -> s.copy(qr = s.qr?.takeIf { it.url == url }?.copy(image = bytes, imageFailed = bytes == null)) }
        }
    }

    /** Ảnh QR tài khoản ngân hàng (tab Chuyển khoản). */
    fun loadImage(url: String) {
        if (_ui.value.images.containsKey(url) && _ui.value.images[url] != null) return
        viewModelScope.launch {
            val bytes = try {
                repo.image(url)
            } catch (e: ApiException) {
                null
            }
            _ui.update { it.copy(images = it.images + (url to bytes)) }
        }
    }

    fun retryQrImage() {
        _ui.value.qr?.let { loadQrImage(it.url) }
    }

    /** Poll 5 giây khi màn đang hiện + dòng QR đang chọn + QR còn hạn. */
    private fun resumeQr() {
        val q = _ui.value.qr ?: return
        if (!visible || _ui.value.selected != PaymentRules.QR_MB || q.status != QrStatus.WAITING || qrJob?.isActive == true) return
        _ui.update { s -> s.copy(qr = s.qr?.copy(netErrors = 0)) }
        qrJob = viewModelScope.launch {
            while (isActive) {
                val cur = _ui.value.qr ?: return@launch
                if (System.currentTimeMillis() >= cur.expiresAt) {
                    _ui.update { s -> s.copy(qr = s.qr?.copy(status = QrStatus.EXPIRED)) }
                    return@launch
                }
                try {
                    val status = repo.queryQr(orderId, cur.reference)
                    _ui.update { s -> s.copy(qr = s.qr?.copy(netErrors = 0)) }
                    when {
                        PaymentRules.qrPaid(status) -> {
                            _ui.update { s -> s.copy(qr = s.qr?.copy(status = QrStatus.PAID)) }
                            delay(PAID_PAUSE_MS)
                            _events.send(PaymentEvent.Confirmation)
                            return@launch
                        }
                        PaymentRules.qrExpired(status) -> {
                            _ui.update { s -> s.copy(qr = s.qr?.copy(status = QrStatus.EXPIRED)) }
                            return@launch
                        }
                    }
                } catch (e: ApiException) {
                    val n = (_ui.value.qr?.netErrors ?: 0) + 1
                    _ui.update { s -> s.copy(qr = s.qr?.copy(netErrors = n)) }
                    if (n >= 3) return@launch
                }
                delay(QR_INTERVAL_MS)
            }
        }
    }

    fun retryQrPoll() {
        qrJob?.cancel()
        resumeQr()
    }

    fun onQrTimeout() {
        val q = _ui.value.qr ?: return
        if (q.status == QrStatus.WAITING && System.currentTimeMillis() >= q.expiresAt) {
            qrJob?.cancel()
            _ui.update { s -> s.copy(qr = s.qr?.copy(status = QrStatus.EXPIRED)) }
        }
    }

    // ── tiền tệ ───────────────────────────────────────────────────────────────

    fun openExchange(open: Boolean) {
        _ui.update { it.copy(exchangeOpen = open, exchangeError = null) }
        if (open) {
            viewModelScope.launch {
                try {
                    val list = repo.exchanges(orderId)
                    val cur = _ui.value.currency
                    val withOwn = if (list.none {
                            it.currency.equals(cur, true)
                        }
                    ) {
                        listOf(ExchangeItemDto(cur, null, _ui.value.method?.totalPrice ?: 0.0, true)) + list
                    } else {
                        list
                    }
                    _ui.update { it.copy(exchanges = withOwn) }
                } catch (e: ApiException) {
                    _ui.update { it.copy(exchangeError = e.message) }
                }
            }
        }
    }

    /**
     * Chọn tiền tệ chỉ đổi cách **hiện** "Chi tiết giá" — không gọi API, không tải lại, không đụng QR / phương thức.
     * Không đổi tổng đơn ở máy chủ (DECISIONS 2026-10-17).
     */
    fun pickCurrency(code: String) {
        _ui.update {
            it.copy(
                displayCurrency = code.takeUnless { c -> c.equals(it.currency, ignoreCase = true) },
                exchangeOpen = false,
            )
        }
    }

    // ── vòng đời ──────────────────────────────────────────────────────────────

    fun onVisible() {
        val wasHidden = !visible
        visible = true
        if (_ui.value.hold == HoldState.WAITING) startHold()
        resumeQr()
        // Quay lại từ nền: đơn có thể đã hết hạn / đã trả ở nơi khác (dogfood edge vòng 3) — đọc lại im lặng.
        if (wasHidden && _ui.value.load == PayLoad.READY && _ui.value.hold == HoldState.NONE && !_ui.value.submitting) refreshOrder()
    }

    private fun refreshOrder() {
        viewModelScope.launch {
            val o = runCatching { repo.order(orderId) }.getOrNull() ?: return@launch
            if (PaymentRules.goConfirmation(o)) {
                stopPolls()
                _events.send(PaymentEvent.Confirmation)
            } else if (PaymentRules.expired(o)) {
                qrJob?.cancel()
            }
            _ui.update { it.copy(order = o) }
        }
    }

    fun onHidden() {
        visible = false
        stopPolls()
    }

    private fun stopPolls() {
        holdJob?.cancel()
        qrJob?.cancel()
    }

    private companion object {
        const val HOLD_INTERVAL_MS = 3_000L
        const val HOLD_LIMIT_MS = 120_000L
        const val QR_INTERVAL_MS = 5_000L
        const val QR_DEFAULT_SECONDS = 300
        const val PAID_PAUSE_MS = 1_200L
        const val FAILED = "Thanh toán thất bại. Vui lòng thử lại."
    }
}
