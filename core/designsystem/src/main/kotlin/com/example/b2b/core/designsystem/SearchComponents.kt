package com.example.b2b.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// ── C10 Chip / nút chọn ────────────────────────────────────────────────────────

/** C10: chưa chọn · đã chọn (nền primary-soft, chữ + viền primary, đậm) · bị khoá (mờ 50%) · có dòng phụ. */
@Composable
fun AppChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    subLabel: String? = null,
    /** Icon đứng trước chữ (vòng 10: nút chọn loại như web — Cá nhân / Doanh nghiệp); thay dấu tick khi đã chọn. */
    icon: ImageVector? = null,
) {
    Column(
        modifier
            // Vòng 9: chip nhìn cao 36dp nhưng vùng chạm đo được 44-45dp -> khung bố cục tối thiểu 48dp (như chip M3: nhìn 32, chạm 48).
            .minimumInteractiveComponentSize()
            .alpha(if (enabled) 1f else 0.5f)
            .heightIn(min = if (subLabel == null) CHIP_HEIGHT else AppShape.ControlHeight + AppSpace.Sm)
            .background(if (selected) AppColors.PrimarySoft else AppColors.Surface, RoundedCornerShape(AppShape.Radius))
            .border(1.dp, if (selected) AppColors.Primary else AppColors.Border, RoundedCornerShape(AppShape.Radius))
            .clickable(enabled = enabled, role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // Đã chọn: viền + nền soft + tick (AC-4 — chip mặc định không còn trông như chưa chọn).
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (selected) AppColors.Primary else AppColors.TextMuted,
                    modifier = Modifier.size(16.dp)
                )
            } else if (selected) {
                Icon(Lucide.Check, contentDescription = null, tint = AppColors.Primary, modifier = Modifier.size(16.dp))
            }
            Text(
                label,
                fontSize = AppType.Base,
                color = if (selected) AppColors.Primary else AppColors.Text,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
            )
        }
        if (subLabel != null) {
            Text(subLabel, fontSize = AppType.Sm, color = if (selected) AppColors.Primary else AppColors.TextMuted, maxLines = 1)
        }
    }
}

private val CHIP_HEIGHT = 36.dp

// ── C13 Bộ đếm ─────────────────────────────────────────────────────────────────

/** C13: nhãn + chú thích tuổi · − · số · + (nút 44dp); chạm ngưỡng → nút mờ 50%, không bấm được. */
@Composable
fun AppCounter(
    label: String,
    hint: String,
    value: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    canMinus: Boolean,
    canPlus: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth().heightIn(min = AppShape.ControlHeight + AppSpace.Sm), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = AppType.Base, fontWeight = FontWeight.SemiBold)
            Text(hint, fontSize = AppType.Sm, color = AppColors.TextMuted)
        }
        CounterButton("−", "Giảm $label", canMinus, onMinus)
        Text(
            value.toString(),
            modifier = Modifier.width(40.dp).semantics { contentDescription = "$label: $value" },
            textAlign = TextAlign.Center,
            fontSize = AppType.Lg,
            fontWeight = FontWeight.SemiBold,
        )
        CounterButton("+", "Tăng $label", canPlus, onPlus)
    }
}

@Composable
private fun CounterButton(glyph: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(AppShape.ControlHeight)
            .alpha(if (enabled) 1f else 0.5f)
            .border(1.dp, if (enabled) AppColors.Primary else AppColors.Border, RoundedCornerShape(AppShape.Radius))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, fontSize = AppType.Xl, color = if (enabled) AppColors.Primary else AppColors.TextMuted)
    }
}

// ── C14 Ô tick ─────────────────────────────────────────────────────────────────

/** C14: ô vuông 20dp, tick nền primary; cả dòng cao 44dp bấm được · bị khoá. */
@Composable
fun AppCheckRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailing: String? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = AppShape.ControlHeight)
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(enabled = enabled, role = Role.Checkbox, onClick = onToggle)
            .semantics { stateDescription = if (checked) "Đã chọn" else "Chưa chọn" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm),
    ) {
        Box(
            Modifier
                .size(20.dp)
                .background(if (checked) AppColors.Primary else AppColors.Surface, RoundedCornerShape(4.dp))
                .border(1.dp, if (checked) AppColors.Primary else AppColors.Border, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(Lucide.Check, contentDescription = null, tint = AppColors.OnPrimary, modifier = Modifier.size(14.dp))
        }
        Text(label, fontSize = AppType.Base, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, fontSize = AppType.Sm, color = AppColors.TextMuted)
    }
}

