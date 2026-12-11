package com.example.b2b.feature.booking.ui

import java.time.LocalDate
import com.example.b2b.core.model.VnDate
import com.example.b2b.feature.booking.data.OrderLegDto
import com.example.b2b.feature.booking.data.SessionInfoDto

/** Một chặng rút gọn cho thẻ "Chuyến bay của bạn" (C11 rút gọn không giá — S15, S18). */
data class LegSummary(val title: String, val dep: String, val arr: String, val depTime: String, val arrTime: String, val detail: String)

/** `session-info` trả giờ dạng `yyyy-MM-dd HH:mm`; `order-info` dạng ISO `yyyy-MM-ddTHH:mm:ss`. */
internal fun splitDateTime(text: String?): Pair<LocalDate?, String> {
    val t = text?.trim().orEmpty()
    if (t.length < 16) return null to t
    return runCatching { LocalDate.parse(t.take(10)) }.getOrNull() to t.substring(11, 16)
}

private fun wayTitle(index: Int, total: Int, date: LocalDate?): String {
    val way = if (total <= 1) "Chuyến bay" else if (index <= 1) "Chiều đi" else "Chiều về"
    return way + (date?.let { " · ${VnDate.display(it)}" } ?: "")
}

/** Mã hành lý BE (`7K`, `20K`, `1P`, `0N`) → chữ. */
internal fun baggageLabel(code: String?): String? {
    val c = code?.trim()?.uppercase().orEmpty()
    if (c.isEmpty()) return null
    val n = c.dropLast(1).toIntOrNull() ?: return c
    return when (c.last()) {
        'K' -> if (n == 0) null else "$n kg"
        'P', 'N' -> if (n == 0) null else "$n kiện"
        else -> c
    }
}

private fun minutes(m: Int?): String? = m?.takeIf { it > 0 }?.let {
    when {
        it < 60 -> "${it}p"
        it % 60 == 0 -> "${it / 60}g"
        else -> "${it / 60}g ${it % 60}p"
    }
}

fun legSummaries(info: SessionInfoDto): List<LegSummary> = info.items.sortedBy { it.tripIndex }.map { l ->
    val (date, dep) = splitDateTime(l.depDateTime)
    val (_, arr) = splitDateTime(l.arrDateTime)
    val cabin = l.segments.firstOrNull()?.let { s ->
        val cabinText = s.cabin?.let(::cabinLabel)
        val klass = s.ticketClass?.trim()?.takeIf { it.isNotBlank() }
        // BE trả `Cabin` = `TicketClass` (VJ: "U1ECO") → không lặp "U1ECO · Hạng U1ECO" (báo cáo test 2026-10-01 A-08).
        listOfNotNull(
            cabinText?.takeIf { !it.equals(klass, ignoreCase = true) },
            klass?.let { c -> "Hạng $c" },
        ).joinToString(" · ")
    }
    val detail = listOfNotNull(
        l.flightNumber?.takeIf { it.isNotBlank() },
        minutes(l.elapsedTime),
        if ((l.numberStop ?: 0) == 0) "Bay thẳng" else "${l.numberStop} điểm dừng",
        cabin?.takeIf { it.isNotBlank() },
        baggageLabel(l.carryOnBaggage)?.let { "Xách tay $it" },
        baggageLabel(l.freeBaggage)?.let { "Ký gửi $it" },
    ).joinToString(" · ")
    LegSummary(wayTitle(l.tripIndex, info.items.size, date), l.depAirport, l.arrAirport, dep, arr, detail)
}

fun legSummaries(items: List<OrderLegDto>): List<LegSummary> = items.sortedBy { it.wayIndex }.map { l ->
    val (date, dep) = splitDateTime(l.depDateTime)
    val (_, arr) = splitDateTime(l.arrDateTime)
    val numbers = l.segments.mapNotNull { s ->
        s.flightNumber?.takeIf {
            it.isNotBlank()
        }?.let { (s.marketingAirline ?: l.airline).orEmpty() + it }
    }
    val detail = listOfNotNull(
        numbers.joinToString(" - ").ifBlank { l.airline },
        l.cabin?.let(::cabinLabel),
        baggageLabel(l.carryOnBaggage)?.let { "Xách tay $it" },
        baggageLabel(l.freeBaggage)?.let { "Ký gửi $it" },
    ).joinToString(" · ")
    LegSummary(wayTitle(l.wayIndex, items.size, date), l.depAirport, l.arrAirport, dep, arr, detail)
}

private fun cabinLabel(c: String): String = when (c.trim().uppercase()) {
    "Y", "ECONOMY" -> "Phổ thông"
    "W", "PREMIUM" -> "Phổ thông đặc biệt"
    "C", "BUSINESS" -> "Thương gia"
    "F", "FIRST" -> "Hạng nhất"
    else -> c
}

/** Ngày giờ ISO của `order-info` (không múi giờ, giờ Việt Nam) → `HH:mm, dd/MM/yyyy` như web; không parse được → chuỗi thô. */
fun displayDateTime(text: String?): String {
    val (date, time) = splitDateTime(text?.replace('T', ' '))
    return if (date == null) text.orEmpty().ifBlank { "—" } else "$time, ${VnDate.ddMMyyyy(date)}"
}
