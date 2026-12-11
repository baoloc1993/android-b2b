package com.example.b2b.feature.paymentconfig.domain

import java.time.LocalDate
import kotlin.math.roundToLong
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.designsystem.statusKind
import com.example.b2b.core.model.Money
import com.example.b2b.core.network.ApiJson
import com.example.b2b.feature.paymentconfig.data.FeeDto
import com.example.b2b.feature.paymentconfig.data.FeeUpsertBody
import com.example.b2b.feature.paymentconfig.data.GatewayDto
import com.example.b2b.feature.paymentconfig.data.GatewayUpsertBody
import com.example.b2b.feature.paymentconfig.data.MultiLangDto
import com.example.b2b.feature.paymentconfig.data.PaymentTypeDto

const val REQUIRED_MESSAGE = "Vui lòng nhập đầy đủ thông tin bắt buộc (*)"
const val NETWORK_WRITE_MESSAGE = "Không có kết nối mạng. Kiểm tra mạng và thử lại."
const val SERVER_WRITE_MESSAGE = "Máy chủ đang gặp lỗi. Vui lòng thử lại sau."
const val UPLOAD_FAILED_MESSAGE = "Không tải được ảnh lên. Vui lòng thử lại."

// ── PaymentTypeCatalog ─────────────────────────────────────────────────────────

/** `id → {name, displayName}` từ `payment-types` (`ARCHITECTURE.md §6`). */
class PaymentTypeCatalog(val items: List<PaymentTypeDto>) {
    private val byId = items.associateBy { it.id }

    fun label(id: Int, fallback: String? = null): String =
        byId[id]?.displayName?.takeIf { it.isNotBlank() } ?: fallback?.takeIf { it.isNotBlank() } ?: "Mã $id"

    /** Id của kiểu form S47 theo `Name`; không có trong danh mục → id dự phòng (thứ tự seed BE). */
    fun idOf(kind: GatewayKind): Int = items.firstOrNull { it.name.equals(kind.typeName, ignoreCase = true) }?.id ?: kind.fallbackId

    fun kindOf(id: Int): GatewayKind? = GatewayKind.of(byId[id]?.name) ?: GatewayKind.entries.firstOrNull {
        it.fallbackId == id && byId.isEmpty()
    }

    fun kindLabel(kind: GatewayKind): String =
        items.firstOrNull { it.name.equals(kind.typeName, ignoreCase = true) }?.displayName?.takeIf { it.isNotBlank() } ?: kind.label
}

/**
 * 4 kiểu form S47 (CREDIT = số dư không có form — không cho chọn). [fallbackId] theo seed BE
 * (BE: "PaymentTypeId 2 = Thanh toán tiền mặt") khi `payment-types` lỗi.
 */
enum class GatewayKind(val typeName: String, val label: String, val fallbackId: Int) {
    BANK("BANK", "Chuyển khoản ngân hàng", 1),
    OFFICE("OFFICE", "Tiền mặt", 2),
    CARD("CARD_VN", "Cổng thanh toán", 3),
    QR("QR_MB", "QR tự động", 4),
    ;

    companion object {
        fun of(name: String?): GatewayKind? = entries.firstOrNull { it.typeName.equals(name?.trim(), ignoreCase = true) }
    }
}

// ── Danh mục chép cứng (web `paymentMethod.shared.tsx`; BE không có API) ───────

object PaymentCatalogs {
    val BANKS = listOf(
        "ABBank", "ACB", "Agribank", "BIDV", "BVBank", "CB Bank",
        "Eximbank", "HDBank", "LPBank", "MB Bank", "MSB", "Nam A Bank",
        "OCB", "Oceanbank", "PGBank", "Sacombank", "SCB", "SHB",
        "Techcombank", "TPBank", "VIB", "VietinBank", "Vietcombank", "VPBank",
    )
    val GATEWAYS = listOf("OnePay", "Payoo", "VNPay", "9Pay")

    /** Phương thức cổng: (giá trị gửi BE như web, nhãn chip). */
    val GATEWAY_METHODS = listOf(
        "Thanh toán thẻ" to "Thẻ",
        "Chuyển khoản trực tuyến" to "Chuyển khoản trực tuyến",
        "QR Code" to "QR Code",
        "Ví điện tử" to "Ví điện tử",
    )
    val CARD_TYPES = listOf("CREDIT", "DOM", "AMEX", "QRCODE", "APPLE")

