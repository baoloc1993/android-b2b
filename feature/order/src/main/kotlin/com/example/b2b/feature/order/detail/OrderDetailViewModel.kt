package com.example.b2b.feature.order.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.network.ApiException
import com.example.b2b.feature.order.data.BookingContentDto
import com.example.b2b.feature.order.data.BookingDetailDto
import com.example.b2b.feature.order.data.ContactDto
import com.example.b2b.feature.order.data.IssueGuard
import com.example.b2b.feature.order.data.OrderGeneralDto
import com.example.b2b.feature.order.data.OrderPassengerDto
import com.example.b2b.feature.order.data.OrderPaymentDto
import com.example.b2b.feature.order.data.OrderRepository
import com.example.b2b.feature.order.data.PriceBreakdownDto
import com.example.b2b.feature.order.data.RetrievePnrDto
import com.example.b2b.feature.order.data.Section
import com.example.b2b.feature.order.data.SegmentDto
import com.example.b2b.feature.order.data.ServicesDto
import com.example.b2b.feature.order.domain.OrderRules

/** Dải dưới các nút của S22 (AC-5). */
sealed interface IssueBanner {
    data object None : IssueBanner

    data object Tracking : IssueBanner

    data object Issued : IssueBanner

    data class SomeFailed(val text: String) : IssueBanner

    data object StillRunning : IssueBanner

    data object Uncertain : IssueBanner

    data class Error(val message: String) : IssueBanner
}

sealed interface RetrieveState {
    data object Loading : RetrieveState

    data class Ready(val data: RetrievePnrDto) : RetrieveState

    data class Failed(val message: String, val forbidden: Boolean = false) : RetrieveState
}

data class RetrieveSheet(val pnr: BookingContentDto, val state: RetrieveState = RetrieveState.Loading, val showNew: Boolean = true)

data class OrderDetailUi(
    val general: Section<OrderGeneralDto> = Section.Loading,
    val itinerary: Section<List<SegmentDto>> = Section.Loading,
    val passengers: Section<List<OrderPassengerDto>> = Section.Loading,
    val services: Section<ServicesDto> = Section.Loading,
    val contact: Section<ContactDto> = Section.Loading,
    val price: Section<PriceBreakdownDto> = Section.Loading,
    val payments: Section<List<OrderPaymentDto>> = Section.Loading,
    val pnrs: Section<List<BookingContentDto>> = Section.Loading,
    /**
     * Chi tiết từng đặt chỗ (`booking-management/{orderId}/{pnr}`) theo mã PNR — nguồn tiền / hành lý / mặt booking / đối tác của
     * web (`BookingDetailView`), vòng 8 AC-1. Thiếu khoá = chưa tải.
     */
    val bookings: Map<String, Section<BookingDetailDto>> = emptyMap(),
    val statusNames: Map<String, String> = emptyMap(),
    val pnrNames: Map<String, String> = emptyMap(),
    val confirmIssue: Boolean = false,
    val issuing: Boolean = false,
    val banner: IssueBanner = IssueBanner.None,
    /** "HH:mm" lúc gửi lệnh nếu `IssueGuard` còn giữ đơn này. */
    val guardedAt: String? = null,
    /** "HH:mm" lúc `IssueGuard` nhả đơn (gửi + 10 phút). */
    val guardUntil: String? = null,
    val retrieve: RetrieveSheet? = null,
    /** BE trả 403 khi xuất vé (quyền đổi sau khi đăng nhập) → ẩn nút trong phiên màn này (dogfood breaker vòng 4). */
    val issueForbidden: Boolean = false,
    val refreshing: Boolean = false,
) {
    val pnrList: List<BookingContentDto> get() = (pnrs as? Section.Ready)?.value.orEmpty()

    /** Các đặt chỗ đã tải xong, đúng thứ tự PNR của đơn. */
    val readyBookings: List<BookingDetailDto>
        get() = pnrList.mapNotNull { p -> (bookings[p.pnrNumber] as? Section.Ready)?.value }

    /** Đơn huỷ khi chưa có đặt chỗ nào — web ghi một câu, không dựng hành trình / giá (vòng 8 AC-1). */
    val cancelledBeforeBooking: Boolean
        get() = (general as? Section.Ready)?.value?.status?.trim() == OrderRules.ORDER_CANCELLED &&
            pnrs is Section.Ready && pnrList.isEmpty()
}

