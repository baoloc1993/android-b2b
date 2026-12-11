package com.example.b2b.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Token chép NGUYÊN từ `context/DESIGN-SYSTEM.md §2` — nguồn duy nhất cho màu, cỡ chữ,
 * khoảng cách. UI không đẻ giá trị mới; đổi token → sửa DESIGN-SYSTEM.md + DECISIONS.
 */
object AppColors {
    val Bg = Color(0xFFF2F2F2) // --color-bg
    val Surface = Color(0xFFFFFFFF) // --color-surface
    val Text = Color(0xFF3A3A3A) // --color-text
    val TextMuted = Color(0xFF6E6E6E) // --color-text-muted (web textSecondary)
    val Primary = Color(0xFF4558B6) // --color-primary
    val PrimaryPressed = Color(0xFF3447A0) // --color-primary-pressed
    val OnPrimary = Color(0xFFFFFFFF) // --color-on-primary
    val PrimarySoft = Color(0xFFCDE7FF) // --color-primary-soft
    val Border = Color(0xFF8A8A8A) // --color-border (web borderMain)
    val Divider = Color(0xFFF4F4F4) // --color-divider (web borderLight)
    val Danger = Color(0xFFCB221B) // --color-danger (web error)
    val Skeleton = Color(0xFFE0E0E0) // --color-skeleton

    /** Vòng 12 (AC-7): cam đậm cho nút / điểm nhấn chép từ web `#FF5E00` (chữ trắng trên đó chỉ 3,06:1) — trắng trên `#C2410C` 5,18:1. */
    val Orange = Color(0xFFC2410C) // --color-orange

    // Vòng 7 (DECISIONS pha I vòng 7): 5 token trạng thái cho huy hiệu C16 — map theo `StatusCell` của web.
    val Success = Color(0xFF047D58) // --color-success (web StatusCell)
    val SuccessSoft = Color(0xFFD1FAE5) // --color-success-soft
    val Warning = Color(0xFFA75C05) // --color-warning (web StatusCell)
    val WarningSoft = Color(0xFFFEF3C7) // --color-warning-soft
    val DangerSoft = Color(0xFFFEE2E2) // --color-danger-soft

    // Vòng 7 (theo web, 2026-10-02): sidebar / drawer di động nền `#4F65CD` (`colorsSidebar`), icon `#D7DEFF`, chấm mục con `#B4C4F9`.
    val Sidebar = Color(0xFF4F65CD) // --color-sidebar
    val SidebarIcon = Color(0xFFD7DEFF) // --color-sidebar-icon
    val SidebarDot = Color(0xFFB4C4F9) // --color-sidebar-dot

    /** Nền mờ tấm trượt / hộp thoại / drawer: `--color-text` ở 40 % (DECISIONS pha V vòng 7 — một độ mờ). */
    val Scrim = Text.copy(alpha = 0.4f)
}

object AppType {
    val Sm = 12.sp // --text-sm
    val Base = 14.sp // --text-base (web fontSizeBase)
    val Lg = 16.sp // --text-lg (web fontSizeLG)
    val Xl = 22.sp // --text-xl

    /** `--font-mono` (vòng 4): chỉ văn bản GDS căn cột — "Mặt booking" S23, S25. */
    val Mono = androidx.compose.ui.text.font.FontFamily.Monospace // --font-mono
}

object AppSpace {
    val Xs = 4.dp // --space-xs
    val Sm = 8.dp // --space-sm
    val Md = 16.dp // --space-md
    val Lg = 24.dp // --space-lg
}

object AppShape {
    val Radius = 8.dp // --radius
    val RadiusLg = 12.dp // --radius-lg
    val ControlHeight = 44.dp // --control-h (vùng chạm tối thiểu: dòng, chip, ô tick)

    /** Vòng 7 (theo web): ô nhập cao 50, nút chính cao 48, bo 10 — `INPUT_CLASS` / `!h-12 !rounded-[10px]` của web. */
    val FieldHeight = 50.dp // --field-h
    val ButtonHeight = 48.dp // --button-h
    val FieldRadius = 10.dp // --radius-field
    val ShadowElevation = 1.dp // --shadow (một mức)
}

/** Điểm gãy hẹp → rộng (`DESIGN-SYSTEM.md §2.4`). */
val WideBreakpoint = 600.dp
