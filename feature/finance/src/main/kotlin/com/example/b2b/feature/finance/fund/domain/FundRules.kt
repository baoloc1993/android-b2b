package com.example.b2b.feature.finance.fund.domain

import kotlinx.serialization.Serializable
import com.example.b2b.feature.finance.fund.data.FundAccountDto
import com.example.b2b.feature.finance.fund.data.FundUpsertBody

/** Nháp tấm S45 — cất `SavedStateHandle` dạng JSON (xoay màn không mất chữ đang gõ). */
@Serializable
data class FundDraft(
    val id: Long = 0,
    val accountType: String = FundRules.TYPE_BANK,
    val currency: String = FundRules.CURRENCIES.first(),
    val accountCode: String = "",
    val accountName: String = "",
    val bankName: String = "",
    val bankBranch: String = "",
    val accountNumber: String = "",
    val note: String = "",
    val status: String = FundRules.STATUS_ACTIVE,
) {
    val isNew: Boolean get() = id == 0L
    val isCash: Boolean get() = accountType == FundRules.TYPE_CASH
}

enum class FundField { TYPE, CODE, NAME, BANK }

/** Luật thuần của S44–S45. */
object FundRules {
    const val TYPE_CASH = "Tiền mặt"
    const val TYPE_BANK = "Chuyển khoản ngân hàng"

    /** Chuỗi gửi BE = đúng nhãn (giả định — BE `AccountType` là chuỗi tự do). */
    val ACCOUNT_TYPES = listOf(TYPE_CASH, TYPE_BANK, "Cổng thanh toán", "Khác")

    /** BE nhận tên nước, không nhận mã ISO (`ARCHITECTURE.md §5` `fund`). */
    val CURRENCIES = listOf("Vietnam", "France", "Japan")

    const val STATUS_ACTIVE = "Hoạt động"
    const val STATUS_INACTIVE = "Ngưng hoạt động"
    val STATUSES = listOf(STATUS_ACTIVE, STATUS_INACTIVE)

    /** 40 ngân hàng Việt Nam phổ biến, tên ngắn (web chép cứng 40 mục — không có nguồn web trong repo, tự lập). */
    val BANKS = listOf(
        "Vietcombank", "VietinBank", "BIDV", "Agribank", "Techcombank", "MB Bank", "ACB", "VPBank", "Sacombank", "TPBank",
        "HDBank", "VIB", "SHB", "SeABank", "MSB", "OCB", "Eximbank", "LPBank", "Nam A Bank", "Bac A Bank",
        "ABBANK", "BaoViet Bank", "PVcomBank", "Viet Capital Bank", "Kienlongbank", "NCB", "SCB", "Saigonbank", "PGBank", "VietABank",
        "VietBank", "Dong A Bank", "GPBank", "OceanBank", "CBBank", "Shinhan Bank", "Woori Bank", "HSBC", "Standard Chartered", "UOB",
    )

    fun draftOf(a: FundAccountDto): FundDraft = FundDraft(
        id = a.id,
        accountType = a.accountType.orEmpty(),
        currency = a.currency?.takeIf { it.isNotBlank() } ?: CURRENCIES.first(),
        accountCode = a.accountCode.orEmpty(),
        accountName = a.accountName.orEmpty(),
        bankName = a.bankName.orEmpty(),
        bankBranch = a.bankBranch.orEmpty(),
        accountNumber = a.accountNumber.orEmpty(),
        note = a.note.orEmpty(),
        status = a.status?.takeIf { it.isNotBlank() } ?: STATUS_ACTIVE,
    )

    /** Đổi loại: sang Tiền mặt → xoá trắng 3 ô ngân hàng (`ARCHITECTURE.md §6` `FundAccount`). */
    fun withType(d: FundDraft, type: String): FundDraft =
        if (type == TYPE_CASH) {
            d.copy(
                accountType = type,
                bankName = "",
                bankBranch = "",
                accountNumber = ""
            )
        } else {
            d.copy(accountType = type)
        }

    /** Lỗi tại ô — câu nguyên văn AC-13. */
    fun validate(d: FundDraft): Map<FundField, String> = buildMap {
        if (d.accountType.isBlank()) put(FundField.TYPE, "Vui lòng chọn loại tài khoản")
        if (d.accountCode.isBlank()) put(FundField.CODE, "Vui lòng nhập mã tài khoản")
        if (d.accountName.isBlank()) put(FundField.NAME, "Vui lòng nhập tên tài khoản")
        if (!d.isCash && d.bankName.isBlank()) put(FundField.BANK, "Vui lòng chọn ngân hàng")
    }

    fun body(d: FundDraft): FundUpsertBody = FundUpsertBody(
        id = d.id,
        accountType = d.accountType,
        currency = d.currency,
        accountCode = d.accountCode.trim(),
        accountName = d.accountName.trim(),
        bankName = if (d.isCash) "" else d.bankName.trim(),
        bankBranch = if (d.isCash) "" else d.bankBranch.trim(),
        accountNumber = if (d.isCash) "" else d.accountNumber.trim(),
        note = d.note.trim(),
        status = d.status,
    )

    /** Lọc trên máy: từ khoá khớp mã / tên / ngân hàng / số TK (không phân biệt hoa thường); loại / trạng thái khớp đúng. */
    fun filter(all: List<FundAccountDto>, keyword: String, type: String?, status: String?): List<FundAccountDto> {
        val k = keyword.trim().lowercase()
        return all.filter { a ->
            (type == null || a.accountType.orEmpty().trim() == type) &&
                (status == null || a.status.orEmpty().trim() == status) &&
                (
                    k.isEmpty() ||
                        listOf(a.accountCode, a.accountName, a.bankName, a.accountNumber).any { it.orEmpty().lowercase().contains(k) }
                    )
        }
    }
}
