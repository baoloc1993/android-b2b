package com.example.b2b.feature.settings.domain

import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong
import kotlinx.serialization.Serializable
import com.example.b2b.feature.settings.data.EmailConfigBody
import com.example.b2b.feature.settings.data.EmailConfigDto
import com.example.b2b.feature.settings.data.MailServerBody
import com.example.b2b.feature.settings.data.MailServerDto
import com.example.b2b.feature.settings.data.TicketConfigBody
import com.example.b2b.feature.settings.data.TicketConfigDto

/** Màu của mẫu (C27) — **dữ liệu** chép bảng web, không phải token (DECISIONS pha V vòng 6 "Không thêm token"). */
data class PaletteColor(val name: String, val hex: String)

/** Nháp S63 = 20 field cấu hình vé (giữ nguyên hex gốc tới khi người dùng chọn ô khác). */
@Serializable
data class TicketDraft(
    val templateType: String = "ClassicBlue",
    val customTemplateUrl: String = "",
    val primaryColor: String = "#7c3aed",
    val showTicketNumber: Boolean = false,
    val showFareClass: Boolean = true,
    val showPrice: Boolean = true,
    val showDateOfBirth: Boolean = false,
    val showGender: Boolean = false,
    val hasHeader: Boolean = false,
    val logoUrl: String = "",
    val agencyName: String = "",
    val agencyWebsite: String = "",
    val agencyHotline: String = "",
    val hasRemark: Boolean = false,
    val remarkText: String = "",
    val hasFooter: Boolean = false,
    val footerAddress: String = "",
    val footerHotline: String = "",
    val footerEmail: String = "",
    val footerWebsite: String = "",
)

/** Nháp S66: khối tắt → `Custom*` gửi null. */
@Serializable
data class EmailDraft(
    val template: String = "Mau1",
    val primaryColor: String = TemplateRules.EMAIL_DEFAULT_COLOR,
    val ticketFormat: String = "PDF",
    val attachmentMode: String = "AllInOne",
    val showHeader: Boolean = true,
    val showFooter: Boolean = true,
    val showPrice: Boolean = true,
    val showSeatClass: Boolean = true,
    val showBookingCode: Boolean = true,
    val showDob: Boolean = false,
    val showGender: Boolean = false,
    val headerOn: Boolean = false,
    val customHeader: String = "",
    val headerImageUrl: String = "",
    val logoUrl: String = "",
    val remarkOn: Boolean = false,
    val customRemark: String = "",
    val footerOn: Boolean = false,
    val customFooter: String = "",
)

/** Nháp S67; [password] "••••••••" = giữ mật khẩu cũ. */
@Serializable
data class MailDraft(
    val provider: String = "Gmail",
    val host: String = "smtp.gmail.com",
    val email: String = "no-reply@example.com",
    val username: String = "demotravel.agency",
    val password: String = "",
    val port: String = "587",
    val useSsl: Boolean = true,
    val senderName: String = "DemoTravel Agency",
    val ccEmail: String = "",
)

/** Một công tắc "Tuỳ chọn hiển thị". */
data class Toggle<T>(val label: String, val get: (T) -> Boolean, val set: (T, Boolean) -> T)

/** Mẫu vé (AC-9), email mẫu (AC-10), mail server (AC-11). */
object TemplateRules {
    const val MASK = "••••••••"
    private val EMAIL = Regex("""^[^\s@]+@[^\s@]+\.[^\s@]+$""")
    const val CUSTOM = "Custom"

    /** Web `ticketTemplate.shared.ts` `PALETTE` (6 màu). */
    val TICKET_COLORS = listOf(
        PaletteColor("Xanh dương", "#1D4ED8"),
        PaletteColor("Xanh lá", "#059669"),
        PaletteColor("Đỏ", "#DC2626"),
        PaletteColor("Tím", "#7C3AED"),
        PaletteColor("Cam", "#EA580C"),
        PaletteColor("Xanh navy", "#1E3A5F"),
    )

    /** Web `emailTemplate.shared.ts` (9 màu). */
    val EMAIL_COLORS = listOf(
        PaletteColor("Đỏ", "#DC2626"),
        PaletteColor("Cam", "#EA580C"),
        PaletteColor("Vàng", "#D97706"),
        PaletteColor("Xanh lá", "#16A34A"),
        PaletteColor("Xanh dương", "#2563EB"),
        PaletteColor("Hồng", "#DB2777"),
        PaletteColor("Tím", "#7C3AED"),
        PaletteColor("Nâu", "#78350F"),
        PaletteColor("Xám", "#475569"),
    )