// ── C15 Thanh tab trong màn ────────────────────────────────────────────────────

/** C15: chữ `--text-base`, gạch chân primary 2dp ở tab đang mở. */
@Composable
fun AppTabs(tabs: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().background(AppColors.Surface)) {
        Row(Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { i, label ->
                val on = i == selectedIndex
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = AppShape.ControlHeight)
                        .clickable(role = Role.Tab, onClick = { onSelect(i) })
                        .semantics { selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(
                        label,
                        modifier = Modifier.padding(vertical = AppSpace.Sm),
                        fontSize = AppType.Base,
                        color = if (on) AppColors.Primary else AppColors.Text,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    Box(Modifier.fillMaxWidth().height(2.dp).background(if (on) AppColors.Primary else Color.Transparent))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Divider))
    }
}

// ── C16 Huy hiệu / tag ─────────────────────────────────────────────────────────

/**
 * C16 (vòng 7: năm biến thể theo web `StatusCell`): thông tin · thành công · chờ · thất bại · trung tính — nền soft, không viền.
 * [warning] = tương thích mã cũ (vòng 1–6): `true` → [TagKind.Failed]; [kind] khác null thì thắng. Chữ trạng thái → [statusKind].
 */
@Composable
fun AppTag(
    text: String,
    modifier: Modifier = Modifier,
    warning: Boolean = false,
    kind: TagKind? = null,
    /** Icon vector 12dp đứng trước chữ, cùng màu chữ (vd. [Lucide.Check] / [Lucide.X] thay cho ký tự ✓ / ✕ — vòng 8, AC-4). */
    icon: ImageVector? = null,
    /** Mô tả cho trình đọc màn hình khi có [icon] (icon không tự đọc được). */
    iconDescription: String? = null,
) {
    val k = kind ?: if (warning) TagKind.Failed else TagKind.Info
    val (bg, fg) = when (k) {
        TagKind.Info -> AppColors.PrimarySoft to AppColors.Primary
        TagKind.Success -> AppColors.SuccessSoft to AppColors.Success
        TagKind.Pending -> AppColors.WarningSoft to AppColors.Warning
        TagKind.Failed -> AppColors.DangerSoft to AppColors.Danger
        TagKind.Neutral -> AppColors.Skeleton to AppColors.Text // 8.6:1 (muted trên skeleton chỉ 3.86:1, vòng 9)
    }
    if (icon == null) {
        Text(
            text,
            modifier = modifier
                .background(bg, RoundedCornerShape(AppShape.Radius))
                .padding(horizontal = AppSpace.Sm, vertical = 2.dp),
            fontSize = AppType.Sm,
            color = fg,
            fontWeight = FontWeight.Medium,
        )
    } else {
        Row(
            modifier
                .background(bg, RoundedCornerShape(AppShape.Radius))
                .padding(horizontal = AppSpace.Sm, vertical = 2.dp)
                .semantics(mergeDescendants = true) { iconDescription?.let { contentDescription = it } },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs),
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(12.dp))
            Text(text, fontSize = AppType.Sm, color = fg, fontWeight = FontWeight.Medium)
        }
    }
}

/** Huy hiệu trạng thái: màu theo chữ hiển thị như `StatusCell` của web ([statusKind]). */
@Composable
fun StatusTag(text: String, modifier: Modifier = Modifier) = AppTag(text, modifier, kind = statusKind(text))

// ── C11 Thẻ chuyến bay ─────────────────────────────────────────────────────────

/**
 * C11: hãng + số hiệu · giờ đi – thời lượng / điểm dừng – giờ đến · hành lý · tag · giá đậm + "/ khách"
 * · nút hành động. `price == null` → biến thể rút gọn không giá (S13, S14). `selected` → viền primary 2dp.
 */
