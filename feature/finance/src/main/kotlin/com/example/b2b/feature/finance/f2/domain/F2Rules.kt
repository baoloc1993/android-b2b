package com.example.b2b.feature.finance.f2.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import com.example.b2b.core.model.Money
import com.example.b2b.core.model.Validation
import com.example.b2b.feature.finance.f2.data.SupplierDto
import com.example.b2b.feature.finance.f2.data.SupplierUpsertBody
import com.example.b2b.feature.finance.f2.data.TopupCreateBody

/** Luật thuần của phần Đại lý F2 (S36–S43) — tách khỏi UI để unit test. */
object F2Rules {
    const val STATUS_PENDING = "Chưa duyệt"
    const val STATUS_APPROVED = "Đã duyệt"
    const val TYPE_COLLECT = "Thu tiền"
    const val TYPE_REFUND = "Hoàn tiền"
    const val SUPPLIER_TYPE = "Đại lý cấp 2"
    const val ACTIVE = "Hoạt động"

    /** Hạn mức nợ: 4 mức như web (`ARCHITECTURE.md §6` `SupplierDraft`). */
    val DEBT_LIMITS = listOf(0.0, 10_000_000.0, 50_000_000.0, 100_000_000.0)
    val CURRENCIES = listOf("VND", "EUR", "JPY")

    /** Nhãn hạn mức nợ như web: "0 (Không hạn mức)", còn lại "10.000.000 đ" (vòng 7 AC-7). */
    fun debtLimitLabel(v: Double): String = if (v == 0.0) "0 (Không hạn mức)" else Money.vnd(v)
    val PAYMENT_METHODS = listOf("Tiền mặt", "Chuyển khoản", "Cổng thanh toán")
    const val DEFAULT_PAYMENT_METHOD = "Chuyển khoản"

    const val REQUIRED = "Vui lòng điền đầy đủ các thông tin bắt buộc (*)."
    const val BAD_EMAIL = "Định dạng email không hợp lệ."

    // ── Phiếu nạp (S41) ────────────────────────────────────────────────────────

    /** Nút "Duyệt": phiếu "Chưa duyệt" + `FINANCE_F2_DEPOSIT` `canEdit` (DECISIONS pha V vòng 5). */
    fun canApprove(status: String?, canEdit: Boolean): Boolean = canEdit && isPending(status)

    /** Nút "Xóa": **chỉ** phiếu "Chưa duyệt"; phiếu đã duyệt là chứng từ, không xoá. */
    fun canDelete(status: String?, canDelete: Boolean): Boolean = canDelete && isPending(status)

    fun isPending(status: String?): Boolean = status?.trim() == STATUS_PENDING

    fun isRefund(transactionType: String?): Boolean = transactionType?.trim() == TYPE_REFUND

    /** Số tiền có dấu: Hoàn tiền "−1.000.000 đ", Thu tiền "+1.000.000 đ" ([signed] = false → không dấu +). */
    fun signedAmount(amount: Double, currency: String?, transactionType: String?, signed: Boolean = true): String {
        val body = Money.format(kotlin.math.abs(amount), Money.currencyLabel(currency).ifBlank { currency })
        return when {
            isRefund(transactionType) -> "−$body"
            signed -> "+$body"
            else -> body
        }
    }

    /** Câu hộp duyệt (AC-11). */
    fun approveMessage(agencyName: String?, amount: Double, currency: String?, transactionType: String?): String {
        val dir = if (isRefund(transactionType)) "giảm" else "tăng"
        val money = Money.format(kotlin.math.abs(amount), Money.currencyLabel(currency).ifBlank { currency })
        val name = agencyName?.takeIf { it.isNotBlank() } ?: "F2"
        return "Số dư của đại lý $name sẽ $dir $money. Thao tác này không hoàn tác được."
    }

    // ── Đại lý F2 (S38) ────────────────────────────────────────────────────────

    /** Nháp form S38 — chỉ các ô người dùng sửa. */
    data class SupplierForm(
        val name: String = "",
        val business: String = "",
        val login: String = "",
        val password: String = "",
        val contact: String = "",
        val phone: String = "",
        val email: String = "",
        val address: String = "",
        val debtLimit: Double = 0.0,
    )

