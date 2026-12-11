package com.example.b2b.core.model

/**
 * Nhãn mã trạng thái đơn / phương thức thanh toán — chép `orderFormatters.ts` của web (vòng 3).
 * Dùng chung S16 (`feature/payment`) và S18 (`feature/booking`); mã lạ hiện nguyên mã.
 */
object OrderLabels {
    private val seat = mapOf(
        "Common_SeatStatus_Issue" to "Đã xuất vé",
        "Common_SeatStatus_Booked" to "Đã giữ chỗ",
        "Common_SeatStatus_Hold" to "Đang giữ chỗ",
        "Common_SeatStatus_Pending" to "Đang xử lý",
        "Common_SeatStatus_Cancel" to "Đã hủy",
        "Common_SeatStatus_Expired" to "Hết hạn",
        "Common_SeatStatus_None" to "Chưa giữ chỗ",
        "Common_SeatStatus_OK" to "Đã xác nhận",
        "Common_SeatStatus_OK_PAID" to "Đã xác nhận",
        "OK" to "Đã xác nhận",
    )
    private val payment = mapOf(
        "Common_PaymentStatus_0" to "Chưa thanh toán",
        "Common_PaymentStatus_1" to "Đã thanh toán",
        "Common_PaymentStatus_2" to "Đã thanh toán",
        "Common_PaymentStatus_3" to "Đã hoàn tiền",
        "Common_PaymentStatus_9" to "Đã hủy",
    )
    private val method = mapOf(
        "CREDIT" to "Số dư tài khoản",
        "CARD_VN" to "Thẻ quốc tế (Visa/MC/JCB/UnionPay)",
        "ATM_VN" to "Thẻ ATM nội địa",
        "QR_VN" to "Mã QR OnePay",
        "BANK" to "Chuyển khoản ngân hàng",
        "QR_MB" to "QR MB Bank",
        "OFFICE" to "Thanh toán tại văn phòng",
    )
    private val pax = mapOf("ADT" to "Người lớn", "CHD" to "Trẻ em", "INF" to "Em bé")

    /** Ghế đã giữ được (OK / OK_PAID / Issue) — khớp `isSeatHeld` của web; `None` và mã khác là chưa giữ. */
    fun isSeatHeld(code: String?): Boolean =
        code in setOf("Common_SeatStatus_OK", "Common_SeatStatus_OK_PAID", "OK", "Common_SeatStatus_Issue")

    fun seatStatus(code: String?): String = code?.let { seat[it] ?: it }.orEmpty().ifEmpty { "—" }

    fun paymentStatus(code: String?): String = if (code.isNullOrBlank()) "Chưa thanh toán" else payment[code] ?: code

    fun paymentMethod(code: String?): String = if (code.isNullOrBlank()) "—" else method[code] ?: code

    fun paxType(code: String?): String = pax[code?.uppercase()] ?: code.orEmpty()

    /** Đã trả tiền: `PaymentStatus` 1 / 2. */
    fun isPaid(code: String?): Boolean = code == "Common_PaymentStatus_1" || code == "Common_PaymentStatus_2"
}