/** S22 Chi tiết đơn (AC-2) + xuất vé (AC-5) + lấy lại PNR (AC-6, tấm S23). */
@HiltViewModel
class OrderDetailViewModel @Inject constructor(
    private val repo: OrderRepository,
    private val guard: IssueGuard,
    saved: SavedStateHandle,
) : ViewModel() {
    val orderId: Long = checkNotNull(saved.get<Long>("orderId"))

    /** Nhãn trạng thái mang theo từ S21 (nếu có) — đỡ một lời gọi catalog. */
    private val passedStatusName: String? = saved.get<String>("statusName")?.takeIf { it.isNotBlank() }

    private val _ui = MutableStateFlow(OrderDetailUi(guardedAt = guardedAt(), guardUntil = guardUntil()))
    val ui: StateFlow<OrderDetailUi> = _ui.asStateFlow()
    private var trackJob: Job? = null
    private var pendingAtSend: Set<Long> = emptySet()
    private var trackStartedAt = 0L
    private var visible = true

    init {
        loadAll()
    }

    private fun guardedAt(): String? = guard.active(orderId)?.let(::hm)

    private fun guardUntil(): String? = guard.active(orderId)?.let { hm(it + IssueGuard.WINDOW_MS) }

    private fun hm(ms: Long): String = DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    fun loadAll(pull: Boolean = false) {
        if (pull) _ui.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            val g = async { repo.general(orderId) }
            val it1 = async { repo.itinerary(orderId) }
            val pa = async { repo.passengers(orderId) }
            val se = async { repo.services(orderId) }
            val co = async { repo.contact(orderId) }
            val pr = async { repo.price(orderId) }
            val pm = async { repo.payments(orderId) }
            val pn = async { repo.pnrs(orderId) }
            val pnrNames = async { repo.pnrStatusNames() }
            val statusNames = async { if (passedStatusName == null) repo.orderStatusNames() else emptyMap() }
            _ui.update {
                it.copy(
                    general = g.await(),
                    itinerary = it1.await(),
                    passengers = pa.await(),
                    services = se.await(),
                    contact = co.await(),
                    price = pr.await(),
                    payments = pm.await(),
                    pnrs = pn.await(),
                    pnrNames = pnrNames.await(),
                    statusNames = statusNames.await(),
                    refreshing = false,
                    guardedAt = guardedAt(), guardUntil = guardUntil(),
                )
            }
            resumeTrackingIfGuarded()
            loadBookings()
        }
    }

    /** Tải chi tiết từng PNR song song; lỗi một PNR không chặn PNR khác (thẻ PNR rơi về số của `booking-content`). */
    private suspend fun loadBookings() {
        val codes = _ui.value.pnrList.mapNotNull { it.pnrNumber?.takeIf { n -> n.isNotBlank() } }.distinct()
        if (codes.isEmpty()) return _ui.update { it.copy(bookings = emptyMap()) }
        _ui.update { s -> s.copy(bookings = codes.associateWith { s.bookings[it] ?: Section.Loading }) }
        kotlinx.coroutines.coroutineScope {
            codes.map { c -> async { c to repo.bookingDetail(orderId, c) } }.forEach { job ->
                val (c, sec) = job.await()
                _ui.update { it.copy(bookings = it.bookings + (c to sec)) }
            }
        }
    }

    /**
     * VM mới (rời S22 rồi vào lại, hoặc app bị kill) mà `IssueGuard` còn giữ đơn và còn PNR chưa xuất →
     * theo dõi tiếp từ mốc gửi lệnh, để kết quả (kể cả "một số không xuất được") vẫn hiện ra.
     */
    private fun resumeTrackingIfGuarded() {
        val sentAt = guard.active(orderId) ?: return
        val s = _ui.value
        if (s.banner != IssueBanner.None || trackJob?.isActive == true) return
        val pending = s.pnrList.filter { OrderRules.pnrPending(it.status) }.map { it.id }.toSet()
        if (pending.isEmpty()) return
        pendingAtSend = pending
        trackStartedAt = sentAt
        if (System.currentTimeMillis() - sentAt >= TRACK_LIMIT_MS) return
        _ui.update { it.copy(banner = IssueBanner.Tracking) }
        trackJob = viewModelScope.launch { trackLoop() }
    }

    /** Thử lại ở một mục lỗi: gọi lại mọi mục (rẻ, song song) — mục đang tốt giữ nguyên tới khi có dữ liệu mới. */
    fun retry() = loadAll()

    fun statusLabel(code: String?): String {
        val c = code?.trim().orEmpty()
        if (c.isEmpty()) return "—"
        return passedStatusName ?: _ui.value.statusNames[c]?.takeIf { it.isNotBlank() } ?: "Mã $c"
    }

    fun pnrLabel(code: String?): String {
        val c = code?.trim().orEmpty()
        return _ui.value.pnrNames[c]?.takeIf { it.isNotBlank() } ?: c.ifEmpty { "—" }
    }

    // ── Xuất vé (AC-5) ──────────────────────────────────────────────────────────

    fun askIssue(open: Boolean) {
        if (_ui.value.issuing) return
        _ui.update { it.copy(confirmIssue = open) }
    }

    fun issue() {
        val s = _ui.value
        if (s.issuing || guard.active(orderId) != null) return
        pendingAtSend = s.pnrList.filter { OrderRules.pnrPending(it.status) }.map { it.id }.toSet()
        _ui.update { it.copy(issuing = true, confirmIssue = false, banner = IssueBanner.None) }
        viewModelScope.launch {
            try {
                repo.issue(orderId)
                guard.mark(orderId)
                _ui.update { it.copy(issuing = false, guardedAt = guardedAt(), guardUntil = guardUntil(), banner = IssueBanner.Tracking) }
                startTracking()
            } catch (e: ApiException.Network) {
                // Chưa rõ BE đã nhận chưa → vẫn khoá 10 phút, không tự gửi lại (DECISIONS 2026-10-01).
                guard.mark(orderId)
                _ui.update { it.copy(issuing = false, guardedAt = guardedAt(), guardUntil = guardUntil(), banner = IssueBanner.Uncertain) }
            } catch (e: ApiException.Server) {
                guard.mark(orderId)
                _ui.update { it.copy(issuing = false, guardedAt = guardedAt(), guardUntil = guardUntil(), banner = IssueBanner.Uncertain) }
            } catch (e: ApiException.Forbidden) {
                _ui.update { it.copy(issuing = false, issueForbidden = true, banner = IssueBanner.Error(e.message.orEmpty())) }
            } catch (e: ApiException) {
                // 400: BE đã từ chối, không gửi đi đâu → không khoá, hiện nguyên câu.
                _ui.update { it.copy(issuing = false, banner = IssueBanner.Error(e.message.orEmpty())) }
            }
        }
    }

    private fun startTracking() {
        trackJob?.cancel()
        trackStartedAt = System.currentTimeMillis()
        trackJob = viewModelScope.launch { trackLoop() }
    }

    private suspend fun trackLoop() {
        while (true) {
            delay(TRACK_INTERVAL_MS)
            if (!visible) return
            val now = repo.pnrs(orderId)
            if (now is Section.Ready) {
                _ui.update { it.copy(pnrs = now) }
                when (val p = OrderRules.issueProgress(pendingAtSend, now.value)) {
                    OrderRules.IssueProgress.Running -> Unit
                    OrderRules.IssueProgress.AllIssued -> {
                        _ui.update { it.copy(banner = IssueBanner.Issued) }
                        loadAll()
                        return
                    }
                    is OrderRules.IssueProgress.SomeFailed -> {
                        val text = p.failed.joinToString(", ") { "${it.pnrNumber.orEmpty()} — ${pnrLabel(it.status)}" }
                        _ui.update { it.copy(banner = IssueBanner.SomeFailed(text)) }
                        loadAll()
                        return
                    }
                }
            }
            if (System.currentTimeMillis() - trackStartedAt >= TRACK_LIMIT_MS) {
                _ui.update { it.copy(banner = IssueBanner.StillRunning) }
                return
            }
        }
    }

    /** "Tải lại trạng thái" sau khi chưa rõ / còn đang xuất. */
    fun reloadPnrs() {
        viewModelScope.launch {
            val now = repo.pnrs(orderId)
            _ui.update { it.copy(pnrs = now) }
            loadBookings()
            if (now is Section.Ready && pendingAtSend.isNotEmpty() &&
                OrderRules.issueProgress(pendingAtSend, now.value) == OrderRules.IssueProgress.AllIssued
            ) {
                _ui.update { it.copy(banner = IssueBanner.Issued) }
            }
        }
    }

    fun onVisible() {
        val wasHidden = !visible
        visible = true
        if (wasHidden && _ui.value.banner == IssueBanner.Tracking) {
            // Quay lại: tải một lần, còn trong 120 giây thì theo dõi tiếp.
            if (System.currentTimeMillis() - trackStartedAt < TRACK_LIMIT_MS) {
                trackJob = viewModelScope.launch { trackLoop() }
            } else {
                reloadPnrs()
            }
        }
        _ui.update { it.copy(guardedAt = guardedAt(), guardUntil = guardUntil()) }
    }

    fun onHidden() {
        visible = false
        trackJob?.cancel()
    }

    // ── Lấy lại PNR (AC-6) ─────────────────────────────────────────────────────

    fun openRetrieve(p: BookingContentDto?) {
        if (p == null) return _ui.update { it.copy(retrieve = null) }
        // Đang gọi hãng thì bỏ qua lần chạm dồn (dogfood rushed vòng 4 — từng gọi hãng hai lần).
        if (_ui.value.retrieve?.state == RetrieveState.Loading) return
        _ui.update { it.copy(retrieve = RetrieveSheet(p)) }
        fetchRetrieve(p)
    }

    fun retryRetrieve() = _ui.value.retrieve?.takeIf { it.state != RetrieveState.Loading }?.pnr?.let { p ->
        _ui.update { it.copy(retrieve = RetrieveSheet(p)) }
        fetchRetrieve(p)
    }

    fun retrieveTab(new: Boolean) = _ui.update { s -> s.copy(retrieve = s.retrieve?.copy(showNew = new)) }

    private fun fetchRetrieve(p: BookingContentDto) {
        viewModelScope.launch {
            val st = try {
                RetrieveState.Ready(repo.retrieve(orderId, p.id))
            } catch (e: ApiException.Server) {
                RetrieveState.Failed("Không lấy được dữ liệu từ hãng. Vui lòng thử lại sau.")
            } catch (e: ApiException.Network) {
                RetrieveState.Failed("Không lấy được dữ liệu từ hãng. Vui lòng thử lại sau.")
            } catch (e: ApiException.Forbidden) {
                RetrieveState.Failed(e.message.orEmpty(), forbidden = true)
            } catch (e: ApiException) {
                RetrieveState.Failed(e.message.orEmpty())
            }
            _ui.update { s -> if (s.retrieve?.pnr?.id == p.id) s.copy(retrieve = s.retrieve.copy(state = st)) else s }
        }
    }

    private companion object {
        const val TRACK_INTERVAL_MS = 5_000L
        const val TRACK_LIMIT_MS = 120_000L
    }
}
