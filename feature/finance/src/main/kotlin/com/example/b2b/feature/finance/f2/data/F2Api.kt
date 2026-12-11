package com.example.b2b.feature.finance.f2.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Vòng 5 — phần Đại lý F2 (S36–S43): contract `supplier` + `f2-topup` (`ARCHITECTURE.md §5`), cộng `fund/list` tối thiểu
 * cho tấm "Tài khoản tiền" của S42 (khai riêng ở đây — không dùng code của `finance.fund`).
 */
interface F2Api {
    // ── supplier ────────────────────────────────────────────────────────────────

    @GET("supplier/list")
    suspend fun suppliers(
        @Query("keyword") keyword: String?,
        @Query("pageNumber") pageNumber: Int,
        @Query("pageSize") pageSize: Int,
    ): SupplierListDto

    @GET("supplier/detail/{id}")
    suspend fun supplier(@Path("id") id: Long): SupplierDto

    @GET("supplier/detail/{id}/topup-history")
    suspend fun supplierHistory(
        @Path("id") id: Long,
        @Query("FromDate") fromDate: String?,
        @Query("ToDate") toDate: String?,
        @Query("Keyword") keyword: String?,
        @Query("PageNumber") pageNumber: Int,
        @Query("PageSize") pageSize: Int,
    ): SupplierHistoryDto

    @GET("supplier/dropdown")
    suspend fun dropdown(): List<SupplierOptionDto>

    @POST("supplier/upsert")
    suspend fun upsert(@Body body: SupplierUpsertBody): SuccessDto

    @POST("supplier/{id}/reset-password")
    suspend fun resetPassword(@Path("id") id: Long, @Body body: ResetPasswordBody): ResetPasswordDto

    @DELETE("supplier/delete/{id}")
    suspend fun deleteSupplier(@Path("id") id: Long): SuccessDto

    // ── f2-topup ────────────────────────────────────────────────────────────────

    /** Thiếu mọi query → BE 400 "Params required": luôn gửi `PageNumber` + `PageSize` (`ARCHITECTURE.md §6`). */
    @GET("agent-topup/agency/list")
    suspend fun topups(
        @Query("AgentId") agentId: Long?,
        @Query("FromDate") fromDate: String?,
        @Query("ToDate") toDate: String?,
        @Query("Keyword") keyword: String?,
        @Query("PageNumber") pageNumber: Int,
        @Query("PageSize") pageSize: Int,
    ): TopupListDto

    @GET("agent-topup/agency/{id}")
    suspend fun topup(@Path("id") id: Long): TopupDto

    @DELETE("agent-topup/agency/delete/{id}")
    suspend fun deleteTopup(@Path("id") id: Long): SuccessDto

    @POST("supplier/agency/topup/create")
    suspend fun createTopup(@Body body: TopupCreateBody): TopupDto

    /** Lệnh ghi cộng / trừ số dư F2 — **không tự gửi lại** (DECISIONS pha V vòng 5). */
    @POST("supplier/agency/topup/approve/{id}")
    suspend fun approveTopup(@Path("id") id: Long): TopupDto

    @GET("supplier/sub-agency/payment-history")
    suspend fun paymentHistory(
        @Query("ChildAgencyId") childAgencyId: Long?,
        @Query("Keyword") keyword: String?,
        @Query("PageNumber") pageNumber: Int,
        @Query("PageSize") pageSize: Int,
    ): PaymentHistoryDto

    // ── fund (chỉ đọc, cho tấm chọn S42) ───────────────────────────────────────

    @GET("agent-topup/fund/list")
    suspend fun funds(): FundListDto
}

// ── DTO supplier ───────────────────────────────────────────────────────────────

@Serializable
data class SupplierListDto(
    @SerialName("Summary") val summary: SupplierSummaryDto? = null,
    @SerialName("Suppliers") val suppliers: List<SupplierDto> = emptyList(),
    @SerialName("TotalCount") val totalCount: Int = 0,
)

@Serializable
data class SupplierSummaryDto(
    @SerialName("TotalSuppliers") val totalSuppliers: Int = 0,
    @SerialName("ActiveSuppliers") val activeSuppliers: Int = 0,
)

