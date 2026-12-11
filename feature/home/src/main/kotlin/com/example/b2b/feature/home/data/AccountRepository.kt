package com.example.b2b.feature.home.data

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import com.example.b2b.core.model.UserProfile
import com.example.b2b.core.network.requireSuccess
import com.example.b2b.core.network.safeApiCall

/** `account` contract (`ARCHITECTURE.md §5`) — camelCase, `{success, code?, message}`. */
interface AccountApi {
    @GET("auth/account")
    suspend fun get(): AccountDto

    @PUT("auth/account")
    suspend fun update(@Body body: UpdateProfileRequest): StatusDto

    @POST("auth/account/change-password")
    suspend fun changePassword(@Body body: ChangePasswordRequest): StatusDto
}

@Serializable
data class AccountRoleDto(val code: String? = null, val name: String? = null)

@Serializable
data class AccountDto(
    val success: Boolean? = null,
    val message: String? = null,
    val userName: String? = null,
    val fullName: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val role: AccountRoleDto? = null,
)

@Serializable
data class StatusDto(val success: Boolean? = null, val message: String? = null, val code: String? = null)

/** BE bỏ qua trường rỗng (`NullIfEmpty`) — chỉ gửi trường có giá trị, như web. */
@Serializable
data class UpdateProfileRequest(
    @SerialName("FullName") val fullName: String? = null,
    @SerialName("Email") val email: String? = null,
    @SerialName("Phone") val phone: String? = null,
)

@Serializable
data class ChangePasswordRequest(
    @SerialName("CurrentPassword") val currentPassword: String,
    @SerialName("NewPassword") val newPassword: String,
)

class AccountRepository @Inject constructor(private val api: AccountApi) {
    suspend fun load(): UserProfile {
        val dto = safeApiCall { api.get() }
        requireSuccess(dto.success, dto.message)
        return UserProfile(
            userName = dto.userName.orEmpty(),
            fullName = dto.fullName.orEmpty(),
            email = dto.email.orEmpty(),
            phone = dto.phone.orEmpty(),
            roleName = dto.role?.name,
        )
    }

    suspend fun update(fullName: String, email: String, phone: String) {
        val res = safeApiCall {
            api.update(UpdateProfileRequest(fullName.trim().ifEmpty { null }, email.trim().ifEmpty { null }, phone.trim().ifEmpty { null }))
        }
        requireSuccess(res.success, res.message)
    }

    suspend fun changePassword(current: String, new: String) {
        val res = safeApiCall { api.changePassword(ChangePasswordRequest(current, new)) }
        requireSuccess(res.success, res.message, res.code)
    }
}

@Module
@InstallIn(SingletonComponent::class)
object HomeModule {
    @Provides
    @Singleton
    fun accountApi(retrofit: Retrofit): AccountApi = retrofit.create(AccountApi::class.java)
}
