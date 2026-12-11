package com.example.b2b.feature.flightsearch.domain

import kotlin.math.ceil
import kotlin.math.floor

/** Luật danh sách khứ hồi (`roundTripFlightUtils.ts` của web). */
object RoundTrip {
    /** Id chuyến về ghép được với chuyến đi; `IdRelates` rỗng → chính id của nó (như web). */
    fun relatedIds(outbound: Flight): Set<String> = outbound.relates.keys.ifEmpty { setOf(outbound.id) }

    /** Chưa `done`: đủ block 1 (danh sách không co lại giữa chừng). `done`: chỉ chuyến đi ghép được (id đánh riêng từng chặng). */
    fun outboundList(s: ResultSnapshot): List<Flight> {
        if (!s.isRoundTrip || !s.isDone) return s.outbound
        val returnIds = s.inbound.map { it.id }.toSet()
        return s.outbound.filter { relatedIds(it).any { id -> id in returnIds } }
    }

    fun inboundList(s: ResultSnapshot, outbound: Flight): List<Flight> {
        val allowed = relatedIds(outbound)
        return s.inbound.filter { it.id in allowed }.map { priced(it, outbound) }
    }

    /** Giá chiều về = `IdRelates[].Price` của chuyến đi đang chọn; không có danh sách ghép → giá chuyến đi cùng id. */
    fun priced(inbound: Flight, outbound: Flight): Flight {
        val rel = if (outbound.relates.isEmpty()) {
            outbound.headline?.takeIf { inbound.id == outbound.id }
        } else {
            outbound.relates[inbound.id]
        } ?: return inbound
        val quotes = inbound.quotes.ifEmpty { listOf(rel.withBaggage(inbound.carryOn, inbound.checked)) }
        return inbound.copy(
            headline = rel,
            quotes = quotes.marked(rel),
            pairPriced = !(outbound.ownFares && inbound.ownFares),
        )
    }
}

enum class SortKey(val label: String) {
    RECOMMENDED("Đề xuất"),
    DIRECT("Bay thẳng"),
    CHEAPEST("Rẻ nhất"),
    FASTEST("Bay nhanh nhất"),
}

/** Sắp xếp ổn định (`useFlightSorting.ts`). */
object Sorting {
    fun sort(list: List<Flight>, key: SortKey): List<Flight> = when (key) {
        SortKey.RECOMMENDED, SortKey.DIRECT -> list.sortedWith(
            compareBy<Flight> { if (it.numberStop == 0) 1 else 2 }.thenBy { it.pricePerPax }
        )
        SortKey.CHEAPEST -> list.sortedBy { it.pricePerPax }
        SortKey.FASTEST -> list.sortedBy { it.elapsedMinutes }
    }

    /** Tab "Bay thẳng" ẩn khi không có chuyến bay thẳng. */
    fun tabs(list: List<Flight>): List<SortKey> =
        SortKey.entries.filter { it != SortKey.DIRECT || list.any { f -> f.numberStop == 0 } }

    /** Giá thấp nhất hiện dưới nhãn tab; 0 → "—". */
    fun minPrice(list: List<Flight>, key: SortKey): Double {
        val priced = list.filter { it.pricePerPax > 0 }
        val direct = priced.filter { it.numberStop == 0 }
        return when (key) {
            SortKey.RECOMMENDED -> (direct.ifEmpty { priced }).minOfOrNull { it.pricePerPax }
            SortKey.DIRECT -> direct.minOfOrNull { it.pricePerPax }
            SortKey.CHEAPEST -> priced.minOfOrNull { it.pricePerPax }
            SortKey.FASTEST -> priced.minByOrNull { it.elapsedMinutes }?.pricePerPax
        } ?: 0.0
    }
}

@kotlinx.serialization.Serializable
data class FloatRange(val start: Float, val end: Float)

