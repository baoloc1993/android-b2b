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
import com.example.b2b.core.auth.SessionManager
import com.example.b2b.core.auth.SessionState
import com.example.b2b.core.network.ApiException

data class LoginUiState(
    val agencyCode: String = "",
    val userName: String = "",
    val password: String = "",
    val agencyError: String? = null,
    val userError: String? = null,
    val passwordError: String? = null,
    /** Lỗi nghiệp vụ từ BE — dưới form, giữ nguyên ô đã nhập. */
    val formError: String? = null,
    /** Mất mạng → khuôn lỗi toàn màn + Thử lại, dữ liệu nhập vẫn giữ. */
    val networkError: Boolean = false,
    val submitting: Boolean = false,
    val sessionExpired: Boolean = false,
    val notice: String? = null,
)

@HiltViewModel
class LoginViewModel @Inject constructor(private val session: SessionManager) : ViewModel() {
    private val _ui = MutableStateFlow(LoginUiState())
    val ui: StateFlow<LoginUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            session.state.collect { s ->
                if (s is SessionState.SignedOut) {
                    // AC-2: điền sẵn tên + mã đại lý, KHÔNG điền mật khẩu.
                    _ui.update {
                        it.copy(
                            agencyCode = it.agencyCode.ifBlank { s.lastLogin?.agencyCode.orEmpty() },
                            userName = it.userName.ifBlank { s.lastLogin?.userName.orEmpty() },
                            password = "",
                            sessionExpired = s.expired,
                            submitting = false,
                        )
                    }
                }
            }
        }
    }

    fun onAgency(v: String) = _ui.update { it.copy(agencyCode = v, agencyError = null, formError = null) }

    fun onUser(v: String) = _ui.update { it.copy(userName = v, userError = null, formError = null) }

    fun onPassword(v: String) = _ui.update { it.copy(password = v, passwordError = null, formError = null) }

    /** Đăng ký xong → điền sẵn mã đại lý + email (tên đăng nhập), KHÔNG điền mật khẩu. */
    fun prefill(agencyCode: String, userName: String, notice: String) = _ui.update {
        it.copy(
            agencyCode = agencyCode,
            userName = userName,
            password = "",
            agencyError = null,
            userError = null,
            passwordError = null,
            formError = null,
            notice = notice,
            sessionExpired = false,
        )
    }

    fun showNotice(text: String) = _ui.update { it.copy(notice = text, sessionExpired = false) }

    fun dismissNetworkError() = _ui.update { it.copy(networkError = false) }

    fun submit() {
        val s = _ui.value
        if (s.submitting) return // gửi hai lần: bỏ qua lệnh thứ hai (ARCHITECTURE §6)
        val agencyError = if (s.agencyCode.isBlank()) "Vui lòng nhập mã đại lý." else null
        val userError = if (s.userName.isBlank()) "Vui lòng nhập tên đăng nhập." else null
        val passwordError = if (s.password.isEmpty()) "Vui lòng nhập mật khẩu." else null
        if (agencyError != null || userError != null || passwordError != null) {
            _ui.update { it.copy(agencyError = agencyError, userError = userError, passwordError = passwordError) }
            return
        }
        _ui.update { it.copy(submitting = true, formError = null, networkError = false, notice = null, sessionExpired = false) }
        viewModelScope.launch {
            try {
                session.login(s.userName, s.password, s.agencyCode)
                _ui.update { it.copy(password = "", submitting = false) }
            } catch (e: ApiException.Network) {
                _ui.update { it.copy(networkError = true, submitting = false) }
            } catch (e: ApiException) {
                _ui.update { it.copy(formError = e.message, submitting = false) }
            }
        }
    }
}
