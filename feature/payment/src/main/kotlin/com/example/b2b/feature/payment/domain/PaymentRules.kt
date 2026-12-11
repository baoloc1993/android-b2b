package com.example.b2b.feature.payment.domain

import com.example.b2b.core.model.OrderLabels
import com.example.b2b.feature.payment.data.BalanceDto
import com.example.b2b.feature.payment.data.ExchangeItemDto
import com.example.b2b.feature.payment.data.MethodDto
import com.example.b2b.feature.payment.data.PayOrderDto
import com.example.b2b.feature.payment.data.ProcessBody

/** Luật thuần của S16 — tách khỏi ViewModel để unit test không cần Android. */
object PaymentRules {
    const val CREDIT = "CREDIT"
    const val QR_MB = "QR_MB"
    const val CARD_VN = "CARD_VN"
    const val BANK = "BANK"
    const val OFFICE = "OFFICE"
    val ONEPAY = setOf(CARD_VN, "ATM_VN", "QR_VN")

    /** Web: `origin + /flights/confirmation/{id}` (DECISIONS 2026-09-30 OnePay). */
    fun returnUrl(orderId: Long) = "https://b2b.example.com/flights/confirmation/$orderId"

    /** Đơn không còn gì để trả ở S16 → chuyển thẳng S18. */
    fun goConfirmation(o: PayOrderDto): Boolean {
        val s = o.order ?: return false
        return s.isDisablePayment || OrderLabels.isPaid(s.paymentStatus)
    }

    /** `isShowPayment` luôn true với đơn chưa trả nên không dùng được; chỉ ghế đã giữ mới cho chọn phương thức. */
    fun needsHold(o: PayOrderDto): Boolean = o.order != null && !OrderLabels.isSeatHeld(o.order.seatStatus) && !goConfirmation(o)

    fun expired(o: PayOrderDto): Boolean = o.order?.isTimeoutTimeLimit == true

    /** Lý do khoá dòng CREDIT, null = trả được (DECISIONS 2026-09-30: chỉ đơn VND, số dư ≥ tổng). */
    fun creditLock(m: MethodDto, balance: BalanceDto?): String? = when {
        !m.currency.equals("VND", ignoreCase = true) -> "Số dư chỉ thanh toán được đơn tính bằng VND"
        balance == null -> "Không tải được số dư. Chọn lại dòng này để thử lại, hoặc chọn phương thức khác."
        balance.balance < m.totalPayment -> "Số dư không đủ. Vui lòng nạp thêm hoặc chọn phương thức thanh toán khác."
        else -> null
    }

    /**
     * `FeeType` của thẻ quốc tế: `VCVN` / `AEVN` / `VCNN` / `AENN` — định dạng BE và web cũ;
     * web React gửi `VC_VN` nên luôn rơi vào merchant quốc tế (DECISIONS pha I vòng 3). Phương thức khác: rỗng.
     */
    fun feeType(method: String, card: String?, issuer: String?): String =
        if (method == CARD_VN && card != null && issuer != null) card + issuer else ""

    fun process(orderId: Long, m: MethodDto, card: String?, issuer: String?): ProcessBody = ProcessBody(
        orderId = orderId.toString(),
        paymentMethod = m.id,
        totalPrice = m.totalPrice,
        feePayment = m.feePayment,
        currency = m.currency ?: "VND",
        feeType = feeType(m.id, card, issuer),
        returnUrl = returnUrl(orderId),
        paymentLink = returnUrl(orderId),
    )

    /**
     * `create-qr-mb`: BE tự cộng `Amount + Fee` → gửi `Amount = TotalPrice` (chưa phí), `Fee = FeePayment`
     * để số trên QR đúng `TotalPayment`. Web gửi `TotalPayment` + phí = cộng phí hai lần (DECISIONS pha I vòng 3).
     */
    fun qrAmount(m: MethodDto): Pair<Double, Double> = m.totalPrice to m.feePayment

