package com.example.b2b.feature.flightsearch.results

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.model.VnDate
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.ApiJson
import com.example.b2b.feature.flightsearch.data.FareRuleDto
import com.example.b2b.feature.flightsearch.data.FlightSearchRepository
import com.example.b2b.feature.flightsearch.domain.FareQuote
import com.example.b2b.feature.flightsearch.domain.FilterBounds
import com.example.b2b.feature.flightsearch.domain.Filters
import com.example.b2b.feature.flightsearch.domain.Flight
import com.example.b2b.feature.flightsearch.domain.PollStop
import com.example.b2b.feature.flightsearch.domain.ResultSnapshot
import com.example.b2b.feature.flightsearch.domain.RoundTrip
import com.example.b2b.feature.flightsearch.domain.SearchQuery
import com.example.b2b.feature.flightsearch.domain.SearchValidation
import com.example.b2b.feature.flightsearch.domain.SessionPoller
import com.example.b2b.feature.flightsearch.domain.SortKey
import com.example.b2b.feature.flightsearch.domain.Sorting

/** Lựa chọn giữ bằng id (`ARCHITECTURE.md §6` `Selection`) — dựng lại từ mỗi snapshot mới. */
data class Pick(val flightId: String, val priceId: Int)

/** Bàn giao vòng 3: `sessionId` + `currency` + `item="<Id>:<PriceId>[,…]"`. */
data class Handoff(val sessionId: Long, val currency: String, val item: String)

enum class Leg { OUTBOUND, INBOUND }

/**
 * Phạm vi bộ lọc (vòng 11 AC-3, báo cáo QC A-02): danh sách **chặng đi** chỉ phụ thuộc phiên tìm — chọn một chuyến đi
 * KHÔNG đổi phạm vi (trước đây khoá có `outbound.flightId` nên bộ lọc "Vietjet" mất ngay khi bấm Chọn); danh sách
 * **chặng về** phụ thuộc chuyến đi đã chọn.
 */
internal fun filterScope(sessionId: Long, leg: Leg, outboundFlightId: String?): String =
    if (leg == Leg.OUTBOUND) "$sessionId|OUTBOUND" else "$sessionId|INBOUND|$outboundFlightId"

sealed interface RuleLoad {
    data object Loading : RuleLoad

    data class Ready(val dto: FareRuleDto?) : RuleLoad

    /** [offline] = mất mạng; sai thì là lỗi máy chủ (AC-6). */
    data class Failed(val offline: Boolean) : RuleLoad
}

data class Detail(val leg: Leg, val flightId: String, val priceId: Int?, val tab: Int = 0)

/** Hạng vé không đặt được đang chờ xác nhận (Hủy / Vẫn đặt). */
data class PendingPick(val leg: Leg, val flight: Flight, val quote: FareQuote)

