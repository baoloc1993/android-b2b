package com.example.b2b.feature.flightsearch.domain

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import com.example.b2b.feature.flightsearch.data.FareOptionDto
import com.example.b2b.feature.flightsearch.data.FareQuoteDto
import com.example.b2b.feature.flightsearch.data.FlightItemDto
import com.example.b2b.feature.flightsearch.data.SessionResultDto

/** Nhãn hạng theo mã Cabin (`CABIN_LABEL` web — BE luôn trả `TicketClassName` rỗng). */
object CabinLabels {
    private val map = mapOf(
        "Y" to "Hạng phổ thông", "M" to "Hạng phổ thông", "W" to "Phổ thông đặc biệt", "C" to "Thương gia", "J" to "Thương gia",
        "F" to "Hạng nhất", "A" to "Hạng nhất", "ECO" to "Phổ thông", "DLX" to "Deluxe", "BLOCK" to "Phổ thông đặc biệt",
        "SBOSS" to "SkyBoss", "SKYBOSS" to "SkyBoss",
    )

    fun of(cabin: String?): String? = cabin?.trim()?.takeIf { it.isNotEmpty() }?.let { map[it.uppercase()] ?: it }

    fun known(cabin: String?): Boolean = cabin?.trim()?.uppercase() in map
}

data class FareQuote(
    val priceId: Int,
    val pricePerPax: Double,
    val totalPrice: Double,
    val totalBasePrice: Double,
    val cabin: String?,
    val ticketClass: String?,
    val carryOn: String,
    val checked: String,
    val seats: Int?,
    val showSeats: Boolean,
    val isValidBook: Boolean,
    val isBestPrice: Boolean,
) {
    /** "Hạng phổ thông · R" — mã hạng đặt chỗ phân biệt các mức cùng cabin. */
    val label: String
        get() {
            val tc = ticketClass?.trim()?.takeIf { it.isNotEmpty() }
            val base = CabinLabels.of(cabin) ?: tc?.let { "Hạng $it" } ?: "Hạng vé"
            // Chỉ nối mã khi nhãn là tên dịch được (cabin lạ như "E1DLX" đã là mã — tránh "E1DLX · E1DLX").
            val translated = CabinLabels.known(cabin)
            return if (tc != null && translated && tc != base) "$base · $tc" else base
        }
}

/** Giá tóm tắt (`Prices[]`, `IdRelates[]`) không kèm hành lý → lấy của chuyến. */
internal fun FareQuote.withBaggage(carryOnOfFlight: String?, checkedOfFlight: String?): FareQuote = copy(
    carryOn = carryOn.ifBlank { carryOnOfFlight.orEmpty() },
    checked = checked.ifBlank { checkedOfFlight.orEmpty() },
)

/** Gắn "Giá tốt nhất" và cờ đặt được của giá trên thẻ vào hạng đứng đầu; số tiền của hạng giữ nguyên. */
internal fun List<FareQuote>.marked(headline: FareQuote?): List<FareQuote> {
    if (headline == null) return this
    return mapIndexed { i, q ->
        if (i == 0) q.copy(isBestPrice = headline.isBestPrice, isValidBook = q.isValidBook && headline.isValidBook) else q
    }
}

data class Segment(
    val depAirport: String,
    val arrAirport: String,
    val depCity: String,
    val arrCity: String,
    val depAirportName: String,
    val arrAirportName: String,
    val depTime: String,
    val arrTime: String,
    val depTerminal: String?,
    val arrTerminal: String?,
    val flightNumber: String,
    val airlineName: String,
    val equipment: String,
    val elapsedMinutes: Int,
    val waitMinutes: Int,
)