    /** `query-qr-mb` đã trả: BE trả `done` (chữ thường); nhận thêm `SUCCESS` / `PAID` như AC-5. */
    fun qrPaid(status: String): Boolean = status.lowercase() in setOf("done", "success", "paid")

    fun qrExpired(status: String): Boolean = status.equals("expired", ignoreCase = true)

    /** Chuyển khoản: nội dung chuyển khoản như web. */
    fun transferNote(orderId: Long) = "Thanh toán đơn hàng DH$orderId"

    /**
     * Chỉ tin URL do **host tin cậy** trả về: https + `*.onepay.vn` / `*.example.com`; bản debug cho thêm `10.0.2.2` / `localhost`
     * (server giả). Không còn "chứa chuỗi là tin" — chuỗi `/flights/confirmation/` nằm ở query của host lạ không được coi là thành công
     * (vòng 13, reviewer pha P TB-3).
     */
    fun isTrustedUrl(url: String?, allowLocal: Boolean = false): Boolean {
        val uri = runCatching { java.net.URI(url.orEmpty().trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        val trustedHost = TRUSTED_HOSTS.any { host == it || host.endsWith(".$it") }
        return when (uri.scheme?.lowercase()) {
            "https" -> trustedHost
            "http" -> allowLocal && host in LOCAL_HOSTS
            else -> false
        }
    }

    /** Path (không phải query / host) bắt đầu `/flights/confirmation/` và host đáng tin → OnePay trả về thành công. */
    fun isConfirmationUrl(url: String?, allowLocal: Boolean = false): Boolean = isTrustedUrl(url, allowLocal) &&
        pathOf(url).startsWith("/flights/confirmation/", ignoreCase = true)

    fun isPaymentUrl(url: String?, allowLocal: Boolean = false): Boolean = isTrustedUrl(url, allowLocal) &&
        pathOf(url).startsWith("/flights/payment/", ignoreCase = true)

    private fun pathOf(url: String?): String = runCatching { java.net.URI(url.orEmpty().trim()).path }.getOrNull().orEmpty()

    private val TRUSTED_HOSTS = listOf("onepay.vn", "example.com")
    private val LOCAL_HOSTS = setOf("10.0.2.2", "localhost", "127.0.0.1")

    /**
     * Tỉ lệ quy đổi **chỉ để xem** (DECISIONS 2026-10-17): `Total` của tiền tệ chọn ÷ `Total` của tiền tệ gốc
     * trong `price-exchange`. null = không quy đổi (chọn đúng tiền tệ gốc, chưa có danh sách, hoặc thiếu số gốc).
     * Không ghi xuống đơn — thanh toán luôn theo tiền tệ gốc.
     */
    fun exchangeRate(exchanges: List<ExchangeItemDto>?, orderCurrency: String, display: String?): Double? {
        if (display == null || display.equals(orderCurrency, ignoreCase = true)) return null
        val list = exchanges ?: return null
        val base = list.firstOrNull { it.currency.equals(orderCurrency, ignoreCase = true) }?.total ?: return null
        val target = list.firstOrNull { it.currency.equals(display, ignoreCase = true) }?.total ?: return null
        return if (base > 0 && target > 0) target / base else null
    }

    /** Số tiền gốc quy đổi theo [rate], làm tròn như web: VND / JPY / KRW 0 số lẻ, còn lại 2. */
    fun convert(amount: Double, rate: Double, display: String): Double {
        val scale = if (display.uppercase() in ZERO_DECIMAL_CURRENCIES) 1.0 else 100.0
        return kotlin.math.round(amount * rate * scale) / scale
    }

    private val ZERO_DECIMAL_CURRENCIES = setOf("VND", "JPY", "KRW")

    val CURRENCY_NAMES = mapOf(
        "VND" to "Việt Nam Đồng",
        "USD" to "Đô la Mỹ",
        "JPY" to "Yên Nhật",
        "EUR" to "Euro",
        "KRW" to "Won Hàn Quốc",
        "THB" to "Baht Thái",
        "SGD" to "Đô la Singapore",
        "AUD" to "Đô la Úc",
        "GBP" to "Bảng Anh",
    )
}
