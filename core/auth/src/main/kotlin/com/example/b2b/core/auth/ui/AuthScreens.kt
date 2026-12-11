package com.example.b2b.core.auth.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.AppColors

private enum class AuthPage { LOGIN, FORGOT, REGISTER }

/** S1 ↔ S2 ↔ S77. Các màn khi chưa đăng nhập (`PERSONAS.md §2`). */
@Composable
fun AuthFlow(modifier: Modifier = Modifier) {
    var page by rememberSaveable { mutableStateOf(AuthPage.LOGIN) }
    val login: LoginViewModel = hiltViewModel()
    val forgotVm: ForgotPasswordViewModel = hiltViewModel()
    val registerVm: RegisterViewModel = hiltViewModel()
    Box(modifier.fillMaxSize().background(AuthGradient)) {
        when (page) {
            AuthPage.FORGOT -> ForgotPasswordScreen(
                vm = forgotVm,
                onBack = {
                    forgotVm.reset()
                    page = AuthPage.LOGIN
                },
                onDone = { message ->
                    forgotVm.reset()
                    login.showNotice(message)
                    page = AuthPage.LOGIN
                },
            )
            AuthPage.REGISTER -> RegisterScreen(
                vm = registerVm,
                onBack = {
                    registerVm.reset()
                    page = AuthPage.LOGIN
                },
                onLogin = { agencyCode, userName ->
                    registerVm.reset()
                    if (agencyCode.isNotBlank()) login.prefill(agencyCode, userName, PENDING_NOTICE)
                    page = AuthPage.LOGIN
                },
            )
            AuthPage.LOGIN -> LoginScreen(
                vm = login,
                onForgot = { page = AuthPage.FORGOT },
                onRegister = { page = AuthPage.REGISTER },
            )
        }
    }
}

/**
 * Khung S1 / S2 theo `AuthMobileDrawer.tsx`: nền gradient xanh → xám, thân cuộn được (ô focus tự `bringIntoView`),
 * lề ngang 20, cách đáy 32. Gốc app đã co màn theo bàn phím (`safeDrawingPadding`). [onClose] ≠ null → nút ✕ góc trái
 * (web: `left-4 top-4`, icon 24) — S2 dùng để quay lại đăng nhập.
 */
