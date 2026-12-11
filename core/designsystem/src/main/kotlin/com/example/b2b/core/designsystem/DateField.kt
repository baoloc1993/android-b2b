package com.example.b2b.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/** Ngày nhỏ nhất ô chọn ngày cho phép khi màn không nêu (ngày sinh người cao tuổi vẫn nằm trong). */
val DateFieldMin: LocalDate = LocalDate.of(1900, 1, 1)

/**
 * C28 — ô chọn ngày (vòng 10): nhìn như ô nhập C2, **không có bàn phím**; chạm cả ô mở lịch Material 3
 * ([AppDatePickerDialog]). Giá trị là chuỗi chữ số `ddMMyyyy` (đúng dạng nháp / DTO đang lưu — đổi cách nhập,
 * không đổi dữ liệu); chuỗi gõ dở hoặc không ra ngày thật (31/02) coi là **chưa chọn** và giữ nguyên tới khi chọn lại.
 * [clearable]: có nút × xoá về rỗng (ô không bắt buộc). Ngày ngoài `[minDate, maxDate]` bị khoá ở lịch.
 */
@Composable
fun AppDateField(
    label: String,
    digits: String,
    onDigitsChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
    clearable: Boolean = true,
    minDate: LocalDate = DateFieldMin,
    maxDate: LocalDate? = null,
    placeholder: String = "Chọn ngày",
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val date = DmyDate.parseDigits(digits)
    val shown = date?.let(DmyDate::format)
    Column(modifier.alpha(if (enabled) 1f else 0.5f), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
        if (label.isNotEmpty()) FormLabel(label)
        Row(
            Modifier
                .fillMaxWidth()
                .height(AppShape.FieldHeight)
                .background(AppColors.Surface, RoundedCornerShape(AppShape.FieldRadius))
                .border(
                    if (error != null) 2.dp else 1.dp,
                    if (error != null) AppColors.Danger else AppColors.Border,
                    RoundedCornerShape(AppShape.FieldRadius),
                )
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Chọn ngày", onClick = { open = true })
                .semantics { contentDescription = "$label: ${shown ?: placeholder}" }
                .padding(start = AppSpace.Sm + AppSpace.Xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                shown ?: placeholder,
                fontSize = AppType.Base,
                color = if (shown == null) AppColors.TextMuted else AppColors.Text,
                modifier = Modifier.weight(1f),
            )
            if (clearable && enabled && digits.isNotEmpty()) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .width(40.dp)
                        .clickable(role = Role.Button, onClickLabel = "Xoá ngày", onClick = { onDigitsChange("") })
                        .semantics { contentDescription = "Xoá ngày" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Lucide.X, contentDescription = null, tint = AppColors.TextMuted, modifier = Modifier.size(18.dp))
                }
            }
            Box(Modifier.width(40.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Icon(Lucide.CalendarDays, contentDescription = null, tint = AppColors.TextMuted, modifier = Modifier.size(20.dp))
            }
        }
        if (error != null) InlineError(error)
    }
    if (open) {
        AppDatePickerDialog(
            initial = date ?: LocalDate.now(),
            minDate = minDate,
            maxDate = maxDate,
            onPick = {
                onDigitsChange(DmyDate.digits(it))
                open = false
            },
            onDismiss = { open = false },
        )
    }
}
