package com.example.b2b.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

/** Rộng khả dụng (dp ÷ cỡ chữ) dưới mức này → bố cục hẹp (hai hàng / lưới 2 cột) thay vì cắt chữ — vòng 11 AC-7. */
const val NARROW_LAYOUT_WIDTH = 380f

/** 360dp chữ 1.0 · 411dp chữ ≥ 1.1 · 360dp+ chữ lớn → true; 411dp chữ 1.0 → false. */
@Composable
fun isNarrowLayout(): Boolean {
    val cfg = LocalConfiguration.current
    return cfg.screenWidthDp / cfg.fontScale < NARROW_LAYOUT_WIDTH
}
