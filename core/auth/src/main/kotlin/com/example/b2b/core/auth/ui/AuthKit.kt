package com.example.b2b.core.auth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.AppColors

/*
 * Bộ dựng S1 / S2 theo `AuthMobileDrawer.tsx` + `SignInContent.tsx` + `ForgotPassword*Content.tsx` của web (mobile):
 * nền gradient xanh → xám, logo, thẻ trắng bo 10 padding 20, ô nhập cao 60 bo 10, nút cao 48 bo 14.
 * Authority (2026-10-02): giá trị dp / màu hardcode ngay trong màn, không qua design system.
 */

internal val WebText = Color(0xFF3A3A3A) // web: --color-text-main
internal val WebPlaceholder = Color(0xFF6E6E6E) // đậm hơn web (#BFBFBF) cho AA — vòng 8; web: antd placeholder (đo từ web-login-mobile.png)
internal val WebBorder = Color(0xFF8A8A8A) // web: --color-border-main
internal val WebLink = Color(0xFF4558B6) // primary (web #8ED0E7 trên nền xám 1.5:1 — vòng 8 đổi cho AA); liên kết điều khoản

/** web: `--background-image-auth-mobile-drawer` — primary 0–18 % → bg-page 45 % → hết. */
internal val AuthGradient: Brush = Brush.verticalGradient(
    0f to AppColors.Primary,
    0.18f to AppColors.Primary,
    0.45f to AppColors.Bg,
    1f to AppColors.Bg,
)

/** web: `PromotionBadgeIcon` (huy chương vàng + dải xanh) — vẽ lại bằng màu phẳng. */
internal val PromotionBadge: ImageVector by lazy {
    ImageVector.Builder("promotion-badge", 20.dp, 20.dp, 20f, 20f).apply {
        addPath(
            addPathNodes(
                "M10 12.755C11.43 12.757 12.83 12.319 14 11.5V17.5C14 17.59 13.97 17.68 13.93 17.76C13.88 17.84 13.81" +
                    " 17.9 13.73 17.94C13.65 17.99 13.56 18 13.46 18C13.37 17.99 13.28 17.96 13.21 17.91L10 16L6.79 17.91" +
                    "C6.72 17.96 6.63 17.99 6.54 18C6.44 18 6.35 17.99 6.27 17.94C6.19 17.9 6.12 17.84 6.07 17.76C6.03 17" +
                    ".68 6 17.59 6 17.5V11.5C7.17 12.32 8.57 12.757 10 12.755Z"
            ),
            fill = SolidColor(Color(0xFF2B8FE0)),
        )
        addPath(
            addPathNodes(
                "M16 8C16 9.59 15.37 11.12 14.24 12.24C13.12 13.37 11.59 14 10 14C8.41 14 6.88 13.37 5.76 12.24C4.63 " +
                    "11.12 4 9.59 4 8C4 6.41 4.63 4.88 5.76 3.76C6.88 2.63 8.41 2 10 2C11.59 2 13.12 2.63 14.24 3.76C15.3" +
                    "7 4.88 16 6.41 16 8Z"
            ),
            fill = SolidColor(Color(0xFFFFB80F)),
        )
        addPath(
            addPathNodes(
                "M10.16 5.1C10.15 5.07 10.13 5.05 10.1 5.03C10.07 5.01 10.04 5 10 5C9.97 5 9.94 5.01 9.91 5.03C9.88 5" +
                    ".05 9.86 5.07 9.85 5.1L9.13 6.65L8.99 6.75L7.29 6.96C7.26 6.96 7.23 6.97 7.2 7C7.18 7.02 7.16 7.04 7" +
                    ".15 7.08C7.14 7.11 7.14 7.14 7.14 7.17C7.15 7.21 7.17 7.24 7.19 7.26L8.45 8.42C8.47 8.44 8.49 8.46 8" +
                    ".5 8.49C8.51 8.52 8.51 8.55 8.5 8.58L8.17 10.26C8.16 10.29 8.17 10.33 8.18 10.36C8.19 10.39 8.21 10." +
                    "42 8.24 10.44C8.27 10.45 8.3 10.47 8.33 10.47C8.36 10.47 8.4 10.46 8.43 10.45L9.92 9.61C9.95 9.6 9.9" +
                    "8 9.59 10 9.59C10.03 9.59 10.06 9.6 10.09 9.61L11.58 10.45C11.71 10.52 11.87 10.41 11.84 10.26L11.51" +
                    " 8.58C11.5 8.55 11.5 8.52 11.51 8.49C11.52 8.46 11.54 8.44 11.56 8.42L12.81 7.26C12.84 7.24 12.86 7." +
                    "21 12.86 7.17C12.87 7.14 12.87 7.11 12.86 7.08C12.85 7.04 12.83 7.02 12.81 7C12.78 6.97 12.75 6.96 1" +
                    "2.72 6.96L11.02 6.75C10.99 6.75 10.96 6.74 10.94 6.72C10.91 6.7 10.89 6.68 10.88 6.65Z"
            ),
            fill = SolidColor(Color(0xFFC4501B)),
        )
    }.build()
}

/** Thẻ trắng của web: `rounded-[10px] bg-white p-5`. */
@Composable
internal fun AuthCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(10.dp)).padding(20.dp),
    ) { content() }
}

