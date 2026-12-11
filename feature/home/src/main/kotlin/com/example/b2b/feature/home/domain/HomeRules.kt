package com.example.b2b.feature.home.domain

import com.example.b2b.core.model.Money

/** Chặng + ngày đọc từ `dataSearch` của `home-page/deal-flights` ("NGO-HAN-12/11/2026-22/11/2026"). */
data class DealSearch(val from: String, val to: String, val departIso: String, val returnIso: String?)

/** Một chuyến bay ưa thích đã chuẩn hoá (C41). */
data class DealFlight(val title: String, val price: String, val dates: String, val imageUrl: String, val search: DealSearch?)

data class LandingItem(val name: String, val pageUrl: String, val imageUrl: String)

enum class ActivityTag(val label: String) { HOT("Hot"), SALE("Sale"), TRAVEL("Du lịch") }

data class Activity(
    val id: Long,
    val name: String,
    val imageUrl: String,
    val location: String,
    val tag: ActivityTag,
    val rating: String,
    val reviews: Int,
    val booked: String,
    val price: String,
    val discount: Int,
)

data class Voucher(val name: String, val code: String, val description: String)

/** Quy tắc thuần của trang chủ (vòng 14) — chép hành vi web `TrendingFlightsSection` / `PopularActivitiesSection`. */
object HomeRules {
    const val DEMOTRAVEL_BASE = "https://example.com"
    const val FILE_BASE = "https://files.example.com"
    private const val BACKSLASH = '\\'

    private val iata = Regex("^[A-Za-z]{3}$")

    /**
     * `DEP-ARR-dd/MM/yyyy[-dd/MM/yyyy]` → [DealSearch]. Sai khuôn / mã không phải 3 chữ cái / ngày không có thật / ngày đi đã qua /
     * ngày về trước ngày đi → null (mở form trống, không điền dữ liệu lạ — dogfood breaker vòng 14).
     */
    fun parseDataSearch(raw: String?, today: java.time.LocalDate = java.time.LocalDate.now()): DealSearch? {
        val parts = raw?.trim()?.split("-").orEmpty()
        if (parts.size !in 3..4 || !iata.matches(parts[0]) || !iata.matches(parts[1])) return null
        val depart = dateOf(parts[2]) ?: return null
        val ret = parts.getOrNull(3)?.let { dateOf(it) ?: return null }
        if (parts[0].equals(parts[1], ignoreCase = true)) return null
        if (depart.isBefore(today) || (ret != null && ret.isBefore(depart))) return null
        return DealSearch(parts[0].uppercase(), parts[1].uppercase(), depart.toString(), ret?.toString())
    }

    private fun dateOf(ddmmyyyy: String): java.time.LocalDate? {
        val p = ddmmyyyy.trim().split("/")
        val shapeOk = p.size == 3 && p[0].length in 1..2 && p[1].length in 1..2 && p[2].length == 4 && p.all { s -> s.all { it.isDigit() } }
        if (!shapeOk) return null
        return runCatching { java.time.LocalDate.of(p[2].toInt(), p[1].toInt(), p[0].toInt()) }.getOrNull()
    }

    /**
     * `//files.example.com/…` → https; đường dẫn tương đối → nối [FILE_BASE]; rỗng → "". Chỉ nhận **https** tới `example.com` và
     * `*.example.com` — ảnh từ host lạ lộ IP người dùng (reviewer TB-1 vòng 14) → "" (khung skeleton).
     */
    fun imageUrl(raw: String?): String {
        val u = raw?.trim().orEmpty()
        val abs = when {
            u.isEmpty() -> ""
            u.startsWith("//") -> "https:$u"
            u.startsWith("https://") -> u
            u.startsWith("http") -> ""
            u.startsWith("/") -> FILE_BASE + u
            else -> "$FILE_BASE/$u"
        }
        val host = abs.removePrefix("https://").substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        val own = host == "example.com" || host.endsWith(".example.com")
        return if (abs.startsWith("https://") && own && !abs.contains('@') && !abs.contains(BACKSLASH)) abs else ""
    }

    /** Giá BE ở dạng chuỗi ("19,435,000") hoặc số → "19.435.000 VND" (web `formatVnd` + tiền tệ). */
    fun price(raw: String?, currency: String?): String {
        val n = Money.parse(raw)
        val cur = currency?.trim().orEmpty().ifEmpty { "VND" }
        if (n == null) return listOf(raw?.trim().orEmpty(), cur).filter { it.isNotEmpty() }.joinToString(" ")
        return group(n.toLong()) + " " + cur
    }

    fun price(amount: Double, currency: String?): String = group(amount.toLong()) + " " + currency?.trim().orEmpty().ifEmpty { "VND" }

    private fun group(v: Long): String = v.toString().reversed().chunked(3).joinToString(".").reversed()

    fun tag(isHot: Boolean, discountPercent: Int): ActivityTag = when {
        isHot -> ActivityTag.HOT
        discountPercent > 0 -> ActivityTag.SALE
        else -> ActivityTag.TRAVEL
    }

    /** Điểm sao: BE trả 0 → web hiện "4.9"; số khác → một chữ số thập phân. */
    fun rating(rate: Double): String = if (rate > 0) String.format(java.util.Locale.US, "%.1f", rate) else "4.9"

    /** "12.345 Đã được đặt"; 0 → "50K+ Đã được đặt" (đúng web). */
    fun booked(count: Int): String =
        (if (count > 0) group(count.toLong()) else "50K+") + " Đã được đặt"

    private val safePath = Regex("^/[A-Za-z0-9_./%?=&#~-]*\$")

    /**
     * Liên kết "Khám phá" mở trang example.com ở trình duyệt. Chỉ nhận đường dẫn tuyệt đối thuần (bắt đầu bằng một "/", không "//",
     * không ký tự lạ): `@evil.example/x` ghép sau "https://example.com" từng trỏ sang host khác (breaker vòng 14). Sai → null.
     */
    fun landingUrl(
        pageUrl: String
    ): String? = if (!pageUrl.startsWith("//") && safePath.matches(pageUrl)) DEMOTRAVEL_BASE + pageUrl else null
}
