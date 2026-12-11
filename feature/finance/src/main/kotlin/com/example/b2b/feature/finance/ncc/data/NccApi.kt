package com.example.b2b.feature.finance.ncc.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Vòng 5 — `self-topup` + `topup-history` (`ARCHITECTURE.md §5`): S33 nạp quỹ QR, S34 lịch sử nạp, S35 lịch sử thanh toán NCC.
 * Không khai `agent-topup/topup-request` (luồng demo cũ), `pay-gate/deposit-bank-charge-request`, `export-*` (PRD §5).
 */
interface NccApi {
    @GET("agent-topup/self/balance")
    suspend fun balance(): BalanceDto

    /** Proxy PayGate thật — schema không cố định → đọc thô, parse phòng thủ ở `TopupRules.parseBanks`. */
    @GET("pay-gate/banks")
    suspend fun banks(@Query("type") type: Int = 0): JsonElement

    @POST("agent-topup/self/request-qr")
    suspend fun requestQr(@Header("Idempotency-Key") key: String, @Body body: QrRequestBody): QrResponseDto

    @GET("agent-topup/self/status/{id}")
    suspend fun status(@Path("id") requestId: String): QrStatusDto

    @GET("agent-topup/transaction-history")
    suspend fun history(
        @Query("FromDate") from: String?,
        @Query("ToDate") to: String?,
        @Query("TransactionType") type: String?,
        @Query("Status") status: String?,
        @Query("Keyword") keyword: String?,
        @Query("PageNumber") page: Int,
        @Query("PageSize") pageSize: Int,
    ): TopupHistoryDto

    @DELETE("agent-topup/delete-transaction/{id}")
    suspend fun deleteTopup(@Path("id") id: Long): SuccessDto

    @GET("agent-topup/retail-payment-history")
    suspend fun retailPayments(
        @Query("Keyword") keyword: String?,
        @Query("PageNumber") page: Int,
        @Query("PageSize") pageSize: Int,
    ): RetailPaymentListDto
}

// ── self-topup (camelCase) ─────────────────────────────────────────────────────

@Serializable
data class BalanceDto(@SerialName("balance") val balance: Double? = null)

/** Không có giá trị mặc định → luôn được gửi (`ApiJson.encodeDefaults = false`). */
@Serializable
data class QrRequestBody(
    @SerialName("Amount") val amount: Long,
    @SerialName("BankCode") val bankCode: String,
)

@Serializable
data class QrResponseDto(
    /** Số hay chuỗi tuỳ BE → đọc thô. */
    @SerialName("requestId") val requestId: JsonElement? = null,
    @SerialName("reqCode") val reqCode: String? = null,
    @SerialName("bankName") val bankName: String? = null,
    @SerialName("bankAccount") val bankAccount: String? = null,
    @SerialName("bankAccountName") val bankAccountName: String? = null,
    @SerialName("amount") val amount: Double? = null,
    @SerialName("timeExpire") val timeExpire: String? = null,
    @SerialName("qrCodeUrl") val qrCodeUrl: String? = null,
)

/** `paidAmount` = số yêu cầu ngay từ lúc tạo, không phải số đã trả — cố ý không khai; chỉ tin `isCredited`. */
@Serializable
data class QrStatusDto(
    @SerialName("id") val id: JsonElement? = null,
    @SerialName("reqCode") val reqCode: String? = null,
    @SerialName("isCredited") val isCredited: Boolean? = null,
    @SerialName("timeExpire") val timeExpire: String? = null,
)

// ── topup-history (PascalCase) ─────────────────────────────────────────────────

@Serializable
data class TopupHistoryDto(
    @SerialName("TotalRecords") val totalRecords: Int? = null,
    @SerialName("Summary") val summary: TopupSummaryDto? = null,
    @SerialName("Transactions") val transactions: List<TopupHistoryRowDto>? = null,
)

/** Chuỗi BE đã format ("100.000.000") — hiện nguyên (DECISIONS pha V vòng 5). */
@Serializable
data class TopupSummaryDto(
    @SerialName("TotalTransactions") val totalTransactions: JsonElement? = null,
    @SerialName("TotalDeposit") val totalDeposit: JsonElement? = null,
    @SerialName("TotalWithdraw") val totalWithdraw: JsonElement? = null,
)

@Serializable
data class TopupHistoryRowDto(
    @SerialName("Id") val id: Long? = null,
    @SerialName("TopupCode") val topupCode: String? = null,
    /** Có thể là chuỗi đã format hoặc số. */
    @SerialName("Amount") val amount: JsonElement? = null,
    @SerialName("Currency") val currency: String? = null,
    @SerialName("TransactionType") val transactionType: String? = null,
    @SerialName("TransactionId") val transactionId: String? = null,
    @SerialName("Provider") val provider: String? = null,
    @SerialName("PaymentMethod") val paymentMethod: String? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("TransactionDate") val transactionDate: String? = null,
)

@Serializable
data class SuccessDto(@SerialName("Success") val success: Boolean? = null)

@Serializable
data class RetailPaymentListDto(
    @SerialName("Payments") val payments: List<RetailPaymentRowDto>? = null,
    @SerialName("TotalRecords") val totalRecords: Int? = null,
)

@Serializable
data class RetailPaymentRowDto(
    @SerialName("Id") val id: JsonElement? = null,
    @SerialName("TransactionCode") val transactionCode: String? = null,
    @SerialName("Amount") val amount: JsonElement? = null,
    @SerialName("PaidAmount") val paidAmount: JsonElement? = null,
    @SerialName("Currency") val currency: String? = null,
    @SerialName("PaymentDate") val paymentDate: String? = null,
    @SerialName("ReceivingAccount") val receivingAccount: String? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("Provider") val provider: String? = null,
    @SerialName("ServiceType") val serviceType: String? = null,
    @SerialName("OrderCode") val orderCode: JsonElement? = null,
    @SerialName("Airline") val airline: String? = null,
    @SerialName("PassengerCount") val passengerCount: JsonElement? = null,
    @SerialName("Departure") val departure: String? = null,
    @SerialName("Destination") val destination: String? = null,
    @SerialName("Content") val content: String? = null,
    @SerialName("BookingCode") val bookingCode: String? = null,
    @SerialName("TicketNumber") val ticketNumber: String? = null,
    @SerialName("DepartureDate") val departureDate: String? = null,
    @SerialName("Note") val note: String? = null,
)