/**
 * Ô nhập của web: cao 60, bo 10, viền `#DBDBDB` (focus: primary), chữ 14, placeholder `#BFBFBF`, mật khẩu có mắt.
 * Lỗi: viền đỏ + câu 14sp đỏ dưới ô. Cách ô dưới = [bottomGap] (web: `!mb-5` = 20, bước 2 `!mb-4` = 16).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AuthField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    bottomGap: Int = 20,
    required: Boolean = false,
    /** Cuộn thêm phần này bên dưới ô khi nhận focus lúc bàn phím mở — ô mật khẩu kéo theo nút "Đăng nhập" (vòng 12 AC-4, dogfood mobile #9). */
    revealBelow: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    var fieldSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    var visible by rememberSaveable { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val bring = remember { BringIntoViewRequester() }
    val imeVisible = WindowInsets.isImeVisible
    LaunchedEffect(focused, imeVisible) {
        if (focused && imeVisible) {
            delay(150)
            val extra = with(density) { revealBelow.toPx() }
            if (extra > 0f) {
                bring.bringIntoView(androidx.compose.ui.geometry.Rect(0f, 0f, fieldSize.width.toFloat(), fieldSize.height + extra))
            } else {
                bring.bringIntoView()
            }
        }
    }
    val shape = RoundedCornerShape(10.dp)
    val borderColor = when {
        error != null -> AppColors.Danger
        focused && enabled -> AppColors.Primary
        else -> WebBorder
    }
    Column(modifier.fillMaxWidth().onSizeChanged { fieldSize = it }.bringIntoViewRequester(bring)) {
        // Nhãn luôn thấy cả khi đã điền (vòng 11 AC-8, QC N-18): web có "Mã đại lý", "Tên đăng nhập *", chỉ placeholder thì điền xong không biết ô nào.
        Text(
            if (required) "$label *" else label,
            Modifier.padding(bottom = 6.dp),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = WebText,
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            interactionSource = interaction,
            textStyle = TextStyle(fontSize = 14.sp, color = if (enabled) WebText else Color(0xFF6E6E6E)),
            cursorBrush = SolidColor(AppColors.Primary),
            visualTransformation = if (password && !visible) {
                PasswordVisualTransformation()
            } else {
                androidx.compose.ui.text.input.VisualTransformation.None
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = if (password) KeyboardType.Password else keyboardType,
                imeAction = imeAction,
                autoCorrectEnabled = false,
            ),
            keyboardActions = if (onImeAction != null) KeyboardActions(onAny = { onImeAction() }) else KeyboardActions.Default,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            decorationBox = { inner ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .background(if (enabled) Color.White else Color(0xFFF9FAFB), shape)
                        .border(1.dp, borderColor, shape)
                        .padding(start = 12.dp, end = if (password) 4.dp else 12.dp)
                        .alpha(if (enabled) 1f else 0.6f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) {
                            Text(placeholder, fontSize = 14.sp, color = WebPlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        inner()
                    }
                    if (password) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = if (visible) "Ẩn mật khẩu" else "Hiện mật khẩu"
                                ) { visible = !visible },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (visible) Lucide.Eye else Lucide.EyeOff,
                                contentDescription = null,
                                tint = Color.Black.copy(alpha = 0.45f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            },
        )
        if (error != null) {
            Text(error, fontSize = 14.sp, lineHeight = 22.sp, color = AppColors.Danger, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(bottomGap.dp))
    }
}

/** Nút chính của web: cao 48, bo 14, chữ 16 đậm (`!h-12 !rounded-[14px] !text-base !font-semibold`). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun AuthButton(text: String, onClick: () -> Unit, loading: Boolean = false, loadingText: String = "Đang xử lý…") {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalRippleConfiguration provides null) {
        Button(
            onClick = onClick,
            interactionSource = interaction,
            enabled = !loading,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (pressed) AppColors.PrimaryPressed else AppColors.Primary,
                contentColor = Color.White,
                disabledContainerColor = AppColors.Primary,
                disabledContentColor = Color.White,
            ),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(loadingText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            } else {
                Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Liên kết chữ của web (`text-sm text-primary`): cao 22 như dòng chữ, vùng chạm 44 tràn ra hai bên theo chiều dọc. */
@Composable
internal fun AuthTextLink(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    weight: FontWeight = FontWeight.Normal,
    fontSize: androidx.compose.ui.unit.TextUnit = 14.sp,
    color: Color = AppColors.Primary,
) {
    Box(modifier.height(22.dp).alpha(if (enabled) 1f else 0.5f), contentAlignment = Alignment.CenterStart) {
        Box(
            Modifier.requiredHeight(44.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(text, fontSize = fontSize, fontWeight = weight, color = color)
        }
    }
}

/** Đầu trang S1 / S2: logo cao 50 trong khung 60, tiêu đề 16 đậm trắng, dòng phụ 14 trắng. */
@Composable
internal fun AuthHeader(title: String, subtitle: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(60.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(com.example.b2b.core.designsystem.R.drawable.logo_header),
                contentDescription = "DemoTravel",
                modifier = Modifier.height(50.dp),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            )
        }
        // Tiêu đề trống: màn đăng ký đặt tiêu đề trong thẻ trắng như modal của web, đầu trang chỉ còn logo.
        if (title.isNotBlank()) {
            Text(
                title,
                modifier = Modifier.padding(top = 8.dp).semantics { heading() },
                fontSize = 16.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Box(Modifier.padding(top = 8.dp)) { subtitle() }
        }
    }
}

@Composable
internal fun AuthSubtitleText(text: String) {
    Text(text, fontSize = 14.sp, lineHeight = 22.sp, color = Color.White)
}
