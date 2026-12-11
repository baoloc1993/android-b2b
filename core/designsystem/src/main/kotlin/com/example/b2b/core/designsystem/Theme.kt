package com.example.b2b.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

private val colors = lightColorScheme(
    primary = AppColors.Primary,
    onPrimary = AppColors.OnPrimary,
    primaryContainer = AppColors.PrimarySoft,
    onPrimaryContainer = AppColors.Primary,
    secondary = AppColors.Primary,
    onSecondary = AppColors.OnPrimary,
    background = AppColors.Bg,
    onBackground = AppColors.Text,
    surface = AppColors.Surface,
    onSurface = AppColors.Text,
    surfaceVariant = AppColors.Bg,
    onSurfaceVariant = AppColors.TextMuted,
    surfaceContainer = AppColors.Surface,
    surfaceContainerLow = AppColors.Surface,
    surfaceContainerHigh = AppColors.Surface,
    surfaceContainerHighest = AppColors.Surface,
    outline = AppColors.Border,
    outlineVariant = AppColors.Divider,
    error = AppColors.Danger,
    onError = AppColors.OnPrimary,
    inverseSurface = AppColors.Text,
    inverseOnSurface = AppColors.Surface,
    scrim = AppColors.Text,
)

// --font-sans: Inter (nhúng bản biến thiên `res/font/inter.ttf`, SIL OFL — `core/designsystem/INTER-OFL.txt`); vòng 7, Authority chọn nhúng 2026-10-02.
// Lưu ý: web khai Inter nhưng không tải → trên Android web thật hiển thị Roboto; app dùng đúng Inter của thiết kế.
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val sans = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { w ->
        androidx.compose.ui.text.font.Font(
            resId = R.font.inter,
            weight = w,
            variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(
                androidx.compose.ui.text.font.FontVariation.weight(w.weight),
            ),
        )
    },
)

private fun style(size: androidx.compose.ui.unit.TextUnit, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = sans, fontSize = size, fontWeight = weight)

private val typography = Typography(
    headlineSmall = style(AppType.Xl, FontWeight.SemiBold),
    titleLarge = style(AppType.Xl, FontWeight.SemiBold),
    titleMedium = style(AppType.Lg, FontWeight.SemiBold),
    titleSmall = style(AppType.Base, FontWeight.SemiBold),
    bodyLarge = style(AppType.Lg),
    bodyMedium = style(AppType.Base),
    bodySmall = style(AppType.Sm),
    labelLarge = style(AppType.Base, FontWeight.Medium),
    labelMedium = style(AppType.Sm, FontWeight.Medium),
    labelSmall = style(AppType.Sm),
)

private val shapes = Shapes(
    small = RoundedCornerShape(AppShape.Radius),
    medium = RoundedCornerShape(AppShape.Radius),
    large = RoundedCornerShape(AppShape.RadiusLg),
    extraLarge = RoundedCornerShape(AppShape.RadiusLg),
)

/** Không dark mode, không đổi theme theo đại lý (`ARCHITECTURE.md §10`). */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, shapes = shapes, content = content)
}
