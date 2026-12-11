@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.b2b.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

// Vòng 5 (DECISIONS pha I vòng 5): khuôn danh sách / chi tiết dùng chung cho `feature/customer` · `finance` ·
// `paymentconfig` + C23–C25. Chỉ thêm (additive) — màn vòng 1–4 không đổi.

// ── C23 Ô thống kê ─────────────────────────────────────────────────────────────

/** Một ô C23: [value] null = đang tải (khung skeleton); chuỗi BE hiện nguyên. [icon] (vòng 10): icon trong ô tint như web. */
data class StatTile(
    val label: String,
    val value: String?,
    val valueColor: Color = Color.Unspecified,
    val icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
)

/**
 * C23 lưới ô thống kê (vòng 10, theo web bản mobile): hai ô một hàng (ô lẻ cuối tràn cả hàng; màn rộng ≥ 600dp bốn ô một hàng) thay
 * cho hàng cuộn ngang giấu ô. Mỗi ô: [icon trong ô tint theo màu số] + nhãn in hoa nhỏ, số `--text-lg` đậm bên dưới (đủ chỗ cho
 * "309.563.000 đ" ở 360dp).
 */
@Composable
fun StatTilesRow(tiles: List<StatTile>, modifier: Modifier = Modifier) {
    // Màn thấp (xoay ngang) hoặc bàn phím đang mở: lưới ô thống kê không cuộn theo danh sách sẽ ăn hết chỗ của dòng
    // dữ liệu → ẩn (dogfood mobile vòng 5: S27 xoay ngang không còn dòng nào). Số liệu vẫn còn khi về dọc / cất phím.
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    if (cfg.screenHeightDp < COMPACT_HEIGHT_DP || WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0) return
    val perRow = if (cfg.screenWidthDp >= WideBreakpoint.value) 4 else 2
    Column(
        modifier.fillMaxWidth().padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm),
        verticalArrangement = Arrangement.spacedBy(AppSpace.Sm),
    ) {
        tiles.chunked(perRow).forEach { row ->
            // Cả hàng dùng CHUNG một cỡ chữ số: ô nào tràn hạ cỡ thì cả hàng hạ theo, không còn số cao thấp lệch nhau
            // (vòng 13 AC-5g, dogfood mobile #9).
            val shared = androidx.compose.runtime.remember(row.map { it.value }) {
                androidx.compose.runtime.mutableStateOf(AppType.Lg)
            }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                row.forEach { t ->
                    StatTileCard(t, Modifier.weight(1f).fillMaxHeight(), shared.value) { next ->
                        if (next.value < shared.value.value) shared.value = next
                    }
                }
                // Hàng lẻ ở màn hẹp: ô cuối tràn hết hàng (web: ô "VIP" rộng cả hàng) — hàng bốn ô giữ cột trống.
                if (perRow == 4) repeat(perRow - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** Icon mặc định của ô thống kê theo từ khoá trong nhãn (web mỗi ô một icon); nơi gọi truyền `icon` thì thắng. */
private fun statIconFor(label: String): androidx.compose.ui.graphics.vector.ImageVector {
    val l = label.lowercase()
    return when {
        "điểm" in l && "thưởng" in l -> Lucide.Gift
        "điểm" in l -> Lucide.Star
        "doanh nghiệp" in l -> Lucide.Building2
        "chiết khấu" in l -> Lucide.Percent
        "doanh thu" in l || "tổng thu" in l -> Lucide.TrendingUp
        "hoạt động" in l -> Lucide.TrendingUp
        "đại lý" in l -> Lucide.Store
        "khách" in l || "thành viên" in l -> Lucide.Users
        "nhóm" in l -> Lucide.Layers
        "đơn" in l -> Lucide.ClipboardList
        "số dư" in l -> Lucide.Wallet
        "hạn mức" in l -> Lucide.CreditCard
        "xuất" in l -> Lucide.Ticket
        "nạp" in l -> Lucide.ArrowDownToLine
        "rút" in l -> Lucide.ArrowUpFromLine
        "phương thức" in l -> Lucide.CreditCard
        "tạm dừng" in l || "chờ" in l -> Lucide.Clock
        "thành công" in l -> Lucide.CircleCheck
        "lỗi" in l -> Lucide.CircleAlert
        "thanh toán" in l -> Lucide.Banknote
        "giao dịch" in l -> Lucide.Receipt
        else -> Lucide.Layers
    }
}

@Composable
private fun StatTileCard(
    t: StatTile,
    modifier: Modifier,
    valueSize: androidx.compose.ui.unit.TextUnit,
    onShrink: (androidx.compose.ui.unit.TextUnit) -> Unit
) {
    val accent = if (t.valueColor == Color.Unspecified) AppColors.Primary else t.valueColor
    val icon = t.icon ?: statIconFor(t.label)
    // Icon trái, nhãn + số xếp dọc bên phải (như ô thống kê của web) — thấp hơn bố cục icon-trên: đầu danh sách ghim không ăn nửa màn.
    Row(
        modifier.appShadow(RoundedCornerShape(AppShape.RadiusLg))
            .background(AppColors.Surface, RoundedCornerShape(AppShape.RadiusLg))
            .padding(horizontal = AppSpace.Sm + AppSpace.Xs, vertical = AppSpace.Sm + AppSpace.Xs)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm + AppSpace.Xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).background(accent.copy(alpha = 0.12f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.material3.Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                t.label.uppercase(),
                fontSize = AppType.Sm,
                color = AppColors.TextMuted,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.3.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (t.value == null) {
                SkeletonBox(Modifier.width(72.dp).height(20.dp))
            } else {
                val v = t.value.ifBlank { "—" }
                // Số tiền dài ("309.563.000 đ") tự hạ cỡ chữ từng bậc tới khi vừa ô nửa màn, không cắt "…" (dogfood mobile vòng 10 #6).
                Text(
                    v,
                    fontSize = valueSize,
                    fontWeight = FontWeight.Bold,
                    // Web tô màu số theo ý nghĩa (tổng xanh, doanh thu xanh lá, điểm cam) — truyền token ở nơi gọi (vòng 9).
                    color = if (t.valueColor == Color.Unspecified) AppColors.Text else t.valueColor,
                    maxLines = 1,
                    softWrap = false,
                    onTextLayout = { r ->
                        if (r.hasVisualOverflow && valueSize.value > MIN_STAT_SP) {
                            onShrink(
                                (valueSize.value * 0.92f).sp
                            )
                        }
                    },
                )
            }
        }
    }
}

/** Cỡ chữ tối thiểu số trong ô thống kê khi tự hạ cỡ (chữ hệ thống 1.5 + 360dp cần xuống tới ~7sp để đủ "35.000.000 đ" — vòng 11, dogfood mobile #8). */
private const val MIN_STAT_SP = 7f

/** Dưới ngưỡng này (dp) coi là màn thấp — điện thoại xoay ngang. */
private const val COMPACT_HEIGHT_DP = 480

// ── C24 Công tắc ───────────────────────────────────────────────────────────────

/** C24 công tắc 40×24 (vùng chạm 48dp): rãnh border / primary khi bật; [busy] mờ 50% không bấm; [enabled]=false khoá. */
@Composable
fun AppSwitch(
    checked: Boolean,
    onToggle: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    val active = enabled && !busy
    Box(
        modifier.size(48.dp).alpha(if (active) 1f else 0.5f)
            .clickable(enabled = active, role = Role.Switch, onClick = onToggle)
            .semantics {
                contentDescription = label
                stateDescription = if (checked) "Bật" else "Tắt"
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.width(40.dp).height(24.dp).background(if (checked) AppColors.Primary else AppColors.Border, CircleShape)
                .padding(3.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.size(18.dp).background(AppColors.Surface, CircleShape))
        }
    }
}

// ── C25 Vùng chọn ảnh ──────────────────────────────────────────────────────────

/**
 * C25: khung đứt `--color-border` cao 120dp, "Chạm để chọn ảnh"; có ảnh → xem trước + "Xóa ảnh";
 * [uploading] → vòng quay + "Đang tải ảnh..."; [error] → viền danger + câu lỗi. [preview] null mà [hasImage] = ảnh cũ chưa tải về máy.
 */
@Composable
fun ImagePickerBox(
    label: String,
    preview: ImageBitmap?,
    hasImage: Boolean,
    uploading: Boolean,
    error: String?,
    onPick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    imageNote: String? = null,
) {
    val borderColor = if (error != null) AppColors.Danger else AppColors.Border
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
        FormLabel(label)
        Box(
            Modifier.fillMaxWidth().height(120.dp)
                .drawBehind {
                    drawRoundRect(
                        color = borderColor,
                        style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))),
                        cornerRadius = CornerRadius(AppShape.Radius.toPx()),
                    )
                }
                .clickable(enabled = !uploading, role = Role.Button, onClickLabel = "Chọn ảnh", onClick = onPick),
            contentAlignment = Alignment.Center,
        ) {
            when {
                uploading -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)
                ) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = AppColors.Primary, strokeWidth = 2.dp)
                    Text("Đang tải ảnh...", fontSize = AppType.Base, color = AppColors.TextMuted)
                }
                preview != null -> Image(
                    preview,
                    contentDescription = label,
                    Modifier.fillMaxSize().padding(AppSpace.Xs),
                    contentScale = ContentScale.Fit
                )
                hasImage -> Text(
                    imageNote ?: "Đã có ảnh — chạm để đổi",
                    fontSize = AppType.Base,
                    color = AppColors.Text,
                    textAlign = TextAlign.Center
                )
                else -> Text("Chạm để chọn ảnh", fontSize = AppType.Base, color = AppColors.TextMuted)
            }
        }
        if (error != null) InlineError(error)
        if ((preview != null || hasImage) && !uploading) LinkButton("Xóa ảnh", onClear)
    }
}

