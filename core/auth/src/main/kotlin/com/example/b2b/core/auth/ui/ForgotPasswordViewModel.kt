package com.example.b2b.core.auth.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.auth.data.AuthApi
import com.example.b2b.core.auth.data.PhoneRequest
import com.example.b2b.core.auth.data.ResetPasswordRequest
import com.example.b2b.core.model.Validation
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.requireSuccess
import com.example.b2b.core.network.safeApiCall

data class ForgotUiState(
    val step: Int = 1,
    val phone: String = "",
    val otp: String = "",
    val newPassword: String = "",
    val confirm: String = "",
    val phoneError: String? = null,
    val otpError: String? = null,
    val newPasswordError: String? = null,
    val confirmError: String? = null,
    val formError: String? = null,
    val networkError: Boolean = false,
    val submitting: Boolean = false,
    /** Đặt lại xong → màn đăng nhập hiện thông báo này. */
    val done: String? = null,
)

/** S2 — hai bước OTP (AC-3). BE chỉ nhận `Phone` (DECISIONS 2026-09-29 pha I). */
@HiltViewModel
class ForgotPasswordViewModel @Inject constructor(private val api: AuthApi) : ViewModel() {
    private val _ui = MutableStateFlow(ForgotUiState())
    val ui: StateFlow<ForgotUiState> = _ui.asStateFlow()

    fun onPhone(v: String) = _ui.update {
        it.copy(phone = v.filter { c -> c.isDigit() || c == '+' }.take(Validation.MAX_PHONE), phoneError = null, formError = null)
    }

    fun onOtp(v: String) = _ui.update { it.copy(otp = v.filter(Char::isDigit).take(6), otpError = null, formError = null) }

    fun onNewPassword(v: String) = _ui.update { it.copy(newPassword = v, newPasswordError = null, formError = null) }

    fun onConfirm(v: String) = _ui.update { it.copy(confirm = v, confirmError = null, formError = null) }

    fun backToStep1() = _ui.update { it.copy(step = 1, otp = "", otpError = null, formError = null) }

    fun dismissNetworkError() = _ui.update { it.copy(networkError = false) }

    fun reset() {
        _ui.value = ForgotUiState()
    }

    fun requestOtp() {
        val s = _ui.value
        if (s.submitting) return
        if (s.phone.isBlank()) {
            _ui.update { it.copy(phoneError = "Vui lòng nhập số điện thoại.") }
            return
        }
        run {
            val res = safeApiCall { api.requestOtp(PhoneRequest(s.phone.trim())) }
            requireSuccess(res.success, res.message)
            _ui.update { it.copy(step = 2) }
        }
    }

    fun resetPassword() {
        val s = _ui.value
        if (s.submitting) return
        val otpError = if (s.otp.isBlank()) "Vui lòng nhập mã OTP." else null
        val newError = when {
            s.newPassword.isEmpty() -> "Vui lòng nhập mật khẩu mới."
            Validation.passwordError(s.newPassword) != null -> Validation.passwordError(s.newPassword)
            else -> null
        }
        val confirmError = if (s.confirm != s.newPassword) "Hai mật khẩu không khớp." else null
        if (otpError != null || newError != null || confirmError != null) {
            _ui.update { it.copy(otpError = otpError, newPasswordError = newError, confirmError = confirmError) }
            return
        }
        run {
            val res = safeApiCall { api.resetPassword(ResetPasswordRequest(s.phone.trim(), s.otp.trim(), s.newPassword)) }
            requireSuccess(res.success, res.message)
            _ui.update { it.copy(done = "Đặt lại mật khẩu thành công. Hãy đăng nhập bằng mật khẩu mới.") }
        }
    }

    /** Lỗi hiện đúng chỗ: OTP sai → ô OTP; luật mật khẩu → ô mật khẩu mới; SĐT → ô SĐT. */
    private fun run(block: suspend () -> Unit) {
        _ui.update { it.copy(submitting = true, formError = null, networkError = false) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: ApiException.Network) {
                _ui.update { it.copy(networkError = true) }
            } catch (e: ApiException) {
                val msg = e.message.orEmpty()
                _ui.update {
                    when {
                        msg.startsWith("Mã OTP") -> it.copy(otpError = msg)
                        msg.startsWith("Mật khẩu") -> it.copy(newPasswordError = msg)
                        msg.startsWith("Số điện thoại") && it.step == 1 -> it.copy(phoneError = msg)
                        else -> it.copy(formError = msg)
                    }
                }
            } finally {
                _ui.update { it.copy(submitting = false) }
            }
        }
    }
}
