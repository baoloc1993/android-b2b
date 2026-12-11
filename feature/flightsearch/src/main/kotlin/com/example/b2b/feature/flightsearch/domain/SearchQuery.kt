package com.example.b2b.feature.flightsearch.domain

import java.time.LocalDate
import kotlinx.serialization.Serializable
import com.example.b2b.core.model.AirportChoice
import com.example.b2b.core.model.VnDate
import com.example.b2b.feature.flightsearch.data.SearchItemDto
import com.example.b2b.feature.flightsearch.data.SearchRequestDto

/** Hạng ghế — mã `Cabin` như web (`buildFlightSearchInput.ts`). */
enum class Cabin(val code: String, val label: String) {
    ECONOMY("Y", "Phổ thông"),
    PREMIUM("W", "Phổ thông đặc biệt"),
    BUSINESS("C", "Thương gia"),
    FIRST("F", "Hạng nhất"),
}

/** Loại vé ở hàng chip S3 — mã `PriceTypes` như web (`shared/constants/flights.ts`). */
enum class TicketType(val code: String, val label: String) {
    LABOR("LBR", "Lao động"),
    STUDENT("STU", "Du học"),
    BLOCK("BLOCK", "Block"),
    CHARTER("CHARTER", "Charter"),
}

/**
 * `SearchQuery` (`ARCHITECTURE.md §6`) — sống qua xoay màn hình / chết tiến trình bằng
 * `SavedStateHandle` (JSON), và đi theo nav args sang S10. Ngày dạng `yyyy-MM-dd`.
 */
@Serializable
data class SearchQuery(
    val roundTrip: Boolean = true,
    val fromCode: String? = "HAN",
    val fromName: String? = "Hà Nội",
    val toCode: String? = "TYO",
    val toName: String? = "Tokyo",
    val departDate: String,
    val returnDate: String?,
    val adult: Int = 1,
    val child: Int = 0,
    val infant: Int = 0,
    val cabins: List<Cabin> = listOf(Cabin.ECONOMY),
    val isDirect: Boolean = false,
    val ticketTypes: List<TicketType> = emptyList(),
) {
    val from: AirportChoice? get() = fromCode?.let { AirportChoice(it, fromName ?: it) }
    val to: AirportChoice? get() = toCode?.let { AirportChoice(it, toName ?: it) }
    val depart: LocalDate get() = VnDate.parseIso(departDate) ?: LocalDate.now()
    val ret: LocalDate? get() = returnDate?.let { VnDate.parseIso(it) }
    val totalPax: Int get() = adult + child + infant

    /** "1 người lớn, Phổ thông" / "3 hành khách, Phổ thông, Thương gia" (`PassengerSelect/index.tsx`). */
    val paxSummary: String
        get() {
            val who = if (child > 0 || infant > 0) "hành khách" else "người lớn"
            return "$totalPax $who, " + cabins.sortedBy { it.ordinal }.joinToString(", ") { it.label }
        }

    fun withFrom(a: AirportChoice) = copy(fromCode = a.code, fromName = a.name)

    fun withTo(a: AirportChoice) = copy(toCode = a.code, toName = a.name)

    fun swapped() = copy(fromCode = toCode, fromName = toName, toCode = fromCode, toName = fromName)

    /** Đổi ngày đi: ngày về trước ngày đi mới → dời theo, giữ độ dài chuyến (≥ 1 ngày). */
    fun withDepart(date: LocalDate): SearchQuery {
        val oldDepart = depart
        val r = ret ?: return copy(departDate = VnDate.iso(date))
        val newRet = if (r.isBefore(date)) date.plusDays(maxOf(1L, r.toEpochDay() - oldDepart.toEpochDay())) else r
        return copy(departDate = VnDate.iso(date), returnDate = VnDate.iso(newRet))
    }

    fun withReturn(date: LocalDate) = copy(returnDate = VnDate.iso(date))

    fun toRequest(): SearchRequestDto {
        val out = SearchItemDto(fromCode.orEmpty(), toCode.orEmpty(), departDate)
        val items = if (roundTrip) {
            listOf(
                out,
                SearchItemDto(toCode.orEmpty(), fromCode.orEmpty(), returnDate ?: departDate)
            )
        } else {
            listOf(out)
        }
        return SearchRequestDto(
            tripType = if (roundTrip) "RT" else "OW",
            adult = adult,
            child = child,
            infant = infant,
            isDirect = isDirect,
            cabin = cabins.sortedBy { it.ordinal }.joinToString(";") { it.code }.ifEmpty { null },
            priceTypes = ticketTypes.sortedBy { it.ordinal }.joinToString(";") { it.code }.ifEmpty { null },
            items = items,
        )
    }

    companion object {
        /** Mặc định như web: HAN → TYO, khứ hồi, +3 / +7 ngày, 1 người lớn, Phổ thông. */
        fun default(today: LocalDate = LocalDate.now()) = SearchQuery(
            departDate = VnDate.iso(today.plusDays(3)),
            returnDate = VnDate.iso(today.plusDays(7)),
        )
    }
}

