package com.example.b2b.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

// ── C18 Thanh bước ─────────────────────────────────────────────────────────────

/** C18: 3 bước đánh số; bước đang ở chữ primary đậm, còn lại muted. [current] đếm từ 1. */
@Composable
fun StepBar(current: Int, modifier: Modifier = Modifier) {
    val steps = listOf("Chi tiết chuyến đi", "Thanh toán", "Xác nhận")
    Row(
        modifier.fillMaxWidth().horizontalScroll(
            rememberScrollState()
        ).background(AppColors.Surface).padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        steps.forEachIndexed { i, label ->
            val on = i + 1 == current
            Text(
                "${i + 1}. $label",
                fontSize = AppType.Sm,
                color = if (on) AppColors.Primary else AppColors.TextMuted,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                modifier = Modifier.semantics { selected = on },
            )
            if (i < steps.lastIndex) Text(" › ", fontSize = AppType.Sm, color = AppColors.TextMuted)
        }
    }
}

// ── C19 Bảng chi tiết giá ──────────────────────────────────────────────────────

/** Một dòng C19: [negative] = dòng giảm (chữ danger). */
data class PriceLine(val label: String, val amount: String, val negative: Boolean = false)

/** C19: dòng nhãn – số căn phải, kẻ divider, "Tổng thanh toán" `--text-lg` đậm primary. */
@Composable
fun PriceTable(lines: List<PriceLine>, totalLabel: String, total: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        lines.forEach { l ->
            Row(Modifier.fillMaxWidth().padding(vertical = AppSpace.Xs), verticalAlignment = Alignment.Top) {
                Text(l.label, fontSize = AppType.Base, modifier = Modifier.weight(1f))
                Text(
                    l.amount,
                    fontSize = AppType.Base,
                    color = if (l.negative) AppColors.Danger else AppColors.Text,
                    textAlign = TextAlign.End,
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Divider))
        }
        Row(Modifier.fillMaxWidth().padding(top = AppSpace.Sm), verticalAlignment = Alignment.CenterVertically) {
            Text(totalLabel, fontSize = AppType.Sm, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(total, fontSize = AppType.Lg, fontWeight = FontWeight.Bold, color = AppColors.Primary)
        }
    }
}

// ── C20 Dòng chọn một ──────────────────────────────────────────────────────────

/**
 * C20: vòng tròn 20dp, chấm primary khi chọn; nhãn + dòng phụ; cao ≥ 44dp; chọn → viền primary + mở [expanded].
 * Bị khoá: mờ 50% + [lockReason] màu danger (vẫn chạm được để đọc lý do).
 */
@Composable
fun RadioCard(
    title: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: String? = null,
    lockReason: String? = null,
    expanded: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(AppShape.Radius)
    Column(
        modifier
            .fillMaxWidth()
            .background(AppColors.Surface, shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) AppColors.Primary else AppColors.Border, shape),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = AppShape.ControlHeight + AppSpace.Sm)
                .clickable(role = Role.RadioButton, onClick = onSelect)
                .semantics { this.selected = selected }
                .padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm),
        ) {
            Box(
                Modifier
                    .alpha(if (lockReason != null) 0.5f else 1f)
                    .size(20.dp)
                    .border(if (selected) 2.dp else 1.dp, if (selected) AppColors.Primary else AppColors.Border, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Box(Modifier.size(10.dp).background(AppColors.Primary, CircleShape))
            }
            Column(Modifier.weight(1f).alpha(if (lockReason != null) 0.5f else 1f)) {
                Text(title, fontSize = AppType.Base, fontWeight = FontWeight.SemiBold)
                if (subtitle != null) Text(subtitle, fontSize = AppType.Sm, color = AppColors.TextMuted)
            }
            if (trailing != null) {
                Text(
                    trailing,
                    fontSize = AppType.Base,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(max = 160.dp).alpha(if (lockReason != null) 0.5f else 1f),
                )
            }
        }
        if (lockReason != null) {
            Text(
                lockReason,
                fontSize = AppType.Sm,
                color = AppColors.Danger,
                modifier = Modifier.padding(start = AppSpace.Md, end = AppSpace.Md, bottom = AppSpace.Sm),
            )
        }
        if (selected && expanded != null) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Divider))
            Column(Modifier.padding(AppSpace.Md), verticalArrangement = Arrangement.spacedBy(AppSpace.Sm), content = expanded)
        }
    }
}

// ── C21 Thanh đáy hành động ────────────────────────────────────────────────────

