package com.example.b2b.feature.booking.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import com.example.b2b.core.designsystem.AppSpace

/**
 * Cho một hàng (vd. `ChipRow` đã có lề `--space-md` hai bên) tràn ra hết bề ngang của thẻ cha: đo rộng thêm
 * `2 × [amount]` rồi đặt lệch `-amount` — chip đầu thẳng hàng với ô nhập, dấu "còn nữa" nằm sát mép thẻ (AC-4).
 */
internal fun Modifier.bleedHorizontal(amount: Dp = AppSpace.Md): Modifier = layout { measurable, constraints ->
    val extra = amount.roundToPx() * 2
    val wider = if (constraints.hasBoundedWidth) constraints.maxWidth + extra else constraints.maxWidth
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = wider))
    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
    layout(width, placeable.height) { placeable.place(-extra / 2, 0) }
}

/**
 * Chip / ô chọn / ô tick KHÔNG nhận focus bàn phím: phím "Tiếp" của bàn phím nhảy thẳng từ ô chữ này sang ô chữ kế tiếp,
 * không rơi vào một chip rồi đóng bàn phím (chuỗi Next từng đứt ở Ngày sinh / Ghi chú — dogfood mobile vòng 3, AC-1).
 */
internal fun Modifier.skipOnNext(): Modifier = focusProperties { canFocus = false }
