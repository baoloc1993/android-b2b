package com.example.b2b.feature.finance.ncc.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import com.example.b2b.core.model.Money

/** Một ngân hàng nhận tiền của PayGate (S33). */
data class TopupBank(val code: String, val name: String, val account: String?, val accountName: String?)

/**
 * QR đang chờ (S33) — cất nguyên vào `SavedStateHandle` dạng JSON: xoay màn / process death quay lại vẫn còn
 * `requestId` + `Idempotency-Key` + hạn (DECISIONS "Nạp quỹ QR (S33)").
 */
@Serializable
data class QrRequest(
    val requestId: String,
    val idempotencyKey: String,
    val reqCode: String,
    val bankName: String,
    val bankAccount: String,
    val bankAccountName: String,
    val amount: Double,
    val qrCodeUrl: String,
    /** Epoch ms — `timeExpire` của BE (giờ VN) hoặc +15 phút từ lúc tạo. */
    val expireAt: Long,
)

/** Kết quả `request-qr` trước khi tính hạn. */
data class QrCreated(
    val requestId: String,
    val reqCode: String?,
    val bankName: String?,
    val bankAccount: String?,
    val bankAccountName: String?,
    val amount: Double?,
    val timeExpire: String?,
    val qrCodeUrl: String?,
)

/** Luật thuần của phần nhà cung cấp (S33–S35) — unit test được, không phụ thuộc Android. */
object TopupRules {
    const val MIN_AMOUNT = 2_000L

    /** Trần một lần nạp (vòng 11 AC-8, QC C-02): app chặn nhập nhầm số quá lớn. */
    const val MAX_AMOUNT = 500_000_000L
    const val MAX_DIGITS = 11
    const val DEFAULT_BANK = "VCB"
    const val FALLBACK_TTL_MS = 15 * 60 * 1000L
    const val SUCCESS_STATUS = "Thành công"

    /** BE / máy chủ chạy giờ Việt Nam; `timeExpire` là ISO không timezone. */
    val SERVER_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

    val QUICK_AMOUNTS = listOf(500_000L, 2_000_000L, 5_000_000L, 10_000_000L, 50_000_000L, 100_000_000L)

    /** Ô số tiền chỉ giữ chữ số, bỏ số 0 đầu, tối đa [MAX_DIGITS]. */
    fun digits(input: String): String = input.filter(Char::isDigit).trimStart('0').take(MAX_DIGITS)

    /** `1234567` → `1.234.567`. */
    fun group(digits: String): String = digits.reversed().chunked(3).joinToString(".").reversed()

    fun canCreate(amount: Long, bankCode: String?, banksReady: Boolean): Boolean =
        amount in MIN_AMOUNT..MAX_AMOUNT && !bankCode.isNullOrBlank() && banksReady

    // ── Ngân hàng: parse phòng thủ ──────────────────────────────────────────────

    private val ARRAY_KEYS = listOf("data", "Data", "banks", "Banks", "Items", "items")
    private val CODE_KEYS = listOf("bankCode", "BankCode", "Code", "code")
    private val NAME_KEYS = listOf("bankName", "BankName", "shortName", "ShortName", "Name", "name")
    private val ACCOUNT_KEYS = listOf("bankAccount", "BankAccount", "accountNumber", "AccountNumber")
    private val ACCOUNT_NAME_KEYS = listOf("bankAccountName", "BankAccountName", "accountName", "AccountName")