@Serializable
data class SupplierDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("SupplierCode") val supplierCode: String? = null,
    @SerialName("SupplierName") val supplierName: String? = null,
    @SerialName("BusinessName") val businessName: String? = null,
    @SerialName("SupplierType") val supplierType: String? = null,
    @SerialName("ContactName") val contactName: String? = null,
    @SerialName("Phone") val phone: String? = null,
    @SerialName("Email") val email: String? = null,
    @SerialName("Address") val address: String? = null,
    @SerialName("DebtLimit") val debtLimit: Double = 0.0,
    @SerialName("Note") val note: String? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("CreatedDate") val createdDate: String? = null,
    @SerialName("LoginAccount") val loginAccount: String? = null,
    @SerialName("Balance") val balance: Double = 0.0,
    @SerialName("LastTopupDate") val lastTopupDate: String? = null,
    @SerialName("LastTopupAmount") val lastTopupAmount: Double? = null,
    @SerialName("GuaranteeAmount") val guaranteeAmount: Double = 0.0,
    @SerialName("AllowedIssueAmount") val allowedIssueAmount: Double = 0.0,
)

@Serializable
data class SupplierHistoryDto(
    @SerialName("Items") val items: List<SupplierHistoryItemDto> = emptyList(),
    @SerialName("TotalCount") val totalCount: Int = 0,
)

/** Dòng gộp của tab "Lịch sử nạp rút": `RecordType` "Topup" (Thu tiền / Hoàn tiền) hoặc "Payment" (Thanh toán). */
@Serializable
data class SupplierHistoryItemDto(
    @SerialName("RecordType") val recordType: String? = null,
    @SerialName("Id") val id: Long = 0,
    @SerialName("Code") val code: String? = null,
    @SerialName("Amount") val amount: Double = 0.0,
    @SerialName("Currency") val currency: String? = null,
    @SerialName("TransactionDate") val transactionDate: String? = null,
    @SerialName("TransactionType") val transactionType: String? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("Description") val description: String? = null,
    @SerialName("Note") val note: String? = null,
    @SerialName("OrderId") val orderId: String? = null,
    @SerialName("Pnr") val pnr: String? = null,
)

@Serializable
data class SupplierOptionDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("SupplierName") val supplierName: String? = null,
    @SerialName("SupplierCode") val supplierCode: String? = null,
)

/**
 * Thân `supplier/upsert`. **Không có giá trị mặc định** — `ApiJson` `encodeDefaults=false` sẽ bỏ field có mặc định, mà BE
 * ghi đè rỗng / 0 cho field thiếu (DECISIONS pha V vòng 5). [password] null = không gửi (chỉ khi tạo mới).
 */
@Serializable
data class SupplierUpsertBody(
    @SerialName("Id") val id: Long,
    @SerialName("SupplierName") val supplierName: String,
    @SerialName("BusinessName") val businessName: String,
    @SerialName("ContactName") val contactName: String,
    @SerialName("Phone") val phone: String,
    @SerialName("Email") val email: String,
    @SerialName("SupplierType") val supplierType: String,
    @SerialName("ChildAgencyId") val childAgencyId: Long,
    @SerialName("Address") val address: String,
    @SerialName("DebtLimit") val debtLimit: Double,
    @SerialName("GuaranteeAmount") val guaranteeAmount: Double,
    @SerialName("Note") val note: String,
    @SerialName("Status") val status: String,
    @SerialName("LoginAccount") val loginAccount: String,
    @SerialName("Password") val password: String?,
)

@Serializable
data class ResetPasswordBody(@SerialName("NewPassword") val newPassword: String)

@Serializable
data class ResetPasswordDto(
    @SerialName("Success") val success: Boolean = false,
    @SerialName("LoginAccount") val loginAccount: String? = null,
    @SerialName("NewPassword") val newPassword: String? = null,
)

@Serializable
data class SuccessDto(
    @SerialName("Success") val success: Boolean? = null,
    @SerialName("Message") val message: String? = null,
)

// ── DTO f2-topup ───────────────────────────────────────────────────────────────

@Serializable
data class TopupListDto(
    @SerialName("Topups") val topups: List<TopupDto> = emptyList(),
    @SerialName("TotalCount") val totalCount: Int = 0,
    @SerialName("TotalRevenue") val totalRevenue: Double? = null,
    @SerialName("TotalTransactions") val totalTransactions: Int? = null,
)

