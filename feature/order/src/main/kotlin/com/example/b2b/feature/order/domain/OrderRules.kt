package com.example.b2b.feature.order.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.designsystem.statusKind
import com.example.b2b.feature.order.data.BookingContentDto
import com.example.b2b.feature.order.data.BookingDetailDto
import com.example.b2b.feature.order.data.BookingRowDto
import com.example.b2b.feature.order.data.ReservationDto

/** Luật thuần của vòng 4 — `ARCHITECTURE.md §6` (đơn hàng, xuất vé), DECISIONS 2026-10-01. */
object OrderRules {
    /** Mã đơn: `3` hoàn thành, `4` huỷ (proc `sp_Order_Status_Update`). */
    const val ORDER_DONE = "3"
    const val ORDER_CANCELLED = "4"

    /** PNR: `1` đã xuất · `2`/`3`/`5` void / huỷ / hoàn · khác = chưa xuất. */
    const val PNR_ISSUED = "1"
    private val PNR_DEAD = setOf("2", "3", "5")

    fun pnrIssued(status: String?): Boolean = status?.trim() == PNR_ISSUED

    fun pnrDead(status: String?): Boolean = status?.trim() in PNR_DEAD

    fun pnrFinal(status: String?): Boolean = pnrIssued(status) || pnrDead(status)

    fun pnrPending(status: String?): Boolean = !pnrFinal(status)

    /**
     * Màu huy hiệu PNR theo mã (`WEB-PARITY.md §4`, vòng 7): `1` đã xuất = xanh lá · `0` giữ chỗ = cam · `2` void = xám ·
     * `3` huỷ = đỏ · `5` hoàn = thông tin. Mã lạ → theo chữ hiển thị ([label]) như `StatusCell` của web.
     */
    fun pnrKind(status: String?, label: String? = null): TagKind = when (status?.trim()) {
        "1" -> TagKind.Success
        "0" -> TagKind.Pending
        "2" -> TagKind.Neutral
        "3" -> TagKind.Failed
        "5" -> TagKind.Info
        else -> statusKind(label)
    }

    /** Màu huy hiệu đơn: `3` hoàn thành = xanh lá · `4` huỷ = đỏ · còn lại theo chữ ([label]). */
    fun orderKind(status: String?, label: String? = null): TagKind = when (status?.trim()) {
        ORDER_DONE -> TagKind.Success
        ORDER_CANCELLED -> TagKind.Failed
        else -> statusKind(label)
    }

    /** Đơn đã quá hạn thanh toán: còn mở (chưa hoàn thành / huỷ), chưa có giao dịch và hạn đã qua ([now]). */
    fun overdue(orderStatus: String?, deadline: String?, paymentCount: Int, now: LocalDateTime = LocalDateTime.now()): Boolean {
        val d = parseDateTime(deadline) ?: return false
        return orderStatus?.trim() !in setOf(ORDER_DONE, ORDER_CANCELLED) && paymentCount == 0 && d.isBefore(now)
    }

    /** Nút "Xuất vé" (AC-5): quyền Add · có PNR chưa xuất · đơn không huỷ · không bị `IssueGuard` giữ. */
    fun canIssue(canAdd: Boolean, orderStatus: String?, pnrs: List<BookingContentDto>?, guarded: Boolean): Boolean =
        canAdd && !guarded && orderStatus?.trim() != ORDER_CANCELLED && pnrs.orEmpty().any { pnrPending(it.status) }

    /** Nút "Thanh toán" (AC-2): chưa có giao dịch thanh toán và đơn không hoàn thành / huỷ. */
    fun canPay(orderStatus: String?, paymentsLoaded: Boolean, paymentCount: Int): Boolean =
        paymentsLoaded && paymentCount == 0 && orderStatus?.trim() !in setOf(ORDER_DONE, ORDER_CANCELLED)

    sealed interface IssueProgress {
        data object Running : IssueProgress

        data object AllIssued : IssueProgress

        /** Đã về trạng thái cuối nhưng có PNR không xuất được. */
        data class SomeFailed(val failed: List<BookingContentDto>) : IssueProgress
    }

    /**
     * Theo dõi xuất vé (DECISIONS pha I vòng 4 — challenge): xét các PNR **chưa xuất lúc gửi lệnh** ([pendingIds]).
     * Còn PNR chưa về trạng thái cuối → Running; tất cả `1` → AllIssued; có `2`/`3`/`5` → SomeFailed.
     */
    fun issueProgress(pendingIds: Set<Long>, now: List<BookingContentDto>): IssueProgress {
        val watched = now.filter { it.id in pendingIds }
        if (watched.isEmpty() || watched.any { pnrPending(it.status) }) return IssueProgress.Running
        val failed = watched.filter { pnrDead(it.status) }
        return if (failed.isEmpty()) IssueProgress.AllIssued else IssueProgress.SomeFailed(failed)
    }

