package com.example.b2b.feature.paymentconfig.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Vòng 5 — `payment-gateway` (gồm phí) + `agent-payment` (`ARCHITECTURE.md §5`,
 * web cũ). Lệnh ghi chỉ dogfood trên server giả (DECISIONS pha V vòng 5).
 */
interface PaymentConfigApi {
    @GET("payment-gateway/payment-types")
    suspend fun paymentTypes(): PaymentTypesDto

    @GET("payment-gateway/list")
    suspend fun gateways(
        @Query("PaymentTypeId") paymentTypeId: Int?,
        @Query("Status") status: String?,
        @Query("PageNumber") page: Int,
        @Query("PageSize") pageSize: Int,
    ): GatewayListDto

    @Multipart
    @POST("payment-gateway/upload-image")
    suspend fun uploadImage(@Part file: MultipartBody.Part): UploadDto

    @POST("payment-gateway/upsert")
    suspend fun upsertGateway(@Body body: GatewayUpsertBody): IdDto

    @POST("payment-gateway/toggle-active/{id}")
    suspend fun toggleActive(@Path("id") id: Long): ToggleDto

    @DELETE("payment-gateway/delete/{id}")
    suspend fun deleteGateway(@Path("id") id: Long): SuccessDto

    @GET("payment-gateway/fee/list")
    suspend fun fees(
        @Query("PaymentTypeId") paymentTypeId: Int?,
        @Query("SalesChannel") channel: String?,
        @Query("Status") status: String?,
        @Query("PageNumber") page: Int,
        @Query("PageSize") pageSize: Int,
    ): FeeListDto

    @POST("payment-gateway/fee/upsert")
    suspend fun upsertFee(@Body body: FeeUpsertBody): IdDto

    @DELETE("payment-gateway/fee/delete/{id}")
    suspend fun deleteFee(@Path("id") id: Long): SuccessDto

    @GET("agent-payment/list")
    suspend fun transactions(
        @Query("FromDate") fromDate: String?,
        @Query("ToDate") toDate: String?,
        @Query("Status") status: String?,
        @Query("PaymentMethod") method: String?,
        @Query("Keyword") keyword: String?,
        @Query("PageNumber") page: Int,
        @Query("PageSize") pageSize: Int,
    ): TransactionListDto

    @GET("agent-payment/detail/{id}")
    suspend fun transaction(@Path("id") id: Long): TransactionDto
}

// ── payment-types ──────────────────────────────────────────────────────────────

@Serializable
data class PaymentTypesDto(@SerialName("Items") val items: List<PaymentTypeDto> = emptyList())

@Serializable
data class PaymentTypeDto(
    @SerialName("Id") val id: Int = 0,
    @SerialName("Name") val name: String? = null,
    @SerialName("DisplayName") val displayName: String? = null,
    @SerialName("SortOrder") val sortOrder: Int = 0,
)

// ── Cổng thanh toán ────────────────────────────────────────────────────────────

@Serializable
data class GatewayListDto(
    @SerialName("Summary") val summary: GatewaySummaryDto? = null,
    @SerialName("Items") val items: List<GatewayDto> = emptyList(),
    @SerialName("TotalCount") val totalCount: Int = 0,
)

@Serializable
data class GatewaySummaryDto(
    @SerialName("TotalMethods") val totalMethods: Int = 0,
    @SerialName("ActiveMethods") val activeMethods: Int = 0,
    @SerialName("PausedMethods") val pausedMethods: Int = 0,
)

/** Một dòng `payment-gateway/list` — cũng là dữ liệu của S47 khi sửa (BE không có `detail`). */
@Serializable
data class GatewayDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("PaymentTypeId") val paymentTypeId: Int = 0,
    @SerialName("PaymentTypeName") val paymentTypeName: String? = null,
    @SerialName("PaymentTypeDisplayName") val paymentTypeDisplayName: String? = null,
    @SerialName("Title") val title: String? = null,
    @SerialName("BankName") val bankName: String? = null,
    @SerialName("AccountName") val accountName: String? = null,
    @SerialName("AccountNumber") val accountNumber: String? = null,
    @SerialName("QRCodeImage") val qrCodeImage: String? = null,
    @SerialName("GatewayName") val gatewayName: String? = null,
    @SerialName("Method") val method: String? = null,
    @SerialName("Address") val address: String? = null,
    @SerialName("AddressImage") val addressImage: String? = null,
    @SerialName("GoogleMapsUrl") val googleMapsUrl: String? = null,
    @SerialName("EmbedCode") val embedCode: String? = null,
    @SerialName("QRParameter") val qrParameter: String? = null,
    @SerialName("SortOrder") val sortOrder: Int = 0,
    @SerialName("IsActive") val isActive: Boolean = false,
    @SerialName("Status") val status: String? = null,
)

@Serializable
data class MultiLangDto(@SerialName("Id") val id: Int, @SerialName("Name") val name: String)