data class ResultsUi(
    val query: SearchQuery,
    val sessionId: Long,
    val snapshot: ResultSnapshot? = null,
    val stop: PollStop? = null,
    val leg: Leg = Leg.OUTBOUND,
    val outbound: Pick? = null,
    val inbound: Pick? = null,
    val sort: SortKey = SortKey.RECOMMENDED,
    val filters: Filters = Filters(),
    /** Bộ lọc chặng đi cất lại khi sang chặng về, trả lại khi quay về chặng đi (vòng 11 AC-3). */
    val outboundFilters: Filters = Filters(),
    val bounds: FilterBounds? = null,
    val shown: Int = PAGE,
    val researching: Boolean = false,
    val researchError: String? = null,
    /** Dòng thông báo sau khi đổi ngày thành công mà bộ lọc / chuyến đã chọn bị đặt lại (vòng 12 AC-3). */
    val notice: String? = null,
    val detail: Detail? = null,
    val rules: Map<String, RuleLoad> = emptyMap(),
    val pending: PendingPick? = null,
    val filterOpen: Boolean = false,
) {
    /** Danh sách của chặng đang xem, trước lọc. */
    val legList: List<Flight>
        get() {
            val s = snapshot ?: return emptyList()
            if (leg == Leg.OUTBOUND) return RoundTrip.outboundList(s)
            val out = outboundFlight ?: return emptyList()
            return RoundTrip.inboundList(s, out)
        }

    val filtered: List<Flight> get() = Sorting.sort(filters.apply(legList), sort)

    val outboundFlight: Flight? get() = outbound?.let { p -> snapshot?.outbound?.firstOrNull { it.id == p.flightId } }

    val inboundFlight: Flight? get() {
        val p = inbound ?: return null
        val out = outboundFlight ?: return null
        return snapshot?.inbound?.firstOrNull { it.id == p.flightId }?.let { RoundTrip.priced(it, out) }
    }

    fun quoteOf(f: Flight?, p: Pick?): FareQuote? = f?.quotes?.firstOrNull { it.priceId == p?.priceId } ?: f?.price

    /** Đã chọn đủ để hiện thẻ "Chuyến bay của bạn". */
    val complete: Boolean get() = outbound != null && (!query.roundTrip || inbound != null)

    /** Tổng cả đoàn (`TotalPrice`). */
    val totalGroup: Double get() = total { it.totalPrice }

    val totalPerPax: Double get() = total { it.pricePerPax }

    /** Tính như BE thu tiền: hai chuyến có hạng vé riêng → cộng hạng đã chọn; giá trọn cặp → chỉ một lần. */
    private fun total(amount: (FareQuote) -> Double): Double {
        val out = outboundFlight ?: return 0.0
        val outQuote = quoteOf(out, outbound) ?: return 0.0
        val back = if (query.roundTrip) inboundFlight else null
        if (back == null) {
            // Mới có chiều đi: giá đang hiện trên thẻ, cộng phần chênh nếu chọn hạng khác hạng đầu.
            val first = out.price ?: return 0.0
            return amount(out.headline ?: first) + amount(outQuote) - amount(first)
        }
        if (back.pairPriced) return back.headline?.let(amount) ?: 0.0
        return amount(outQuote) + (quoteOf(back, inbound)?.let(amount) ?: 0.0)
    }

    companion object {
        const val PAGE = 20
    }
}