    /**
     * Mảng ở gốc / trong `data` / `Data` / `banks` / `Items` (lồng tối đa 2 tầng); phần tử không có mã bị bỏ;
     * trùng mã giữ cái đầu (`ARCHITECTURE.md §6` "Nạp quỹ: pay-gate/banks 502 / shape lạ").
     */
    fun parseBanks(root: JsonElement?): List<TopupBank> {
        val array = findArray(root, depth = 0) ?: return emptyList()
        return array.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val code = o.firstString(CODE_KEYS)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            TopupBank(
                code = code,
                name = o.firstString(NAME_KEYS)?.trim()?.takeIf { it.isNotEmpty() } ?: code,
                account = o.firstString(ACCOUNT_KEYS),
                accountName = o.firstString(ACCOUNT_NAME_KEYS),
            )
        }.distinctBy { it.code.uppercase() }
    }

    private fun findArray(el: JsonElement?, depth: Int): JsonArray? = when (el) {
        is JsonArray -> el
        is JsonObject -> if (depth >= 2) {
            null
        } else {
            ARRAY_KEYS.firstNotNullOfOrNull { k -> el[k]?.let { findArray(it, depth + 1) } }
        }
        else -> null
    }

    private fun JsonObject.firstString(keys: List<String>): String? = keys.firstNotNullOfOrNull { k ->
        (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }
    }

    /** Giữ ngân hàng đã chọn nếu còn trong danh sách; không thì `VCB`; không thì cái đầu. */
    fun defaultBank(banks: List<TopupBank>, current: String?): String? =
        banks.firstOrNull { it.code == current }?.code
            ?: banks.firstOrNull { it.code.equals(DEFAULT_BANK, ignoreCase = true) }?.code
            ?: banks.firstOrNull()?.code

    // ── Hạn QR ──────────────────────────────────────────────────────────────────

    /**
     * `timeExpire` ISO không timezone → coi là giờ máy chủ (VN), so với đồng hồ máy; có offset / `Z` thì theo offset;
     * thiếu / không đọc được → [createdAtMs] + 15 phút.
     */
    fun expireAt(timeExpire: String?, createdAtMs: Long, zone: ZoneId = SERVER_ZONE): Long {
        val t = timeExpire?.trim().orEmpty()
        if (t.isEmpty()) return createdAtMs + FALLBACK_TTL_MS
        runCatching { return OffsetDateTime.parse(t).toInstant().toEpochMilli() }
        runCatching { return LocalDateTime.parse(t.replace(' ', 'T')).atZone(zone).toInstant().toEpochMilli() }
        return createdAtMs + FALLBACK_TTL_MS
    }

    /** Đếm ngược `mm:ss` (≥ 60 phút vẫn hiện tổng số phút). */
    fun countdown(remainingMs: Long): String {
        val s = (remainingMs.coerceAtLeast(0) + 999) / 1000
        return "%02d:%02d".format(s / 60, s % 60)
    }

    /** Khối "Sao chép thông tin chuyển khoản". */
    fun transferText(qr: QrRequest): String = listOf(
        "Ngân hàng: ${qr.bankName}",
        "Số tài khoản: ${qr.bankAccount}",
        "Tên tài khoản: ${qr.bankAccountName}",
        "Số tiền: ${group(qr.amount.toLong().toString())}",
        "Nội dung chuyển khoản: ${qr.reqCode}",
    ).joinToString("\n")

    // ── Lịch sử ─────────────────────────────────────────────────────────────────

    /** Xoá chỉ khi có `canDelete` **và** trạng thái ≠ "Thành công" (DECISIONS "Xoá chỉ cho phiếu chưa duyệt"). */
    fun canDeleteTopup(canDelete: Boolean, status: String?): Boolean =
        canDelete && !status.orEmpty().trim().equals(SUCCESS_STATUS, ignoreCase = true)

    fun fromParam(d: LocalDate?): String? = d?.toString()

    /** SP so `<= @ToDate` → gửi cuối ngày (DECISIONS "Chuỗi đã format của BE hiện nguyên"). */
    fun toParam(d: LocalDate?): String? = d?.let { "${it}T23:59:59" }

    /**
     * Số tiền của lịch sử: chuỗi BE hiện nguyên (không parse tiền từ chuỗi); số → `Money.format`;
     * kèm nhãn loại tiền ("Vietnam" → VND).
     */
    fun amountText(amount: JsonElement?, currency: String?): String {
        val label = Money.currencyLabel(currency)
        val p = amount as? JsonPrimitive
        if (p == null || p is JsonNull) return "—"
        if (p.isString) return listOf(p.content.trim(), label).filter { it.isNotEmpty() }.joinToString(Money.NBSP).ifBlank { "—" }
        val n = p.doubleOrNull ?: return p.content
        return Money.format(n, label.ifEmpty { "VND" })
    }

    /** Giá trị thô bất kỳ (chuỗi / số) → chữ để hiện; rỗng → null. */
    fun text(
        el: JsonElement?
    ): String? = (el as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
}
