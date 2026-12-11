package com.example.b2b.core.auth.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.AppColors

internal const val PENDING_NOTICE =
    "Đại lý đang chờ DemoTravel duyệt. Nhân viên DemoTravel sẽ liên hệ xác nhận; bạn đăng nhập được sau khi được duyệt."

/** S77 Đăng ký đại lý (CAP-AUTH-03) — một form, gửi xong hiện mã đại lý và chờ CS DemoTravel duyệt. */
@Composable
fun RegisterScreen(vm: RegisterViewModel, onBack: () -> Unit, onLogin: (agencyCode: String, userName: String) -> Unit) {
    val s by vm.ui.collectAsStateWithLifecycle()
    val done = s.result
    BackHandler {
        // Có mã đại lý rồi thì Back cũng đưa về đăng nhập với ô đã điền sẵn, không quay lại form trống.
        if (done != null) onLogin(done.agencyCode, done.userName) else onBack()
    }
    Box(Modifier.fillMaxWidth()) {
        AuthScaffold(onClose = { if (done != null) onLogin(done.agencyCode, done.userName) else onBack() }) {
            AuthHeader(if (done == null) "" else "Đã gửi đăng ký") {
                AuthSubtitleText("Vui lòng lưu lại mã đại lý")
            }
            Spacer(Modifier.height(24.dp))
            AuthCard {
                when {
                    done != null -> RegisterDone(done.agencyCode, done.userName) { onLogin(done.agencyCode, done.userName) }
                    s.networkError -> NetworkErrorPanel(
                        message = "Kiểm tra mạng rồi thử lại. Thông tin bạn nhập vẫn được giữ.",
                        onRetry = {
                            vm.dismissNetworkError()
                            vm.submit()
                        },
                    )
                    else -> RegisterFormFields(s, vm, onBack)
                }
            }
        }
    }
}

@Composable
private fun RegisterFormFields(s: RegisterUiState, vm: RegisterViewModel, onBack: () -> Unit) {
    val e = s.errors
    val on = !s.submitting
    // Khớp modal "Đăng ký - Đại lý" của b2b.example.com: tiêu đề trong thẻ, nhãn không dấu *, SĐT + họ tên một hàng, hai ô mật khẩu một hàng.
    val gap = 16
    Text(
        "Đăng ký - Đại lý",
        Modifier.fillMaxWidth().padding(bottom = 16.dp).semantics { heading() },
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        color = WebText,
        textAlign = TextAlign.Center,
    )
    AuthField("Tên đại lý", s.form.agencyName, vm::onAgencyName, "Tên đại lý", error = e.agencyName, enabled = on, bottomGap = gap)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AuthField(
            "Số điện thoại",
            s.form.phone,
            vm::onPhone,
            "Số điện thoại",
            Modifier.weight(1f),
            error = e.phone,
            enabled = on,
            keyboardType = KeyboardType.Phone,
            bottomGap = gap,
        )
        AuthField(
            "Họ và tên",
            s.form.fullName,
            vm::onFullName,
            "Họ và tên",
            Modifier.weight(1f),
            error = e.fullName,
            enabled = on,
            bottomGap = gap,
        )
    }
    AuthField(
        "Email",
        s.form.email,
        vm::onEmail,
        "Email",
        error = e.email,
        enabled = on,
        keyboardType = KeyboardType.Email,
        bottomGap = gap,
    )
    AuthField(
        "Địa chỉ (không bắt buộc)",
        s.form.address,
        vm::onAddress,
        "Địa chỉ (không bắt buộc)",
        error = e.address,
        enabled = on,
        bottomGap = gap,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AuthField(
            "Mật khẩu",
            s.form.password,
            vm::onPassword,
            "Mật khẩu",
            Modifier.weight(1f),
            error = e.password,
            enabled = on,
            password = true,
            bottomGap = gap,
        )
        AuthField(
            "Nhập lại mật khẩu",
            s.form.confirm,
            vm::onConfirm,
            "Nhập lại",
            Modifier.weight(1f),
            error = e.confirm,
            enabled = on,
            password = true,
            imeAction = ImeAction.Done,
            onImeAction = vm::submit,
            bottomGap = gap,
            revealBelow = 150.dp,
        )
    }
    val link = TextLinkStyles(SpanStyle(color = WebLink, textDecoration = TextDecoration.Underline))
    Text(
        buildAnnotatedString {
            append("Bằng việc đăng ký, bạn được xem như đã đồng ý với ")
            withLink(LinkAnnotation.Url(TERMS_URL, link)) { append("Điều kiện và điều khoản") }
            append(" và ")
            withLink(LinkAnnotation.Url(PRIVACY_URL, link)) { append("Tuyên bố quyền riêng tư") }
        },
        Modifier.padding(bottom = 12.dp),
        fontSize = 12.sp,
        lineHeight = 18.sp,
        color = WebText.copy(alpha = 0.6f),
    )
    s.formError?.let {
        InlineError(it)
        Spacer(Modifier.height(12.dp))
    }
    AuthButton("Gửi đăng ký", vm::submit, loading = s.submitting, loadingText = "Đang gửi…")
    Row(
        Modifier.fillMaxWidth().padding(top = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Đã có tài khoản? ", fontSize = 13.sp, color = WebText.copy(alpha = 0.6f))
        AuthTextLink("Đăng nhập", onBack, enabled = on, weight = FontWeight.Medium, fontSize = 13.sp)
    }
}

/** Mã đại lý chỉ hiện ở đây một lần (BE chưa gửi email) — chọn được và có nút sao chép. */
@Composable
private fun RegisterDone(agencyCode: String, userName: String, onLogin: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var copied by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Lucide.CircleCheck, contentDescription = null, tint = AppColors.Primary, modifier = Modifier.size(24.dp))
        Text("Đã gửi đăng ký", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = WebText)
    }
    Text(PENDING_NOTICE, Modifier.padding(top = 12.dp), fontSize = 14.sp, lineHeight = 22.sp, color = WebText)
    Text("Mã đại lý", Modifier.padding(top = 20.dp), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = WebText)
    SelectionContainer {
        Text(
            agencyCode.ifBlank { "—" },
            Modifier.padding(top = 4.dp),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = WebText,
        )
    }
    Text("Tên đăng nhập: $userName", Modifier.padding(top = 8.dp), fontSize = 14.sp, color = WebText)
    if (agencyCode.isNotBlank()) {
        Box(Modifier.padding(top = 8.dp)) {
            AuthTextLink(if (copied) "Đã sao chép mã đại lý" else "Sao chép mã đại lý", {
                clipboard.setText(AnnotatedString(agencyCode))
                copied = true
            })
        }
    }
    Spacer(Modifier.height(24.dp))
    AuthButton("Về đăng nhập", onLogin)
}