    /** LanguageId của `MultilangValue.Id` (BE: 1=VI, 2=EN, 3=JA, 4=FR). */
    val LANGUAGES = listOf(1 to "VI", 2 to "EN", 3 to "JA", 4 to "FR")

    val CHANNELS = listOf("WEB" to "Web", "APP" to "App", "API" to "API", "LANDING" to "Landing")

    /** Lọc S50 "Phương thức": giá trị gửi `PaymentMethod` = nhãn như web `PaymentTransactionsPage.tsx`. */
    val TX_METHODS = listOf("Chuyển khoản ngân hàng", "Thanh toán tiền mặt", "Cổng thanh toán", "QR code tự động")

    /** Lọc S50 "Trạng thái": (giá trị gửi, nhãn). */
    val TX_STATUSES = listOf("SUCCESS" to "Thành công", "PENDING" to "Chờ thanh toán", "ERROR" to "Lỗi")

    const val STATUS_ACTIVE = "Hoạt động"
    const val STATUS_PAUSED = "Tạm dừng"

    fun channelLabel(code: String?): String = CHANNELS.firstOrNull { it.first.equals(code, ignoreCase = true) }?.second ?: code.orEmpty()
}

// ── Chuỗi JSON đa ngôn ngữ ─────────────────────────────────────────────────────

object MultiLang {
    /** `[{Id, Name}]` → `{Id → Name}`; null khi không phải JSON mảng / parse lỗi. */
    fun parse(raw: String?): Map<Int, String>? {
        val t = raw?.trim().orEmpty()
        if (!t.startsWith("[")) return null
        return try {
            val arr = ApiJson.parseToJsonElement(t) as? JsonArray ?: return null
            val out = LinkedHashMap<Int, String>()
            arr.forEachIndexed { i, e ->
                val o = e as? JsonObject ?: return null
                val id = (o["Id"] ?: o["id"])?.jsonPrimitive?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() } ?: (i + 1)
                val name = (o["Name"] ?: o["name"])?.jsonPrimitive?.contentOrNull.orEmpty()
                out[id] = name
            }
            out
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /** Hiển thị: phần tử đầu khi là JSON đa ngôn ngữ; chuỗi thường / parse lỗi → chuỗi thô. */
    fun first(raw: String?): String {
        val m = parse(raw) ?: return raw.orEmpty()
        return m.values.firstOrNull().orEmpty()
    }
}

// ── Nháp S47 ───────────────────────────────────────────────────────────────────

enum class GatewayField { BANK, ACCOUNT_NAME, ACCOUNT_NUMBER, TITLE, ADDRESS, QR_PARAM }

/**
 * `GatewayDraft` (`ARCHITECTURE.md §6`). Tiêu đề / địa chỉ tiền mặt giữ theo từng ngôn ngữ ([titles] / [addresses]):
 * đổi chip ngôn ngữ = sửa bản ngôn ngữ đó; lưu gửi mọi bản không rỗng — sửa không làm mất ngôn ngữ khác.
 */
@Serializable
data class GatewayDraft(
    val id: Long = 0,
    val kind: GatewayKind = GatewayKind.BANK,
    val bank: String = "",
    val accountName: String = "",
    val accountNumber: String = "",
    val qrImage: String = "",
    val lang: Int = 1,
    val titles: Map<Int, String> = emptyMap(),
    val addresses: Map<Int, String> = emptyMap(),
    val bankRef: String = "",
    val mapsUrl: String = "",
    val embed: String = "",
    val officeImage: String = "",
    val gatewayName: String = "VNPay",
    val method: String = "Thanh toán thẻ",
    val cardType: String = "CREDIT",
    val gatewayTitle: String = "",
    val qrParameter: String = "",
    val sortOrder: String = "1",
    val active: Boolean = true,
) {
    val officeTitle: String get() = titles[lang].orEmpty()
    val officeAddress: String get() = addresses[lang].orEmpty()
}

object GatewayRules {
    /** Màu huy hiệu kiểu theo web: tiền mặt lục, QR cam, số dư xám, còn lại xanh (web tím cho cổng, app không có token tím). */
    fun tagKind(g: GatewayDto): TagKind = when (GatewayKind.of(g.paymentTypeName)) {
        GatewayKind.OFFICE -> TagKind.Success
        GatewayKind.QR -> TagKind.Pending
        GatewayKind.BANK, GatewayKind.CARD -> TagKind.Info
        null -> TagKind.Neutral // số dư (và kiểu lạ): xám như web
    }

