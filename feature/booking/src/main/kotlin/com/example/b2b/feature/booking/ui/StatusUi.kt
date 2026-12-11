package com.example.b2b.feature.booking.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.designsystem.statusKind

/**
 * Nhóm màu huy hiệu cho chữ trạng thái chỗ / thanh toán của đơn (`OrderLabels`), theo bảng web `orderFormatters.ts`:
 * "Đang giữ chỗ" cam, "Chưa giữ chỗ" xám — hai chữ `statusKind` của core chưa có (đề xuất core); còn lại dùng `statusKind`.
 */
internal fun orderStatusKind(text: String): TagKind = when (text.trim().lowercase()) {
    "đang giữ chỗ" -> TagKind.Pending
    "chưa giữ chỗ", "—" -> TagKind.Neutral
    else -> statusKind(text)
}

/** Hàng nhãn – huy hiệu trạng thái (AC-4: Đã thanh toán xanh lá · Chưa thanh toán cam · Hết hạn xám …). */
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

/** Hàng nhãn – giá trị có nút ⓘ giải nghĩa cạnh nhãn (AC-6: PNR…). Cùng bố cục 42 / 58 của `InfoRow`. */
@Composable
internal fun HintInfoRow(label: String, value: String, hint: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = AppSpace.Xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm),
    ) {
        Row(Modifier.weight(0.42f), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = AppType.Sm, color = AppColors.TextMuted)
            InfoHint(hint)
        }
        Text(value, fontSize = AppType.Base, modifier = Modifier.weight(0.58f))
    }
}