    fun formFrom(d: SupplierDto) = SupplierForm(
        name = d.supplierName.orEmpty(),
        business = d.businessName.orEmpty(),
        login = d.loginAccount.orEmpty(),
        contact = d.contactName.orEmpty(),
        phone = d.phone.orEmpty(),
        email = d.email.orEmpty(),
        address = d.address.orEmpty(),
        debtLimit = d.debtLimit,
    )

    /** Lỗi tại ô (khoá = tên ô: name / business / login / phone / email); rỗng = hợp lệ. */
    fun validateSupplier(f: SupplierForm, creating: Boolean): Map<String, String> = buildMap {
        if (f.name.isBlank()) put("name", "Vui lòng nhập tên đại lý.")
        if (f.business.isBlank()) put("business", "Vui lòng nhập tên doanh nghiệp.")
        if (creating && f.login.isBlank()) put("login", "Vui lòng nhập tài khoản đăng nhập.")
        if (f.phone.isBlank()) put("phone", "Vui lòng nhập số điện thoại.")
        when {
            f.email.isBlank() -> put("email", "Vui lòng nhập email.")
            !Validation.isValidEmail(f.email) -> put("email", BAD_EMAIL)
        }
    }

    /**
     * Thân upsert. Sửa ([base] = `detail`): giữ **mọi** field BE ghi đè (DebtLimit, GuaranteeAmount, Status, Note, LoginAccount,
     * SupplierType…) rồi mới ghi đè ô form — BE ghi rỗng / 0 cho field thiếu (DECISIONS pha V vòng 5). Tạo ([base] null):
     * Id 0, `ChildAgencyId` 0, mật khẩu trống = BE tự sinh (không gửi).
     */
    fun upsertBody(base: SupplierDto?, f: SupplierForm): SupplierUpsertBody = SupplierUpsertBody(
        id = base?.id ?: 0,
        supplierName = f.name.trim(),
        businessName = f.business.trim(),
        contactName = f.contact.trim(),
        phone = f.phone.trim(),
        email = f.email.trim(),
        supplierType = base?.supplierType?.takeIf { it.isNotBlank() } ?: SUPPLIER_TYPE,
        childAgencyId = 0,
        address = f.address.trim(),
        debtLimit = f.debtLimit,
        guaranteeAmount = base?.guaranteeAmount ?: 0.0,
        note = base?.note.orEmpty(),
        status = base?.status?.takeIf { it.isNotBlank() } ?: ACTIVE,
        loginAccount = if (base != null) base.loginAccount.orEmpty() else f.login.trim(),
        password = if (base == null) f.password.takeIf { it.isNotEmpty() } else null,
    )

    // ── Mật khẩu (S39) ─────────────────────────────────────────────────────────

    data class PasswordChecks(val length: Boolean, val cases: Boolean, val special: Boolean) {
        val all: Boolean get() = length && cases && special
    }

    /** 8–20 ký tự · có hoa + thường · có ký tự đặc biệt (như web). */
    fun passwordChecks(p: String) = PasswordChecks(
        length = p.length in 8..20,
        cases = p.any { it.isUpperCase() } && p.any { it.isLowerCase() },
        special = p.any { !it.isLetterOrDigit() && !it.isWhitespace() },
    )

    const val MISMATCH = "Mật khẩu không khớp."

    /** Câu dưới ô "Nhập lại mật khẩu" — chỉ khi đã gõ mà khác. */
    fun confirmError(p: String, confirm: String): String? = if (confirm.isNotEmpty() && confirm != p) MISMATCH else null

    fun canSavePassword(p: String, confirm: String): Boolean = passwordChecks(p).all && confirm == p

    // ── Tạo phiếu nạp (S42) ────────────────────────────────────────────────────

    /** Nháp S42 — mọi giá trị là chuỗi để giữ trong `SavedStateHandle`. [amountDigits] chỉ chữ số; [dateDigits] `ddMMyyyy`. */
    data class TopupForm(
        val transactionType: String = TYPE_COLLECT,
        val agentId: Long? = null,
        val agentLabel: String? = null,
        val collector: String = "",
        val amountDigits: String = "",
        val currency: String = "VND",
        val fundId: Long? = null,
        val fundLabel: String? = null,
        val description: String = "",
        val note: String = "",
        val paymentMethod: String = DEFAULT_PAYMENT_METHOD,
        val dateDigits: String = "",
        val refNo: String = "",
        val debitAccount: String = "",
        val creditAccount: String = "",
        val autoApprove: Boolean = false,
    ) {
        val amount: Double get() = amountDigits.toDoubleOrNull() ?: 0.0
    }

