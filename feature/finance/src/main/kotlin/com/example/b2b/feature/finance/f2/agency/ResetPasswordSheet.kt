package com.example.b2b.feature.finance.f2.agency

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.NoticeBanner
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.feature.finance.f2.data.SupplierDto
import com.example.b2b.feature.finance.f2.domain.F2Rules

/** S39 tấm "Đặt lại mật khẩu đại lý" (AC-9): 3 điều kiện tick dần; kết quả hiện một lần, đóng tấm là mất. */
@Composable
fun ResetPasswordSheet(d: SupplierDto, r: ResetSheetUi, vm: AgencyDetailViewModel, onMessage: (String) -> Unit) {
    val clipboard = LocalClipboardManager.current
    val done = r.resultPassword != null
    AppBottomSheet(
        title = "Đặt lại mật khẩu đại lý",
        onDismiss = { if (!r.sending) vm.openReset(false) },
        footer = {
            if (done) {
                PrimaryButton("Đóng", { vm.openReset(false) })
            } else if (!r.forbidden) {
                PrimaryButton(
                    "Lưu mật khẩu mới",
                    vm::savePassword,
                    loading = r.sending,
                    loadingText = "Đang lưu...",
                    enabled = F2Rules.canSavePassword(r.password, r.confirm),
                )
            }
        },
    ) {
        MutedText(
            listOfNotNull(d.supplierCode, d.supplierName, d.loginAccount?.takeIf { it.isNotBlank() }?.let { "TK: $it" })
                .filter { it.isNotBlank() }.joinToString(" · "),
        )
        when {
            done -> NoticeBanner("Đã đặt lại mật khẩu", glyph = "✓") {
                Text("Tài khoản đăng nhập: ${r.resultAccount.orEmpty()}", fontSize = AppType.Base, color = AppColors.Text)
                Text(
                    "Mật khẩu mới: ${r.resultPassword}",
                    fontSize = AppType.Base,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.Text
                )
                LinkButton("Sao chép", {
                    clipboard.setText(AnnotatedString(r.resultPassword.orEmpty()))
                    onMessage("Đã sao chép mật khẩu")
                })
                Text("Vui lòng lưu lại và gửi mật khẩu này cho đại lý.", fontSize = AppType.Sm, color = AppColors.Text)
            }
            r.forbidden -> NoticeBanner(
                "Bạn không có quyền dùng chức năng này",
                message = "Liên hệ quản trị đại lý để được cấp quyền (mã SUPPLIER.ChangePassword).",
                warning = true,
            )
            else -> {
                AppTextField("Mật khẩu mới *", r.password, vm::setPassword, password = true, enabled = !r.sending)
                AppTextField(
                    "Nhập lại mật khẩu *",
                    r.confirm,
                    vm::setConfirm,
                    password = true,
                    enabled = !r.sending,
                    imeAction = ImeAction.Done,
                    error = F2Rules.confirmError(r.password, r.confirm),
                )
                val c = F2Rules.passwordChecks(r.password)
                CheckLine("8–20 ký tự", c.length)
                CheckLine("Có chữ hoa và chữ thường", c.cases)
                CheckLine("Có ký tự đặc biệt", c.special)
                r.error?.let { InlineError(it) }
            }
        }
        Box(Modifier.height(AppSpace.Xs))
    }
}

@Composable
private fun CheckLine(text: String, ok: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
        // Icon Material thay ký tự "✓" / "○" (vòng 7 AC-3); trạng thái đọc được cho TalkBack.
        Icon(
            if (ok) Lucide.CircleCheck else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = if (ok) "Đạt" else "Chưa đạt",
            tint = if (ok) AppColors.Success else AppColors.TextMuted,
            modifier = Modifier.size(18.dp),
        )
        Text(text, fontSize = AppType.Sm, color = if (ok) AppColors.Success else AppColors.TextMuted)
    }
}
