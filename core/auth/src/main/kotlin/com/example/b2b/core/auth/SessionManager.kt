package com.example.b2b.core.auth

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import com.example.b2b.core.auth.data.AuthApi
import com.example.b2b.core.auth.data.LastLoginStore
import com.example.b2b.core.auth.data.LoginRequest
import com.example.b2b.core.model.LastLogin
import com.example.b2b.core.model.Permission
import com.example.b2b.core.model.PermissionSet
import com.example.b2b.core.model.Role
import com.example.b2b.core.model.SessionUser
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.SessionCookies
import com.example.b2b.core.network.SessionEvents
import com.example.b2b.core.network.requireSuccess
import com.example.b2b.core.network.safeApiCall

sealed interface SessionState {
    /** Đang đọc cookie jar lúc mở app. */
    data object Checking : SessionState

    /** Chưa đăng nhập / đã đăng xuất / phiên hết (`expired = true` → 401). */
    data class SignedOut(val lastLogin: LastLogin?, val expired: Boolean = false) : SessionState

    /** Có cookie, đang tải `me/permissions`. */
    data object Loading : SessionState

    /** `me/permissions` lỗi → không dựng menu mù, khuôn lỗi + Thử lại (`ARCHITECTURE.md §7` bước 3). */
    data class LoadFailed(val error: ApiException) : SessionState

    data class Ready(val user: SessionUser, val permissions: PermissionSet) : SessionState
}

/**
 * Phiên đăng nhập của app — nguồn sự thật cho "đã đăng nhập chưa" và `PermissionSet`.
 * Luồng: `ARCHITECTURE.md §7` bước 1–3, 7.
 */
class SessionManager(
    private val api: AuthApi,
    private val cookies: SessionCookies,
    private val lastLoginStore: LastLoginStore,
    events: SessionEvents,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<SessionState>(SessionState.Checking)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val mutex = Mutex()

    init {
        scope.launch { events.unauthorized.collect { onUnauthorized() } }
    }

    /** Mở app: có cookie sống → tải quyền; không → S1 điền sẵn `LastLogin`. */
    fun start() {
        scope.launch {
            if (cookies.hasSession()) bootstrap() else _state.value = SessionState.SignedOut(lastLoginStore.get())
        }
    }

    /** Ném [ApiException] để màn đăng nhập hiện tại chỗ; thành công → state Ready / LoadFailed. */
    suspend fun login(userName: String, password: String, agencyCode: String) {
        val user = userName.trim()
        val agency = agencyCode.trim()
        val res = safeApiCall { api.login(LoginRequest(user, password, agency)) }
        requireSuccess(res.success, res.message)
        lastLoginStore.save(LastLogin(res.userName?.takeIf { it.isNotBlank() } ?: user, agency))
        bootstrap()
    }

    fun retry() {
        scope.launch { bootstrap() }
    }

    fun logout() {
        scope.launch {
            // Gọi BE để huỷ phiên phía server; lỗi mạng vẫn xoá phiên cục bộ.
            runCatching { safeApiCall { api.logout() } }
            clearLocal(expired = false)
        }
    }

    /** Hồ sơ vừa lưu → cập nhật tên hiển thị trên trang chủ / drawer. */
    fun updateFullName(fullName: String) {
        _state.update { s -> if (s is SessionState.Ready) s.copy(user = s.user.copy(fullName = fullName)) else s }
    }

    private suspend fun bootstrap() = mutex.withLock {
        _state.value = SessionState.Loading
        val last = lastLoginStore.get()
        try {
            coroutineScope {
                val perms = async { safeApiCall { api.mePermissions() } }
                // Phụ: lỗi / 403 không chặn vào app (DECISIONS 2026-09-29 pha I).
                val account = async { optional { api.account() } }
                val agent = async { optional { api.agentInfo() } }
                val p = perms.await()
                val acc = account.await()?.takeIf { it.success == true }
                val ag = agent.await()?.takeIf { it.success == true }
                val user = SessionUser(
                    userName = acc?.userName ?: last?.userName.orEmpty(),
                    fullName = acc?.fullName,
                    agencyCode = ag?.agentCode?.takeIf { it.isNotBlank() } ?: last?.agencyCode.orEmpty(),
                    agencyName = ag?.businessName,
                    role = Role(p.role?.code, p.role?.name),
                )
                val set = PermissionSet(
                    p.permissions.map {
                        Permission(
                            it.functionCode,
                            it.isLeaf,
                            it.canView,
                            it.canAdd,
                            it.canEdit,
                            it.canDelete,
                            it.canChangePassword
                        )
                    },
                )
                Timber.d(
                    "me/permissions: role=%s, lá canView=%s",
                    p.role?.code,
                    p.permissions.filter { it.isLeaf && it.canView }.map { it.functionCode }
                )
                Timber.d("me/permissions: lá không canView=%s", p.permissions.filter { it.isLeaf && !it.canView }.map { it.functionCode })
                _state.value = SessionState.Ready(user, set)
            }
        } catch (e: ApiException.Unauthorized) {
            clearLocal(expired = true)
        } catch (e: ApiException) {
            Timber.w("me/permissions lỗi: %s", e.javaClass.simpleName)
            _state.value = SessionState.LoadFailed(e)
        }
    }

    private suspend fun <T> optional(block: suspend () -> T): T? = try {
        safeApiCall { block() }
    } catch (e: ApiException.Unauthorized) {
        throw e
    } catch (e: ApiException) {
        Timber.i("dữ liệu phụ lỗi (không chặn): %s", e.javaClass.simpleName)
        null
    }

    private suspend fun onUnauthorized() {
        val s = _state.value
        if (s is SessionState.Ready || s is SessionState.Loading || s is SessionState.LoadFailed) clearLocal(expired = true)
    }

    private suspend fun clearLocal(expired: Boolean) {
        cookies.clear()
        _state.value = SessionState.SignedOut(lastLoginStore.get(), expired)
    }
}