    const val ERR_AGENT = "Vui lòng chọn đại lý F2"
    const val ERR_AMOUNT = "Số tiền phải lớn hơn 0"
    const val ERR_COLLECTOR = "Vui lòng nhập người thực hiện"
    const val ERR_DATE = "Ngày không hợp lệ (dd/mm/yyyy)"

    /** Lỗi tại ô (agent / amount / collector / date). */
    fun validateTopup(f: TopupForm): Map<String, String> = buildMap {
        if (f.agentId == null || f.agentId <= 0) put("agent", ERR_AGENT)
        if (f.amount <= 0.0) put("amount", ERR_AMOUNT)
        if (f.collector.isBlank()) put("collector", ERR_COLLECTOR)
        if (f.dateDigits.isNotEmpty() && parseDmyDigits(f.dateDigits) == null) put("date", ERR_DATE)
    }

    fun topupBody(f: TopupForm): TopupCreateBody = TopupCreateBody(
        agentId = f.agentId ?: 0,
        amount = f.amount,
        currency = f.currency,
        transactionType = f.transactionType,
        bankAccount = f.fundId?.toString().orEmpty(),
        paymentMethod = f.paymentMethod,
        paymentDate = parseDmyDigits(f.dateDigits)?.toString(),
        collector = f.collector.trim(),
        description = f.description.trim(),
        note = f.note.trim(),
        refNo = f.refNo.trim(),
        debitAccount = f.debitAccount.trim(),
        creditAccount = f.creditAccount.trim(),
        autoApprove = f.autoApprove,
    )

    private val strictDmy = DateTimeFormatter.ofPattern("ddMMuuuu").withResolverStyle(java.time.format.ResolverStyle.STRICT)

    fun parseDmyDigits(d: String): LocalDate? = if (d.length != 8) null else runCatching { LocalDate.parse(d, strictDmy) }.getOrNull()

    fun dmyDigits(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("ddMMyyyy"))

    // ── Câu BE tiếng Anh → tiếng Việt (bảng riêng của F2; câu lạ giữ nguyên) ───

    private val vi = mapOf(
        "agency name is required" to "Vui lòng nhập tên đại lý.",
        "business name is required" to "Vui lòng nhập tên doanh nghiệp.",
        "login account is required" to "Vui lòng nhập tài khoản đăng nhập.",
        "phone is required" to "Vui lòng nhập số điện thoại.",
        "email is required" to "Vui lòng nhập email.",
        "invalid agent user" to "Tài khoản đăng nhập không hợp lệ.",
        "agent (đại lý f2) is required" to "Vui lòng chọn đại lý F2.",
        "amount must be greater than 0" to "Số tiền phải lớn hơn 0.",
        "transaction type is required" to "Vui lòng chọn loại giao dịch.",
        "collector (người thực hiện) is required" to "Vui lòng nhập người thực hiện.",
        "params required" to "Thiếu tham số tìm kiếm.",
    )

    fun translate(message: String): String = vi[message.trim().trimEnd('.').lowercase()] ?: message

    // ── Ngày giờ BE (`DateTime` ISO) → hiển thị ─────────────────────────────────

    private val dmy = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val dmyHm = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

    private fun parseIso(raw: String): LocalDateTime? = runCatching { LocalDateTime.parse(raw.trim().removeSuffix("Z").take(19)) }
        .getOrNull() ?: runCatching { LocalDate.parse(raw.trim().take(10)).atStartOfDay() }.getOrNull()

    /** "2026-10-01T09:30:00" → "01/10/2026 09:30"; không đọc được → chuỗi BE nguyên; rỗng → null. */
    fun dateTime(raw: String?): String? {
        val r = raw?.takeIf { it.isNotBlank() } ?: return null
        val t = parseIso(r) ?: return r
        if (t.year <= 1) return null
        return t.format(dmyHm)
    }

    /** Chỉ ngày "01/10/2026". */
    fun date(raw: String?): String? {
        val r = raw?.takeIf { it.isNotBlank() } ?: return null
        val t = parseIso(r) ?: return r
        if (t.year <= 1) return null
        return t.format(dmy)
    }
}