/** S10 + S11 + S12 (AC-3, AC-4, AC-5). Kết quả chỉ sống trong ViewModel này, không lưu đĩa. */
@HiltViewModel
class ResultsViewModel @Inject constructor(
    private val repo: FlightSearchRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(
        ResultsUi(
            query = ApiJson.decodeFromString(SearchQuery.serializer(), checkNotNull(saved.get<String>("queryJson"))),
            sessionId = checkNotNull(saved.get<Long>("sessionId")),
        ),
    )
    val ui: StateFlow<ResultsUi> = _ui.asStateFlow()

    private val _handoff = Channel<Handoff>(Channel.BUFFERED)
    val handoff = _handoff.receiveAsFlow()

    private var poller = newPoller(_ui.value.sessionId)
    private var pollJob: Job? = null
    private var researchJob: Job? = null
    private var boundsKey: String? = null

    private fun newPoller(id: Long) = SessionPoller(fetch = { repo.poll(id) }, now = SystemClock::elapsedRealtime)

    // ── Poll ──

    /** Màn hiện lên (ON_START): poll tiếp cùng `sessionId`, trừ khi đã dừng hẳn. */
    fun onVisible() {
        if (pollJob?.isActive == true || researchJob?.isActive == true) return
        val p = poller
        pollJob = viewModelScope.launch {
            val stop = p.run { snap -> onSnapshot(snap) }
            if (p === poller) _ui.update { it.copy(stop = stop) }
        }
    }

    /** Rời màn / app xuống nền → dừng poll. */
    fun onHidden() {
        pollJob?.cancel()
        pollJob = null
    }

    /** Thử lại ở dải lỗi mạng / quá 90 giây. */
    fun retryPoll() {
        poller.reset()
        _ui.update { it.copy(stop = null) }
        onHidden()
        onVisible()
    }

    private fun onSnapshot(s: ResultSnapshot) {
        _ui.update { it.copy(snapshot = s) }
        syncBounds()
    }

    /**
     * Giới hạn lọc tính lại khi đổi phạm vi (chặng / phiên) và một lần khi `done`.
     * Đổi phạm vi → đặt lại bộ lọc; sang chặng về thì **cất** bộ lọc chặng đi, quay về chặng đi thì trả lại (cắt theo
     * giới hạn mới). Chọn chuyến đi **không** đổi phạm vi chặng đi (`filterScope`). Chỉ `done` đổi (poll xong trong lúc
     * người dùng đang ở S12 / S15 rồi quay lại) → **giữ** bộ lọc, chỉ cắt phần không còn trong giới hạn mới
     * (báo cáo QC A-02: mất "Vietjet" sau khi chọn chuyến).
     */
    private fun syncBounds() {
        val s = _ui.value
        val snap = s.snapshot ?: return
        val scope = filterScope(s.sessionId, s.leg, s.outbound?.flightId)
        val key = "$scope|${snap.isDone}"
        if (key == boundsKey && s.bounds != null) return
        val prevScope = boundsKey?.substringBeforeLast('|')
        val sameScope = prevScope == scope && s.bounds != null
        val leftOutbound = !sameScope && prevScope?.contains("|OUTBOUND") == true && s.leg == Leg.INBOUND
        boundsKey = key
        _ui.update {
            val bounds = FilterBounds.of(it.legList)
            val parked = if (leftOutbound) it.filters else it.outboundFilters
            val next = when {
                sameScope -> it.filters.clampTo(bounds)
                it.leg == Leg.OUTBOUND -> parked.clampTo(bounds)
                else -> Filters()
            }
            it.copy(bounds = bounds, filters = next, outboundFilters = parked, shown = ResultsUi.PAGE)
        }
    }

    // ── Tìm lại (dải ngày / phiên hết hạn) ──

    fun changeDate(date: LocalDate) {
        val s = _ui.value
        if (date == s.query.depart || date.isBefore(LocalDate.now())) return
        research(s.query.withDepart(date))
    }

    fun searchAgain() = research(_ui.value.query)

    /** Thử lại ở dải lỗi tìm lại: tìm đúng ngày người dùng vừa chạm, không phải ngày cũ (dogfood edge vòng 2). */
    fun retryResearch() = research(failedQuery ?: _ui.value.query)

    private var failedQuery: SearchQuery? = null

    /** Bấm dồn: lệnh sau bị bỏ qua khi đang gửi; huỷ poll phiên cũ trước khi mở phiên mới. */
    private fun research(q: SearchQuery) {
        if (researchJob?.isActive == true) return
        onHidden()
        _ui.update { it.copy(researching = true, researchError = null) }
        researchJob = viewModelScope.launch {
            try {
                val id = repo.search(q)
                poller = newPoller(id)
                boundsKey = null
                // Chết tiến trình rồi mở lại → dựng lại đúng phiên mới.
                saved["sessionId"] = id
                saved["queryJson"] = ApiJson.encodeToString(SearchQuery.serializer(), q)
                failedQuery = null
                val old = _ui.value
                val reset = old.filters.activeCount > 0 || old.outbound != null || old.inbound != null
                _ui.value = ResultsUi(
                    query = q,
                    sessionId = id,
                    notice = if (reset) "Đã đổi ngày và tìm lại — bộ lọc và chuyến đã chọn được đặt lại." else null,
                )
            } catch (e: ApiException) {
                _ui.update {
                    val reason = if (e is ApiException.Network) e.message else SearchValidation.SEARCH_FAILED
                    val dateChanged = q.departDate != it.query.departDate
                    val msg = if (dateChanged) "Chưa đổi được sang ngày ${VnDate.short(q.depart)}. $reason" else reason
                    failedQuery = q
                    it.copy(researching = false, researchError = msg)
                }
            }
            researchJob = null
            onVisible()
        }
    }

    // ── Sắp xếp, lọc, trang ──

    fun setSort(k: SortKey) = _ui.update { it.copy(sort = k, shown = ResultsUi.PAGE) }

    fun openFilter(open: Boolean) = _ui.update { it.copy(filterOpen = open) }

    fun applyFilters(f: Filters) = _ui.update { it.copy(filters = f, shown = ResultsUi.PAGE, filterOpen = false) }

    fun clearFilters() = _ui.update { it.copy(filters = Filters(), shown = ResultsUi.PAGE) }

    fun showMore() = _ui.update { it.copy(shown = it.shown + ResultsUi.PAGE) }

    // ── Chọn chuyến ──

    fun setLeg(l: Leg) {
        if (l == Leg.INBOUND && _ui.value.outbound == null) return
        _ui.update { it.copy(leg = l, shown = ResultsUi.PAGE) }
        syncBounds()
    }

    /** Nút trên thẻ / hạng vé trong S12. Hạng `IsValidBook=false` → hộp xác nhận trước. */
    fun pick(leg: Leg, flight: Flight, quote: FareQuote? = flight.price) {
        val q = quote ?: return
        if (!q.isValidBook) {
            _ui.update { it.copy(pending = PendingPick(leg, flight, q)) }
            return
        }
        commit(leg, flight, q)
    }

    fun confirmPending() {
        val p = _ui.value.pending ?: return
        _ui.update { it.copy(pending = null) }
        commit(p.leg, p.flight, p.quote)
    }

    fun cancelPending() = _ui.update { it.copy(pending = null) }

    private fun commit(leg: Leg, flight: Flight, quote: FareQuote) {
        val pick = Pick(flight.id, quote.priceId)
        _ui.update {
            if (leg == Leg.OUTBOUND) {
                val next = if (it.query.roundTrip) Leg.INBOUND else Leg.OUTBOUND
                it.copy(outbound = pick, inbound = null, leg = next, detail = null, shown = ResultsUi.PAGE)
            } else {
                it.copy(inbound = pick, detail = null)
            }
        }
        syncBounds()
    }

    /** "Đổi chuyến bay đi": xoá cả hai lựa chọn, về tab Bay đi. */
    fun changeOutbound() {
        _ui.update { it.copy(outbound = null, inbound = null, leg = Leg.OUTBOUND, shown = ResultsUi.PAGE) }
        syncBounds()
    }

    fun changeInbound() {
        _ui.update { it.copy(inbound = null, leg = Leg.INBOUND) }
    }

    fun proceed() {
        val s = _ui.value
        if (!s.complete) return
        val parts = listOfNotNull(
            s.outbound,
            if (s.query.roundTrip) s.inbound else null
        ).joinToString(",") { "${it.flightId}:${it.priceId}" }
        viewModelScope.launch { _handoff.send(Handoff(s.sessionId, FlightSearchRepository.CURRENCY, parts)) }
    }

    // ── S12 chi tiết + điều kiện vé ──

    fun openDetail(leg: Leg, flight: Flight) = _ui.update { it.copy(detail = Detail(leg, flight.id, flight.price?.priceId)) }

    fun closeDetail() = _ui.update { it.copy(detail = null) }

    fun selectDetailQuote(priceId: Int) {
        _ui.update { s -> s.detail?.let { s.copy(detail = it.copy(priceId = priceId)) } ?: s }
        loadRulesIfNeeded()
    }

    fun setDetailTab(tab: Int) {
        _ui.update { s -> s.detail?.let { s.copy(detail = it.copy(tab = tab)) } ?: s }
        loadRulesIfNeeded()
    }

    fun ruleKey(d: Detail): String = "${d.flightId}:${d.priceId ?: 1}|${if (d.leg == Leg.OUTBOUND) 1 else 2}"

    fun retryRules() {
        val d = _ui.value.detail ?: return
        _ui.update { it.copy(rules = it.rules - ruleKey(d)) }
        loadRulesIfNeeded()
    }

    private fun loadRulesIfNeeded() {
        val s = _ui.value
        val d = s.detail ?: return
        if (d.tab == 0) return
        val key = ruleKey(d)
        if (s.rules[key] != null) return
        _ui.update { it.copy(rules = it.rules + (key to RuleLoad.Loading)) }
        viewModelScope.launch {
            val r = try {
                RuleLoad.Ready(repo.fareRule(s.sessionId, "${d.flightId}:${d.priceId ?: 1}", if (d.leg == Leg.OUTBOUND) 1 else 2))
            } catch (e: ApiException) {
                RuleLoad.Failed(e is ApiException.Network)
            }
            _ui.update { it.copy(rules = it.rules + (key to r)) }
        }
    }
}