@Composable
internal fun AuthScaffold(onClose: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(AuthGradient)) {
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
                content = content,
            )
        }
        if (onClose != null) {
            Box(
                Modifier
                    .padding(start = 4.dp)
                    .size(48.dp)
                    .clickable(role = Role.Button, onClick = onClose)
                    .semantics { contentDescription = "Quay lại" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Lucide.X, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
    }
}

// ── S1 Đăng nhập ───────────────────────────────────────────────────────────────

internal const val TERMS_URL = "https://b2b.example.com/docs/terms?tab=terms"
internal const val PRIVACY_URL = "https://b2b.example.com/docs/terms?tab=privacy"

@Composable
fun LoginScreen(vm: LoginViewModel, onForgot: () -> Unit, onRegister: () -> Unit) {
    val s by vm.ui.collectAsStateWithLifecycle()
    // Back từ khuôn lỗi mạng quay về form (mật khẩu đã gõ còn nguyên) thay vì thoát app (vòng 12 AC-3, dogfood edge #8).
    BackHandler(enabled = s.networkError) { vm.dismissNetworkError() }
    Box(Modifier.fillMaxSize()) {
        AuthScaffold(onClose = null) {
            AuthHeader("Đăng nhập") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(PromotionBadge, contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(20.dp))
                    AuthSubtitleText("Tận hưởng quyền lợi thành viên")
                }
            }
            Spacer(Modifier.height(24.dp))
            AuthCard {
                if (s.networkError) {
                    NetworkErrorPanel(message = "Kiểm tra mạng rồi thử lại. Thông tin bạn nhập vẫn được giữ.", onRetry = {
                        vm.dismissNetworkError()
                        vm.submit()
                    })
                    return@AuthCard
                }
                if (s.sessionExpired) {
                    InlineError("Phiên đăng nhập đã hết. Vui lòng đăng nhập lại.")
                    Spacer(Modifier.height(12.dp))
                }
                s.notice?.let {
                    Text(it, fontSize = 14.sp, lineHeight = 22.sp, color = AppColors.Primary)
                    Spacer(Modifier.height(12.dp))
                }
                // Thứ tự ô giống web b2b.example.com: Mã đại lý → Tên đăng nhập → Mật khẩu.
                AuthField(
                    "Mã đại lý",
                    s.agencyCode,
                    vm::onAgency,
                    placeholder = "Mã đại lý",
                    error = s.agencyError,
                    enabled = !s.submitting,
                )
                AuthField(
                    "Tên đăng nhập",
                    s.userName,
                    vm::onUser,
                    placeholder = "Tên đăng nhập",
                    error = s.userError,
                    enabled = !s.submitting,
                    required = true,
                )
                AuthField(
                    "Mật khẩu",
                    s.password,
                    vm::onPassword,
                    placeholder = "Mật khẩu",
                    error = s.passwordError,
                    password = true,
                    enabled = !s.submitting,
                    imeAction = ImeAction.Done,
                    onImeAction = vm::submit,
                    required = true,
                    revealBelow = 150.dp,
                )
                s.formError?.let {
                    InlineError(it)
                    Spacer(Modifier.height(12.dp))
                }
                // Như web: "Quên mật khẩu" nằm dưới ô mật khẩu, trước nút Đăng nhập (`mb-5`).
                AuthTextLink("Quên mật khẩu", onForgot, enabled = !s.submitting)
                Spacer(Modifier.height(20.dp))
                AuthButton("Đăng nhập", vm::submit, loading = s.submitting, loadingText = "Đang đăng nhập…")
                // Như web: chân thẻ "Bạn chưa có tài khoản? Đăng ký" (CAP-AUTH-03, S77).
                Row(
                    Modifier.fillMaxWidth().padding(top = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Bạn chưa có tài khoản? ", fontSize = 14.sp, color = WebText)
                    AuthTextLink("Đăng ký đại lý", onRegister, enabled = !s.submitting, weight = FontWeight.SemiBold)
                }
            }
            val link = TextLinkStyles(SpanStyle(color = WebLink, textDecoration = TextDecoration.Underline))
            Text(
                buildAnnotatedString {
                    append("Bằng việc đăng nhập hoặc đăng ký, bạn được xem như đã đồng ý với ")
                    withLink(LinkAnnotation.Url(TERMS_URL, link)) { append("Điều kiện và điều khoản") }
                    append(" và ")
                    withLink(LinkAnnotation.Url(PRIVACY_URL, link)) { append("Tuyên bố quyền riêng tư") }
                    append(" của DemoTravel")
                },
                modifier = Modifier.padding(top = 24.dp),
                fontSize = 13.sp,
                lineHeight = 21.125.sp,
                color = WebText,
                textAlign = TextAlign.Start,
            )
        }
    }
}

// ── S2 Quên mật khẩu ───────────────────────────────────────────────────────────

