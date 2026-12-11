package com.example.b2b.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsEndWidth
import androidx.compose.foundation.layout.windowInsetsStartWidth
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.b2b.core.auth.SessionManager
import com.example.b2b.core.auth.SessionState
import com.example.b2b.core.auth.ui.AuthFlow
import com.example.b2b.core.designsystem.CutoutFillState
import com.example.b2b.core.designsystem.LocalCutoutFill
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.ServerErrorPanel
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.StatePanel
import com.example.b2b.core.network.ApiException
import com.example.b2b.feature.home.HomeSkeleton

/**
 * Gốc app theo [SessionState]. Phiên hết (401) giữa chừng → màn đăng nhập PHỦ lên NavHost
 * thay vì thay thế nó: back stack + ViewModel (dữ liệu form) còn nguyên, đăng nhập lại đúng
 * người → quay về màn cũ (`ARCHITECTURE.md §6` "Cookie hết hạn giữa form").
 */
@Composable
fun AppRoot(session: SessionManager, onSignedOut: () -> Unit = {}) {
    val state by session.state.collectAsStateWithLifecycle()
    // Không phải state: chỉ đổi cùng lúc với `state`, vốn đã gây recompose.
    val lastReady = remember { LastReady() }

    val s = state
    // Đăng xuất chủ động → xoá nháp hành khách lưu đĩa (vòng 8 AC-2); hết phiên (401) thì giữ để đăng nhập lại còn nháp.
    androidx.compose.runtime.LaunchedEffect(s) { if (s is SessionState.SignedOut && !s.expired) onSignedOut() }
    when (s) {
        // Người KHÁC đăng nhập sau khi phiên cũ hết hạn (401 giữ nháp để đăng nhập lại còn nháp) → xoá nháp hành khách của người
        // trước, không để lộ cho người sau (vòng 13, reviewer TB-2).
        is SessionState.Ready -> {
            val prev = lastReady.value?.user
            if (prev != null && (prev.userName != s.user.userName || prev.agencyCode != s.user.agencyCode)) onSignedOut()
            lastReady.value = s
        }
        is SessionState.SignedOut -> if (!s.expired) lastReady.value = null
        else -> Unit
    }

    // Surface đặt LocalContentColor = --color-text cho mọi Text không tự khai màu.
    Surface(color = AppColors.Bg, contentColor = AppColors.Text, modifier = Modifier.fillMaxSize()) {
        val cutoutFill = remember { CutoutFillState() }
        androidx.compose.runtime.CompositionLocalProvider(LocalCutoutFill provides cutoutFill) {
            Box(Modifier.fillMaxSize()) {
                // Dải thanh trạng thái tô màu primary liền với thanh tiêu đề (web: header #4558B6).
                Box(
                    Modifier.align(androidx.compose.ui.Alignment.TopCenter).fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .background(AppColors.Primary),
                )
                // Xoay ngang có vùng cắt (camera) ở cạnh: dải primary (+ gradient của màn đầu trang) phủ tới mép, không còn dải xám (vòng 11 AC-8, vòng 12 AC-5).
                CutoutStrip(cutoutFill, start = true)
                CutoutStrip(cutoutFill, start = false)
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    val ready = lastReady.value
                    if (ready != null) {
                        // Người khác đăng nhập → dựng lại NavHost từ đầu, không lộ màn của người trước.
                        key(ready.user.userName, ready.user.agencyCode) {
                            MainScaffold(ready = ready, onLogout = session::logout)
                        }
                    }
                    when (s) {
                        // Mở app nguội: skeleton trang chủ có chữ "Đang tải…" thay vì màn trắng (AC-5 vòng 7).
                        SessionState.Checking -> HomeSkeleton()
                        is SessionState.SignedOut -> AuthOverlay(covering = ready != null)
                        SessionState.Loading -> if (ready == null) HomeSkeleton() else AuthOverlay(covering = true)
                        is SessionState.LoadFailed -> Box(Modifier.fillMaxSize().background(AppColors.Bg)) {
                            TouchBlocker()
                            PermissionsLoadError(s.error, onRetry = session::retry, onLogout = session::logout)
                        }
                        is SessionState.Ready -> Unit
                    }
                }
            }
        }
    }
}

/** Dải ở một mép vùng cắt (camera): primary đặc cho thanh trạng thái + thanh tiêu đề, rồi gradient của màn đầu trang nếu có (`CutoutGradient`). */
@Composable
private fun BoxScope.CutoutStrip(fill: CutoutFillState, start: Boolean) {
    val inset = if (start) WindowInsets.displayCutout else WindowInsets.displayCutout
    val top = with(androidx.compose.ui.platform.LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
    val width = if (start) {
        Modifier.align(androidx.compose.ui.Alignment.TopStart).windowInsetsStartWidth(inset)
    } else {
        Modifier.align(androidx.compose.ui.Alignment.TopEnd).windowInsetsEndWidth(inset)
    }
    androidx.compose.foundation.layout.Column(width) {
        Box(Modifier.fillMaxWidth().height(top + fill.solid).background(AppColors.Primary))
        if (fill.gradient > 0.dp) {
            val fade = androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to AppColors.Primary,
                0.12f to AppColors.Primary,
                0.9f to AppColors.Bg,
                1f to AppColors.Bg,
            )
            Box(Modifier.fillMaxWidth().height(fill.gradient).background(fade))
        }
    }
}

@Composable
private fun AuthOverlay(covering: Boolean) {
    val activity = LocalActivity.current
    // Đang phủ lên NavHost: nút back không được lọt xuống màn bên dưới.
    BackHandler(enabled = covering) { activity?.moveTaskToBack(true) }
    // Lớp chặn là phần tử ANH EM nằm sau nội dung, không phải tổ tiên: tổ tiên nuốt sự kiện làm Final-pass của ô / nút con
    // thấy "đã bị dùng" ngay khi ngón tay nhích vài px → không chạm được gì trên máy thật (emulator `tap` không có nhích).
    Box(Modifier.fillMaxSize().background(AppColors.Bg)) {
        TouchBlocker()
        AuthFlow(Modifier)
    }
}

/** `me/permissions` lỗi → không dựng menu mù (ARCHITECTURE §7 bước 3). */
@Composable
private fun PermissionsLoadError(error: ApiException, onRetry: () -> Unit, onLogout: () -> Unit) {
    when (error) {
        is ApiException.Network -> NetworkErrorPanel(onRetry = onRetry, title = "Không tải được quyền của bạn")
        is ApiException.Forbidden -> StatePanel(
            glyph = "✕",
            title = "Tài khoản không tồn tại hoặc đã bị khoá",
            message = "Liên hệ quản trị đại lý của bạn, hoặc đăng nhập bằng tài khoản khác.",
            actionLabel = "Đăng xuất",
            onAction = onLogout,
            bad = true,
            outlineAction = true,
        )
        // 5xx / lỗi nghiệp vụ: không nói "kiểm tra mạng" (AC-6 vòng 7).
        is ApiException.Server -> ServerErrorPanel(onRetry = onRetry, title = "Không tải được quyền của bạn")
        else -> StatePanel(
            glyph = "!",
            title = "Không tải được quyền của bạn",
            message = error.message.orEmpty(),
            actionLabel = "Thử lại",
            onAction = onRetry,
            bad = true,
        )
    }
}

/** Nuốt mọi chạm để màn bên dưới không bấm được. Đặt làm anh em phía SAU nội dung (xem [AuthOverlay]), không dùng như modifier tổ tiên. */
@Composable
private fun TouchBlocker() {
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
        },
    )
}

private class LastReady {
    var value: SessionState.Ready? = null
}
