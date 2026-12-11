package com.example.b2b.core.auth

import javax.inject.Inject
import com.example.b2b.core.auth.data.AuthApi
import com.example.b2b.core.auth.data.CreateAccountRequest
import com.example.b2b.core.auth.data.LastLoginStore
import com.example.b2b.core.model.LastLogin
import com.example.b2b.core.model.Validation
import com.example.b2b.core.network.requireSuccess
import com.example.b2b.core.network.safeApiCall

/** Các ô của form đăng ký đại lý (S77). */
data class RegisterForm(
    val agencyName: String = "",
    val phone: String = "",
    val fullName: String = "",
    val email: String = "",
    val address: String = "",
    val password: String = "",
    val confirm: String = "",
)

/** Lỗi theo ô; mọi trường null = hợp lệ. */
data class RegisterErrors(
    val agencyName: String? = null,
    val phone: String? = null,
    val fullName: String? = null,
    val email: String? = null,
    val address: String? = null,
    val password: String? = null,
    val confirm: String? = null,
) {
    val any: Boolean
        get() = listOf(agencyName, phone, fullName, email, address, password, confirm).any { it != null }
}

/** Kết quả đăng ký: đại lý chờ CS DemoTravel duyệt, mã đại lý chỉ hiện ở lần này. */
data class RegisterResult(val userName: String, val agencyCode: String)

/** Luật kiểm của backend khi đăng ký — kiểm trước để khỏi gọi mạng với ô sai. */
object RegisterRules {
    const val MAX_NAME = 100
    const val MAX_EMAIL = 50 // email là tên đăng nhập (`Agent_User.UserName`)
    const val MAX_ADDRESS = 200

    fun validate(f: RegisterForm): RegisterErrors = RegisterErrors(
        agencyName = when {
            f.agencyName.isBlank() -> "Vui lòng nhập tên đại lý."
            f.agencyName.trim().length > MAX_NAME -> "Tên đại lý tối đa $MAX_NAME ký tự."
            else -> null
        },
        phone = when {
            f.phone.isBlank() -> "Vui lòng nhập số điện thoại."
            !Validation.isValidPhone(f.phone) -> "Số điện thoại không hợp lệ."
            else -> null
        },
        fullName = when {
            f.fullName.isBlank() -> "Vui lòng nhập họ tên."
            f.fullName.trim().length > MAX_NAME -> "Họ tên tối đa $MAX_NAME ký tự."
            else -> null
        },
        email = when {
            f.email.isBlank() -> "Vui lòng nhập email."
            f.email.trim().length > MAX_EMAIL -> "Email tối đa $MAX_EMAIL ký tự."
            !Validation.isValidEmail(f.email) -> "Email không hợp lệ."
            else -> null
        },
        address = if (f.address.trim().length > MAX_ADDRESS) "Địa chỉ tối đa $MAX_ADDRESS ký tự." else null,
        password = if (f.password.isEmpty()) "Vui lòng nhập mật khẩu." else Validation.passwordError(f.password),
        confirm = if (f.confirm != f.password) "Mật khẩu nhập lại không khớp." else null,
    )
}

/** Gọi `POST auth/create-account`; ném `ApiException` để màn hiện đúng chỗ. */
class AgencyRegistration @Inject constructor(
    private val api: AuthApi,
    private val lastLogin: LastLoginStore,
) {
    suspend fun register(f: RegisterForm): RegisterResult {
        val email = f.email.trim()
        val res = safeApiCall {
            api.createAccount(
                CreateAccountRequest(
                    agencyName = f.agencyName.trim(),
                    fullName = f.fullName.trim(),
                    phone = f.phone.trim(),
                    email = email,
                    // Mật khẩu gửi đúng như đã gõ: BE băm nguyên văn, đăng nhập cũng không cắt khoảng trắng.
                    password = f.password,
                    address = f.address.trim().ifEmpty { null },
                ),
            )
        }
        requireSuccess(res.success, res.message)
        val result = RegisterResult(
            userName = res.userName?.takeIf { it.isNotBlank() } ?: email,
            agencyCode = res.agencyCode.orEmpty(),
        )
        // Mã đại lý chỉ hiện một lần: cất để ô "Mã đại lý" ở màn đăng nhập điền sẵn kể cả khi app bị đóng giữa chừng.
        if (result.agencyCode.isNotBlank()) lastLogin.save(LastLogin(result.userName, result.agencyCode))
        return result
    }
}
