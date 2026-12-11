package com.example.b2b.feature.accountadmin.domain

import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong
import kotlinx.serialization.Serializable
import com.example.b2b.feature.accountadmin.data.AccountDto
import com.example.b2b.feature.accountadmin.data.AccountPermissionDto
import com.example.b2b.feature.accountadmin.data.CreateAccountBody
import com.example.b2b.feature.accountadmin.data.OverrideBody
import com.example.b2b.feature.accountadmin.data.UpdateAccountBody

/** Một trong 9 quyền ghi đè theo người (`PRD.md §3` AC-3) — [short] là nhãn huy hiệu ở S52 (null = không hiện ở dòng). */
data class OverrideItem(val code: String, val label: String, val short: String?)

/** Nháp S54 — trong `SavedStateHandle` (JSON). [overrides] đủ 9 mã. */
@Serializable
data class AccountDraft(
    val fullName: String = "",
    val userName: String = "",
    val roleCode: String = "",
    val roleName: String? = null,
    val phone: String = "",
    val email: String = "",
    val note: String = "",
    val avatarUrl: String? = null,
    val isActive: Boolean = true,
    val overrides: Map<String, Boolean> = AccountRules.OVERRIDES.associate { it.code to false },
)

data class AccountErrors(
    val fullName: String? = null,
    val userName: String? = null,
    val roleCode: String? = null,
    val phone: String? = null,
    val email: String? = null,
) {
    val isEmpty: Boolean get() = listOf(fullName, userName, roleCode, phone, email).all { it == null }
}

/** Logic thuần của tài khoản (S52–S56) — test được không cần Android. */
object AccountRules {
    const val PAGE_SIZE = 20
    const val SEARCH_DEBOUNCE_MS = 300L

    /** Họ tên tối đa 100 ký tự, chặn ngay tại ô (vòng 7 AC-6). */
    const val FULL_NAME_MAX = 100
    const val DUPLICATE_USERNAME = "Tên đăng nhập đã tồn tại."
    const val DELETE_FK = "Không xóa được tài khoản này. Hãy khóa tài khoản thay vì xóa."
    const val CREATE_UNKNOWN = "Chưa rõ tài khoản đã được tạo hay chưa. Kiểm tra danh sách trước khi tạo lại — nếu tài khoản đã có, " +
        "dùng \"Đổi mật khẩu\" ở chi tiết tài khoản để cấp mật khẩu mới."
    const val PASSWORD_UNKNOWN = "Chưa rõ mật khẩu đã được đổi hay chưa."
    const val CHANGE_PASSWORD_CODE = "USER_ACCOUNT.ChangePassword"

    /** Thứ tự = form web `AddUserModal` (`PERMISSION_FUNCTION_MAP`); 4 mã đầu là chuỗi đặt vé. */
    val OVERRIDES = listOf(
        OverrideItem("FLIGHT_SEARCH", "Cho phép tìm kiếm", "Tìm kiếm"),
        OverrideItem("FLIGHT_BOOKING", "Cho phép đặt chỗ", "Đặt chỗ"),
        OverrideItem("FLIGHT_TICKET", "Cho phép xuất vé", "Xuất vé"),
        OverrideItem("FLIGHT_VOID", "Cho phép void vé", "Void vé"),
        OverrideItem("BRANCH_DATA_ALL", "Xem dữ liệu tất cả chi nhánh", null),
        OverrideItem("ACCOUNT_DATA_ALL", "Xem dữ liệu tất cả tài khoản", null),
        OverrideItem("RECEIPT_APPROVE", "Duyệt chứng từ thu tiền", "Duyệt CT"),
        OverrideItem("AGENT_BALANCE_VIEW", "Xem số dư đại lý", null),
        OverrideItem("CREDIT_LIMIT_SET", "Nhập hạn mức nợ cho đại lý", null),
    )
    val CHAIN: List<String> = OVERRIDES.take(4).map { it.code }

    /** Ô tick chuỗi: ô sau chỉ tick được khi ô trước đã tick. */
    fun chainEnabled(overrides: Map<String, Boolean>, code: String): Boolean {
        val i = CHAIN.indexOf(code)
        return i <= 0 || overrides[CHAIN[i - 1]] == true
    }