    /** 404 (chưa cấu hình) → ô "Xanh dương" của bảng 9 màu (DECISIONS pha I vòng 6). */
    const val EMAIL_DEFAULT_COLOR = "#2563EB"

    val EMAIL_TEMPLATES =
        listOf(Option("Mau1", "Mẫu 1 — Single Flight"), Option("Mau2", "Mẫu 2 — Multi Segment"), Option("TuyChinh", "Mẫu tùy chỉnh"))
    val TICKET_FORMATS = listOf(Option("PDF", "Dạng PDF"), Option("HTML", "Dạng HTML"), Option("Image", "Dạng ảnh"))
    val ATTACHMENTS =
        listOf(Option("None", "Không đính kèm vé"), Option("AllInOne", "Tất cả chung 1 vé"), Option("PerPassenger", "Mỗi khách 1 vé"))
    val EMAIL_TYPES = listOf(
        Option("OrderInfo", "Thông tin đơn hàng"),
        Option("PaymentConfirm", "Xác nhận thanh toán"),
        Option("TicketIssued", "Thông báo xuất vé"),
        Option("OrderCancelled", "Thông báo hủy đơn hàng"),
        Option("TicketIssuedError", "Thông báo xuất vé lỗi"),
    )
    val PROVIDERS = listOf(
        Option("None", "Không sử dụng"),
        Option("System", "Hệ thống"),
        Option("Gmail", "Google (Gmail)"),
        Option("Outlook", "Outlook"),
        Option("Yahoo", "Yahoo"),
        Option("Other", "Loại khác"),
    )

    val TICKET_TOGGLES = listOf(
        Toggle<TicketDraft>("Hiển thị số vé", { it.showTicketNumber }, { d, v -> d.copy(showTicketNumber = v) }),
        Toggle("Hiển thị hạng chỗ", { it.showFareClass }, { d, v -> d.copy(showFareClass = v) }),
        Toggle("Hiển thị giá", { it.showPrice }, { d, v -> d.copy(showPrice = v) }),
        Toggle("Hiển thị ngày sinh", { it.showDateOfBirth }, { d, v -> d.copy(showDateOfBirth = v) }),
        Toggle("Hiển thị giới tính", { it.showGender }, { d, v -> d.copy(showGender = v) }),
    )

    val EMAIL_TOGGLES = listOf(
        Toggle<EmailDraft>("Hiển thị header", { it.showHeader }, { d, v -> d.copy(showHeader = v) }),
        Toggle("Hiển thị footer", { it.showFooter }, { d, v -> d.copy(showFooter = v) }),
        Toggle("Hiển thị giá vé", { it.showPrice }, { d, v -> d.copy(showPrice = v) }),
        Toggle("Hiển thị hạng chỗ", { it.showSeatClass }, { d, v -> d.copy(showSeatClass = v) }),
        Toggle("Hiển thị mã đặt chỗ", { it.showBookingCode }, { d, v -> d.copy(showBookingCode = v) }),
        Toggle("Hiển thị ngày sinh", { it.showDob }, { d, v -> d.copy(showDob = v) }),
        Toggle("Hiển thị giới tính", { it.showGender }, { d, v -> d.copy(showGender = v) }),
    )

    /** Ô màu đang chọn: khớp hex (không phân biệt hoa thường); hex lạ → ô đầu được đánh dấu, hex gốc giữ trong nháp. */
    fun selectedIndex(palette: List<PaletteColor>, hex: String?): Int =
        palette.indexOfFirst { it.hex.equals(hex?.trim(), ignoreCase = true) }.takeIf { it >= 0 } ?: 0

    fun colorName(palette: List<PaletteColor>, hex: String?): String =
        palette.firstOrNull { it.hex.equals(hex?.trim(), ignoreCase = true) }?.name
            ?: hex?.takeIf { it.isNotBlank() } ?: palette.first().name

