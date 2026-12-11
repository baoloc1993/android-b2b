package com.example.b2b.feature.customer.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Vòng 5 — contract `customer` + `customer-group` (`ARCHITECTURE.md §5`). DTO riêng của `feature/customer`
 * (tab Đơn hàng / Thanh toán không import `feature/order` / `paymentconfig` — DECISIONS pha V vòng 5 "Khách hàng").
 * Body upsert là [JsonObject] dựng ở `CustomerRules` để gửi `null` tường minh (ApiJson `explicitNulls=false` bỏ field null).
 */
interface CustomerApi {
    @GET("customer/list")
    suspend fun list(
        @Query("keyword") keyword: String?,
        @Query("customerType") customerType: String?,
        @Query("status") status: String?,
        @Query("customerGroupId") groupId: Int?,
        @Query("pageNumber") page: Int,
        @Query("pageSize") pageSize: Int,
    ): CustomerListDto

    @GET("customer/detail/{id}")
    suspend fun detail(@Path("id") id: Int): CustomerDto

    @GET("customer/{id}/orders")
    suspend fun orders(@Path("id") id: Int, @Query("PageNumber") page: Int, @Query("PageSize") pageSize: Int): CustomerOrdersDto

    @GET("customer/{id}/payments")
    suspend fun payments(@Path("id") id: Int, @Query("PageNumber") page: Int, @Query("PageSize") pageSize: Int): CustomerPaymentsDto

    @POST("customer/upsert")
    suspend fun upsert(@Body body: JsonObject): SuccessDto

    @DELETE("customer/delete/{id}")
    suspend fun delete(@Path("id") id: Int): SuccessDto

    @GET("customer-group/list")
    suspend fun groups(@Query("Keyword") keyword: String?): GroupListDto

    @GET("customer-group/detail/{id}")
    suspend fun groupDetail(@Path("id") id: Int): GroupDetailDto

    @POST("customer-group/upsert")
    suspend fun upsertGroup(@Body body: JsonObject): GroupIdDto

    @DELETE("customer-group/delete/{id}")
    suspend fun deleteGroup(@Path("id") id: Int): SuccessDto
}

@Serializable
data class SuccessDto(@SerialName("Success") val success: Boolean? = null)

@Serializable
data class GroupIdDto(@SerialName("Id") val id: Int = 0)

// ── Khách hàng ─────────────────────────────────────────────────────────────────

@Serializable
data class CustomerListDto(
    @SerialName("Summary") val summary: CustomerSummaryDto? = null,
    @SerialName("Customers") val customers: List<CustomerDto> = emptyList(),
    @SerialName("TotalCount") val totalCount: Int = 0,
    @SerialName("PageNumber") val pageNumber: Int = 1,
    @SerialName("PageSize") val pageSize: Int = 20,
)

@Serializable
data class CustomerSummaryDto(
    @SerialName("TotalCustomers") val totalCustomers: Int = 0,
    @SerialName("ActiveCustomers") val activeCustomers: Int = 0,
    @SerialName("BusinessCustomers") val businessCustomers: Int = 0,
    /** Chuỗi N0 của BE ("1,234") — hiện nguyên. */
    @SerialName("TotalRewardPoints") val totalRewardPoints: String? = null,
)

/** Một khách — dùng cho dòng `list` và `detail` (detail thêm MST, người liên hệ, ngày sinh, địa chỉ, ghi chú, `CustomerGroupId`). */
@Serializable
data class CustomerDto(
    @SerialName("Id") val id: Int = 0,
    @SerialName("CustomerCode") val customerCode: String? = null,
    @SerialName("FullName") val fullName: String? = null,
    @SerialName("CustomerType") val customerType: String? = null,
    @SerialName("Phone") val phone: String? = null,
    @SerialName("Email") val email: String? = null,
    @SerialName("TaxCode") val taxCode: String? = null,
    @SerialName("ContactPerson") val contactPerson: String? = null,
    @SerialName("DateOfBirth") val dateOfBirth: String? = null,
    @SerialName("Address") val address: String? = null,
    @SerialName("Note") val note: String? = null,
    @SerialName("RewardPoints") val rewardPoints: Double = 0.0,
    @SerialName("TotalOrders") val totalOrders: Int = 0,
    @SerialName("TotalRevenue") val totalRevenue: Double = 0.0,
    @SerialName("LastOrderDate") val lastOrderDate: String? = null,
    @SerialName("RegistrationDate") val registrationDate: String? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("CustomerGroupId") val customerGroupId: Int? = null,
    @SerialName("CustomerGroupName") val customerGroupName: String? = null,
)

