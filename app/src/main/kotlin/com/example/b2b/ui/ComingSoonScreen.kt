package com.example.b2b.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import timber.log.Timber
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.StatePanel
import com.example.b2b.core.model.MenuItem
import com.example.b2b.core.model.PermissionSet

/** Địa chỉ web đại lý — nơi mở các tính năng chưa có trên app (vòng 7, AC-3). */
internal const val WEB_BASE_URL = "https://b2b.example.com"

/**
 * Đường dẫn trang web ứng với một mục menu (nguồn `web/src/app/router/paths`, nhánh `dev`):
 * "Về chúng tôi" → `/about`; "Đổi chuyến" là hộp thoại trong chi tiết đơn `/orders/{id}` → mở danh sách `/orders`;
 * "Đăng ký tài khoản" là hộp thoại trên trang chủ `/`. Khoá lạ → trang chủ.
 */
internal fun webUrlFor(key: String?): String = WEB_BASE_URL + when (key) {
    "about" -> "/about"
    "change-flight" -> "/orders"
    else -> "/"
}

/** Mở [url] bằng trình duyệt; không có trình duyệt → [onMessage]. */
internal fun openOnWeb(context: android.content.Context, url: String, onMessage: (String) -> Unit) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        onMessage("Không tìm thấy trình duyệt trên máy.")
    }
}

/**
 * S7 — khuôn "chỉ có trên web" (C4). Mục có mã quyền mà `canView=false` → biến thể 403
 * (chặn cả khi tới đây không qua menu — ma trận `PERSONAS.md §2`).
 */
@Composable
fun ComingSoonScreen(
    item: MenuItem?,
    permissions: PermissionSet,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    checkPermission: Boolean = true,
) {
    val code = item?.functionCode
    val forbidden = item == null || (checkPermission && code != null && !permissions.can(code))
    if (forbidden) Timber.w("chặn mở mục không có quyền: %s (%s)", item?.key, code)
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar(item?.label ?: "Không có quyền", "‹", "Quay lại", onBack)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (forbidden) {
                    ForbiddenPanel(onBack = onBack, functionCode = code)
                } else {
                    StatePanel(
                        glyph = "→",
                        title = "Tính năng này hiện chỉ có trên web.",
                        message = "${item.label} dùng được trên b2b.example.com.",
                        actionLabel = "Mở trên web",
                        onAction = { openOnWeb(context, webUrlFor(item.key), onMessage) },
                        icon = Icons.Outlined.OpenInBrowser,
                    )
                }
            }
        }
    }
}