    /** S26 lọc trên danh sách đã tải: mã đơn, số hiệu, sân bay, hãng (như web `cb639f0` `matchesBookingQuery`). */
    fun matchesReservation(r: ReservationDto, query: String): Boolean {
        val q = query.trim().uppercase()
        if (q.isEmpty()) return true
        val hay = listOfNotNull(
            r.orderId.toString(),
            "DH${r.orderId}",
            r.flightNumber,
            r.airline,
            r.depAirport,
            r.arrAirport,
            r.airline?.let { a -> r.flightNumber?.let { if (it.startsWith(a, ignoreCase = true)) it else a + it } },
        ).joinToString(" ").uppercase()
        return q in hay
    }

    /** S24: BE không `ORDER BY` → sắp trong trang theo `TimePurchase` mới nhất trước (DECISIONS 2026-10-01). */
    fun sortBookings(rows: List<BookingRowDto>): List<BookingRowDto> =
        rows.sortedByDescending { parseDateTime(it.timePurchase) ?: LocalDateTime.MIN }

    /** Năm nhỏ nhất tấm "Ngày đặt" nhận (S21 / S24) — lớn nhất là năm sau năm hiện tại (vòng 7, AC-8). */
    const val MIN_FILTER_YEAR = 2015

    /** Từ khoá S21 đủ dài để gọi `search` (AC-1: ≥ 2 ký tự). */
    fun isSearch(keyword: String): Boolean = keyword.trim().length >= 2

    // ── Banner "Có thay đổi lịch bay" (S23, vòng 8 AC-1) ──────────────────────────

    private const val GDS_MONTHS = "JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC"
    private val GDS_DATE = Regex("""\b(\d{2}(?:$GDS_MONTHS))\b""")
    private val GDS_ROUTE = Regex("""\b([A-Z]{3})([A-Z]{3})\b""")
    private val GDS_FLIGHT = Regex("""\b([A-Z0-9]{2})\s?(\d{3,4})\b""")
    private val GDS_TIME = Regex("""\b\d{3,4}[AP]?\b""")

    /** Mỗi dòng chặng của mặt booking GDS → khoá "số hiệu | ngày | chặng | giờ" (bỏ trạng thái, hạng, số khách). */
    fun gdsSegments(text: String?): List<String> = text.orEmpty().lines().mapNotNull { line ->
        val date = GDS_DATE.find(line) ?: return@mapNotNull null
        val route = GDS_ROUTE.find(line, date.range.last + 1) ?: return@mapNotNull null
        val flight = GDS_FLIGHT.find(line.substring(0, date.range.first)) ?: return@mapNotNull null
        val times = GDS_TIME.findAll(line.substring(route.range.last + 1)).map { it.value }.take(2).toList()
        listOf(flight.groupValues[1] + flight.groupValues[2], date.value, route.value, times.joinToString("-")).joinToString("|")
    }

    /**
     * Có thay đổi **lịch bay** (giờ / chặng / số hiệu) giữa mặt booking cũ và mới. BE `HasScheduleChange` báo dương tính giả khi chỉ
     * khác chữ mặt booking (trạng thái, ghi chú, số dòng) — so riêng các dòng chặng; không đọc được dòng chặng nào thì tin cờ của BE.
     */
    fun scheduleChanged(beFlag: Boolean, old: String?, new: String?): Boolean {
        val a = gdsSegments(old)
        val b = gdsSegments(new)
        return if (a.isEmpty() && b.isEmpty()) beFlag else a != b
    }

    /** Hành lý ký gửi của hành khách [index] ở mọi đặt chỗ đã tải (web `listBaggage`, S25 cùng nguồn), bỏ trùng. */
    fun freeBaggage(bookings: List<BookingDetailDto>, index: Int): List<String> = bookings
        .flatMap { b -> b.passengers.filter { it.index == index }.flatMap { it.baggage } }
        .filter { it.type.equals("FreeBaggage", true) && !it.value.isNullOrBlank() }
        .mapNotNull { it.value }
        .distinct()

    /** Số hiện ở "Chi tiết giá" cho một đặt chỗ — công thức web `PassengerPricingTableCard` / `totalAmount` (vòng 8 AC-1). */
    data class BookingPrice(val ticket: Double, val taxAndFee: Double, val total: Double, val currency: String?)

    /**
     * "Giá vé" = tổng `BasePrice` các nhóm khách (`TotalBasePrice`), "Thuế & phí" = `TaxAndFee`, "Tổng tiền" = `TotalPrice.Amount`
     * kèm **tiền tệ của chính booking** — không lấy tổng đơn trừ thuế (3.570.000 thay vì 3.060.000).
     */
    fun bookingPrice(b: BookingDetailDto): BookingPrice? {
        val total = b.totalPrice ?: return null
        val fare = b.flightFare?.fareInfo
        val pax = fare?.farePax.orEmpty()
        val ticket = fare?.totalBasePrice?.takeIf { it != 0.0 } ?: pax.sumOf { it.basePrice }
        val tax = fare?.totalTaxAndFee?.takeIf { it != 0.0 } ?: pax.sumOf { it.taxAndFee }
        return BookingPrice(ticket, tax, total.amount, total.currency)
    }

