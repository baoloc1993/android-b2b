package com.example.b2b.feature.home.profile

import androidx.lifecycle.SavedStateHandle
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
import com.example.b2b.core.model.UserProfile
import com.example.b2b.core.model.Validation
import com.example.b2b.core.network.ApiException
import com.example.b2b.feature.home.data.AccountRepository

data class ProfileUiState(
    val loading: Boolean = true,
    val profile: UserProfile? = null,
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val fullNameError: String? = null,
    val emailError: String? = null,
    val phoneError: String? = null,
    val formError: String? = null,
    val loadError: ApiException? = null,
    val saving: Boolean = false,
    val saved: Boolean = false,
) {
    val dirty: Boolean get() = profile != null && (fullName != profile.fullName || email != profile.email || phone != profile.phone)
}

/** S5 — `GET auth/account` → sửa → `PUT` → tải lại (luôn hiện dữ liệu mới nhất, ARCHITECTURE §6). */
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val repo: AccountRepository,
    private val session: SessionManager,
    // Nháp chưa lưu sống qua lúc hệ thống tắt app nền (dogfood rushed 2026-09-30).
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(ProfileUiState())
    val ui: StateFlow<ProfileUiState> = _ui.asStateFlow()

    init {
        load()
    }

    fun load() {
        _ui.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            try {
                val p = repo.load()
                _ui.update {
                    it.copy(
                        loading = false,
                        profile = p,
                        fullName = saved.get<String>(KEY_NAME) ?: p.fullName,
                        email = saved.get<String>(KEY_EMAIL) ?: p.email,
                        phone = saved.get<String>(KEY_PHONE) ?: p.phone,
                    )
                }
            } catch (e: ApiException) {
                _ui.update { it.copy(loading = false, loadError = e) }
            }
        }
    }

    fun onFullName(input: String) {
        val v = input.take(Validation.MAX_NAME)
        saved[KEY_NAME] = v
        _ui.update { it.copy(fullName = v, fullNameError = null, formError = null, saved = false) }
    }

    fun onEmail(input: String) {
        val v = input.take(Validation.MAX_EMAIL)
        saved[KEY_EMAIL] = v
        _ui.update { it.copy(email = v, emailError = null, formError = null, saved = false) }
    }

    fun onPhone(input: String) {
        val v = input.filter { it.isDigit() || it == '+' }.take(Validation.MAX_PHONE)
        saved[KEY_PHONE] = v
        _ui.update { it.copy(phone = v, phoneError = null, formError = null, saved = false) }
    }

    fun consumeSaved() = _ui.update { it.copy(saved = false) }

    fun save() {
        val s = _ui.value
        if (s.saving) return
        // BE bỏ qua trường rỗng (`NullIfEmpty`) → xoá trống sẽ "lưu xong" mà giá trị cũ vẫn còn; chặn tại chỗ.
        val nameError = if (s.fullName.isBlank()) "Vui lòng nhập họ và tên." else null
        val emailError = when {
            s.email.isBlank() -> "Vui lòng nhập email."
            !Validation.isValidEmail(s.email) -> "Email không hợp lệ."
            else -> null
        }
        val phoneError = when {
            s.phone.isBlank() -> "Vui lòng nhập số điện thoại."
            !Validation.isValidPhone(s.phone) -> "Số điện thoại không hợp lệ."
            else -> null
        }
        if (nameError != null || emailError != null || phoneError != null) {
            _ui.update { it.copy(fullNameError = nameError, emailError = emailError, phoneError = phoneError) }
            return
        }
        _ui.update { it.copy(saving = true, formError = null) }
        viewModelScope.launch {
            try {
                repo.update(s.fullName, s.email, s.phone)
                val p = repo.load()
                session.updateFullName(p.fullName)
                listOf(KEY_NAME, KEY_EMAIL, KEY_PHONE).forEach { saved.remove<String>(it) }
                _ui.update { it.copy(saving = false, saved = true, profile = p, fullName = p.fullName, email = p.email, phone = p.phone) }
            } catch (e: ApiException) {
                val msg = e.message.orEmpty()
                _ui.update {
                    when {
                        e is ApiException.Network -> it.copy(saving = false, formError = msg)
                        msg.startsWith("Email") -> it.copy(saving = false, emailError = msg)
                        msg.startsWith("Số điện thoại") -> it.copy(saving = false, phoneError = msg)
                        else -> it.copy(saving = false, formError = msg)
                    }
                }
            }
        }
    }

    private companion object {
        const val KEY_NAME = "draft_full_name"
        const val KEY_EMAIL = "draft_email"
        const val KEY_PHONE = "draft_phone"
    }
}

private const val UNKNOWN_PASSWORD_MESSAGE =
    "Chưa rõ mật khẩu đã được đổi hay chưa. Hãy thử đăng nhập bằng mật khẩu mới trước khi đổi lại."

data class ChangePasswordUiState(
    val current: String = "",
    val new: String = "",
    val confirm: String = "",
    val currentError: String? = null,
    val newError: String? = null,
    val confirmError: String? = null,
    val formError: String? = null,
    val submitting: Boolean = false,
    val done: Boolean = false,
)

/** S6 — `INVALID_CURRENT_PASSWORD` → lỗi đúng ô đầu (AC-6). */
@HiltViewModel
class ChangePasswordViewModel @Inject constructor(private val repo: AccountRepository) : ViewModel() {
    private val _ui = MutableStateFlow(ChangePasswordUiState())
    val ui: StateFlow<ChangePasswordUiState> = _ui.asStateFlow()

    fun onCurrent(v: String) = _ui.update { it.copy(current = v, currentError = null, formError = null) }

    fun onNew(v: String) = _ui.update { it.copy(new = v, newError = null, formError = null) }

    fun onConfirm(v: String) = _ui.update { it.copy(confirm = v, confirmError = null, formError = null) }

    fun submit() {
        val s = _ui.value
        if (s.submitting) return
        val currentError = if (s.current.isEmpty()) "Vui lòng nhập mật khẩu hiện tại." else null
        val newError = when {
            s.new.isEmpty() -> "Vui lòng nhập mật khẩu mới."
            Validation.passwordError(s.new) != null -> Validation.passwordError(s.new)
            s.new == s.current -> "Mật khẩu mới phải khác mật khẩu hiện tại."
            else -> null
        }
        val confirmError = if (s.confirm != s.new) "Hai mật khẩu không khớp." else null
        if (currentError != null || newError != null || confirmError != null) {
            _ui.update { it.copy(currentError = currentError, newError = newError, confirmError = confirmError) }
            return
        }
        _ui.update { it.copy(submitting = true, formError = null) }
        viewModelScope.launch {
            try {
                repo.changePassword(s.current, s.new)
                _ui.update { ChangePasswordUiState(done = true) }
            } catch (e: ApiException.Business) {
                val msg = e.message.orEmpty()
                _ui.update {
                    when {
                        e.code == "INVALID_CURRENT_PASSWORD" -> it.copy(submitting = false, currentError = msg)
                        msg.startsWith("Mật khẩu") -> it.copy(submitting = false, newError = msg)
                        else -> it.copy(submitting = false, formError = msg)
                    }
                }
            } catch (e: ApiException) {
                // Mất mạng SAU khi đã gửi: chưa rõ mật khẩu đã đổi hay chưa — không mời gửi lại mù (AC-6 vòng 7).
                val msg = if (e is ApiException.Network && e.sent) UNKNOWN_PASSWORD_MESSAGE else e.message
                _ui.update { it.copy(submitting = false, formError = msg) }
            }
        }
    }
}
