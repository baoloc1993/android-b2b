package com.example.b2b.feature.home.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.ServerErrorPanel
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.StatePanel
import com.example.b2b.core.network.ApiException

/**
 * Khung form S5 / S6 (AC-1 vòng 7): thân cuộn được (ô focus tự `bringIntoView`) + thanh nút **ghim ở đáy**, nổi trên bàn
 * phím (gốc app đã co màn theo bàn phím). Màn thấp (< 480dp, xoay ngang) thì nút nằm cuối vùng cuộn — thanh đáy ghim sẽ
 * ăn hết chỗ của form. [hPad] / [gap]: lề ngang và khoảng cách giữa các thẻ theo web.
 */
@Composable
private fun FormScaffold(
    footer: (@Composable () -> Unit)?,
    hPad: Dp = 12.dp,
    gap: Dp = 4.dp,
    footerBar: @Composable (@Composable () -> Unit) -> Unit = { f -> Box(Modifier.fillMaxWidth()) { f() } },
    content: @Composable ColumnScope.() -> Unit,
) {
    val compact = LocalConfiguration.current.screenHeightDp < COMPACT_HEIGHT_DP
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = hPad, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                content()
                if (compact) footer?.invoke()
            }
        }
        if (!compact && footer != null) {
            Surface(color = AppColors.Surface, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Divider))
                    Box(
                        Modifier.fillMaxWidth().padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(Modifier.widthIn(max = 560.dp).fillMaxWidth()) { footerBar(footer) }
                    }
                }
            }
        }
    }
}

private const val COMPACT_HEIGHT_DP = 480

/** S5 Hồ sơ cá nhân (AC-6) — dựng theo `/account?tab=profile` của web: ba thẻ THÔNG TIN TÀI KHOẢN / BẢO MẬT / CÁ NHÂN. */
@Composable
fun ProfileScreen(
    vm: ProfileViewModel,
    agencyLabel: String,
    onBack: () -> Unit,
    onChangePassword: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val s by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(s.saved) {
        if (s.saved) {
            onMessage("Đã lưu thông tin cá nhân.")
            vm.consumeSaved()
        }
    }
    Column(Modifier.fillMaxSize().background(PageBg)) {
        AppTopBar("Hồ sơ cá nhân", "‹", "Quay lại", onBack)
        val err = s.loadError
        when {
            err is ApiException.Network -> NetworkErrorPanel(onRetry = vm::load)
            err is ApiException.Forbidden -> ForbiddenPanel(onBack = onBack, functionCode = err.functionCode)
            err is ApiException.Server -> ServerErrorPanel(onRetry = vm::load, title = "Không tải được hồ sơ")
            err != null -> StatePanel("!", "Không tải được hồ sơ", err.message.orEmpty(), "Thử lại", vm::load, bad = true)
            else -> FormScaffold(
                footer = if (s.profile != null && !s.loading) {
                    { PrimaryButton("Lưu thay đổi", vm::save, loading = s.saving, loadingText = "Đang lưu…", enabled = s.dirty) }
                } else {
                    null
                },
            ) {
                val p = s.profile
                if (s.loading || p == null) {
                    // Giữ đúng chiều cao ba thẻ thật (§5).
                    SkeletonBox(Modifier.fillMaxWidth().height(206.dp))
                    SkeletonBox(Modifier.fillMaxWidth().height(272.dp))
                    SkeletonBox(Modifier.fillMaxWidth().height(116.dp))
                } else {
                    ProfileSection("Thông tin tài khoản") {
                        InfoCell("Nhóm tài khoản", p.roleName.orEmpty())
                        InfoCell("Tên đăng nhập", p.userName)
                        InfoCell("Đại lý", agencyLabel)
                    }
                    ProfileSection("Bảo mật tài khoản") {
                        EditCell(
                            "Email đã liên kết",
                            s.email,
                            vm::onEmail,
                            error = s.emailError,
                            keyboardType = KeyboardType.Email,
                            enabled = !s.saving,
                        )
                        EditCell(
                            "Số điện thoại liên kết",
                            s.phone,
                            vm::onPhone,
                            error = s.phoneError,
                            keyboardType = KeyboardType.Phone,
                            enabled = !s.saving,
                        )
                        ActionCell("Mật khẩu", "*******", onChangePassword, enabled = !s.saving, describe = "Đổi mật khẩu")
                    }
                    ProfileSection("Thông tin cá nhân") {
                        EditCell(
                            "Họ và tên",
                            s.fullName,
                            vm::onFullName,
                            error = s.fullNameError,
                            imeAction = ImeAction.Done,
                            // Ô cuối "Xong" = lưu (AC-1 vòng 7).
                            onImeAction = { if (s.dirty) vm.save() },
                            enabled = !s.saving,
                        )
                        s.formError?.let { InlineError(it) }
                    }
                }
            }
        }
    }
}

/** S6 Đổi mật khẩu (AC-6) — dựng theo hộp "Cập nhật mật khẩu" của web: thẻ trắng bo 12, ô antd cao 36, nút Hủy / Lưu. */
@Composable
fun ChangePasswordScreen(vm: ChangePasswordViewModel, onBack: () -> Unit, onDone: () -> Unit) {
    val s by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(s.done) { if (s.done) onDone() }
    Column(Modifier.fillMaxSize().background(PageBg)) {
        AppTopBar("Cập nhật mật khẩu", "‹", "Quay lại", onBack)
        val buttons: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                AntButton("Hủy", onBack, primary = false, enabled = !s.submitting)
                AntButton(if (s.submitting) "Đang lưu…" else "Lưu", vm::submit, primary = true, enabled = !s.submitting)
            }
        }
        FormScaffold(footer = buttons, hPad = 8.dp) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color.White, RoundedCornerShape(12.dp))
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                AntField(
                    "Mật khẩu hiện tại",
                    s.current,
                    vm::onCurrent,
                    placeholder = "Nhập mật khẩu hiện tại",
                    error = s.currentError,
                    enabled = !s.submitting,
                )
                AntField(
                    "Mật khẩu mới",
                    s.new,
                    vm::onNew,
                    placeholder = "Nhập mật khẩu mới",
                    error = s.newError,
                    enabled = !s.submitting,
                )
                AntField(
                    "Xác nhận mật khẩu mới",
                    s.confirm,
                    vm::onConfirm,
                    placeholder = "Nhập lại mật khẩu mới",
                    error = s.confirmError,
                    imeAction = ImeAction.Done,
                    onImeAction = vm::submit,
                    enabled = !s.submitting,
                )
                s.formError?.let { InlineError(it) }
            }
        }
    }
}