/** Giới hạn khách app tự đặt (DECISIONS 2026-09-30): người lớn 1–9, NL + TE ≤ 9, em bé ≤ người lớn. */
object PaxRules {
    const val MAX = 9

    fun canAddAdult(q: SearchQuery) = q.adult + q.child < MAX

    fun canRemoveAdult(q: SearchQuery) = q.adult > 1

    fun canAddChild(q: SearchQuery) = q.adult + q.child < MAX

    fun canRemoveChild(q: SearchQuery) = q.child > 0

    fun canAddInfant(q: SearchQuery) = q.infant < q.adult

    fun canRemoveInfant(q: SearchQuery) = q.infant > 0

    fun addAdult(q: SearchQuery) = if (canAddAdult(q)) q.copy(adult = q.adult + 1) else q

    /** Giảm người lớn xuống dưới số em bé → em bé tự giảm theo (`ARCHITECTURE.md §6`). */
    fun removeAdult(q: SearchQuery): SearchQuery {
        if (!canRemoveAdult(q)) return q
        val a = q.adult - 1
        return q.copy(adult = a, infant = minOf(q.infant, a))
    }

    fun addChild(q: SearchQuery) = if (canAddChild(q)) q.copy(child = q.child + 1) else q

    fun removeChild(q: SearchQuery) = if (canRemoveChild(q)) q.copy(child = q.child - 1) else q

    fun addInfant(q: SearchQuery) = if (canAddInfant(q)) q.copy(infant = q.infant + 1) else q

    fun removeInfant(q: SearchQuery) = if (canRemoveInfant(q)) q.copy(infant = q.infant - 1) else q

    /** Bỏ tick hạng cuối cùng không được. */
    fun toggleCabin(q: SearchQuery, c: Cabin): SearchQuery = when {
        c !in q.cabins -> q.copy(cabins = q.cabins + c)
        q.cabins.size == 1 -> q
        else -> q.copy(cabins = q.cabins - c)
    }
}

/** Kiểm lúc bấm Tìm kiếm — câu chép từ web (AC-1). null = hợp lệ. */
object SearchValidation {
    const val MISSING_PLACE = "Vui lòng chọn điểm đi và điểm đến"
    const val SAME_PLACE = "Điểm đi và điểm đến phải khác nhau"
    const val PAST_DATE = "Ngày đi không được ở quá khứ"
    const val RETURN_BEFORE = "Ngày về phải từ ngày đi trở đi"
    const val SEARCH_FAILED = "Không thể tìm chuyến bay. Vui lòng thử lại sau."

    fun validate(q: SearchQuery, today: LocalDate = LocalDate.now()): String? = when {
        q.fromCode.isNullOrBlank() || q.toCode.isNullOrBlank() -> MISSING_PLACE
        q.fromCode.equals(q.toCode, ignoreCase = true) -> SAME_PLACE
        q.depart.isBefore(today) -> PAST_DATE
        q.roundTrip && (q.ret == null || q.ret!!.isBefore(q.depart)) -> RETURN_BEFORE
        else -> null
    }
}