// ── Khuôn danh sách ────────────────────────────────────────────────────────────

/** Chú thích nhỏ màu muted. */
@Composable
fun MutedText(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    Text(text, modifier, fontSize = AppType.Sm, color = AppColors.TextMuted, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** Dòng nhãn – giá trị (vòng 10, như web: nhãn muted cột trái, giá trị căn trái cột phải, xuống dòng được); [onValueClick] → giá trị màu primary, chạm được. */
@Composable
fun LabelValue(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    valueColor: Color = AppColors.Text,
    onValueClick: (() -> Unit)? = null,
) {
    // Giá trị chạm được (SĐT) cao ≥48dp và nhãn căn giữa theo nó — trước 32dp, đo 44dp (vòng 9, S28).
    val tappable = onValueClick != null && value?.isNotBlank() == true
    Row(
        // Vòng 11 AC-6 (QC N-12): mọi dòng cao ≥48dp như nhau (dòng có giá trị chạm được từng cao hơn 8dp → nhịp dọc lệch).
        modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            Modifier.weight(0.8f).padding(vertical = AppSpace.Xs),
            fontSize = AppType.Base,
            color = AppColors.TextMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        val v = value?.takeIf { it.isNotBlank() } ?: "—"
        Text(
            v,
            Modifier.weight(1.2f).let {
                if (onValueClick != null && value?.isNotBlank() == true) {
                    it.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onValueClick)
                        .wrapContentHeight(Alignment.CenterVertically)
                } else {
                    it.padding(vertical = AppSpace.Xs)
                }
            },
            fontSize = AppType.Base,
            color = if (onValueClick != null && value?.isNotBlank() == true) AppColors.Primary else valueColor,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Start,
        )
    }
}

/** Ô tìm (C2) trên nền surface + dòng gợi ý dưới ô. */
@Composable
fun SearchBox(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().background(AppColors.Surface).padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm)) {
        AppTextField(
            label = "",
            value = value,
            onValueChange = onChange,
            placeholder = placeholder,
            imeAction = ImeAction.Search,
            clearable = true
        )
    }
}