@Serializable
data class TopupDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("TopupCode") val topupCode: String? = null,
    @SerialName("DocNo") val docNo: String? = null,
    @SerialName("CustomerType") val customerType: String? = null,
    @SerialName("CustomerCode") val customerCode: String? = null,
    @SerialName("AgentCode") val agentCode: String? = null,
    @SerialName("Amount") val amount: Double = 0.0,
    @SerialName("Currency") val currency: String? = null,
    @SerialName("PaymentDate") val paymentDate: String? = null,
    @SerialName("TransactionType") val transactionType: String? = null,
    @SerialName("BankAccount") val bankAccount: String? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("PaymentMethod") val paymentMethod: String? = null,
    @SerialName("Collector") val collector: String? = null,
    @SerialName("Creator") val creator: String? = null,
    @SerialName("CreatedDate") val createdDate: String? = null,
    @SerialName("Approver") val approver: String? = null,
    @SerialName("ApprovedDate") val approvedDate: String? = null,
    @SerialName("RefNo") val refNo: String? = null,
    @SerialName("Description") val description: String? = null,
    @SerialName("Note") val note: String? = null,
    @SerialName("DebitAccount") val debitAccount: String? = null,
    @SerialName("CreditAccount") val creditAccount: String? = null,
    @SerialName("AgentId") val agentId: Long = 0,
    @SerialName("AgencyName") val agencyName: String? = null,
)

/** Thân `topup/create` — không mặc định (xem [SupplierUpsertBody]); [paymentDate] null = không gửi. */
@Serializable
data class TopupCreateBody(
    @SerialName("AgentId") val agentId: Long,
    @SerialName("Amount") val amount: Double,
    @SerialName("Currency") val currency: String,
    @SerialName("TransactionType") val transactionType: String,
    @SerialName("BankAccount") val bankAccount: String,
    @SerialName("PaymentMethod") val paymentMethod: String,
    @SerialName("PaymentDate") val paymentDate: String?,
    @SerialName("Collector") val collector: String,
    @SerialName("Description") val description: String,
    @SerialName("Note") val note: String,
    @SerialName("RefNo") val refNo: String,
    @SerialName("DebitAccount") val debitAccount: String,
    @SerialName("CreditAccount") val creditAccount: String,
    @SerialName("AutoApprove") val autoApprove: Boolean,
)

@Serializable
data class PaymentHistoryDto(
    @SerialName("Items") val items: List<PaymentHistoryItemDto> = emptyList(),
    @SerialName("TotalCount") val totalCount: Int = 0,
)

@Serializable
data class PaymentHistoryItemDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("TransactionCode") val transactionCode: String? = null,
    @SerialName("Amount") val amount: Double = 0.0,
    @SerialName("Currency") val currency: String? = null,
    @SerialName("PaymentDate") val paymentDate: String? = null,
    @SerialName("Description") val description: String? = null,
    @SerialName("CustomerName") val customerName: String? = null,
    @SerialName("ServiceType") val serviceType: String? = null,
    @SerialName("OrderCode") val orderCode: String? = null,
    @SerialName("BookingCode") val bookingCode: String? = null,
    @SerialName("TicketNumber") val ticketNumber: String? = null,
    @SerialName("Airline") val airline: String? = null,
    @SerialName("Departure") val departure: String? = null,
    @SerialName("Destination") val destination: String? = null,
    @SerialName("DepartureDate") val departureDate: String? = null,
    @SerialName("Note") val note: String? = null,
    @SerialName("ChildAgencyName") val childAgencyName: String? = null,
)

// ── DTO fund (tối thiểu) ───────────────────────────────────────────────────────

@Serializable
data class FundListDto(@SerialName("Accounts") val accounts: List<FundOptionDto> = emptyList())

@Serializable
data class FundOptionDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("AccountCode") val accountCode: String? = null,
    @SerialName("AccountName") val accountName: String? = null,
    @SerialName("BankName") val bankName: String? = null,
    @SerialName("AccountNumber") val accountNumber: String? = null,
    @SerialName("Status") val status: String? = null,
)