/** Giới hạn bộ lọc tính từ danh sách của chặng đang xem (`flightFilterUtils.ts`). */
data class FilterBounds(
    val price: FloatRange,
    val depHours: FloatRange,
    val arrHours: FloatRange,
    val duration: FloatRange,
    val stops: List<Int>,
    val airlines: List<Pair<String, String>>,
    val cabins: List<String>,
    val ticketTypes: List<String>,
) {
    companion object {
        fun of(list: List<Flight>): FilterBounds {
            val prices = list.map { it.pricePerPax }.filter { it > 0 }
            val pMin = prices.minOrNull()?.let { floor(it).toFloat() } ?: 0f
            var pMax = prices.maxOrNull()?.let { ceil(it).toFloat() } ?: 0f
            if (prices.isNotEmpty() && pMax <= pMin) pMax = pMin + 1f
            fun hours(sel: (Flight) -> Int): FloatRange {
                if (list.isEmpty()) return FloatRange(0f, 24f)
                val h = list.map { sel(it) / 60f }
                return FloatRange(floor(h.min()), ceil(h.max()).coerceAtLeast(floor(h.min()) + 1f))
            }
            val dur = list.map { it.elapsedMinutes / 60f }
            val durRange = if (dur.isEmpty()) {
                FloatRange(0f, 1f)
            } else {
                val lo = floor(dur.min() * 10) / 10
                FloatRange(lo, (ceil(dur.max() * 10) / 10).coerceAtLeast(lo + 0.1f))
            }
            val airlines = list.groupBy { it.airlineCode }.map { (code, fs) -> code to fs.first().airlineName }
                .sortedWith(
                    compareBy<Pair<String, String>> {
                        AIRLINE_ORDER.indexOf(
                            it.first
                        ).let { i -> if (i < 0) 99 else i }
                    }.thenBy { it.second }
                )
            return FilterBounds(
                price = FloatRange(pMin, pMax),
                depHours = hours { it.depMinutes },
                arrHours = hours { it.arrMinutes },
                duration = durRange,
                stops = list.map { it.stopBucket }.distinct().sorted(),
                airlines = airlines,
                cabins = list.mapNotNull { it.price?.cabin?.trim()?.takeIf { c -> c.isNotEmpty() }?.uppercase() }.distinct().sorted(),
                ticketTypes = TicketFilterLabels.ORDER.filter { t -> list.any { t in it.ticketTypes } },
            )
        }

        private val AIRLINE_ORDER = listOf("VN", "VJ")
    }
}

/** Bộ lọc đang bật; khoảng null = trọn giới hạn. */
@kotlinx.serialization.Serializable
data class Filters(
    val price: FloatRange? = null,
    val depHours: FloatRange? = null,
    val arrHours: FloatRange? = null,
    val duration: FloatRange? = null,
    val stops: Set<Int> = emptySet(),
    val airlines: Set<String> = emptySet(),
    val cabins: Set<String> = emptySet(),
    val ticketTypes: Set<String> = emptySet(),
) {
    val activeCount: Int
        get() = listOf(price, depHours, arrHours, duration).count { it != null } +
            listOf(stops, airlines, cabins, ticketTypes).count { it.isNotEmpty() }

    fun matches(f: Flight): Boolean {
        price?.let { r -> if (f.pricePerPax > 0 && (f.pricePerPax < r.start || f.pricePerPax > r.end)) return false }
        depHours?.let { r -> if (f.depMinutes / 60f !in r.start..r.end) return false }
        arrHours?.let { r -> if (f.arrMinutes / 60f !in r.start..r.end) return false }
        duration?.let { r -> if (f.elapsedMinutes / 60f !in (r.start - 0.001f)..(r.end + 0.001f)) return false }
        if (stops.isNotEmpty() && f.stopBucket !in stops) return false
        if (airlines.isNotEmpty() && f.airlineCode !in airlines) return false
        if (cabins.isNotEmpty() && f.price?.cabin?.trim()?.uppercase() !in cabins) return false
        // Loại vé: AND như web — mọi loại đã chọn đều phải khớp.
        if (ticketTypes.isNotEmpty() && !f.ticketTypes.containsAll(ticketTypes)) return false
        return true
    }

    fun apply(list: List<Flight>): List<Flight> = if (this == Filters()) list else list.filter(::matches)

    /** Giữ bộ lọc khi giới hạn đổi (poll thêm chuyến): bỏ lựa chọn không còn trong giới hạn; khoảng lệch giới hạn → trọn. */
    fun clampTo(b: FilterBounds): Filters {
        fun FloatRange?.within(r: FloatRange) = this?.takeIf { it.start >= r.start && it.end <= r.end }
        return Filters(
            price = price.within(b.price),
            depHours = depHours.within(b.depHours),
            arrHours = arrHours.within(b.arrHours),
            duration = duration.within(b.duration),
            stops = stops.filter { it in b.stops }.toSet(),
            airlines = airlines.filter { a -> b.airlines.any { it.first == a } }.toSet(),
            cabins = cabins.filter { it in b.cabins }.toSet(),
            ticketTypes = ticketTypes.filter { it in b.ticketTypes }.toSet(),
        )
    }
}
