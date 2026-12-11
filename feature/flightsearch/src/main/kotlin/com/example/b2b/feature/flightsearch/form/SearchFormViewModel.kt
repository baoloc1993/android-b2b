package com.example.b2b.feature.flightsearch.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.model.AirportChoice
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.ApiJson
import com.example.b2b.feature.flightsearch.data.FlightSearchRepository
import com.example.b2b.feature.flightsearch.domain.Cabin
import com.example.b2b.feature.flightsearch.domain.PaxRules
import com.example.b2b.feature.flightsearch.domain.SearchQuery
import com.example.b2b.feature.flightsearch.domain.SearchValidation
import com.example.b2b.feature.flightsearch.domain.TicketType

/** Đích điều hướng khi `POST flight/search` thành công. */
data class SearchStarted(val queryJson: String, val sessionId: Long)

enum class PlaceField { FROM, TO }

data class SearchFormUi(
    val query: SearchQuery,
    /** Nháp của tấm S9 — chỉ áp khi bấm Hoàn thành (như web). */
    val paxDraft: SearchQuery? = null,
    val error: String? = null,
    val submitting: Boolean = false,
)

/** S3 form tìm vé + S9 (AC-1). `SearchQuery` giữ trong `SavedStateHandle` (xoay màn hình, chết tiến trình). */
@HiltViewModel
class SearchFormViewModel @Inject constructor(
    private val repo: FlightSearchRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(SearchFormUi(restore()))
    val ui: StateFlow<SearchFormUi> = _ui.asStateFlow()

    private val _started = Channel<SearchStarted>(Channel.BUFFERED)
    val started = _started.receiveAsFlow()

    private fun restore(): SearchQuery {
        val q = saved.get<String>(KEY)?.let { runCatching { ApiJson.decodeFromString(SearchQuery.serializer(), it) }.getOrNull() }
            ?: SearchQuery.default()
        // Nháp cũ có ngày đã qua → kéo về hôm nay (lịch không cho chọn quá khứ).
        val today = LocalDate.now()
        return if (q.depart.isBefore(today)) q.withDepart(today) else q
    }

    private fun edit(block: (SearchQuery) -> SearchQuery) {
        _ui.update { it.copy(query = block(it.query), error = null) }
        saved[KEY] = ApiJson.encodeToString(SearchQuery.serializer(), _ui.value.query)
    }

    fun setRoundTrip(on: Boolean) = edit { q ->
        if (!on) {
            q.copy(roundTrip = false)
        } else {
            q.copy(
                roundTrip = true,
                returnDate = q.returnDate?.takeIf { r -> q.ret?.isBefore(q.depart) == false } ?: q.depart.plusDays(4).toString()
            )
        }
    }

    /** "Mua ngay" ở trang chủ (vòng 14): điền sẵn chặng + ngày, KHÔNG tự tìm. [ret] null = một chiều. */
    fun prefill(from: AirportChoice, to: AirportChoice, depart: LocalDate, ret: LocalDate?) = edit { q ->
        val base = q.withFrom(from).withTo(to)
        if (ret == null) {
            base.copy(roundTrip = false, returnDate = null).withDepart(depart)
        } else {
            base.copy(roundTrip = true).withDepart(depart).withReturn(ret)
        }
    }

    fun toggleTicketType(t: TicketType) = edit { q ->
        q.copy(
            ticketTypes = if (t in q.ticketTypes) q.ticketTypes - t else q.ticketTypes + t
        )
    }

    fun setDirect(on: Boolean) = edit { it.copy(isDirect = on) }

    fun setPlace(field: PlaceField, a: AirportChoice) = edit { if (field == PlaceField.FROM) it.withFrom(a) else it.withTo(a) }

    fun swap() = edit { it.swapped() }

    fun setDepart(d: LocalDate) = edit { it.withDepart(d) }

    fun setReturn(d: LocalDate) = edit { it.withReturn(d) }

    // ── S9 ──
    fun openPax() = _ui.update { it.copy(paxDraft = it.query) }

    fun closePax() = _ui.update { it.copy(paxDraft = null) }

    fun editPax(block: (SearchQuery) -> SearchQuery) = _ui.update { s -> s.paxDraft?.let { s.copy(paxDraft = block(it)) } ?: s }

    fun addAdult() = editPax(PaxRules::addAdult)

    fun removeAdult() = editPax(PaxRules::removeAdult)

    fun addChild() = editPax(PaxRules::addChild)

    fun removeChild() = editPax(PaxRules::removeChild)

    fun addInfant() = editPax(PaxRules::addInfant)

    fun removeInfant() = editPax(PaxRules::removeInfant)

    fun toggleCabin(c: Cabin) = editPax { PaxRules.toggleCabin(it, c) }

    fun applyPax() {
        val d = _ui.value.paxDraft ?: return
        edit { it.copy(adult = d.adult, child = d.child, infant = d.infant, cabins = d.cabins) }
        closePax()
    }

    /** Bấm hai lần: lệnh thứ hai bị bỏ qua khi đang gửi (`ARCHITECTURE.md §6`). */
    fun search() {
        val s = _ui.value
        if (s.submitting) return
        SearchValidation.validate(s.query)?.let { msg ->
            _ui.update { it.copy(error = msg) }
            return
        }
        _ui.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            try {
                val id = repo.search(s.query)
                _ui.update { it.copy(submitting = false) }
                _started.send(SearchStarted(ApiJson.encodeToString(SearchQuery.serializer(), s.query), id))
            } catch (e: ApiException) {
                val msg = when (e) {
                    is ApiException.Network -> e.message
                    else -> SearchValidation.SEARCH_FAILED
                }
                _ui.update { it.copy(submitting = false, error = msg) }
            }
        }
    }

    private companion object {
        const val KEY = "search_query"
    }
}