    /** Đảo một ô; bỏ tick ô cha trong chuỗi → các ô con tự bỏ (như web `handleValuesChange`). */
    fun toggle(overrides: Map<String, Boolean>, code: String): Map<String, Boolean> {
        if (!chainEnabled(overrides, code)) return overrides
        val on = overrides[code] != true
        val next = overrides.toMutableMap()
        next[code] = on
        val i = CHAIN.indexOf(code)
        if (!on && i >= 0) CHAIN.drop(i + 1).forEach { next[it] = false }
        return next
    }

    /** Huy hiệu ✓/✕ ở dòng S52 theo thứ tự "Tìm kiếm · Đặt chỗ · Xuất vé · Void vé · Duyệt CT". */
    fun badges(perms: List<AccountPermissionDto>): List<Pair<String, Boolean>> {
        val allowed = perms.associate { it.functionCode to it.allowed }
        return OVERRIDES.filter { it.short != null }.map { it.short!! to (allowed[it.code] == true) }
    }

    /** 9 dòng thẻ "Quyền hạn (chỉ đọc)" ở S53 — nhãn BE, thiếu thì nhãn form. */
    fun readOnlyRows(perms: List<AccountPermissionDto>): List<Pair<String, Boolean>> {
        val byCode = perms.associateBy { it.functionCode }
        return OVERRIDES.map { o -> (byCode[o.code]?.label?.takeIf { it.isNotBlank() } ?: o.label) to (byCode[o.code]?.allowed == true) }
    }

    /** Chữ cái đầu của họ tên — như web (`fullName[0]`). */
    fun initials(name: String?): String {
        val words = name.orEmpty().trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return "?"
        return words.first().take(1).uppercase()
    }

    /** "{roleCode} · {roleName}" (web: tooltip = roleName). */
    fun roleLine(code: String?, name: String?): String =
        listOfNotNull(code?.takeIf { it.isNotBlank() }, name?.takeIf { it.isNotBlank() && it != code }).joinToString(" · ").ifBlank { "—" }

    fun isSelf(account: AccountDto, currentUserName: String): Boolean = isSelfName(account.userName.orEmpty(), currentUserName)

    fun isSelfName(userName: String, currentUserName: String): Boolean =
        currentUserName.isNotBlank() && userName.equals(currentUserName, ignoreCase = true)

    /**
     * Nhóm chọn được ở S54: nhóm hệ thống "SA" chỉ hiện với người quản được nhóm quyền
     * (dogfood breaker vòng 6; DECISIONS pha I vòng 6). Nhóm đang gán sẵn vẫn giữ để form sửa không mất.
     */
    fun grantableRoles(roles: List<com.example.b2b.feature.accountadmin.data.RoleDto>, canGrantSuperAdmin: Boolean, current: String) =
        if (canGrantSuperAdmin) roles else roles.filter { !it.code.equals(SUPER_ADMIN, ignoreCase = true) || it.code == current }

    const val SUPER_ADMIN = "SA"

    // ── Form S54 ──────────────────────────────────────────────────────────────

    fun draftOf(a: AccountDto, perms: List<AccountPermissionDto>): AccountDraft {
        val allowed = perms.associate { it.functionCode to it.allowed }
        return AccountDraft(
            fullName = a.fullName.orEmpty(),
            userName = a.userName.orEmpty(),
            // Nhiều nhóm ("SA, TK") → form một nhóm như web: lấy mã đầu.
            roleCode = a.roleCode.orEmpty().split(",").first().trim(),
            roleName = a.roleName,
            phone = a.phone.orEmpty(),
            email = a.email.orEmpty(),
            note = a.note.orEmpty(),
            avatarUrl = a.avatarUrl?.takeIf { it.isNotBlank() },
            isActive = !a.isLocked,
            overrides = OVERRIDES.associate { it.code to (allowed[it.code] == true) },
        )
    }

    private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

    /** 10–12 chữ số; cho "+84" / "84" đầu số (BE `Phone is required and must be valid.`). */
    fun phoneValid(raw: String): Boolean {
        var s = raw.trim().replace(" ", "")
        if (s.startsWith("+84")) s = "0" + s.drop(3)
        return s.all(Char::isDigit) && s.length in 10..12
    }

    fun phoneInput(raw: String): String = raw.filterIndexed { i, c -> c.isDigit() || (c == '+' && i == 0) }.take(13)