data class Flight(
    val id: String,
    /** 1 = chiều đi, 2 = chiều về (khoá `BlockItems`). */
    val leg: Int,
    val airlineCode: String,
    val airlineName: String,
    val flightNumber: String,
    val depAirport: String,
    val arrAirport: String,
    val depCity: String,
    val arrCity: String,
    val depTime: String,
    val arrTime: String,
    val depDate: String,
    val nextDay: Int,
    val elapsedMinutes: Int,
    val numberStop: Int,
    val segments: List<Segment>,
    val carryOn: String,
    val checked: String,
    val priceType: String,
    val isLabor: Boolean,
    val ticketTag: String?,
    /** Các hạng vé của chuyến ở **chặng này**; `quotes[0]` là hạng mà nút Chọn / Đặt vé lấy. */
    val quotes: List<FareQuote>,
    /** Chỉ chiều đi: id chuyến về ghép được + giá chiều về kèm theo (`Prices[].IdRelates`). */
    val relates: Map<String, FareQuote?>,
    /**
     * Số tiền hiện trên thẻ: chiều đi `Prices[].Price`, chiều về `IdRelates[].Price` của chuyến đi đang chọn
     * (chuyến quốc tế là giá cả hành trình). Chiều về chưa ghép chuyến đi → null.
     */
    val headline: FareQuote? = null,
    /** Block có hạng vé riêng (LCC / nội địa) — BE tính tiền từng chặng; không có (GDS) → một giá trọn hành trình. */
    val ownFares: Boolean = false,
    /** Chuyến về mà cặp chỉ có một giá (đã gồm chiều đi) — tổng khứ hồi chỉ lấy giá này. */
    val pairPriced: Boolean = false,
) {
    val price: FareQuote? get() = quotes.firstOrNull()
    val pricePerPax: Double get() = headline?.pricePerPax?.takeIf { it > 0 } ?: price?.pricePerPax ?: 0.0
    val depMinutes: Int get() = clockMinutes(depTime)
    val arrMinutes: Int get() = clockMinutes(arrTime)
    val stopBucket: Int get() = numberStop.coerceIn(0, 2)

    /** Nhóm "Loại vé" của bộ lọc (tên như web). */
    val ticketTypes: Set<String>
        get() = buildSet {
            val pt = priceType.uppercase()
            if (isLabor || pt == "LBR") add(TicketFilterLabels.LABOR)
            if (pt == "YTH" || pt == "STU") add(TicketFilterLabels.STUDENT)
            if (pt == "BLOCK") add(TicketFilterLabels.BLOCK)
            if (pt == "CHARTER") add(TicketFilterLabels.CHARTER)
            if (pt == "VFR") add(TicketFilterLabels.VFR)
        }
}

object TicketFilterLabels {
    const val LABOR = "Vé lao động"
    const val STUDENT = "Vé du học"
    const val BLOCK = "Vé Block"
    const val CHARTER = "Vé Charter"
    const val VFR = "VFR"
    val ORDER = listOf(LABOR, STUDENT, BLOCK, CHARTER, VFR)
}

internal fun clockMinutes(hhmm: String): Int {
    val p = hhmm.trim().split(":")
    val h = p.getOrNull(0)?.toIntOrNull() ?: return 0
    val m = p.getOrNull(1)?.take(2)?.toIntOrNull() ?: 0
    return h * 60 + m
}

/** "2g 5p" — thời lượng từ phút (web in chuỗi dịch của BE; app tự dựng từ `ElapsedTimeValue`). */
fun durationLabel(minutes: Int): String {
    if (minutes <= 0) return ""
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "${m}p"
        m == 0 -> "${h}g"
        else -> "${h}g ${m}p"
    }
}

enum class SessionStatus { SEARCHING, DONE }

data class ResultSnapshot(
    val status: SessionStatus,
    val isNotFound: Boolean,
    val isPastDate: Boolean,
    val timeOut: Int,
    val outbound: List<Flight>,
    val inbound: List<Flight>,
) {
    val isDone: Boolean get() = status == SessionStatus.DONE
    val isRoundTrip: Boolean get() = inbound.isNotEmpty()

    /** Chỉ khi `done` mới xét hết hạn — chưa done BE luôn trả `TimeOut=0` (DECISIONS 2026-09-30 pha I). */
    val isExpired: Boolean get() = isDone && (timeOut <= 0 || isPastDate)

    val count: Int get() = outbound.size
}

object ResultMapper {
    fun map(dto: SessionResultDto): ResultSnapshot {
        val relatesById = HashMap<String, Map<String, FareQuote?>>()
        dto.prices.orEmpty().forEach { opt ->
            val id = opt.id ?: return@forEach
            relatesById[id] = opt.idRelates.orEmpty().mapNotNull { r ->
                val rid = r.id ?: return@mapNotNull null
                rid to r.price?.let { p ->
                    FareQuote(
                        p.priceId, p.pricePerPaxValue, p.totalPrice, 0.0, null, null, "", "", null, false, p.isValidBook, p.isBestPrice,
                    )
                }
            }.toMap()
        }
        // Block id trùng giữa hai chặng: `Prices[]` chỉ nói về chiều đi, không tra cho chiều về.
        val options = dto.prices.orEmpty().associateBy { it.id }
        fun flights(key: String): List<Flight> = dto.blockItems?.get(key).orEmpty().mapNotNull { item ->
            val leg = key.toIntOrNull() ?: 1
            mapFlight(
                item,
                leg,
                if (leg == 1) options[item.id] else null,
                if (leg == 1) relatesById[item.id].orEmpty() else emptyMap(),
            )
        }
        return ResultSnapshot(
            status = if (dto.status.equals("done", ignoreCase = true)) SessionStatus.DONE else SessionStatus.SEARCHING,
            isNotFound = dto.isNotFound,
            isPastDate = dto.isPastDate,
            timeOut = dto.timeOut,
            outbound = flights("1"),
            inbound = flights("2"),
        )
    }