/**
 * Hàng chip cuộn ngang (C10) trên nền surface. Còn chip khuất bên phải → mờ dần ở mép phải (dấu "còn nữa", vòng 7 AC-4).
 */
@Composable
fun ChipRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val scroll = rememberScrollState()
    Row(
        modifier.fillMaxWidth().background(AppColors.Surface)
            .drawWithContent {
                drawContent()
                if (scroll.canScrollForward) {
                    val w = 28.dp.toPx()
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, AppColors.Surface),
                            startX = size.width - w,
                            endX = size.width,
                        ),
                        topLeft = androidx.compose.ui.geometry.Offset(size.width - w, 0f),
                        size = androidx.compose.ui.geometry.Size(w, size.height),
                    )
                }
            }
            .horizontalScroll(scroll)
            .padding(start = AppSpace.Md, end = AppSpace.Md, bottom = AppSpace.Sm),
        horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Dòng danh sách (C3) bấm được + kẻ divider. */
@Composable
fun ListRow(onClick: (() -> Unit)?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().background(AppColors.Surface)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content,
    )
    HorizontalDivider(color = AppColors.Divider)
}

/** Tiêu đề dòng: chữ `--text-lg` đậm + các huy hiệu bên phải. */
@Composable
fun RowTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    // FlowRow: tên dài đủ một dòng thì huy hiệu xuống hàng — không ép tên còn 123px rồi cắt "CO N…" (dogfood mobile vòng 5).
    androidx.compose.foundation.layout.FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text.ifBlank { "—" },
            Modifier.padding(end = AppSpace.Xs),
            fontSize = AppType.Lg,
            fontWeight = FontWeight.SemiBold,
            color = AppColors.Text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        trailing()
    }
}