    fun newDraft(nextOrder: Int) = GatewayDraft(sortOrder = nextOrder.coerceAtLeast(1).toString())

    /** Dòng `list` → nháp sửa; kiểu lấy theo `PaymentTypeName` (hoặc danh mục theo Id). */
    fun fromRow(g: GatewayDto, catalog: PaymentTypeCatalog?): GatewayDraft {
        val kind = GatewayKind.of(g.paymentTypeName) ?: catalog?.kindOf(g.paymentTypeId)
            ?: GatewayKind.entries.firstOrNull { it.fallbackId == g.paymentTypeId } ?: GatewayKind.BANK
        val titles = MultiLang.parse(g.title) ?: g.title?.takeIf { it.isNotBlank() }?.let { mapOf(1 to it) }.orEmpty()
        val addresses = MultiLang.parse(g.address) ?: g.address?.takeIf { it.isNotBlank() }?.let { mapOf(1 to it) }.orEmpty()
        val base = GatewayDraft(id = g.id, kind = kind, sortOrder = g.sortOrder.toString(), active = g.isActive)
        return when (kind) {
            GatewayKind.BANK -> base.copy(
                bank = g.bankName.orEmpty(),
                accountName = g.accountName.orEmpty(),
                accountNumber = g.accountNumber.orEmpty(),
                qrImage = g.qrCodeImage.orEmpty(),
            )
            GatewayKind.OFFICE -> base.copy(
                lang = titles.keys.firstOrNull() ?: 1,
                titles = titles,
                addresses = addresses,
                bankRef = g.bankName.orEmpty(),
                mapsUrl = g.googleMapsUrl.orEmpty(),
                embed = g.embedCode.orEmpty(),
                officeImage = g.addressImage.orEmpty(),
            )
            GatewayKind.CARD -> base.copy(
                gatewayName = g.gatewayName?.takeIf { it.isNotBlank() } ?: "VNPay",
                method = g.method?.takeIf { it.isNotBlank() } ?: "Thanh toán thẻ",
                cardType = g.bankName?.takeIf { it.isNotBlank() } ?: "CREDIT",
                gatewayTitle = MultiLang.first(g.title),
            )
            GatewayKind.QR -> base.copy(
                bank = g.bankName.orEmpty(),
                accountName = g.accountName.orEmpty(),
                accountNumber = g.accountNumber.orEmpty(),
                qrParameter = g.qrParameter.orEmpty(),
            )
        }
    }

    /** Ô có dấu * còn trống theo kiểu (app kiểm đủ — web bỏ sót "Tên chủ tài khoản", loại QR tự động). */
    fun missing(d: GatewayDraft): Set<GatewayField> {
        val need: List<Pair<GatewayField, String>> = when (d.kind) {
            GatewayKind.BANK -> listOf(
                GatewayField.BANK to d.bank,
                GatewayField.ACCOUNT_NAME to d.accountName,
                GatewayField.ACCOUNT_NUMBER to d.accountNumber
            )
            GatewayKind.OFFICE -> listOf(GatewayField.TITLE to d.officeTitle, GatewayField.ADDRESS to d.officeAddress)
            GatewayKind.CARD -> listOf(GatewayField.TITLE to d.gatewayTitle)
            GatewayKind.QR -> listOf(
                GatewayField.BANK to d.bank,
                GatewayField.ACCOUNT_NAME to d.accountName,
                GatewayField.ACCOUNT_NUMBER to d.accountNumber,
                GatewayField.QR_PARAM to d.qrParameter,
            )
        }
        return need.filter { it.second.isBlank() }.map { it.first }.toSet()
    }

    private fun langList(m: Map<Int, String>): List<MultiLangDto>? =
        m.filterValues { it.isNotBlank() }.map { MultiLangDto(it.key, it.value.trim()) }.ifEmpty { null }

