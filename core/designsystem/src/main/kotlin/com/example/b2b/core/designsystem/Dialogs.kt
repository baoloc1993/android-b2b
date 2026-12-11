package com.example.b2b.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

/**
 * Hộp thoại giữa màn dùng **chung một nền mờ** với tấm trượt: `--color-text` 40 % (vòng 7 AC-4). Hộp thoại M3 mặc định dim
 * đen 60 % của cửa sổ — tắt dim, tự vẽ nền mờ phủ toàn cửa sổ (kể cả dưới thanh trạng thái).
 */
@Composable
fun AppDialog(onDismiss: () -> Unit, dismissible: Boolean = true, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        (LocalView.current.parent as? DialogWindowProvider)?.window?.let { w ->
            w.setDimAmount(0f)
            // Nền mờ phủ cả thanh điều hướng như tấm trượt: thanh trong suốt, không để Android tô đen (dogfood picky vòng 7).
            w.navigationBarColor = android.graphics.Color.TRANSPARENT
            w.statusBarColor = android.graphics.Color.TRANSPARENT
            if (android.os.Build.VERSION.SDK_INT >= 29) w.isNavigationBarContrastEnforced = false
        }
        val none = remember { MutableInteractionSource() }
        Box(
            Modifier
                .fillMaxSize()
                .background(AppColors.Scrim)
                .clickable(interactionSource = none, indication = null, enabled = dismissible, onClick = onDismiss)
                .safeDrawingPadding()
                .padding(AppSpace.Lg),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(AppShape.RadiusLg),
                color = AppColors.Surface,
                modifier = Modifier.widthIn(max = 360.dp).clickable(interactionSource = none, indication = null, onClick = {}),
            ) { content() }
        }
    }
}

/**
 * C12 hộp xác nhận giữa màn: Hủy bên trái (C2 có viền), hành động bên phải (C1). [destructive] = xoá / huỷ / khoá ->
 * nút nền `--color-danger` (C3), như `okButtonProps danger` của web.
 */
@Composable
fun AppConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    AppDialog(onDismiss) {
        Column(Modifier.padding(AppSpace.Lg), verticalArrangement = Arrangement.spacedBy(AppSpace.Md)) {
            Text(title, fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
            Text(message, fontSize = AppType.Base, color = AppColors.Text)
            // Màn hẹp / chữ lớn (< 380): hai nút xếp dọc, chữ không bẻ "Đăng / xuất" (vòng 12 AC-4, dogfood mobile #18).
            if (isNarrowLayout()) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                    PrimaryButton(confirmLabel, onConfirm, Modifier.fillMaxWidth(), danger = destructive)
                    OutlineButton(dismissLabel, onDismiss, Modifier.fillMaxWidth(), color = AppColors.Text)
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                    OutlineButton(dismissLabel, onDismiss, Modifier.weight(1f), color = AppColors.Text)
                    PrimaryButton(confirmLabel, onConfirm, Modifier.weight(1f), danger = destructive)
                }
            }
        }
    }
}