    fun validate(d: AccountDraft, isEdit: Boolean): AccountErrors = AccountErrors(
        fullName = "Vui lòng nhập họ và tên".takeIf { d.fullName.isBlank() },
        userName = "Vui lòng nhập tên đăng nhập".takeIf { !isEdit && d.userName.isBlank() },
        roleCode = "Chọn nhóm tài khoản".takeIf { d.roleCode.isBlank() },
        phone = when {
            d.phone.isBlank() -> "Vui lòng nhập điện thoại"
            !phoneValid(d.phone) -> "Điện thoại phải có 10–12 chữ số"
            else -> null
        },
        email = when {
            d.email.isBlank() -> "Vui lòng nhập email"
            !EMAIL.matches(d.email.trim()) -> "Email không hợp lệ"
            else -> null
        },
    )

    private fun overrides(d: AccountDraft) = OVERRIDES.map { OverrideBody(it.code, d.overrides[it.code] == true) }

    /** `Password` không gửi (null) → BE sinh mật khẩu (DECISIONS pha V vòng 6 "Tạo tài khoản"); luôn gửi đủ 9 override. */
    fun createBody(d: AccountDraft) = CreateAccountBody(
        userName = d.userName.trim(),
        fullName = d.fullName.trim(),
        roleCode = d.roleCode,
        phone = d.phone.trim(),
        email = d.email.trim(),
        isActive = d.isActive,
        note = d.note.trim(),
        avatarUrl = d.avatarUrl,
        permissionOverrides = overrides(d),
    )

    fun updateBody(d: AccountDraft) = UpdateAccountBody(
        fullName = d.fullName.trim(),
        roleCode = d.roleCode,
        phone = d.phone.trim(),
        email = d.email.trim(),
        isActive = d.isActive,
        note = d.note.trim(),
        avatarUrl = d.avatarUrl,
        permissionOverrides = overrides(d),
    )

    /** Câu 400 tiếng Anh của BE → tiếng Việt (luật #7); câu lạ giữ nguyên. */
    fun message(raw: String?): String {
        val m = raw?.trim().orEmpty()
        return when (m.lowercase()) {
            "username already exists." -> DUPLICATE_USERNAME
            "username and fullname are required." -> "Vui lòng nhập họ tên và tên đăng nhập."
            "rolecode is required." -> "Chọn nhóm tài khoản."
            "phone is required and must be valid." -> "Điện thoại không hợp lệ (10–12 chữ số)."
            "email is required and must be valid." -> "Email không hợp lệ."
            "newpassword is required." -> "Vui lòng nhập mật khẩu mới."
            "code already exists." -> GroupRules.DUPLICATE_CODE
            "code and name are required." -> "Vui lòng nhập Mã nhóm và Tên nhóm."
            "code must be at most 6 characters." -> GroupRules.CODE_TOO_LONG
            "name is required." -> "Vui lòng nhập Tên nhóm."
            "functions is required." -> "Chưa có quyền nào để lưu."
            else -> m
        }
    }

    // ── Đổi mật khẩu S55 ──────────────────────────────────────────────────────

    data class PasswordCheck(val length: Boolean, val mix: Boolean, val special: Boolean) {
        val ok: Boolean get() = length && mix && special
    }

    fun checkPassword(pw: String) = PasswordCheck(
        length = pw.length in 8..20,
        mix = pw.any(Char::isUpperCase) && pw.any(Char::isLowerCase) && pw.any(Char::isDigit),
        special = pw.any { !it.isLetterOrDigit() && !it.isWhitespace() },
    )

    // ── Lịch sử S56 ───────────────────────────────────────────────────────────

    private val OUT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

    /** ISO (có / không offset) → "dd/MM/yyyy HH:mm"; không đọc được → chuỗi thô. */
    fun dateTime(raw: String?): String {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return "—"
        return runCatching { OffsetDateTime.parse(s).toLocalDateTime().format(OUT) }.getOrNull()
            ?: runCatching { LocalDateTime.parse(s.take(19)).format(OUT) }.getOrNull()
            ?: s
    }
}

/** Ảnh tải lên (C25) — như `ImageRules` vòng 5 của `feature/paymentconfig` (feature không import nhau). */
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

    /** BE 400 của `upload-logo-image` → câu tiếng Việt như web ("Chỉ chấp nhận ảnh JPG hoặc PNG." / "Ảnh vượt quá 2MB."). */
    fun uploadError(raw: String?): String {
        val m = raw?.trim().orEmpty()
        return when {
            m.isEmpty() -> UPLOAD_FAILED
            m.contains("JPG", ignoreCase = true) || m.contains("không hợp lệ", ignoreCase = true) -> "Chỉ chấp nhận ảnh JPG hoặc PNG."
            m.contains("2MB", ignoreCase = true) -> "Ảnh vượt quá 2MB."
            else -> m
        }
    }
}