/** C21: dính đáy, nền surface, kẻ trên divider; "Tổng thanh toán" + số tiền bên trái, nút C1 bên phải. */
@Composable
fun BottomActionBar(
    totalLabel: String,
    total: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    loadingText: String = "Đang xử lý...",
    enabled: Boolean = true,
) {
    if (hideBarForKeyboard()) return
    Surface(color = AppColors.Surface, modifier = modifier.fillMaxWidth()) {
        Column {
            Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Divider))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpace.Md),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(totalLabel, fontSize = AppType.Sm, color = AppColors.TextMuted)
                    Text(total, fontSize = AppType.Lg, fontWeight = FontWeight.Bold, color = AppColors.Primary, maxLines = 1)
                }
                PrimaryButton(
                    text = actionLabel,
                    onClick = onAction,
                    loading = loading,
                    loadingText = loadingText,
                    enabled = enabled,
                    // Nút rộng hơn cột tổng: máy nhỏ + chữ to từng làm "Xác nhận thanh toán" xuống 2 dòng (dogfood mobile vòng 3).
                    modifier = Modifier.weight(1.4f),
                )
            }
        }
    }
}

// ── C22 Dải thông báo ──────────────────────────────────────────────────────────

/**
 * C22: khối bo `--radius`, icon + tiêu đề + một đến hai dòng chữ.
 * Thông tin / thành công: nền primary-soft, tiêu đề primary · cảnh báo / thất bại ([warning]): nền surface, viền + tiêu đề danger.
 */
@Composable
fun NoticeBanner(
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    warning: Boolean = false,
    glyph: String = if (warning) "!" else "i",
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(AppShape.Radius)
    Row(
        modifier
            .fillMaxWidth()
            .background(if (warning) AppColors.Surface else AppColors.PrimarySoft, shape)
            .then(if (warning) Modifier.border(1.dp, AppColors.Danger, shape) else Modifier)
            .padding(AppSpace.Md),
        horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm),
    ) {
        val accent = if (warning) AppColors.Danger else AppColors.Primary
        val vector = when (glyph) {
            "i" -> Lucide.Info
            "!" -> Lucide.TriangleAlert
            "✓" -> Lucide.CircleCheck
            else -> null
        }
        if (vector != null) {
            Icon(vector, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
        } else {
            Box(Modifier.size(24.dp).border(1.5.dp, accent, CircleShape), contentAlignment = Alignment.Center) {
                Text(glyph, fontSize = AppType.Sm, fontWeight = FontWeight.Bold, color = accent)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
            Text(
                title,
                fontSize = AppType.Base,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                modifier = Modifier.semantics { heading() }
            )
            if (message != null) Text(message, fontSize = AppType.Sm, color = AppColors.Text)
            content?.invoke(this)
        }
    }
}

// ── C12 lớp phủ chờ ────────────────────────────────────────────────────────────

/** C12 biến thể lớp phủ chờ không đóng được: vòng quay + hai dòng chữ ("Đang kiểm tra chỗ ngồi..."). */
@Composable
fun WaitingOverlay(title: String, message: String) {
    AppDialog(onDismiss = {}, dismissible = false) {
        Column(
            Modifier.widthIn(min = 260.dp).padding(AppSpace.Lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpace.Sm),
        ) {
            CircularProgressIndicator(color = AppColors.Primary, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
            Spacer(Modifier.height(AppSpace.Xs))
            Text(title, fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text(message, fontSize = AppType.Sm, color = AppColors.TextMuted, textAlign = TextAlign.Center)
        }
    }
}

// ── Tiêu đề khối trong thẻ ─────────────────────────────────────────────────────

/** Tiêu đề một khối trong thẻ (S15/S16/S18): `--text-lg` đậm. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold, modifier = modifier.semantics { heading() })
}

/** Hàng nhãn – giá trị hai cột (thông tin đặt vé, liên hệ). */
@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier) {
    // Cột nhãn co theo tỉ lệ + khoảng cách: nhãn dài ("Phương thức thanh toán") từng dính vào giá trị (dogfood vòng 3).
    Row(modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
        Text(label, fontSize = AppType.Sm, color = AppColors.TextMuted, modifier = Modifier.weight(0.42f))
        Text(value, fontSize = AppType.Base, modifier = Modifier.weight(0.58f))
    }
}

/** Nền màn full (dùng khi cần ép màu nền trang). */
@Composable
fun ScreenBackground(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(AppColors.Bg)) { content() }
}