/** 4 thẻ skeleton giữ chỗ khi danh sách đang tải. */
@Composable
fun SkeletonList(modifier: Modifier = Modifier, count: Int = 4) {
    Column(modifier.fillMaxSize().padding(AppSpace.Md), verticalArrangement = Arrangement.spacedBy(AppSpace.Md)) {
        repeat(count) {
            AppCard {
                SkeletonBox(Modifier.fillMaxWidth(0.5f).height(18.dp))
                SkeletonBox(Modifier.fillMaxWidth().height(14.dp))
                SkeletonBox(Modifier.fillMaxWidth(0.7f).height(14.dp))
            }
        }
    }
}

/** Khuôn rỗng / lỗi trong vùng cuộn được — để "kéo xuống tải lại" vẫn chạy khi danh sách trống. */
@Composable
fun PullableBox(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), content = content)
}

/** Chân danh sách phân trang: đang tải thêm · lỗi + Thử lại · hết. */
@Composable
fun PagingFooter(loadingMore: Boolean, moreError: Boolean, hasMore: Boolean, endText: String, onRetry: () -> Unit) {
    when {
        loadingMore -> SkeletonBox(Modifier.padding(AppSpace.Md).fillMaxWidth().height(56.dp))
        moreError -> Column(Modifier.fillMaxWidth().padding(AppSpace.Md), horizontalAlignment = Alignment.CenterHorizontally) {
            MutedText("Không tải được thêm")
            LinkButton("Thử lại", onRetry)
        }
        !hasMore -> Column(Modifier.fillMaxWidth().padding(AppSpace.Md), horizontalAlignment = Alignment.CenterHorizontally) {
            MutedText(endText)
        }
    }
}

/** Cuộn tới 3 dòng cuối → [onEnd] (`ARCHITECTURE.md §6` "tải thêm trang"). */
@Composable
fun LoadMoreEffect(state: LazyListState, onEnd: () -> Unit) {
    val nearEnd by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(state) { snapshotFlow { nearEnd }.collect { if (it) onEnd() } }
}

/**
 * Thanh hành động đáy (nền surface, kẻ trên) cho form / chi tiết: một hoặc hai nút. [onCancel] (vòng 10, như chân hộp thoại của
 * web): thêm nút "Hủy" viền bên trái, nút chính nhận nửa còn lại.
 */