/** Body `upsert` — field null không gửi (`explicitNulls=false`), BE coi như null; 4 field bắt buộc không có default. */
@Serializable
data class GatewayUpsertBody(
    @SerialName("Id") val id: Long,
    @SerialName("PaymentTypeId") val paymentTypeId: Int,
    @SerialName("SortOrder") val sortOrder: Int,
    @SerialName("IsActive") val isActive: Boolean,
    @SerialName("Title") val title: String? = null,
    @SerialName("TitleLang") val titleLang: List<MultiLangDto>? = null,
    @SerialName("BankName") val bankName: String? = null,
    @SerialName("AccountName") val accountName: String? = null,
    @SerialName("AccountNumber") val accountNumber: String? = null,
    @SerialName("QRCodeImage") val qrCodeImage: String? = null,
    @SerialName("GatewayName") val gatewayName: String? = null,
    @SerialName("Method") val method: String? = null,
    @SerialName("AddressLang") val addressLang: List<MultiLangDto>? = null,
    @SerialName("AddressImage") val addressImage: String? = null,
    @SerialName("GoogleMapsUrl") val googleMapsUrl: String? = null,
    @SerialName("EmbedCode") val embedCode: String? = null,
    @SerialName("QRParameter") val qrParameter: String? = null,
)

@Serializable
data class UploadDto(@SerialName("Url") val url: String? = null)

@Serializable
data class IdDto(@SerialName("Id") val id: Long = 0)

@Serializable
data class ToggleDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("IsActive") val isActive: Boolean = false,
    @SerialName("Status") val status: String? = null,
)

@Serializable
data class SuccessDto(@SerialName("Success") val success: Boolean = false)

// ── Phí ────────────────────────────────────────────────────────────────────────

@Serializable
data class FeeListDto(
    @SerialName("Items") val items: List<FeeDto> = emptyList(),
    @SerialName("TotalCount") val totalCount: Int = 0,
)

@Serializable
data class FeeDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("PaymentTypeId") val paymentTypeId: Int = 0,
    @SerialName("PaymentTypeName") val paymentTypeName: String? = null,
    @SerialName("PaymentTypeDisplayName") val paymentTypeDisplayName: String? = null,
    @SerialName("SalesChannel") val salesChannel: String? = null,
    @SerialName("PaymentFeeCollectCustomer") val paymentFeeCollectCustomer: Double = 0.0,
    @SerialName("PaymentFeePayProvider") val paymentFeePayProvider: Double = 0.0,
    @SerialName("PaymentFeeUnit") val paymentFeeUnit: String? = null,
    @SerialName("TransactionFeeCollectCustomer") val transactionFeeCollectCustomer: Double = 0.0,
    @SerialName("TransactionFeePayProvider") val transactionFeePayProvider: Double = 0.0,
    @SerialName("TransactionFeeUnit") val transactionFeeUnit: String? = null,
    @SerialName("IsActive") val isActive: Boolean = false,
    @SerialName("Status") val status: String? = null,
)

/** Body `fee/upsert` — đúng tên field của `fee/list`; không field nào có default để BE nhận đủ. */
@Serializable
data class FeeUpsertBody(
    @SerialName("Id") val id: Long,
    @SerialName("PaymentTypeId") val paymentTypeId: Int,
    @SerialName("SalesChannel") val salesChannel: String,
    @SerialName("PaymentFeeCollectCustomer") val paymentFeeCollectCustomer: Double,
    @SerialName("PaymentFeePayProvider") val paymentFeePayProvider: Double,
    @SerialName("PaymentFeeUnit") val paymentFeeUnit: String,
    @SerialName("TransactionFeeCollectCustomer") val transactionFeeCollectCustomer: Double,
    @SerialName("TransactionFeePayProvider") val transactionFeePayProvider: Double,
    @SerialName("TransactionFeeUnit") val transactionFeeUnit: String,
    @SerialName("IsActive") val isActive: Boolean,
)

// ── Giao dịch ──────────────────────────────────────────────────────────────────

@Serializable
data class TransactionListDto(
    @SerialName("Summary") val summary: TransactionSummaryDto? = null,
    @SerialName("Items") val items: List<TransactionDto> = emptyList(),
    @SerialName("TotalCount") val totalCount: Int = 0,
)

@Serializable
data class TransactionSummaryDto(
    @SerialName("TotalPaidAmount") val totalPaidAmount: Double = 0.0,
    @SerialName("SuccessCount") val successCount: Int = 0,
    @SerialName("PendingCount") val pendingCount: Int = 0,
    @SerialName("ErrorCount") val errorCount: Int = 0,
    @SerialName("TotalCount") val totalCount: Int = 0,
)

@Serializable
data class TransactionDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("OrderCode") val orderCode: String? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("PaymentMethod") val paymentMethod: String? = null,
    @SerialName("GatewayName") val gatewayName: String? = null,
    @SerialName("ServiceType") val serviceType: String? = null,
    @SerialName("OrderPrice") val orderPrice: Double = 0.0,
    @SerialName("Fee") val fee: Double = 0.0,
    @SerialName("TotalPaid") val totalPaid: Double = 0.0,
    @SerialName("Currency") val currency: String? = null,
    @SerialName("PaymentDate") val paymentDate: String? = null,
    @SerialName("ContactName") val contactName: String? = null,
    @SerialName("Email") val email: String? = null,
    @SerialName("Phone") val phone: String? = null,
    @SerialName("Address") val address: String? = null,
    @SerialName("TransactionCode") val transactionCode: String? = null,
)
