package com.example.b2b.feature.accountadmin.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Vòng 6 — contract `account-admin` / `role-group` / `permission-matrix` (`ARCHITECTURE.md §5`), **camelCase**.
 * Không dùng: `export-excel`, `managers`, `{id}/roles`, `{id}/permission-overrides`, `PATCH {id}/active`.
 * Body là data class **không giá trị mặc định** — `ApiJson.encodeDefaults=false` sẽ bỏ field có mặc định.
 */
interface AccountAdminApi {
    @GET("agent-account/list")
    suspend fun list(
        @Query("keyword") keyword: String?,
        @Query("pageNumber") page: Int,
        @Query("pageSize") pageSize: Int,
    ): AccountListDto

    @GET("agent-account/roles")
    suspend fun roles(): List<RoleDto>

    @GET("agent-account/{id}")
    suspend fun detail(@Path("id") id: Int): AccountDetailDto

    @POST("agent-account")
    suspend fun create(@Body body: CreateAccountBody): CreateResultDto

    @PUT("agent-account/{id}")
    suspend fun update(@Path("id") id: Int, @Body body: UpdateAccountBody): SuccessDto

    @POST("agent-account/{id}/lock")
    suspend fun lock(@Path("id") id: Int, @Body body: LockBody): SuccessDto

    @POST("agent-account/{id}/unlock")
    suspend fun unlock(@Path("id") id: Int): SuccessDto

    @POST("agent-account/{id}/change-password")
    suspend fun changePassword(@Path("id") id: Int, @Body body: ChangePasswordBody): SuccessDto

    @DELETE("agent-account/{id}")
    suspend fun delete(@Path("id") id: Int): SuccessDto

    @GET("agent-account/{id}/history")
    suspend fun history(@Path("id") id: Int): List<AccessDto>

    @GET("agent-account/role-groups")
    suspend fun roleGroups(): List<RoleGroupDto>

    @POST("agent-account/role-groups")
    suspend fun createGroup(@Body body: CreateGroupBody): SuccessDto

    @PUT("agent-account/role-groups/{code}")
    suspend fun updateGroup(@Path("code") code: String, @Body body: UpdateGroupBody): SuccessDto

    @GET("agent-account/permissions/functions")
    suspend fun functions(): List<FunctionDto>

    @GET("agent-account/permissions/{roleCode}")
    suspend fun matrix(@Path("roleCode") roleCode: String): RoleMatrixDto

    @PUT("agent-account/permissions/{roleCode}")
    suspend fun saveMatrix(@Path("roleCode") roleCode: String, @Body body: SaveMatrixBody): SuccessDto

    /** Ảnh đại diện tải lên cùng endpoint logo email như web (`DECISIONS.md` pha V vòng 6 "Mẫu vé…"). */
    @Multipart
    @POST("email-template-config/upload-logo-image")
    suspend fun uploadImage(@Part image: MultipartBody.Part): UploadDto
}

@Serializable
data class SuccessDto(val success: Boolean? = null, val message: String? = null)

@Serializable
data class UploadDto(val url: String? = null)

// ── Tài khoản ──────────────────────────────────────────────────────────────────

@Serializable
data class AccountListDto(
    val success: Boolean? = null,
    val totalAccounts: Int = 0,
    val pageNumber: Int = 1,
    val pageSize: Int = 20,
    val accounts: List<AccountDto> = emptyList(),
)

@Serializable
data class AccountDto(
    val id: Int = 0,
    val avatarUrl: String? = null,
    val userName: String? = null,
    val fullName: String? = null,
    /** Có thể nhiều mã nối dấu phẩy ("SA, TK"). */
    val roleCode: String? = null,
    val roleName: String? = null,
    val isActive: Boolean? = null,
    val isLocked: Boolean = false,
    val lockNote: String? = null,
    val managerName: String? = null,
    val managerId: Int? = null,
    val phone: String? = null,
    val email: String? = null,
    val note: String? = null,
    val lastAccessDate: String? = null,
    val lastAccessIp: String? = null,
    val permissions: List<AccountPermissionDto> = emptyList(),
)

@Serializable
data class AccountPermissionDto(val functionCode: String = "", val label: String? = null, val allowed: Boolean = false)