    /** "#RRGGBB" → ARGB; hỏng → null. */
    fun argb(hex: String?): Long? {
        val h = hex?.trim()?.removePrefix("#") ?: return null
        if (h.length != 6 || !h.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        return 0xFF000000L or h.toLong(16)
    }

    // ── Mẫu vé ──────────────────────────────────────────────────────────────────

    fun ticketDraft(c: TicketConfigDto) = TicketDraft(
        c.templateType.ifBlank { "ClassicBlue" }, c.customTemplateUrl, c.primaryColor.ifBlank { "#7c3aed" },
        c.showTicketNumber, c.showFareClass,
        c.showPrice, c.showDateOfBirth, c.showGender, c.hasHeader, c.logoUrl, c.agencyName, c.agencyWebsite, c.agencyHotline, c.hasRemark,
        c.remarkText, c.hasFooter, c.footerAddress, c.footerHotline, c.footerEmail, c.footerWebsite,
    )

    fun ticketBody(d: TicketDraft) = TicketConfigBody(
        d.templateType, d.customTemplateUrl.trim(), d.primaryColor, d.showTicketNumber, d.showFareClass, d.showPrice, d.showDateOfBirth,
        d.showGender, d.hasHeader, d.logoUrl, d.agencyName.trim(), d.agencyWebsite.trim(),
        d.agencyHotline.trim(), d.hasRemark, d.remarkText,
        d.hasFooter, d.footerAddress.trim(), d.footerHotline.trim(), d.footerEmail.trim(), d.footerWebsite.trim(),
    )

    /** Custom → cần URL ("Bắt buộc"). */
    fun ticketError(d: TicketDraft, isCustom: Boolean): String? = when {
        !isCustom -> null
        d.customTemplateUrl.isBlank() -> PricingRules.REQUIRED
        !d.customTemplateUrl.trim().let {
            it.startsWith("https://", true) || it.startsWith("http://", true)
        } -> "URL phải bắt đầu bằng http:// hoặc https://"
        else -> null
    }

    fun headerSummary(d: TicketDraft) = listOf(d.agencyName, d.agencyWebsite, d.agencyHotline).filter {
        it.isNotBlank()
    }.joinToString(" · ").ifBlank { "(trống)" }

    fun footerSummary(d: TicketDraft) =
        listOf(d.footerAddress, d.footerHotline, d.footerEmail, d.footerWebsite).filter {
            it.isNotBlank()
        }.joinToString(" · ").ifBlank { "(trống)" }

    // ── Email mẫu ───────────────────────────────────────────────────────────────

    fun emailDraft(c: EmailConfigDto) = EmailDraft(
        template = c.template?.takeIf { it.isNotBlank() } ?: "Mau1",
        primaryColor = c.primaryColor?.takeIf { it.isNotBlank() } ?: EMAIL_DEFAULT_COLOR,
        ticketFormat = c.ticketFormat?.takeIf { it.isNotBlank() } ?: "PDF",
        attachmentMode = c.attachmentMode?.takeIf { it.isNotBlank() } ?: "AllInOne",
        showHeader = c.showHeader ?: true,
        showFooter = c.showFooter ?: true,
        showPrice = c.showPrice ?: true,
        showSeatClass = c.showSeatClass ?: true,
        showBookingCode = c.showBookingCode ?: true,
        showDob = c.showDob ?: false,
        showGender = c.showGender ?: false,
        headerOn = c.customHeader != null || !c.headerImageUrl.isNullOrBlank(),
        customHeader = c.customHeader.orEmpty(),
        headerImageUrl = c.headerImageUrl.orEmpty(),
        logoUrl = c.logoUrl.orEmpty(),
        remarkOn = c.customRemark != null,
        customRemark = c.customRemark.orEmpty(),
        footerOn = c.customFooter != null,
        customFooter = c.customFooter.orEmpty(),
    )

    fun emailBody(d: EmailDraft) = EmailConfigBody(
        template = d.template,
        primaryColor = d.primaryColor,
        ticketFormat = d.ticketFormat,
        attachmentMode = d.attachmentMode,
        showHeader = d.showHeader,
        showFooter = d.showFooter,
        showPrice = d.showPrice,
        showSeatClass = d.showSeatClass,
        showBookingCode = d.showBookingCode,
        showDob = d.showDob,
        showGender = d.showGender,
        customHeader = d.customHeader.takeIf { d.headerOn },
        headerImageUrl = d.headerImageUrl.takeIf { d.headerOn && it.isNotBlank() },
        logoUrl = d.logoUrl.takeIf { it.isNotBlank() },
        customRemark = d.customRemark.takeIf { d.remarkOn },
        customFooter = d.customFooter.takeIf { d.footerOn },
    )

    // ── Mail server ─────────────────────────────────────────────────────────────

    fun mailDraft(m: MailServerDto) = MailDraft(
        provider = m.provider?.takeIf { p -> PROVIDERS.any { it.value == p } } ?: "None",
        host = m.host.orEmpty(),
        email = m.email.orEmpty(),
        username = m.username.orEmpty(),
        password = m.password.orEmpty(),
        port = m.port?.toString().orEmpty(),
        useSsl = m.useSsl ?: false,
        senderName = m.senderName.orEmpty(),
        ccEmail = m.ccEmail.orEmpty(),
    )

    /** Mail server tự cấu hình (≠ Không sử dụng / Hệ thống) cần Host + Email gửi đi (dogfood rushed vòng 6). */
    fun mailError(d: MailDraft): String? = when {
        d.provider == "None" || d.provider == "System" -> null
        d.host.isBlank() || d.email.isBlank() -> "Vui lòng nhập Host và Email gửi đi."
        !EMAIL.matches(d.email.trim()) -> "Email gửi đi không hợp lệ."
        d.ccEmail.isNotBlank() && !EMAIL.matches(d.ccEmail.trim()) -> "CC Email không hợp lệ."
        d.port.isNotBlank() && (d.port.toIntOrNull() ?: 0) !in 1..65535 -> "Cổng phải trong khoảng 1–65535."
        else -> null
    }

    fun portInput(raw: String) = raw.filter(Char::isDigit).take(5)

    /** "Không sử dụng" → ô null + `UseSsl:false`; mật khẩu "••••••••" gửi nguyên (BE giữ cũ); rỗng → null. */
    fun mailBody(d: MailDraft): MailServerBody {
        if (d.provider == "None") return MailServerBody("None", null, null, null, null, null, false, null, null)
        fun s(v: String) = v.trim().ifBlank { null }
        return MailServerBody(
            d.provider, s(d.host), s(d.email), s(d.username),
            d.password.ifBlank {
                null
            },
            d.port.toIntOrNull(), d.useSsl, s(d.senderName), s(d.ccEmail)
        )
    }

    // ── lịch sử ────────────────────────────────────────────────────────────────

    private val OUT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

    /** Lịch sử mẫu vé: BE ghi mã mẫu ("ClassicBlue") trong câu mô tả → thay bằng tên hiển thị của mẫu (vòng 7 AC-6). */
    fun withTemplateNames(description: String?, names: Map<String, String>): String? {
        var s = description ?: return null
        names.forEach { (code, name) -> if (code.isNotBlank() && name.isNotBlank() && code != name) s = s.replace(code, name) }
        return s
    }

    fun dateTime(raw: String?): String {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return "—"
        return runCatching { OffsetDateTime.parse(s).toLocalDateTime().format(OUT) }.getOrNull()
            ?: runCatching { LocalDateTime.parse(s.take(19)).format(OUT) }.getOrNull()
            ?: s
    }
}

/** Ảnh tải lên (C25) — bản của `feature/settings` (feature không import nhau). */
object ImageRules {
    const val MAX_EDGE = 1600
    const val MAX_BYTES = 2 * 1024 * 1024
    val QUALITY_STEPS = listOf(90, 82, 74, 66, 58, 50, 42)
    const val UPLOAD_FAILED = "Không tải được ảnh lên. Vui lòng thử lại."

    fun targetSize(width: Int, height: Int, maxEdge: Int = MAX_EDGE): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 0 to 0
        val longEdge = maxOf(width, height)
        if (longEdge <= maxEdge) return width to height
        val scale = maxEdge.toDouble() / longEdge
        return maxOf(1, (width * scale).roundToLong().toInt()) to maxOf(1, (height * scale).roundToLong().toInt())
    }

    fun sampleSize(width: Int, height: Int, maxEdge: Int = MAX_EDGE): Int {
        var s = 1
        val longEdge = maxOf(width, height)
        while (longEdge / (s * 2) >= maxEdge) s *= 2
        return s
    }

    /** BE 400 → câu BE (đã là tiếng Việt: "File không được vượt quá 2MB", "Chỉ chấp nhận file JPG hoặc PNG"…). */
    fun uploadError(raw: String?): String = raw?.trim()?.takeIf { it.isNotEmpty() } ?: UPLOAD_FAILED
}
