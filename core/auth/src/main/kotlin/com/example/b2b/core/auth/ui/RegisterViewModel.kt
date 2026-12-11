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
import com.example.b2b.core.auth.AgencyRegistration
import com.example.b2b.core.auth.RegisterErrors
import com.example.b2b.core.auth.RegisterForm
import com.example.b2b.core.auth.RegisterResult
import com.example.b2b.core.auth.RegisterRules
import com.example.b2b.core.model.Validation
import com.example.b2b.core.network.ApiException

data class RegisterUiState(
    val form: RegisterForm = RegisterForm(),
    val errors: RegisterErrors = RegisterErrors(),
    /** Lỗi nghiệp vụ không gắn được vào một ô (email / SĐT / mật khẩu có ô riêng). */
    val formError: String? = null,
    val networkError: Boolean = false,
    val submitting: Boolean = false,
    /** Có kết quả → hiện màn "Đã gửi đăng ký" kèm mã đại lý. */
    val result: RegisterResult? = null,
)

/** S77 — đăng ký đại lý, một bước, chờ CS DemoTravel duyệt (CAP-AUTH-03). */
@HiltViewModel
class RegisterViewModel @Inject constructor(private val registration: AgencyRegistration) : ViewModel() {
    private val _ui = MutableStateFlow(RegisterUiState())
    val ui: StateFlow<RegisterUiState> = _ui.asStateFlow()

    private fun edit(clear: (RegisterErrors) -> RegisterErrors, change: (RegisterForm) -> RegisterForm) =
        _ui.update { it.copy(form = change(it.form), errors = clear(it.errors), formError = null) }

    fun onAgencyName(v: String) = edit({ it.copy(agencyName = null) }) { it.copy(agencyName = v.take(RegisterRules.MAX_NAME)) }

    fun onPhone(v: String) = edit({ it.copy(phone = null) }) {
        it.copy(phone = v.filter { c -> c.isDigit() || c == '+' }.take(Validation.MAX_PHONE))
    }

    fun onFullName(v: String) = edit({ it.copy(fullName = null) }) { it.copy(fullName = v.take(RegisterRules.MAX_NAME)) }

    fun onEmail(v: String) = edit({ it.copy(email = null) }) {
        it.copy(email = v.filterNot(Char::isWhitespace).take(RegisterRules.MAX_EMAIL))
    }

    fun onAddress(v: String) = edit({ it.copy(address = null) }) { it.copy(address = v.take(RegisterRules.MAX_ADDRESS)) }

    fun onPassword(v: String) = edit({ it.copy(password = null, confirm = null) }) { it.copy(password = v) }

    fun onConfirm(v: String) = edit({ it.copy(confirm = null) }) { it.copy(confirm = v) }

    fun dismissNetworkError() = _ui.update { it.copy(networkError = false) }

    /** Rời màn đăng ký thì xoá sạch (kể cả mật khẩu đã gõ) để lần sau bắt đầu trống. */
    fun reset() {
        _ui.value = RegisterUiState()
    }

    fun submit() {
        val s = _ui.value
        if (s.submitting) return // gửi hai lần: bỏ qua lệnh thứ hai (ARCHITECTURE §6)
        val errors = RegisterRules.validate(s.form)
        if (errors.any) {
            _ui.update { it.copy(errors = errors) }
            return
        }
        _ui.update { it.copy(submitting = true, formError = null, networkError = false) }
        viewModelScope.launch {
            try {
                val result = registration.register(s.form)
                // Xong: bỏ mật khẩu khỏi bộ nhớ, chỉ giữ kết quả.
                _ui.update { it.copy(result = result, form = RegisterForm(), submitting = false) }
            } catch (e: ApiException.Network) {
                _ui.update { it.copy(networkError = true, submitting = false) }
            } catch (e: ApiException) {
                val msg = e.message.orEmpty()
                _ui.update {
                    val err = it.errors
                    when {
                        msg.startsWith("Email") -> it.copy(errors = err.copy(email = msg), submitting = false)
                        msg.startsWith("Số điện thoại") -> it.copy(errors = err.copy(phone = msg), submitting = false)
                        msg.startsWith("Mật khẩu") -> it.copy(errors = err.copy(password = msg), submitting = false)
                        else -> it.copy(formError = msg, submitting = false)
                    }
                }
            }
        }
    }
}