@Serializable
data class AccountDetailDto(
    val success: Boolean? = null,
    val account: AccountDto? = null,
    val permissions: List<AccountPermissionDto> = emptyList(),
)

@Serializable
data class RoleDto(val code: String = "", val name: String? = null)

@Serializable
data class CreateResultDto(
    val success: Boolean? = null,
    val id: Int? = null,
    val userName: String? = null,
    val generatedPassword: String? = null,
    val overridesError: String? = null,
    val message: String? = null,
)

@Serializable
data class AccessDto(val accessDate: String? = null, val ipAddress: String? = null)

@Serializable
data class OverrideBody(
    @SerialName("FunctionCode") val functionCode: String,
    @SerialName("CanView") val canView: Boolean,
)

@Serializable
data class CreateAccountBody(
    @SerialName("UserName") val userName: String,
    @SerialName("FullName") val fullName: String,
    @SerialName("RoleCode") val roleCode: String,
    @SerialName("Phone") val phone: String,
    @SerialName("Email") val email: String,
    /** Luôn gửi — BE mặc định `false` sẽ tạo tài khoản bị khoá (`ARCHITECTURE.md §6` "Tài khoản: IsActive"). */
    @SerialName("IsActive") val isActive: Boolean,
    @SerialName("Note") val note: String,
    @SerialName("AvatarUrl") val avatarUrl: String?,
    @SerialName("PermissionOverrides") val permissionOverrides: List<OverrideBody>,
)

@Serializable
data class UpdateAccountBody(
    @SerialName("FullName") val fullName: String,
    @SerialName("RoleCode") val roleCode: String,
    @SerialName("Phone") val phone: String,
    @SerialName("Email") val email: String,
    @SerialName("IsActive") val isActive: Boolean,
    @SerialName("Note") val note: String,
    @SerialName("AvatarUrl") val avatarUrl: String?,
    @SerialName("PermissionOverrides") val permissionOverrides: List<OverrideBody>,
)

@Serializable
data class LockBody(@SerialName("LockNote") val lockNote: String)

@Serializable
data class ChangePasswordBody(@SerialName("NewPassword") val newPassword: String)

// ── Nhóm quyền + ma trận ───────────────────────────────────────────────────────

@Serializable
data class RoleGroupDto(
    val code: String = "",
    val name: String? = null,
    val description: String? = null,
    val isSystem: Boolean = false,
    val isActive: Boolean = true,
    val createdDate: String? = null,
)

@Serializable
data class CreateGroupBody(
    @SerialName("Code") val code: String,
    @SerialName("Name") val name: String,
    @SerialName("Description") val description: String,
    @SerialName("IsActive") val isActive: Boolean,
)

@Serializable
data class UpdateGroupBody(
    @SerialName("Name") val name: String,
    @SerialName("Description") val description: String,
    @SerialName("IsActive") val isActive: Boolean,
)

@Serializable
data class FunctionDto(
    val code: String = "",
    val name: String? = null,
    val parentCode: String? = null,
    val sortOrder: Int = 0,
    val isLeaf: Boolean = true,
    val supportsChangePassword: Boolean = false,
)

@Serializable
data class RoleMatrixDto(
    val success: Boolean? = null,
    val roleCode: String? = null,
    val isSystem: Boolean = false,
    val editable: Boolean = false,
    val functions: List<MatrixFunctionDto> = emptyList(),
)

@Serializable
data class MatrixFunctionDto(
    val functionCode: String = "",
    val functionName: String? = null,
    val parentCode: String? = null,
    val sortOrder: Int = 0,
    val isLeaf: Boolean = true,
    val supportsChangePassword: Boolean = false,
    val canView: Boolean = false,
    val canAdd: Boolean = false,
    val canEdit: Boolean = false,
    val canDelete: Boolean = false,
    val canChangePassword: Boolean = false,
)

@Serializable
data class MatrixCellBody(
    @SerialName("FunctionCode") val functionCode: String,
    @SerialName("CanView") val canView: Boolean,
    @SerialName("CanAdd") val canAdd: Boolean,
    @SerialName("CanEdit") val canEdit: Boolean,
    @SerialName("CanDelete") val canDelete: Boolean,
    @SerialName("CanChangePassword") val canChangePassword: Boolean,
)

@Serializable
data class SaveMatrixBody(@SerialName("Functions") val functions: List<MatrixCellBody>)