    private fun String.orNull(): String? = trim().ifBlank { null }

    /** Nháp → body `upsert`, map theo kiểu như web `buildGatewayUpsertInput` (cổng: loại thẻ vào `BankName`). */
    fun toBody(d: GatewayDraft, paymentTypeId: Int, defaultOrder: Int): GatewayUpsertBody {
        val order = d.sortOrder.trim().toIntOrNull() ?: defaultOrder
        val base = GatewayUpsertBody(id = d.id, paymentTypeId = paymentTypeId, sortOrder = order, isActive = d.active)
        return when (d.kind) {
            GatewayKind.BANK -> base.copy(
                title = d.accountName.orNull(),
                bankName = d.bank.orNull(),
                accountName = d.accountName.orNull(),
                accountNumber = d.accountNumber.orNull(),
                qrCodeImage = d.qrImage.orNull(),
            )
            GatewayKind.OFFICE -> base.copy(
                // BE dùng `TitleLang` khi PaymentTypeId = 2; gửi kèm `Title` thường phòng khi danh mục khác id.
                title = d.officeTitle.orNull(),
                titleLang = langList(d.titles),
                bankName = d.bankRef.orNull(),
                addressLang = langList(d.addresses),
                addressImage = d.officeImage.orNull(),
                googleMapsUrl = d.mapsUrl.orNull(),
                embedCode = d.embed.orNull(),
            )
            GatewayKind.CARD -> base.copy(
                title = d.gatewayTitle.orNull(),
                gatewayName = d.gatewayName.orNull(),
                method = d.method.orNull(),
                bankName = d.cardType.orNull(),
            )
            GatewayKind.QR -> base.copy(
                title = d.accountName.orNull(),
                bankName = d.bank.orNull(),
                accountName = d.accountName.orNull(),
                accountNumber = d.accountNumber.orNull(),
                qrParameter = d.qrParameter.orNull(),
            )
        }
    }

    /** Dòng S46 dưới tiêu đề: ngân hàng / cổng / địa chỉ. */
    fun subtitle(g: GatewayDto): String = listOfNotNull(
        g.bankName?.takeIf { it.isNotBlank() && g.gatewayName.isNullOrBlank() },
        g.gatewayName?.takeIf { it.isNotBlank() },
        g.method?.takeIf { it.isNotBlank() && !g.gatewayName.isNullOrBlank() },
        MultiLang.first(g.address).takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    /** Tiêu đề dòng: tiêu đề (phần tử đầu) → chủ TK → cổng. */
    fun title(g: GatewayDto): String =
        MultiLang.first(g.title).ifBlank { g.accountName.orEmpty() }.ifBlank { g.gatewayName.orEmpty() }
}

// ── Ảnh (C25) ──────────────────────────────────────────────────────────────────

object ImageRules {
    const val MAX_EDGE = 1600
    const val MAX_BYTES = 2 * 1024 * 1024
    val QUALITY_STEPS = listOf(90, 82, 74, 66, 58, 50, 42)

    /** Kích thước đích: cạnh dài ≤ [maxEdge], giữ tỉ lệ, không phóng to. */
    fun targetSize(width: Int, height: Int, maxEdge: Int = MAX_EDGE): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 0 to 0
        val longEdge = maxOf(width, height)
        if (longEdge <= maxEdge) return width to height
        val scale = maxEdge.toDouble() / longEdge
        return maxOf(1, (width * scale).roundToLong().toInt()) to maxOf(1, (height * scale).roundToLong().toInt())
    }

    /** `inSampleSize` lũy thừa 2 lớn nhất mà ảnh giải mã vẫn ≥ [maxEdge] cạnh dài (đỡ tốn RAM, rồi mới scale đúng). */
    fun sampleSize(width: Int, height: Int, maxEdge: Int = MAX_EDGE): Int {
        var s = 1
        val longEdge = maxOf(width, height)
        while (longEdge / (s * 2) >= maxEdge) s *= 2
        return s
    }