@Composable
fun ForgotPasswordScreen(vm: ForgotPasswordViewModel, onBack: () -> Unit, onDone: (String) -> Unit) {
    val s by vm.ui.collectAsStateWithLifecycle()
    s.done?.let { msg ->
        LaunchedEffect(msg) { onDone(msg) }
    }
    val back = { if (s.step == 2) vm.backToStep1() else onBack() }
    BackHandler(onBack = back)
    Box(Modifier.fillMaxSize()) {
        AuthScaffold(onClose = back) {
            AuthHeader("Quên mật khẩu") { AuthSubtitleText("Thay đổi mật khẩu bằng số điện thoại") }
            Spacer(Modifier.height(24.dp))
            AuthCard {
                if (s.networkError) {
                    NetworkErrorPanel(message = "Kiểm tra mạng rồi thử lại. Thông tin bạn nhập vẫn được giữ.", onRetry = {
                        vm.dismissNetworkError()
                        if (s.step == 1) vm.requestOtp() else vm.resetPassword()
                    })
                    return@AuthCard
                }
                if (s.step == 1) {
                    Text(
                        "Vui lòng nhập số điện thoại khách hàng đã đăng kí. Chúng tôi sẽ gửi mã OTP tới điện thoại của " +
                            "khách hàng để tạo mật khẩu mới.",
                        fontSize = 14.sp,
                        lineHeight = 22.75.sp,
                        color = WebText,
                        modifier = Modifier.padding(bottom = 20.dp),
                    )
                    AuthField(
                        "Số điện thoại",
                        s.phone,
                        vm::onPhone,
                        placeholder = "Số điện thoại (vd: 0988888888)",
                        error = s.phoneError,
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Done,
                        onImeAction = vm::requestOtp,
                        enabled = !s.submitting,
                    )
                    s.formError?.let {
                        InlineError(it)
                        Spacer(Modifier.height(12.dp))
                    }
                    AuthButton("Gửi mã OTP", vm::requestOtp, loading = s.submitting, loadingText = "Đang gửi…")
                } else {
                    // Số điện thoại đã nhập ở bước 1: ô khoá (web: `disabled`, mờ 60 %).
                    AuthField(
                        "Số điện thoại",
                        s.phone,
                        {},
                        placeholder = "Số điện thoại (vd: 0988888888)",
                        enabled = false,
                        bottomGap = 16,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                        AuthField(
                            "Mã OTP",
                            s.otp,
                            vm::onOtp,
                            placeholder = "Mã OTP",
                            error = s.otpError,
                            keyboardType = KeyboardType.NumberPassword,
                            enabled = !s.submitting,
                            modifier = Modifier.weight(1f),
                            bottomGap = 16,
                        )
                        Row(
                            Modifier
                                .height(60.dp)
                                .alpha(if (s.submitting) 0.5f else 1f)
                                .clickable(enabled = !s.submitting, role = Role.Button, onClick = vm::requestOtp)
                                .padding(horizontal = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Lucide.RefreshCw, contentDescription = null, tint = WebText, modifier = Modifier.size(18.dp))
                            Text("Gửi lại mã", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = WebText)
                        }
                    }
                    AuthField(
                        "Mật khẩu mới",
                        s.newPassword,
                        vm::onNewPassword,
                        placeholder = "Mật khẩu mới",
                        error = s.newPasswordError,
                        password = true,
                        enabled = !s.submitting,
                        bottomGap = 16,
                    )
                    AuthField(
                        "Nhập lại mật khẩu mới",
                        s.confirm,
                        vm::onConfirm,
                        placeholder = "Nhập lại mật khẩu mới",
                        error = s.confirmError,
                        password = true,
                        imeAction = ImeAction.Done,
                        onImeAction = vm::resetPassword,
                        enabled = !s.submitting,
                        bottomGap = 16,
                    )
                    s.formError?.let {
                        InlineError(it)
                        Spacer(Modifier.height(12.dp))
                    }
                    AuthButton("Đổi mật khẩu", vm::resetPassword, loading = s.submitting, loadingText = "Đang đổi…")
                }
                // Chân thẻ: web "Bạn chưa có tài khoản Đăng ký" (bước 1) / "Quay lại đăng nhập" (bước 2) — app luôn dùng
                // "Quay lại đăng nhập" ở cả hai bước (đăng ký đã có nút riêng ở S1).
                Box(Modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.Center) {
                    AuthTextLink("Quay lại đăng nhập", back, enabled = !s.submitting, weight = FontWeight.SemiBold)
                }
            }
        }
    }
}