@Composable
fun FlightCardLayout(
    airline: String,
    flightNumber: String,
    depTime: String,
    arrTime: String,
    depCode: String,
    arrCode: String,
    middleTop: String,
    middleBottom: String,
    modifier: Modifier = Modifier,
    extra: String? = null,
    tags: List<Pair<String, Boolean>> = emptyList(),
    price: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(AppShape.RadiusLg)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .appShadow(shape)
            .then(if (selected) Modifier.border(BorderStroke(2.dp, AppColors.Primary), shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        shape = shape,
        color = AppColors.Surface,
    ) {
        Column(Modifier.padding(AppSpace.Md), verticalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                Text(
                    airline,
                    modifier = Modifier.weight(1f, fill = false),
                    fontSize = AppType.Base,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(flightNumber, fontSize = AppType.Sm, color = AppColors.TextMuted, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TimeBlock(depTime, depCode, Alignment.Start)
                Column(Modifier.weight(1f).padding(horizontal = AppSpace.Sm), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(middleTop, fontSize = AppType.Sm, color = AppColors.TextMuted, maxLines = 1)
                    Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Divider))
                    Text(middleBottom, fontSize = AppType.Sm, color = AppColors.TextMuted, maxLines = 1)
                }
                TimeBlock(arrTime, arrCode, Alignment.End)
            }
            if (extra != null) Text(extra, fontSize = AppType.Sm, color = AppColors.TextMuted)
            if (tags.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                    tags.forEach { (text, warn) -> AppTag(text, warning = warn) }
                }
            }
            if (price != null || actionLabel != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (price != null) {
                        Text(price, fontSize = AppType.Lg, fontWeight = FontWeight.Bold, color = AppColors.Primary)
                        Text(" / khách", fontSize = AppType.Sm, color = AppColors.TextMuted)
                    }
                    Spacer(Modifier.weight(1f))
                    if (actionLabel != null && onAction != null) {
                        Box(
                            Modifier
                                .heightIn(min = AppShape.ControlHeight)
                                .background(AppColors.Primary, RoundedCornerShape(AppShape.Radius))
                                .clickable(role = Role.Button, onClick = onAction)
                                .padding(horizontal = AppSpace.Md),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(actionLabel, color = AppColors.OnPrimary, fontSize = AppType.Base, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeBlock(time: String, code: String, align: Alignment.Horizontal) {
    Column(horizontalAlignment = align) {
        Text(time, fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold)
        Text(code, fontSize = AppType.Sm, color = AppColors.TextMuted)
    }
}

/** C11 đang tải: khung xám cùng chiều cao thẻ thật. */
@Composable
fun FlightCardSkeleton(modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 168.dp) {
    SkeletonBox(modifier.fillMaxWidth().height(height))
}

// ── C12 Tấm trượt đáy / hộp xác nhận ───────────────────────────────────────────

/**
 * C12 tấm trượt: surface, bo `--radius-lg` hai góc trên, nền mờ `--color-text` 40 %, tiêu đề `--text-lg`, nút đóng; cuộn được.
 * Vòng 7: cao tối đa = màn trừ thanh trạng thái (không tràn lên tai thỏ); màn thấp (xoay ngang) đưa [footer] vào vùng cuộn
 * để ô nhập không co về 0 khi bàn phím mở; tay cầm / nút đóng có nhãn tiếng Việt.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBottomSheet(
    title: String,
    onDismiss: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val screenH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    val compact = screenH < SHEET_COMPACT_HEIGHT_DP
    val density = androidx.compose.ui.platform.LocalDensity.current
    val topInset = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    // Trừ thêm 32dp cho tay cầm + lề trên của tấm: ngang không để tay cầm chui vào thanh trạng thái (dogfood mobile vòng 7).
    // Vòng 13 AC-5f: trừ thêm thanh điều hướng đáy + tay cầm (16dp) — bàn phím mở làm tấm cao tối đa, từng chui vào thanh trạng thái.
    val navBottom = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    val maxHeight = (screenH.dp - topInset - navBottom - AppSpace.Md - 48.dp).coerceAtLeast(160.dp)
    val latestDismiss = androidx.compose.runtime.rememberUpdatedState(onDismiss)
    ModalBottomSheet(
        onDismissRequest = { latestDismiss.value() },
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { target ->
                if (target == androidx.compose.material3.SheetValue.Hidden) {
                    latestDismiss.value()
                    false
                } else {
                    true
                }
            },
        ),
        shape = RoundedCornerShape(topStart = AppShape.RadiusLg, topEnd = AppShape.RadiusLg),
        containerColor = AppColors.Surface,
        scrimColor = AppColors.Scrim,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = AppSpace.Sm, bottom = AppSpace.Xs)
                    .size(width = 32.dp, height = 4.dp)
                    .background(AppColors.Border, androidx.compose.foundation.shape.CircleShape)
                    .semantics { contentDescription = "Kéo để đóng" },
            )
        },
    ) {
        // Back của hệ thống do chủ tấm quyết (đóng hẳn / hỏi "Bỏ thay đổi?") — M3 tự ẩn tấm trước khi báo, "Ở lại" sau đó để lại
        // cửa sổ ẩn nuốt mọi chạm (dogfood mobile vòng 10 #1). BackHandler trong nội dung thắng trình xử lý Back của tấm.
        androidx.activity.compose.BackHandler(enabled = true) { latestDismiss.value() }
        // imePadding: bàn phím đẩy tấm lên — xoay ngang từng che ô đang gõ + nút gửi (dogfood mobile vòng 3).
        // Trần cao theo khoảng trống THẬT của cửa sổ tấm (bàn phím có thể co cửa sổ lại), không theo cấu hình màn hình — vòng 13 AC-5f.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cap = minOf(maxHeight, this.maxHeight - topInset - 40.dp).coerceAtLeast(160.dp)
            Column(Modifier.fillMaxWidth().heightIn(max = cap).navigationBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(start = AppSpace.Md), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        fontSize = AppType.Lg,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    Box(
                        Modifier.size(48.dp).clickable(role = Role.Button, onClickLabel = "Đóng", onClick = onDismiss)
                            .semantics { contentDescription = "Đóng" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Lucide.X, contentDescription = null, tint = AppColors.TextMuted) }
                }
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = AppSpace.Md),
                    verticalArrangement = Arrangement.spacedBy(AppSpace.Sm),
                ) {
                    content()
                    if (compact && footer != null) {
                        Box(Modifier.padding(vertical = AppSpace.Sm)) { footer() }
                    }
                }
                if (!compact && footer != null) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Divider))
                    Box(Modifier.padding(AppSpace.Md)) { footer() }
                }
            }
        }
    }
}

/** Dưới ngưỡng này (dp) coi là màn thấp — điện thoại xoay ngang. */
private const val SHEET_COMPACT_HEIGHT_DP = 480

// ── C17 Thanh kéo khoảng ───────────────────────────────────────────────────────

/** C17: hai đầu, rãnh divider, đoạn chọn + núm primary, nhãn giá trị hai đầu. */
@Composable
fun AppRangeSlider(
    title: String,
    value: ClosedFloatingPointRange<Float>,
    bounds: ClosedFloatingPointRange<Float>,
    onChange: (ClosedFloatingPointRange<Float>) -> Unit,
    format: (Float) -> String,
    modifier: Modifier = Modifier,
    steps: Int = 0,
) {
    Column(modifier.fillMaxWidth()) {
        Text(title, fontSize = AppType.Base, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth()) {
            Text(format(value.start), fontSize = AppType.Sm, color = AppColors.TextMuted)
            Spacer(Modifier.weight(1f))
            Text(format(value.endInclusive), fontSize = AppType.Sm, color = AppColors.TextMuted)
        }
        // Lề hai bên: núm sát mép màn hình trúng cử chỉ Back của hệ thống (dogfood picky/edge vòng 2).
        RangeSlider(
            modifier = Modifier.padding(horizontal = AppSpace.Lg),
            value = value,
            onValueChange = onChange,
            valueRange = bounds,
            steps = steps,
            enabled = bounds.endInclusive > bounds.start,
            colors = SliderDefaults.colors(
                thumbColor = AppColors.Primary,
                activeTrackColor = AppColors.Primary,
                inactiveTrackColor = AppColors.Divider,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
        )
    }
}

// ── C5 dải ngang trên danh sách ────────────────────────────────────────────────

/** C5 biến thể dải ngang (poll lỗi / quá 90 giây): danh sách phía dưới vẫn hiện. */
@Composable
fun ErrorStrip(message: String, actionLabel: String, onAction: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .background(AppColors.Surface, RoundedCornerShape(AppShape.Radius))
            .border(1.dp, AppColors.Danger, RoundedCornerShape(AppShape.Radius))
            .padding(start = AppSpace.Md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message, fontSize = AppType.Sm, color = AppColors.Danger, modifier = Modifier.weight(1f).padding(vertical = AppSpace.Sm))
        LinkButton(actionLabel, onAction)
    }
}

// ── C4 khuôn rỗng không nút ────────────────────────────────────────────────────

/** C4 khi danh sách tra cứu không có gì để làm tiếp: icon + tiêu đề + câu, không nút (`DESIGN-SYSTEM.md §5`). */
@Composable
fun EmptyPanel(
    title: String,
    message: String?,
    modifier: Modifier = Modifier,
    glyph: String = "○",
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(AppSpace.Lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpace.Sm),
    ) {
        Box(
            Modifier.size(56.dp).background(AppColors.Skeleton, androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center
        ) {
            val vector = icon ?: iconForGlyph(glyph)
            if (vector != null) {
                Icon(vector, contentDescription = null, tint = AppColors.TextMuted, modifier = Modifier.size(28.dp))
            } else {
                Text(glyph, fontSize = AppType.Xl, color = AppColors.TextMuted)
            }
        }
        Text(title, fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (message != null) Text(message, fontSize = AppType.Base, color = AppColors.TextMuted, textAlign = TextAlign.Center)
        // Rộng tối thiểu 200dp, nới theo nhãn (chữ 1.5 không gãy hai dòng rồi cắt đáy — vòng 9).
        if (actionLabel != null) PrimaryButton(actionLabel, onAction, Modifier.widthIn(min = 200.dp).width(IntrinsicSize.Max))
    }
}

// ── C2 biến thể ô chọn (chạm mở màn / tấm / lịch) ──────────────────────────────

/** C2 chỉ-đọc: nhãn trên, ô viền `--color-border`, chạm → mở bộ chọn; sai → viền + câu lỗi danger. */
@Composable
fun SelectField(
    label: String,
    value: String?,
    placeholder: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
) {
    Column(modifier.alpha(if (enabled) 1f else 0.5f), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
        FormLabel(label)
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = AppShape.FieldHeight)
                .background(AppColors.Surface, RoundedCornerShape(AppShape.FieldRadius))
                .border(
                    if (error != null) 2.dp else 1.dp,
                    if (error != null) AppColors.Danger else AppColors.Border,
                    RoundedCornerShape(AppShape.FieldRadius)
                )
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
                .semantics { contentDescription = "$label: ${value ?: placeholder}" }
                .padding(horizontal = AppSpace.Sm + AppSpace.Xs),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                Text(
                    value ?: placeholder,
                    Modifier.weight(1f),
                    fontSize = AppType.Base,
                    color = if (value == null) AppColors.TextMuted else AppColors.Text,
                    // Màn hẹp / chữ to: xuống dòng thay vì cắt mất mã sân bay, năm (dogfood mobile vòng 2).
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // Vòng 10: mũi tên như ô chọn của web — báo chạm để mở danh sách.
                Icon(Lucide.ChevronDown, contentDescription = null, tint = AppColors.TextMuted, modifier = Modifier.size(18.dp))
            }
        }
        if (error != null) InlineError(error)
    }
}

/**
 * Lịch chọn ngày (Material 3) tô theo token; ngày ngoài `[minDate, maxDate]` bị khoá (`maxDate` null → không chặn trên,
 * bộ chọn năm dừng ở năm sau `minDate` như màn tìm vé). `initial` ngoài khoảng được kéo về mép gần nhất.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDatePickerDialog(
    initial: java.time.LocalDate,
    minDate: java.time.LocalDate,
    onPick: (java.time.LocalDate) -> Unit,
    onDismiss: () -> Unit,
    maxDate: java.time.LocalDate? = null,
) {
    val utc = java.time.ZoneOffset.UTC
    val minMillis = minDate.atStartOfDay(utc).toInstant().toEpochMilli()
    val maxMillis = maxDate?.atStartOfDay(utc)?.toInstant()?.toEpochMilli() ?: Long.MAX_VALUE
    val start = when {
        initial.isBefore(minDate) -> minDate
        maxDate != null && initial.isAfter(maxDate) -> maxDate
        else -> initial
    }
    val compactHeight = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480
    // Ngày đang chọn sống qua việc dựng lại khi xoay màn hình (lưới lịch dọc bị bóp còn 4dp khi xoay ngang giữa chừng).
    var picked by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableLongStateOf(start.atStartOfDay(utc).toInstant().toEpochMilli())
    }
    val state = androidx.compose.runtime.key(compactHeight) {
        androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = picked,
            // Ngang (< 480dp cao): lưới lịch M3 đè hàng thứ lên ngày 1–4 → dùng ô nhập ngày (vòng 8 AC-2).
            initialDisplayMode = if (compactHeight) {
                androidx.compose.material3.DisplayMode.Input
            } else {
                androidx.compose.material3.DisplayMode.Picker
            },
            yearRange = minDate.year..(maxDate?.year ?: (minDate.year + 1)),
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in minMillis..maxMillis

                override fun isSelectableYear(year: Int) = year >= minDate.year && (maxDate == null || year <= maxDate.year)
            },
        )
    }
    androidx.compose.runtime.LaunchedEffect(state.selectedDateMillis) { state.selectedDateMillis?.let { picked = it } }
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            LinkButton("Chọn", {
                state.selectedDateMillis?.let { onPick(java.time.Instant.ofEpochMilli(it).atZone(utc).toLocalDate()) }
            }, enabled = state.selectedDateMillis != null)
        },
        dismissButton = { LinkButton("Hủy", onDismiss) },
        colors = androidx.compose.material3.DatePickerDefaults.colors(containerColor = AppColors.Surface),
    ) {
        // Lịch M3 lấy ngôn ngữ từ LocalConfiguration → ép vi-VN; tiêu đề/ngày chọn tự dựng theo thang chữ token.
        val base = androidx.compose.ui.platform.LocalConfiguration.current
        val vi = android.content.res.Configuration(base).apply { setLocale(java.util.Locale("vi", "VN")) }
        val compact = base.screenHeightDp < 480
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalConfiguration provides vi) {
            androidx.compose.material3.DatePicker(
                state = state,
                showModeToggle = false,
                // Màn thấp (xoay ngang): bỏ tiêu đề + dòng ngày đã chọn — hộp chọn ngày M3 xếp chúng đè lên lưới lịch (vòng 8 AC-2).
                title = if (compact) {
                    null
                } else {
                    (
                        {
                            Text(
                                "Chọn ngày",
                                fontSize = AppType.Sm,
                                color = AppColors.TextMuted,
                                modifier = Modifier.padding(start = AppSpace.Lg, top = AppSpace.Md)
                            )
                        }
                        )
                },
                headline = if (compact) {
                    null
                } else {
                    (
                        {
                            val picked = state.selectedDateMillis?.let { java.time.Instant.ofEpochMilli(it).atZone(utc).toLocalDate() }
                            Text(
                                picked?.let { com.example.b2b.core.model.VnDate.display(it) } ?: "Chưa chọn",
                                fontSize = AppType.Xl,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = AppSpace.Lg, bottom = AppSpace.Sm),
                            )
                        }
                        )
                },
                colors = androidx.compose.material3.DatePickerDefaults.colors(
                    containerColor = AppColors.Surface,
                    selectedDayContainerColor = AppColors.Primary,
                    selectedDayContentColor = AppColors.OnPrimary,
                    todayDateBorderColor = AppColors.Primary,
                    todayContentColor = AppColors.Primary,
                ),
            )
        }
    }
}