    // ── Ngày giờ ────────────────────────────────────────────────────────────────

    private val DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val HM = DateTimeFormatter.ofPattern("HH:mm")
    private val GDS = DateTimeFormatter.ofPattern("yyyyMMdd HHmm")

    /**
     * ISO của .NET (`2026-10-01T10:00:00`, có thể kèm phần lẻ / `Z`), ISO cách bằng dấu cách (`2026-10-04 05:00:00` —
     * `reservations` trả `DateTime.ToString()` qua `ToStr`, báo cáo test 2026-10-01 A-01), .NET mặc định
     * (`10/4/2026 5:00:00 AM` · `04/10/2026 05:00:00`) hoặc kiểu GDS `yyyyMMdd HHmm`. Web dùng `new Date(str)` nên đọc được
     * mọi dạng này; app phải đọc đủ, nếu không giờ rơi về 00:00 (chỉ còn ngày).
     */
    fun parseDateTime(text: String?): LocalDateTime? {
        val t = text?.trim().orEmpty()
        if (t.isEmpty()) return null
        val iso = t.substringBefore('.').removeSuffix("Z").take(19)
        runCatching { return LocalDateTime.parse(iso) }
        runCatching { return LocalDateTime.parse(iso.replaceFirst(' ', 'T')) }
        runCatching { return LocalDateTime.parse(t, GDS) }
        DOTNET.forEach { f -> runCatching { return LocalDateTime.parse(t, f) } }
        runCatching { return LocalDate.parse(t.take(10)).atStartOfDay() }
        return null
    }

    /** Chuỗi `DateTime.ToString()` của .NET theo culture máy chủ: `M/d/yyyy h:mm:ss tt` (en-US) hoặc `dd/MM/yyyy HH:mm:ss` (vi-VN). */
    private val DOTNET = listOf(
        DateTimeFormatter.ofPattern("M/d/yyyy h:mm:ss a", java.util.Locale.US),
        DateTimeFormatter.ofPattern("M/d/yyyy H:mm:ss", java.util.Locale.US),
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"),
        DateTimeFormatter.ofPattern("d/M/yyyy H:mm:ss"),
    )

    /** Ngày giấy tờ của booking-detail BE trả `yyyyMMdd` ("20300101") — web đổi thành 01/01/2030 (vòng 9, S25). */
    private val COMPACT_DATE = Regex("""^(\d{4})(\d{2})(\d{2})$""")

    fun date(text: String?): String {
        COMPACT_DATE.matchEntire(text.orEmpty().trim())?.let { m ->
            return "${m.groupValues[3]}/${m.groupValues[2]}/${m.groupValues[1]}"
        }
        return parseDateTime(text)?.format(DMY) ?: text.orEmpty().ifBlank { "—" }
    }

    /**
     * SĐT liên hệ S22 = mã vùng + số, **liền, không cách** như web (S25 / web chi tiết hiện `+84912345000`; BE có đơn trả
     * `+84` + `0912345000` → web `+840912345000`, S25 cũng thế). Không đoán bỏ "0" — dữ liệu BE (vòng 9).
     */
    fun contactPhone(dialCode: String?, phone: String?): String =
        (dialCode.orEmpty().trim() + phone.orEmpty().trim()).trim()

    fun time(text: String?): String = parseDateTime(text)?.format(HM) ?: "—"

    fun dateTime(text: String?): String =
        parseDateTime(text)?.let { "${it.format(HM)} ${it.format(DMY)}" } ?: text.orEmpty().ifBlank { "—" }

    /** Ô `dd/mm/yyyy` của tấm "Ngày đặt" → ISO gửi BE; sai → null. */
    fun parseDmy(text: String): LocalDate? = runCatching { LocalDate.parse(text.trim(), DMY_STRICT) }.getOrNull()

    private val DMY_STRICT = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(java.time.format.ResolverStyle.STRICT)

    fun dmy(date: LocalDate): String = date.format(DMY)

    /** Loại khách ADT / CHD / INF → nhãn. */
    fun paxType(code: String?): String = when (code?.uppercase()) {
        "ADT" -> "Người lớn"
        "CHD" -> "Trẻ em"
        "INF" -> "Em bé"
        else -> code.orEmpty()
    }

    fun gender(code: String?): String = when (code?.uppercase()) {
        "M", "MR", "MALE", "NAM" -> "Nam"
        "F", "MS", "MRS", "FEMALE", "NU", "NỮ" -> "Nữ"
        else -> code.orEmpty()
    }

    fun wayType(code: String?): String = when (code?.trim()) {
        "0", "1" -> "Chiều đi" // BE: WayType "0" = một chiều (dogfood production 2026-10-02: hiện "Chặng 0")
        "2" -> "Chiều về"
        null, "" -> ""
        else -> "Chặng $code"
    }
}