@Composable
fun ActionBar(modifier: Modifier = Modifier, onCancel: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    if (hideBarForKeyboard()) return
    Column(modifier.fillMaxWidth().background(AppColors.Surface)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Divider))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm),
            horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Chữ ≥ 1.15: nút chính cần cả hàng (không xuống hai dòng); ‹ ở thanh tiêu đề vẫn là lối thoát.
            if (onCancel != null && androidx.compose.ui.platform.LocalConfiguration.current.fontScale <= 1.15f) {
                OutlineButton("Hủy", onCancel, Modifier.weight(0.7f), color = AppColors.TextMuted)
            }
            content()
        }
    }
}

/** Màn thấp (xoay ngang điện thoại): dưới 480dp chiều cao — thanh đáy chiếm chỗ của danh sách (vòng 8 AC-3). */
@Composable
fun isCompactHeight(): Boolean = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480

/**
 * Nút "Thêm" của danh sách: màn cao → thanh đáy [ActionBar]; màn thấp (ngang) → nút nổi góc phải dưới, không chiếm chỗ danh sách.
 * Đặt trong [Column] của màn **và** gọi [AddFab] ở một [Box] bao ngoài — xem hai cách dùng ở S27 / S52.
 */
@Composable
fun AddFab(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (hideBarForKeyboard()) return
    androidx.compose.material3.ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier.padding(AppSpace.Md),
        containerColor = AppColors.Primary,
        contentColor = AppColors.OnPrimary,
        shape = RoundedCornerShape(AppShape.Radius),
    ) { Text(text, fontSize = AppType.Base, fontWeight = FontWeight.SemiBold) }
}

/** Nút nguy hiểm (C8 đỏ, viền): "Xóa". */
@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    androidx.compose.material3.OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = AppShape.ButtonHeight),
        shape = RoundedCornerShape(AppShape.FieldRadius),
        border = BorderStroke(1.dp, if (enabled) AppColors.Danger else AppColors.Divider),
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = AppColors.Danger),
    ) { Text(text, fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold) }
}

/** Chấm màu tròn (màu nhóm khách hàng — dữ liệu BE, không phải token). */
@Composable
fun ColorDot(color: Color, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 12.dp, selected: Boolean = false) {
    // Chọn = viền primary 2dp + dấu tick như C27 (S63 / S66) — một kiểu chọn màu trong app (dogfood picky vòng 10 #11).
    Box(
        modifier.size(size).background(color, CircleShape)
            .let { if (selected) it.border(2.dp, AppColors.Primary, CircleShape) else it },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            androidx.compose.material3.Icon(
                Lucide.Check,
                contentDescription = null,
                tint = AppColors.OnPrimary,
                modifier = Modifier.size(size * 0.6f),
            )
        }
    }
}

// ── Ngày ───────────────────────────────────────────────────────────────────────

object DmyDate {
    private val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val strict = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)

    fun format(d: LocalDate): String = d.format(fmt)

    /** `dd/mm/yyyy` STRICT (31/02 → null). */
    fun parse(text: String): LocalDate? = runCatching { LocalDate.parse(text.trim(), strict) }.getOrNull()

    /** Chữ số `ddMMyyyy` → `dd/mm/yyyy` (ô [AppDateField] lưu chữ số). */
    fun mask(raw: String): String {
        val d = raw.filter(Char::isDigit).take(8)
        return buildString {
            d.forEachIndexed { i, c ->
                if (i == 2 || i == 4) append('/')
                append(c)
            }
        }
    }

    fun parseDigits(raw: String): LocalDate? = parse(mask(raw))

    fun digits(d: LocalDate?): String = d?.let(::format).orEmpty().filter(Char::isDigit)

    /** Nhãn nút ngày: "{prefix}: dd/mm/yyyy – dd/mm/yyyy" hoặc [prefix] khi chưa chọn. */
    fun rangeLabel(prefix: String, from: LocalDate?, to: LocalDate?): String {
        if (from == null && to == null) return prefix
        // Cùng năm: bỏ năm ở đầu trái ("01/10 – 06/10/2026") để chip không dài hơn màn hình (dogfood picky vòng 10).
        val short = DateTimeFormatter.ofPattern("dd/MM")
        val left = from?.let { if (to != null && it.year == to.year) it.format(short) else format(it) } ?: "…"
        return "$prefix: $left – ${to?.let(::format) ?: "…"}"
    }
}