    /** BE 400 → câu tiếng Việt; câu lạ giữ nguyên. */
    fun uploadError(raw: String?): String {
        val m = raw?.trim().orEmpty()
        return when {
            m.isEmpty() -> UPLOAD_FAILED_MESSAGE
            m.startsWith("No file uploaded", ignoreCase = true) -> "Chưa có tệp ảnh nào được gửi lên. Vui lòng chọn lại ảnh."
            m.startsWith("File too large", ignoreCase = true) -> {
                val kb = Regex("(\\d+)\\s*KB", RegexOption.IGNORE_CASE).find(m)?.groupValues?.get(1)
                "Ảnh quá lớn — tối đa ${kb ?: "2048"} KB."
            }
            m.startsWith("File extension", ignoreCase = true) -> {
                val ext = Regex(
                    "File extension\\s*(\\S*)\\s*is not allowed",
                    RegexOption.IGNORE_CASE
                ).find(m)?.groupValues?.get(1).orEmpty()
                "Định dạng tệp ${ext.ifBlank { "này" }} không được hỗ trợ."
            }
            else -> m
        }
    }
}

// ── Phí (S48–S49) ──────────────────────────────────────────────────────────────

enum class FeeUnit { PERCENT, VND }

@Serializable
data class FeeDraft(
    val id: Long = 0,
    val paymentTypeId: Int? = null,
    val paymentTypeLabel: String = "",
    val channel: String = "WEB",
    val payUnit: FeeUnit = FeeUnit.PERCENT,
    val payCustomer: String = "",
    val payProvider: String = "",
    val txUnit: FeeUnit = FeeUnit.VND,
    val txCustomer: String = "",
    val txProvider: String = "",
    val active: Boolean = true,
)

object FeeRules {
    fun unitOf(raw: String?): FeeUnit = if (raw.equals("PERCENT", ignoreCase = true)) FeeUnit.PERCENT else FeeUnit.VND

    /** "Phí TT: thu KH {x}": PERCENT → "1,5%", VND → `Money.format`. */
    fun display(value: Double, unit: String?): String =
        if (unitOf(unit) == FeeUnit.PERCENT) percentText(value).replace('.', ',') + "%" else Money.format(value, "VND")

    private fun percentText(v: Double): String {
        val tenth = (v * 10).roundToLong()
        return if (tenth % 10 == 0L) (tenth / 10).toString() else "${tenth / 10}.${kotlin.math.abs(tenth % 10)}"
    }

    /** Ô nhập theo đơn vị: % → chữ số + một dấu thập phân + tối đa 1 số lẻ; đ → chỉ chữ số (tối đa 12). */
    fun sanitize(input: String, unit: FeeUnit): String = when (unit) {
        FeeUnit.VND -> input.filter(Char::isDigit).trimStart('0').ifEmpty { if (input.any(Char::isDigit)) "0" else "" }.take(12)
        FeeUnit.PERCENT -> {
            val sb = StringBuilder()
            var dot = false
            var decimals = 0
            for (c in input) {
                when {
                    c.isDigit() && !dot -> if (sb.length < 3) sb.append(c)
                    c.isDigit() && dot -> if (decimals < 1) {
                        sb.append(c)
                        decimals++
                    }
                    (c == '.' || c == ',') && !dot -> {
                        if (sb.isEmpty()) sb.append('0')
                        sb.append('.')
                        dot = true
                    }
                }
            }
            sb.toString()
        }
    }

    /** Hiển thị trong ô: đ → phân cách nghìn "1.234.000"; % → dấu phẩy thập phân như tiếng Việt. */
    fun fieldText(raw: String, unit: FeeUnit): String = when (unit) {
        FeeUnit.VND -> if (raw.isEmpty()) "" else raw.reversed().chunked(3).joinToString(".").reversed()
        FeeUnit.PERCENT -> raw.replace('.', ',')
    }

    fun parse(raw: String): Double? = raw.trim().removeSuffix(".").takeIf { it.isNotEmpty() }?.toDoubleOrNull()

    /** Số từ BE → chữ trong nháp sửa. */
    fun toRaw(value: Double, unit: FeeUnit): String = when (unit) {
        FeeUnit.VND -> value.roundToLong().toString()
        FeeUnit.PERCENT -> percentText(value)
    }