@Serializable
data class CustomerOrdersDto(
    @SerialName("TotalOrders") val totalOrders: Int = 0,
    @SerialName("TotalRevenue") val totalRevenue: Double = 0.0,
    @SerialName("Orders") val orders: List<CustomerOrderDto> = emptyList(),
)

@Serializable
data class CustomerOrderDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("OrderCode") val orderCode: String? = null,
    @SerialName("TotalPrice") val totalPrice: Double = 0.0,
    @SerialName("OrderDate") val orderDate: String? = null,
    @SerialName("ServiceType") val serviceType: String? = null,
    @SerialName("DepartDate") val departDate: String? = null,
    @SerialName("OrderStatus") val orderStatus: String? = null,
    @SerialName("BookingStatus") val bookingStatus: String? = null,
    @SerialName("PaymentStatus") val paymentStatus: String? = null,
)

@Serializable
data class CustomerPaymentsDto(
    @SerialName("Items") val items: List<CustomerPaymentDto> = emptyList(),
    @SerialName("TotalCount") val totalCount: Int = 0,
)

@Serializable
data class CustomerPaymentDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("OrderCode") val orderCode: String? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("ServiceType") val serviceType: String? = null,
    @SerialName("OrderPrice") val orderPrice: Double = 0.0,
    @SerialName("TotalPaid") val totalPaid: Double = 0.0,
    @SerialName("Currency") val currency: String? = null,
    /** "dd/MM/yyyy HH:mm" của BE — hiện nguyên. */
    @SerialName("PaymentDate") val paymentDate: String? = null,
    @SerialName("TransactionCode") val transactionCode: String? = null,
)

// ── Nhóm khách hàng ────────────────────────────────────────────────────────────

@Serializable
data class GroupListDto(
    @SerialName("Summary") val summary: GroupSummaryDto? = null,
    @SerialName("Groups") val groups: List<GroupDto> = emptyList(),
)

@Serializable
data class GroupSummaryDto(
    @SerialName("TotalGroups") val totalGroups: Int = 0,
    @SerialName("TotalCustomersGrouped") val totalCustomersGrouped: Int = 0,
    @SerialName("VIPGroupName") val vipGroupName: String? = null,
    @SerialName("VIPGroupCount") val vipGroupCount: Int = 0,
)

@Serializable
data class GroupDto(
    @SerialName("Id") val id: Int = 0,
    @SerialName("GroupCode") val groupCode: String? = null,
    @SerialName("GroupName") val groupName: String? = null,
    @SerialName("Criteria") val criteria: String? = null,
    @SerialName("Description") val description: String? = null,
    @SerialName("GroupColor") val groupColor: String? = null,
    @SerialName("TotalCustomers") val totalCustomers: Int = 0,
    /** "10%" — chuỗi BE hiện nguyên. */
    @SerialName("Discount") val discount: String? = null,
)

@Serializable
data class GroupDetailDto(
    @SerialName("GroupInfo") val groupInfo: GroupDto? = null,
    @SerialName("Summary") val summary: GroupDetailSummaryDto? = null,
    @SerialName("Members") val members: List<GroupMemberDto> = emptyList(),
)

@Serializable
data class GroupDetailSummaryDto(
    @SerialName("TotalCustomers") val totalCustomers: Int = 0,
    @SerialName("TotalGroupPoints") val totalGroupPoints: String? = null,
    @SerialName("AppliedDiscount") val appliedDiscount: String? = null,
)

@Serializable
data class GroupMemberDto(
    @SerialName("Id") val id: Int = 0,
    @SerialName("CustomerCode") val customerCode: String? = null,
    @SerialName("FullName") val fullName: String? = null,
    @SerialName("CustomerType") val customerType: String? = null,
    @SerialName("Phone") val phone: String? = null,
    @SerialName("RewardPoints") val rewardPoints: String? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("RegistrationDate") val registrationDate: String? = null,
)