    private fun mapFlight(item: FlightItemDto, leg: Int, option: FareOptionDto?, relates: Map<String, FareQuote?>): Flight? {
        val id = item.id ?: return null
        val headline = option?.price?.toDomain()
        val own = item.prices.orEmpty().map { it.toDomain() }.sortedBy { it.pricePerPax }
        val quotes = own.ifEmpty {
            // GDS: block không có giá — lấy từ `Prices[]` (chỉ chiều đi), hạng đang hiện đứng đầu.
            val list = option?.prices?.takeIf { it.isNotEmpty() } ?: listOfNotNull(option?.price)
            list.map { it.toDomain().withBaggage(item.carryOnBaggage, item.freeBaggage) }
                .sortedBy { if (it.priceId == headline?.priceId) 0 else 1 }
        }
        return Flight(
            id = id,
            leg = leg,
            airlineCode = item.marketingAirline.orEmpty(),
            airlineName = item.marketingAirlineName?.takeIf { it.isNotBlank() } ?: item.marketingAirline.orEmpty(),
            flightNumber = item.flightNumber.orEmpty(),
            depAirport = item.depAirport.orEmpty(),
            arrAirport = item.arrAirport.orEmpty(),
            depCity = item.depCityName.orEmpty(),
            arrCity = item.arrCityName.orEmpty(),
            depTime = item.depTime.orEmpty(),
            arrTime = item.arrTime.orEmpty(),
            depDate = item.depDate.orEmpty(),
            nextDay = item.nextDay?.trim()?.toIntOrNull() ?: 0,
            elapsedMinutes = item.elapsedTimeValue,
            numberStop = item.numberStop,
            segments = item.segments.orEmpty().map {
                Segment(
                    depAirport = it.depAirport.orEmpty(),
                    arrAirport = it.arrAirport.orEmpty(),
                    depCity = it.depCityName.orEmpty(),
                    arrCity = it.arrCityName.orEmpty(),
                    depAirportName = it.depAirportName.orEmpty(),
                    arrAirportName = it.arrAirportName.orEmpty(),
                    depTime = it.depTime.orEmpty(),
                    arrTime = it.arrTime.orEmpty(),
                    depTerminal = it.depTerminal?.takeIf { t -> t.isNotBlank() },
                    arrTerminal = it.arrTerminal?.takeIf { t -> t.isNotBlank() },
                    flightNumber = it.flightNumber.orEmpty(),
                    airlineName = it.operatingAirlineName?.takeIf { n -> n.isNotBlank() } ?: it.marketingAirlineName.orEmpty(),
                    equipment = it.airEquipType.orEmpty(),
                    elapsedMinutes = it.elapsedTime,
                    waitMinutes = it.timeChange,
                )
            },
            carryOn = item.carryOnBaggage.orEmpty(),
            checked = item.freeBaggage.orEmpty(),
            priceType = item.priceType.orEmpty(),
            isLabor = item.isLbr,
            ticketTag = item.ticketTag?.takeIf { it.isNotBlank() },
            quotes = quotes.marked(headline),
            relates = relates,
            headline = headline,
            ownFares = own.isNotEmpty(),
        )
    }

    private fun FareQuoteDto.toDomain() = FareQuote(
        priceId = priceId,
        pricePerPax = pricePerPaxValue,
        totalPrice = totalPrice,
        totalBasePrice = totalBasePrice,
        cabin = cabin,
        ticketClass = ticketClass,
        carryOn = carryOnBaggages.orEmpty(),
        checked = freeBaggages.orEmpty(),
        seats = (seatsAvailable as? JsonPrimitive)?.let { it.intOrNull ?: it.content.toIntOrNull() },
        showSeats = isShowSeatsAvailable,
        isValidBook = isValidBook,
        isBestPrice = isBestPrice,
    )
}

/** Hành lý "có" khi chuỗi khác rỗng và không phải "not included" / "0kg" (`flightItineraryHelpers.ts`). */
private val ZERO_BAGGAGE = Regex("""^0\s*(kg|n|pc|pcs|kiện)?\b""")

fun baggageIncluded(text: String?): Boolean {
    val t = text?.trim()?.lowercase().orEmpty()
    // "0kg", "0 kg", "0N" (0 kiện), "0PC"… = không có hành lý.
    return t.isNotEmpty() && !t.contains("not included") && !ZERO_BAGGAGE.containsMatchIn(t)
}

/** Chữ hành lý hiển thị: "1N" → "1 kiện", "20Kg" → "20 kg"; không có → "không" (dogfood newbie vòng 2). */
fun baggageText(raw: String?): String {
    if (!baggageIncluded(raw)) return "không"
    val t = raw!!.trim()
    PIECES.matchEntire(t)?.let { return "${it.groupValues[1]} kiện" }
    KG.matchEntire(t)?.let { return "${it.groupValues[1]} kg" }
    return t
}

private val PIECES = Regex("""(?i)(\d+)\s*(n|pc|pcs)""")
private val KG = Regex("""(?i)(\d+)\s*kg""")