    fun fromRow(f: FeeDto, label: String): FeeDraft {
        val pu = unitOf(f.paymentFeeUnit)
        val tu = unitOf(f.transactionFeeUnit)
        return FeeDraft(
            id = f.id,
            paymentTypeId = f.paymentTypeId,
            paymentTypeLabel = label,
            channel = f.salesChannel?.uppercase()?.takeIf { it.isNotBlank() } ?: "WEB",
            payUnit = pu,
            payCustomer = toRaw(f.paymentFeeCollectCustomer, pu),
            payProvider = toRaw(f.paymentFeePayProvider, pu),
            txUnit = tu,
            txCustomer = toRaw(f.transactionFeeCollectCustomer, tu),
            txProvider = toRaw(f.transactionFeePayProvider, tu),
            active = f.isActive,
        )
    }

    /** Đổi đơn vị khối "Phí thanh toán" → xoá trắng 2 ô. */
    fun switchPayUnit(d: FeeDraft): FeeDraft =
        d.copy(payUnit = if (d.payUnit == FeeUnit.PERCENT) FeeUnit.VND else FeeUnit.PERCENT, payCustomer = "", payProvider = "")

    fun switchTxUnit(d: FeeDraft): FeeDraft =
        d.copy(txUnit = if (d.txUnit == FeeUnit.PERCENT) FeeUnit.VND else FeeUnit.PERCENT, txCustomer = "", txProvider = "")

    /** Câu lỗi đầu tiên (AC-15) hoặc null khi hợp lệ. */
    fun validate(d: FeeDraft): String? {
        if (d.paymentTypeId == null) return "Vui lòng chọn phương thức thanh toán!"
        val values = listOf(d.payCustomer, d.payProvider, d.txCustomer, d.txProvider).map(::parse)
        if (values.any { it == null }) return "Vui lòng nhập đủ 4 ô loại phí."
        val payOver = d.payUnit == FeeUnit.PERCENT && (values[0]!! > 100 || values[1]!! > 100)
        val txOver = d.txUnit == FeeUnit.PERCENT && (values[2]!! > 100 || values[3]!! > 100)
        if (payOver || txOver) return "Phí phần trăm không được vượt quá 100%."
        return null
    }

    fun toBody(d: FeeDraft): FeeUpsertBody = FeeUpsertBody(
        id = d.id,
        paymentTypeId = d.paymentTypeId ?: 0,
        salesChannel = d.channel,
        paymentFeeCollectCustomer = parse(d.payCustomer) ?: 0.0,
        paymentFeePayProvider = parse(d.payProvider) ?: 0.0,
        paymentFeeUnit = d.payUnit.name,
        transactionFeeCollectCustomer = parse(d.txCustomer) ?: 0.0,
        transactionFeePayProvider = parse(d.txProvider) ?: 0.0,
        transactionFeeUnit = d.txUnit.name,
        isActive = d.active,
    )
}

// ── Giao dịch (S50–S51) ────────────────────────────────────────────────────────

object TransactionRules {
    /**
     * Màu huy hiệu theo `StatusCell` của web (`WEB-PARITY.md §4`, vòng 7 AC-3): đã / thành công = xanh lá; chờ = cam;
     * lỗi / thất bại / huỷ = đỏ; hoàn = xám. Trước đây mọi giá trị ≠ "Đã thanh toán" đều đỏ (kể cả "Chờ thanh toán").
     */
    fun kind(status: String?): TagKind {
        val t = status?.trim()?.lowercase().orEmpty()
        return when {
            t.isEmpty() -> TagKind.Neutral
            "hoàn" in t -> TagKind.Neutral
            "lỗi" in t || "thất bại" in t || "hủy" in t || "huỷ" in t -> TagKind.Failed
            "chờ" in t || "chưa" in t -> TagKind.Pending
            else -> statusKind(status)
        }
    }

    fun fromDate(d: LocalDate?): String? = d?.toString()

    /** SP so `<= @ToDate` → gửi cuối ngày (DECISIONS pha V vòng 5). */
    fun toDate(d: LocalDate?): String? = d?.let { "${it}T23:59:59" }

    fun money(amount: Double, currency: String?): String = Money.format(amount, Money.currencyLabel(currency).ifBlank { "VND" })

    /** "DH{OrderCode}" → id đơn để mở S22; null khi mã không phải số. */
    fun orderId(orderCode: String?): Long? = orderCode?.trim()?.removePrefix("DH")?.toLongOrNull()
}