/** Tấm khoảng ngày (C12 + 2 ô chọn ngày C28 mở lịch), "Xóa" + "Áp dụng" — S34, S37, S40, S43, S50. */
@Composable
fun DateRangePickerSheet(
    title: String,
    from: LocalDate?,
    to: LocalDate?,
    onApply: (LocalDate?, LocalDate?) -> Unit,
    onDismiss: () -> Unit,
) {
    var f by rememberSaveable { mutableStateOf(DmyDate.digits(from)) }
    var t by rememberSaveable { mutableStateOf(DmyDate.digits(to)) }
    var errTo by rememberSaveable { mutableStateOf<String?>(null) }
    val fromDate = DmyDate.parseDigits(f)
    val toDate = DmyDate.parseDigits(t)
    val minDate = LocalDate.of(2000, 1, 1)
    val maxDate = LocalDate.of(LocalDate.now().year + 1, 12, 31)
    AppBottomSheet(
        title = title,
        onDismiss = onDismiss,
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                OutlineButton("Xóa", { onApply(null, null) }, Modifier.weight(1f))
                PrimaryButton(
                    "Áp dụng",
                    {
                        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
                            errTo = "Đến ngày phải sau hoặc bằng từ ngày"
                        } else {
                            onApply(fromDate, toDate)
                        }
                    },
                    Modifier.weight(1f),
                )
            }
        },
    ) {
        // Lịch chặn ngày lệch thứ tự: "Từ" không quá "Đến" đã chọn, "Đến" không trước "Từ".
        AppDateField("Từ ngày", f, {
            f = it
            errTo = null
        }, minDate = minDate, maxDate = toDate ?: maxDate)
        AppDateField("Đến ngày", t, {
            t = it
            errTo = null
        }, error = errTo, minDate = fromDate ?: minDate, maxDate = maxDate)
        Box(Modifier.height(AppSpace.Sm))
    }
}

/** Tấm chọn một mục (C12): danh sách dòng chọn, "Tất cả" tuỳ chọn, trạng thái tải / lỗi + Thử lại. */
@Composable
fun <T> PickerSheet(
    title: String,
    options: List<T>?,
    label: (T) -> String,
    selected: (T) -> Boolean,
    onPick: (T?) -> Unit,
    onDismiss: () -> Unit,
    allLabel: String? = null,
    failed: Boolean = false,
    onRetry: () -> Unit = {},
    emptyText: String = "Không có lựa chọn nào.",
) {
    AppBottomSheet(title = title, onDismiss = onDismiss) {
        when {
            failed -> {
                InlineError("Không tải được danh sách.")
                LinkButton("Thử lại", onRetry)
            }
            options == null -> repeat(3) { SkeletonBox(Modifier.fillMaxWidth().height(36.dp)) }
            else -> {
                if (allLabel != null) PickRow(allLabel, options.none(selected)) { onPick(null) }
                if (options.isEmpty() && allLabel == null) MutedText(emptyText)
                options.forEach { o -> PickRow(label(o), selected(o)) { onPick(o) } }
            }
        }
        Box(Modifier.height(AppSpace.Sm))
    }
}

@Composable
private fun PickRow(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = AppShape.ControlHeight)
            .background(if (selected) AppColors.PrimarySoft else Color.Transparent, RoundedCornerShape(AppShape.Radius))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = AppSpace.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            Modifier.weight(1f),
            fontSize = AppType.Base,
            color = if (selected) AppColors.Primary else AppColors.Text,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
        if (selected) Icon(Lucide.Check, contentDescription = "Đã chọn", tint = AppColors.Primary, modifier = Modifier.size(20.dp))
    }
}
