package com.example.b2b.feature.payment

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.designsystem.statusKind

/**
 * Cho một hàng (vd. `ChipRow` đã có lề `--space-md` hai bên) tràn ra hết bề ngang của thẻ cha: đo rộng thêm
 * `2 × [amount]` rồi đặt lệch `-amount` — chip đầu thẳng hàng với nội dung thẻ, dấu "còn nữa" nằm sát mép thẻ (AC-4).
 */
internal fun Modifier.bleedHorizontal(amount: Dp = AppSpace.Md): Modifier = layout { measurable, constraints ->
    val extra = amount.roundToPx() * 2
    val wider = if (constraints.hasBoundedWidth) constraints.maxWidth + extra else constraints.maxWidth
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = wider))
    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
    layout(width, placeable.height) { placeable.place(-extra / 2, 0) }
}

/** Chip / ô chọn không nhận focus bàn phím — phím "Tiếp" không rơi vào chip rồi đóng bàn phím (AC-1). */
internal fun Modifier.skipOnNext(): Modifier = focusProperties { canFocus = false }

/** Nhóm màu huy hiệu cho chữ trạng thái chỗ / thanh toán của đơn, theo bảng web `orderFormatters.ts` (xem `feature/booking`). */
internal fun orderStatusKind(text: String): TagKind = when (text.trim().lowercase()) {
    "đang giữ chỗ" -> TagKind.Pending
    "chưa giữ chỗ", "—" -> TagKind.Neutral
    else -> statusKind(text)
}

/** Hàng nhãn – huy hiệu trạng thái (AC-4), có thể kèm nút ⓘ giải nghĩa cạnh nhãn (AC-6). */
@Composable
internal fun StatusInfoRow(label: String, value: String, hint: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = AppSpace.Xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm),
    ) {
        Row(Modifier.weight(0.42f), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = AppType.Sm, color = AppColors.TextMuted)
            if (hint != null) InfoHint(hint)
        }
        Box(Modifier.weight(0.58f)) { AppTag(value, kind = orderStatusKind(value)) }
    }
}
