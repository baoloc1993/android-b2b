package com.example.b2b.core.auth.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

/** Endpoint vòng 1 của `core/auth` — `ARCHITECTURE.md §5` auth-cookie · me-permissions · account. */
interface AuthApi {
    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): LoginResponse

    @POST("auth/create-account")
    suspend fun createAccount(@Body body: CreateAccountRequest): CreateAccountResponse

    @POST("auth/logout")
    suspend fun logout(): SimpleResponse

    @POST("auth/forgot-password/request-otp")
    suspend fun requestOtp(@Body body: PhoneRequest): SimpleResponse

    @POST("auth/forgot-password/reset")
    suspend fun resetPassword(@Body body: ResetPasswordRequest): SimpleResponse

    @GET("agent-account/me/permissions")
    suspend fun mePermissions(): MePermissionsResponse

    @GET("auth/account")
    suspend fun account(): AccountSummaryResponse

    @GET("agent/info")
    suspend fun agentInfo(): AgentInfoResponse
}

@Serializable
data class LoginRequest(
    @SerialName("UserName") val userName: String,
    @SerialName("Password") val password: String,
    @SerialName("AgencyCode") val agencyCode: String,
)

@Serializable
data class LoginResponse(
    val success: Boolean? = null,
    val message: String? = null,
    val userName: String? = null,
    val mustChangePassword: Boolean? = null,
)

/** Đăng ký đại lý mới: email đồng thời là tên đăng nhập. */
@Serializable
data class CreateAccountRequest(
    @SerialName("AgencyName") val agencyName: String,
    @SerialName("FullName") val fullName: String,
    @SerialName("Phone") val phone: String,
    @SerialName("Email") val email: String,
    @SerialName("Password") val password: String,
    @SerialName("Address") val address: String? = null,
)

@Serializable
data class CreateAccountResponse(
    val success: Boolean? = null,
    val message: String? = null,
    val pendingApproval: Boolean? = null,
    val userName: String? = null,
    val agencyCode: String? = null,
)

@Serializable
data class SimpleResponse(val success: Boolean? = null, val message: String? = null, val code: String? = null)

@Serializable
data class PhoneRequest(@SerialName("Phone") val phone: String)

@Serializable
data class ResetPasswordRequest(
    @SerialName("Phone") val phone: String,
    @SerialName("Otp") val otp: String,
    @SerialName("NewPassword") val newPassword: String,
)

@Serializable
data class RoleDto(val code: String? = null, val name: String? = null)

@Serializable
data class PermissionDto(
    val functionCode: String = "",
    val isLeaf: Boolean = false,
    val canView: Boolean = false,
    val canAdd: Boolean = false,
    val canEdit: Boolean = false,
    val canDelete: Boolean = false,
    val canChangePassword: Boolean = false,
)

@Serializable
data class MePermissionsResponse(val role: RoleDto? = null, val permissions: List<PermissionDto> = emptyList())

@Serializable
data class AccountSummaryResponse(
    val success: Boolean? = null,
    val message: String? = null,
    val userName: String? = null,
    val fullName: String? = null,
)

@Serializable
data class AgentInfoResponse(
    val success: Boolean? = null,
    val message: String? = null,
    val agentCode: String? = null,
    val businessName: String? = null,
)
