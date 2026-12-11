package com.example.b2b.feature.flightsearch.results

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.LogoKind
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.NoticeBanner
import com.example.b2b.core.designsystem.RemoteLogo
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.StatePanel
import com.example.b2b.core.designsystem.isCompactHeight
import com.example.b2b.core.designsystem.isNarrowLayout
import com.example.b2b.core.model.Money
import com.example.b2b.feature.flightsearch.WebBorder
import com.example.b2b.feature.flightsearch.WebBorderLight
import com.example.b2b.feature.flightsearch.WebIcons
import com.example.b2b.feature.flightsearch.WebMuted
import com.example.b2b.feature.flightsearch.WebPrimary
import com.example.b2b.feature.flightsearch.WebText
import com.example.b2b.feature.flightsearch.domain.Flight
import com.example.b2b.feature.flightsearch.domain.PollStop
import com.example.b2b.feature.flightsearch.domain.Sorting
import com.example.b2b.feature.flightsearch.domain.baggageIncluded
import com.example.b2b.feature.flightsearch.domain.baggageText
import com.example.b2b.feature.flightsearch.form.webDate

/*
 * S10 dựng theo `BookPageMobile.tsx` + `FlightSearchResults` của web (375px). Authority 2026-10-02: dp / màu hardcode
 * theo web, không qua design system. Số đo web ghi ở `context/reference/WEB-PARITY.md §5`.
 */

private val SoftBg = Color(0xFFCDE7FF) // web: bg-primary-soft-bg
private val SoftBorder = Color(0xFF78ABCD) // web: border-primary-soft-border
private val LegActive = AppColors.PrimaryPressed // web: tab chặng đang chọn
private val PageBg = Color(0xFFF2F2F2) // web: bg-bg-page

/** S10 Kết quả tìm vé (AC-3, AC-4). S11 / S12 là tấm trượt / lớp phủ trong cùng màn. */
@Composable
fun ResultsScreen(vm: ResultsViewModel, onBack: () -> Unit, onHandoff: (Handoff) -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onVisible() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onHidden() }
    LaunchedEffect(vm) { vm.handoff.collect { onHandoff(it) } }

    val q = ui.query
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(PageBg)) {
            AppTopBar("Kết quả tìm vé", "‹", "Quay lại", onBack)
            // Xoay ngang (màn thấp): thẻ tóm tắt tuyến cuộn cùng danh sách, không ghim ăn 1/3 chiều cao (vòng 12 AC-5, dogfood mobile #13).
            if (!isCompactHeight()) RouteBar(ui, onBack)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) { Body(ui, vm, onBack) }
            }
        }

        // Tấm mở TỨC THÌ: chưa có giới hạn lọc thì hiện khuôn "Đang tải…" bên trong (AC-5).
        if (ui.filterOpen) {
            FilterSheet(ui.bounds, ui.filters, ui.legList, onApply = vm::applyFilters, onDismiss = { vm.openFilter(false) })
        }
        ui.detail?.let { d -> DetailOverlay(ui, d, vm) }
        ui.pending?.let { p ->
            AppConfirmDialog(
                title = "Vé có thể không đặt được",
                message = invalidReason(p.flight) + "\n\n" + TRY_ANYWAY,
                confirmLabel = "Vẫn đặt",
                dismissLabel = "Hủy",
                onConfirm = vm::confirmPending,
                onDismiss = vm::cancelPending,
            )
        }
    }
}

private const val TRY_ANYWAY = "Bạn vẫn có thể thử đặt. Nếu xuất vé thất bại, vui lòng liên hệ CSKH để được hỗ trợ."

internal fun invalidReason(f: Flight): String {
    val dep = runCatching { java.time.LocalDateTime.parse("${f.depDate}T${f.depTime}") }.getOrNull()
    val soon = dep != null && dep.isBefore(java.time.LocalDateTime.now().plusHours(24))
    return "Lý do hệ thống không thể đặt tự động: " +
        if (soon) "Chuyến bay khởi hành trong vòng 24 giờ tới." else "Loại giá hoặc hãng bay tạm ngừng nhận đặt hôm nay."
}

/** web `MobileFlightSearchBar`: dải gradient (như trang chủ) + thẻ trắng bo 14 cao 59.6: vòng tìm, `HAN ✈ TYO`, dòng phụ, "Sửa". */
@Composable
private fun RouteBar(ui: ResultsUi, onEdit: () -> Unit) {
    val q = ui.query
    val sub = buildString {
        append(webDate(q.depart))
        if (q.roundTrip) q.ret?.let { append(" - ").append(it.dayOfMonth).append("/").append(it.monthValue) }
        append(" · ").append(q.totalPax).append(" khách · ").append(q.cabins.sortedBy { it.ordinal }.joinToString(", ") { it.label })
        // Loại vé đã chọn ở form (Lao động / Du học / Block / Charter) hiện ở thanh tóm tắt — trước đây không ghi, không biết bộ lọc loại vé có áp không (QC Q-03).
        if (q.ticketTypes.isNotEmpty()) append(" · ").append(q.ticketTypes.sortedBy { it.ordinal }.joinToString(", ") { it.label })
    }
    val base = Brush.verticalGradient(0.12f to AppColors.Primary, 0.9f to Color(0xFFF2F2F2))
    val overlay = Brush.verticalGradient(0f to AppColors.Primary, 0.45f to AppColors.Primary.copy(alpha = 0f))
    Box(Modifier.fillMaxWidth().background(base).background(overlay).padding(10.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 59.6.dp)
                .background(Color.White, RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClick = onEdit)
                .semantics { contentDescription = "Sửa tìm kiếm" }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(36.dp).background(WebPrimary.copy(alpha = 0.1f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Lucide.Search, null, tint = WebPrimary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(q.fromCode.orEmpty(), fontSize = 15.sp, lineHeight = 18.75.sp, fontWeight = FontWeight.Bold, color = WebText)
                    Icon(Lucide.Plane, null, tint = WebPrimary, modifier = Modifier.padding(horizontal = 6.dp).size(16.dp))
                    Text(q.toCode.orEmpty(), fontSize = 15.sp, lineHeight = 18.75.sp, fontWeight = FontWeight.Bold, color = WebText)
                }
                Text(
                    sub,
                    modifier = Modifier.padding(top = 2.dp),
                    fontSize = 12.sp,
                    lineHeight = 18.857.sp,
                    color = WebMuted,
                    // Chữ lớn: dòng phụ xuống dòng, không còn "Phổ t…" (vòng 11 AC-7, picky #13).
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Lucide.Pencil, null, tint = WebPrimary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Sửa", fontSize = 13.sp, lineHeight = 20.4.sp, fontWeight = FontWeight.SemiBold, color = WebPrimary)
        }
    }
}

@Composable
private fun Body(ui: ResultsUi, vm: ResultsViewModel, onEdit: () -> Unit) {
    val snap = ui.snapshot
    if (ui.stop == PollStop.EXPIRED) {
        StatePanel(
            glyph = "!",
            title = "Phiên tìm kiếm đã hết hạn",
            message = "Kết quả không còn dùng được. Tìm lại để lấy giá mới nhất.",
            actionLabel = if (ui.researching) "Đang tìm…" else "Tìm lại",
            onAction = vm::searchAgain,
        )
        return
    }
    val list = ui.filtered
    val legList = ui.legList
    val compactHeight = isCompactHeight()
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            // web: container lề 11, hàng cuối cách đáy 24.
            contentPadding = PaddingValues(start = 11.dp, end = 11.dp, top = 8.dp, bottom = 24.dp),
        ) {
            if (compactHeight) item(key = "route") { RouteBar(ui, onEdit) }
            item(key = "dates") { DateStrip(ui, vm) }
            item(key = "legs") { LegHeader(ui, vm) }
            val status = when {
                ui.researching -> "Đang tìm..."
                ui.stop == PollStop.NETWORK && legList.isEmpty() -> "Chưa tải được kết quả"
                snap == null || (!snap.isDone && legList.isEmpty()) -> "Đang tìm..."
                !snap.isDone -> "${legList.size} chuyến..."
                // Số sau lọc đứng đầu (web: "Xem 23 chuyến bay"), tổng chưa lọc xuống dòng sau — không bị cắt ở màn nhỏ (QC N-04 / N-05).
                ui.filters.activeCount > 0 -> "${list.size} chuyến bay\nlọc từ ${legList.size}"
                else -> "${legList.size} chuyến bay"
            }
            item(key = "sort") { SortRow(ui, vm, status) }
            ui.researchError?.let { msg -> item(key = "research-error") { ErrorStrip(msg, "Thử lại", vm::retryResearch) } }
            ui.notice?.let { msg -> item(key = "notice") { NoticeBanner(msg) } }
            if (ui.researching) {
                // Đang mở phiên mới (đổi ngày / tìm lại): web hiện Spin lớn giữa vùng danh sách.
                item(key = "spin") { Spin(80, 40) }
                return@LazyColumn
            }
            item(key = "summary") { SummaryCard(ui, vm) }
            item(key = "quick") { QuickFilter(ui, vm) }
            when (ui.stop) {
                PollStop.NETWORK -> if (legList.isNotEmpty()) {
                    item(key = "strip") { ErrorStrip("Mất kết nối khi đang tải kết quả.", "Thử lại", vm::retryPoll) }
                }
                PollStop.TIMEOUT -> item(key = "strip") {
                    ErrorStrip("Tìm kiếm mất nhiều thời gian hơn dự kiến.", "Thử lại", vm::retryPoll)
                }
                else -> Unit
            }
            when {
                ui.stop == PollStop.NETWORK && legList.isEmpty() -> item(key = "neterr") { NetworkErrorPanel(onRetry = vm::retryPoll) }
                legList.isEmpty() && (snap == null || !snap.isDone) && ui.stop == null -> {
                    item(key = "loading") {
                        // web: <Spin /> + "Đang tải kết quả..." (py-10, gap 12).
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 40.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = WebPrimary, strokeWidth = 2.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("Đang tải kết quả...", fontSize = 14.sp, lineHeight = 22.sp, color = WebMuted)
                        }
                    }
                }
                legList.isEmpty() -> item(key = "empty") {
                    if (ui.leg == Leg.INBOUND) {
                        WebEmpty("Không có chuyến bay về phù hợp với chuyến đi đã chọn.", "Đổi chuyến bay đi", vm::changeOutbound)
                    } else {
                        WebEmpty("Không tìm thấy chuyến bay phù hợp.", "Sửa tìm kiếm", onEdit)
                    }
                }
                list.isEmpty() -> item(key = "filter-empty") {
                    WebEmpty("Không có chuyến bay phù hợp với bộ lọc.", "Xóa bộ lọc", vm::clearFilters)
                }
                else -> {
                    itemsIndexed(list.take(ui.shown), key = { i, f -> "${f.id}#$i" }) { _, f -> FlightRow(ui, vm, f) }
                    if (list.size > ui.shown) {
                        item(key = "more") {
                            Box(Modifier.fillMaxWidth().background(Color.White).padding(16.dp), contentAlignment = Alignment.Center) {
                                Box(
                                    Modifier
                                        .height(40.dp)
                                        .border(1.dp, WebBorder, RoundedCornerShape(8.dp))
                                        .clickable(role = Role.Button, onClick = vm::showMore)
                                        .padding(horizontal = 24.dp),
                                    contentAlignment = Alignment.Center,
                                ) { Text("Xem thêm chuyến bay", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WebText) }
                            }
                        }
                    }
                }
            }
        }
        // Đã chọn đủ: tổng + "Tiếp tục" dính đáy — chọn chuyến ở cuối danh sách không phải cuộn lên tìm (AC-2).
        if (ui.complete && !ui.researching) {
            ContinueBar(
                total = if (ui.totalPerPax > 0) Money.vnd(ui.totalPerPax) else "—",
                onClick = vm::proceed,
            )
        }
    }
}

@Composable
private fun Spin(vPad: Int, size: Int) {
    Box(Modifier.fillMaxWidth().padding(vertical = vPad.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(size.dp), color = WebPrimary, strokeWidth = 3.dp)
    }
}

/** web: chữ 16 `text-secondary` giữa vùng (py-20) + nút link "Xóa bộ lọc". */
@Composable
private fun WebEmpty(text: String, actionLabel: String?, onAction: () -> Unit) {
    // Khuôn rỗng theo `DESIGN-SYSTEM.md §5`: icon + câu + một nút (vòng 12 AC-2, picky #15) — trước đây chỉ chữ + liên kết.
    EmptyPanel(text, null, Modifier.padding(vertical = 32.dp), icon = Lucide.SearchX, actionLabel = actionLabel, onAction = onAction)
}

/** web `DatePriceSlider`: thẻ trắng bo 12 cao 40, mũi tên 28 hai đầu (viền phải), 4 cột ngày `dd/MM`, gạch chân 3 dưới ngày chọn. */
@Composable
private fun DateStrip(ui: ResultsUi, vm: ResultsViewModel) {
    val today = LocalDate.now()
    // Tab "Bay về" (vòng 11 AC-4, QC N-15): dải tô **ngày về** và chỉ để xem — đổi ngày về qua "Sửa", bấm ngày ở đây
    // không còn đổi nhầm ngày đi (web tô ngày đi ở cả hai tab).
    val viewingReturn = ui.query.roundTrip && ui.leg == Leg.INBOUND && ui.query.ret != null
    val center = if (viewingReturn) ui.query.ret ?: ui.query.depart else ui.query.depart
    val dates = (-3..3).map { center.plusDays(it.toLong()) }
    // Cửa sổ 4 cột trượt từng ngày; ban đầu ngày chọn nằm cột thứ 3 (web: 03/10 · 04/10 · [05/10] · 06/10).
    var start by remember(center) { mutableIntStateOf(1) }
    val maxStart = dates.size - 4
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .shadow(2.dp, shape, ambientColor = Color(0x0F000000), spotColor = Color(0x0F000000))
            .background(Color.White, shape)
            .clip(shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DateArrow(false, start > 0 && !ui.researching) { start = (start - 1).coerceAtLeast(0) }
        Row(Modifier.weight(1f).fillMaxSize()) {
            dates.drop(start).take(4).forEach { d ->
                val active = d == center
                val enabled = !d.isBefore(today) && !ui.researching && !viewingReturn
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable(enabled = enabled && !active, role = Role.Button) { vm.changeDate(d) }
                        .semantics { contentDescription = "Ngày ${d.format(DateTimeFormatter.ofPattern("dd/MM"))}" }
                        .drawBehind {
                            if (active) drawRect(WebText, Offset(0f, size.height - 3.dp.toPx()), size.copy(height = 3.dp.toPx()))
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        d.format(DateTimeFormatter.ofPattern("dd/MM")),
                        fontSize = 13.sp,
                        lineHeight = 20.4.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) WebText else WebText.copy(alpha = if (enabled) 0.6f else 0.3f),
                    )
                }
            }
        }
        DateArrow(true, start < maxStart && !ui.researching) { start = (start + 1).coerceAtMost(maxStart) }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun DateArrow(next: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .width(28.dp)
            .fillMaxSize()
            .alpha(if (enabled) 1f else 0.3f)
            .drawBehind {
                val x = if (next) 0f else size.width - 0.5f
                drawLine(WebBorderLight, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (next) "Ngày sau" else "Ngày trước" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Lucide.ChevronRight, null, tint = WebText, modifier = Modifier.size(16.dp).rotate(if (next) 0f else 180f))
    }
}

/** web `FlightLegHeader`: dải primary cao 40, bo trên 10; tab chặng đang chọn nền `#6A7CD9` bo 10 cao 28; dưới là vạch xám 10. */
@Composable
private fun LegHeader(ui: ResultsUi, vm: ResultsViewModel) {
    val q = ui.query
    val toLabel = q.to?.label ?: q.toCode.orEmpty()
    val fromLabel = q.from?.label ?: q.fromCode.orEmpty()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .background(WebPrimary, RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LegTab("Bay đến $toLabel", ui.leg == Leg.OUTBOUND, true, Modifier.weight(1f, fill = false)) { vm.setLeg(Leg.OUTBOUND) }
        if (q.roundTrip) {
            LegTab("Bay về $fromLabel", ui.leg == Leg.INBOUND, ui.outbound != null, Modifier.weight(1f, fill = false)) {
                vm.setLeg(Leg.INBOUND)
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(10.dp).background(WebBorderLight))
}

@Composable
private fun LegTab(label: String, active: Boolean, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .heightIn(min = 28.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .then(if (active) Modifier.background(LegActive, RoundedCornerShape(10.dp)) else Modifier)
            .clickable(enabled = enabled, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            // Màn hẹp / chữ lớn: tên chặng xuống 2 dòng, không "Bay đến To…" (vòng 12 AC-4, dogfood mobile #5).
            maxLines = if (isNarrowLayout()) 2 else 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** web `FlightSortTabs` (mobile): nhãn đếm bên trái, nút sắp xếp (viền primary) + nút Bộ lọc (viền xám), cao 30, bo 5, cách 8. */
@Composable
private fun SortRow(ui: ResultsUi, vm: ResultsViewModel, status: String) {
    val base = ui.filters.apply(ui.legList)
    var menu by rememberSaveable { mutableStateOf(false) }
    // Màn hẹp / chữ lớn: dòng đếm đứng riêng một hàng, đọc đủ số chuyến (vòng 11 AC-3, QC N-04 "57 chuyến bay · hiệ…").
    val narrow = isNarrowLayout()
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (narrow) {
            Text(
                status.replace("\n", " · "),
                Modifier.fillMaxWidth(),
                fontSize = 13.sp,
                lineHeight = 20.4.sp,
                fontWeight = FontWeight.SemiBold,
                color = WebText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (narrow) {
                Spacer(Modifier.weight(1f))
            } else {
                Text(
                    status,
                    Modifier.weight(1f),
                    fontSize = 13.sp,
                    lineHeight = 20.4.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WebText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (ui.legList.isNotEmpty() && !ui.researching) {
                Box {
                    Row(
                        Modifier
                            .height(30.dp)
                            .background(Color.White, RoundedCornerShape(5.dp))
                            .border(1.dp, WebPrimary, RoundedCornerShape(5.dp))
                            .clickable(role = Role.Button) { menu = true }
                            .semantics { contentDescription = "Sắp xếp: ${ui.sort.label}" }
                            .padding(start = 20.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            ui.sort.label,
                            fontSize = 14.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Medium,
                            color = WebPrimary,
                            maxLines = 1
                        )
                        Spacer(Modifier.width(12.dp))
                        Icon(Lucide.ChevronDown, null, tint = WebPrimary, modifier = Modifier.size(20.dp))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Color.White) {
                        Sorting.tabs(ui.legList).forEach { k ->
                            val min = Sorting.minPrice(base, k)
                            DropdownMenuItem(
                                text = {
                                    Row(Modifier.widthIn(min = 200.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            k.label,
                                            Modifier.weight(1f),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = WebText
                                        )
                                        Spacer(Modifier.width(32.dp))
                                        Text(
                                            if (min > 0) Money.vnd(min) else "—",
                                            fontSize = 14.sp,
                                            color = WebMuted,
                                        )
                                    }
                                },
                                onClick = {
                                    vm.setSort(k)
                                    menu = false
                                },
                                modifier = Modifier.background(if (k == ui.sort) WebPrimary.copy(alpha = 0.08f) else Color.Transparent),
                            )
                        }
                    }
                }
                val n = ui.filters.activeCount
                Row(
                    Modifier
                        .height(30.dp)
                        .background(Color.White, RoundedCornerShape(5.dp))
                        .border(1.dp, WebBorder, RoundedCornerShape(5.dp))
                        .clickable(role = Role.Button) { vm.openFilter(true) }
                        .semantics { contentDescription = if (n > 0) "Bộ lọc ($n)" else "Bộ lọc" }
                        .padding(start = 20.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (n > 0) "Bộ lọc ($n)" else "Bộ lọc",
                        fontSize = 13.sp,
                        lineHeight = 20.4.sp,
                        fontWeight = FontWeight.Medium,
                        color = WebText,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(12.dp))
                    Icon(Lucide.ChevronDown, null, tint = Color(0xFF333333), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/** web `FlightQuickFilters`: viên thuốc trắng viền `#f4f4f4`, icon 18 + chữ 12; chọn → viền primary, nền primary 10 %. */
@Composable
private fun QuickFilter(ui: ResultsUi, vm: ResultsViewModel) {
    if (ui.legList.isEmpty()) return
    val active = ui.filters.stops == setOf(0)
    val shape = RoundedCornerShape(50)
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
        Row(
            Modifier
                .height(28.8.dp)
                .background(if (active) WebPrimary.copy(alpha = 0.1f) else Color.White, shape)
                .border(1.dp, if (active) WebPrimary else WebBorderLight, shape)
                .clickable(role = Role.Checkbox) {
                    vm.applyFilters(ui.filters.copy(stops = if (active) emptySet() else setOf(0)))
                }
                .semantics { contentDescription = "Bay thẳng" + if (active) ", đã chọn" else "" }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(WebIcons.Zap, null, tint = WebPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Bay thẳng", fontSize = 12.sp, lineHeight = 18.857.sp, color = if (active) WebPrimary else WebText)
        }
    }
    Spacer(Modifier.height(4.dp))
}

private val TagAmber = AppColors.Warning // web: bg-amber-500
private val TagGray = Color(0xFF6B7280) // web: bg-gray-500

/** web `FlightCard` (mobile): hàng trắng px 8 / py 10, gạch dưới `#f4f4f4`; logo 38 · hãng + nhãn + số hiệu · giờ + hành lý · giá + Chi tiết / Chọn. */
@Composable
private fun FlightRow(ui: ResultsUi, vm: ResultsViewModel, f: Flight) {
    val leg = ui.leg
    val selected = (leg == Leg.OUTBOUND && ui.outbound?.flightId == f.id) || (leg == Leg.INBOUND && ui.inbound?.flightId == f.id)
    val action = when {
        selected -> "Đã chọn"
        leg == Leg.OUTBOUND && ui.query.roundTrip -> "Chọn"
        else -> "Đặt vé"
    }
    val q = f.price
    val carry = baggageIncluded(q?.carryOn?.takeIf(::baggageIncluded) ?: f.carryOn)
    val checked = baggageIncluded(q?.checked?.takeIf(::baggageIncluded) ?: f.checked)
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (selected) Color(0xFFF1F3FA) else Color.White)
            .drawBehind {
                drawLine(WebBorderLight, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1.dp.toPx())
            }
            .clickable(role = Role.Button) { vm.openDetail(leg, f) }
            .semantics(mergeDescendants = true) {
                contentDescription = "${f.airlineName} ${f.flightNumber}, ${f.depTime} đến ${f.arrTime}"
            },
    ) {
        // Màn hẹp / chữ lớn (rộng khả dụng = dp ÷ cỡ chữ < 380, `isNarrowLayout`): ba cột không còn chỗ cho số hiệu chuyến — xếp hai hàng
        // (vòng 11 AC-7, QC N-13: "VJ9…", "Vi…"): hàng trên logo + hãng + số hiệu + giá, hàng dưới giờ + hành lý + nút.
        if (isNarrowLayout()) {
            FlightRowCompact(ui, vm, f, selected, action, carry, checked)
        } else {
            FlightRowWide(ui, vm, f, selected, action, carry, checked)
        }
    }
}

@Composable
private fun FlightTags(f: Flight) {
    val tags = buildList {
        if (f.price?.isBestPrice == true) add("Giá tốt nhất" to TagAmber)
        if (f.isLabor) add("Lao động" to WebPrimary)
        f.ticketTag?.let { add(it to TagGray) }
    }
    if (tags.isNotEmpty()) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            tags.forEach { (t, c) ->
                Text(
                    t,
                    Modifier.background(c, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp),
                    fontSize = 11.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun FlightTimes(f: Flight, carry: Boolean, checked: Boolean, horizontal: Boolean) {
    val time = "${f.depTime} - ${f.arrTime}" + if (f.nextDay > 0) " +${f.nextDay}" else ""
    val bags: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(WebIcons.Briefcase, null, tint = WebText, modifier = Modifier.size(18.dp).alpha(if (carry) 1f else 0.35f))
            Icon(WebIcons.Luggage, null, tint = WebText, modifier = Modifier.size(18.dp).alpha(if (checked) 1f else 0.35f))
        }
    }
    if (horizontal) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(time, fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = WebText, maxLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stopLabel(f), fontSize = 12.sp, lineHeight = 18.857.sp, color = WebMuted, maxLines = 1)
                bags()
            }
        }
    } else {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            Text(time, fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = WebText, maxLines = 1)
            Text(stopLabel(f), Modifier.padding(top = 0.dp), fontSize = 12.sp, lineHeight = 18.857.sp, color = WebMuted, maxLines = 1)
            bags()
        }
    }
}

@Composable
private fun FlightPrice(f: Flight) {
    Text(
        f.pricePerPax.takeIf { it > 0 }?.let(Money::vnd) ?: "—",
        fontSize = 14.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Bold,
        color = WebText,
        maxLines = 1,
    )
}

/** Hai nút "Chi tiết" và "Chọn / Đặt vé / Đã chọn": nhìn cao 26, vùng chạm ≥ 48dp, cách nhau ≥ 8dp (vòng 11 AC-7). */
@Composable
private fun FlightActions(ui: ResultsUi, vm: ResultsViewModel, f: Flight, selected: Boolean, action: String) {
    val leg = ui.leg
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .minimumInteractiveComponentSize()
                // Cao theo chữ (chữ 1.5 từng tràn khỏi viền 26dp cố định — dogfood mobile #3).
                .heightIn(min = 26.dp)
                .background(Color.White, RoundedCornerShape(6.dp))
                .border(1.dp, SoftBorder, RoundedCornerShape(6.dp))
                .clickable(role = Role.Button) { vm.openDetail(leg, f) }
                .semantics { contentDescription = "Chi tiết ${f.flightNumber}" }
                .padding(horizontal = 10.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Chi tiết", fontSize = 13.sp, lineHeight = 20.4.sp, fontWeight = FontWeight.SemiBold, color = WebPrimary, maxLines = 1) }
        Box(
            Modifier
                .minimumInteractiveComponentSize()
                .widthIn(min = 62.dp)
                .heightIn(min = 26.dp)
                // Đã chọn = nút VIỀN (chữ primary, không nền) để phân biệt với "Chọn" / "Đặt vé" (vòng 8, AC-4).
                .then(
                    if (selected) {
                        Modifier.border(1.dp, WebPrimary, RoundedCornerShape(6.dp))
                    } else {
                        Modifier.background(SoftBg, RoundedCornerShape(6.dp))
                    }
                )
                .clickable(role = Role.Button) { vm.pick(leg, f) }
                .semantics { contentDescription = "$action ${f.flightNumber}" }
                .padding(horizontal = 8.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(action, fontSize = 12.sp, lineHeight = 18.857.sp, fontWeight = FontWeight.Bold, color = WebPrimary, maxLines = 1)
        }
    }
}

/** Ba cột như web: logo · hãng + nhãn + số hiệu · giờ + hành lý · giá + nút. */
@Composable
private fun FlightRowWide(
    ui: ResultsUi,
    vm: ResultsViewModel,
    f: Flight,
    selected: Boolean,
    action: String,
    carry: Boolean,
    checked: Boolean
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.width(38.dp).heightIn(min = 40.dp), contentAlignment = Alignment.Center) { AirlineTile(f.airlineCode) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
            Text(
                f.airlineName,
                fontSize = 14.sp,
                lineHeight = 17.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = WebText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            FlightTags(f)
            // Số hiệu liên danh dài ("MU5076-MU6014", "7C2202-7C11") xuống dòng sau dấu "-" thay vì bị cắt cụt (đọc trên production, vòng 12).
            Text(f.flightNumber.replace("-", "-\u200B"), fontSize = 14.sp, lineHeight = 22.sp, color = WebMuted, maxLines = 2)
        }
        FlightTimes(f, carry, checked, horizontal = false)
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.SpaceBetween) {
            FlightPrice(f)
            Spacer(Modifier.height(8.dp))
            FlightActions(ui, vm, f, selected, action)
        }
    }
}

/** Hai hàng cho màn hẹp / chữ lớn: số hiệu và tên hãng luôn đọc đủ (xuống dòng thay vì cắt). */
@Composable
private fun FlightRowCompact(
    ui: ResultsUi,
    vm: ResultsViewModel,
    f: Flight,
    selected: Boolean,
    action: String,
    carry: Boolean,
    checked: Boolean
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(38.dp).heightIn(min = 40.dp), contentAlignment = Alignment.Center) { AirlineTile(f.airlineCode) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    f.airlineName,
                    fontSize = 14.sp,
                    lineHeight = 17.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WebText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                FlightTags(f)
                Text(f.flightNumber, fontSize = 14.sp, lineHeight = 22.sp, color = WebMuted, maxLines = 1, softWrap = false)
            }
            FlightPrice(f)
        }
        if (LocalConfiguration.current.fontScale >= 1.2f) {
            // Chữ lớn: giờ đi – đến một khối riêng, hai nút xuống dòng sau — giờ đến không còn bị cắt "21:30 -" (dogfood mobile #2).
            Column(Modifier.padding(start = 46.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FlightTimes(f, carry, checked, horizontal = true)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { FlightActions(ui, vm, f, selected, action) }
            }
        } else {
            Row(
                Modifier.padding(start = 46.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f, fill = false)) { FlightTimes(f, carry, checked, horizontal = true) }
                Spacer(Modifier.width(8.dp))
                FlightActions(ui, vm, f, selected, action)
            }
        }
    }
}

/** Logo hãng (vòng 11 AC-2, C37): ảnh theo mã hãng; chưa tải / lỗi / mất mạng → ô màu + mã hãng. */
@Composable
private fun AirlineTile(code: String) {
    RemoteLogo(LogoKind.Airline, code, Modifier.size(30.dp), fallbackSize = 10.sp)
}

internal fun stopLabel(f: Flight): String = when (f.numberStop) {
    0 -> "Bay thẳng"
    1 -> "1 điểm dừng"
    else -> "${f.numberStop} điểm dừng"
}

internal fun baggageLine(f: Flight): String {
    val q = f.price
    val carry = q?.carryOn?.takeIf(::baggageIncluded) ?: f.carryOn
    val checked = q?.checked?.takeIf(::baggageIncluded) ?: f.checked
    return "Xách tay: ${baggageText(carry)} · Ký gửi: ${baggageText(checked)}"
}

/** web `FlightSummaryCard`: viền `#dbdbdb` bo 16; đầu "Chuyến bay của bạn" 12 / 600; mỗi chặng (vòng số + ngày + tuyến); chân nền xanh nhạt "giá / khách". */
@Composable
private fun SummaryCard(ui: ResultsUi, vm: ResultsViewModel) {
    val legs = buildList {
        ui.outboundFlight?.takeIf { ui.outbound != null }?.let { add(Triple(1, it, "Đổi chuyến bay đi")) }
        ui.inboundFlight?.takeIf { ui.inbound != null }?.let { add(Triple(2, it, "Đổi chuyến bay về")) }
    }
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().background(Color.White, shape).border(1.dp, WebBorder, shape).clip(shape)) {
        Text(
            "Chuyến bay của bạn",
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            fontSize = 12.sp,
            lineHeight = 18.857.sp,
            fontWeight = FontWeight.SemiBold,
            color = WebText,
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(WebBorder))
        if (legs.isEmpty()) {
            SummaryLeg(1, null, "Chọn chuyến bay", {})
        } else {
            legs.forEachIndexed { i, (n, f, label) ->
                SummaryLeg(n, f, label) { if (n == 1) vm.changeOutbound() else vm.changeInbound() }
                if (i < legs.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(WebBorder))
            }
        }
        Column(
            Modifier.fillMaxWidth().background(
                SoftBg
            ).drawBehind { drawLine(WebBorder, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (ui.totalPerPax > 0 && ui.outbound != null) Money.vnd(ui.totalPerPax) else "—",
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WebText,
                )
                Text(" / khách", fontSize = 14.sp, lineHeight = 22.sp, color = WebText)
            }
            if (ui.inboundFlight?.pairPriced == true) {
                Text(
                    "Giá khứ hồi trọn cặp (đã gồm chiều đi)",
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 2.dp),
                    fontSize = 12.sp,
                    color = WebMuted,
                    textAlign = TextAlign.Center,
                )
            }
            if (ui.complete && ui.totalGroup > 0) {
                Text(
                    "Cả đoàn (${ui.query.paxSummary.substringBefore(",")}): ${Money.vnd(ui.totalGroup)}",
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 4.dp),
                    fontSize = 12.sp,
                    color = WebText,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun SummaryLeg(n: Int, f: Flight?, changeLabel: String, onChange: () -> Unit) {
    var open by rememberSaveable(n, f?.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = f != null, role = Role.Button) { open = !open }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.padding(top = 1.dp).size(18.dp).background(WebPrimary, CircleShape), contentAlignment = Alignment.Center) {
                Text(n.toString(), fontSize = 11.sp, lineHeight = 17.286.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Column {
                Text(
                    f?.let { parseFlightDate(it.depDate) }
                        ?.let(com.example.b2b.core.model.VnDate::display) ?: "—",
                    fontSize = 12.sp,
                    lineHeight = 16.8.sp,
                    color = WebText,
                )
                Text(
                    if (f == null) "Chọn chuyến bay" else "${f.depCity} → ${f.arrCity}",
                    fontSize = 12.sp,
                    lineHeight = 14.4.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WebPrimary,
                )
            }
        }
        if (f != null && open) {
            Column(Modifier.padding(horizontal = 10.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(30.dp)) { AirlineTile(f.airlineCode) }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        f.airlineName,
                        Modifier.weight(1f),
                        fontSize = 12.sp,
                        lineHeight = 18.857.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WebText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text("${f.depTime} - ${f.arrTime}", fontSize = 12.sp, lineHeight = 18.857.sp, color = WebText)
                }
                Box(
                    Modifier
                        .padding(vertical = 10.dp)
                        .fillMaxWidth()
                        .height(30.dp)
                        .background(WebPrimary, RoundedCornerShape(5.dp))
                        .clickable(role = Role.Button, onClick = onChange),
                    contentAlignment = Alignment.Center,
                ) { Text(changeLabel, fontSize = 12.sp, lineHeight = 18.857.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
            }
        }
    }
}

/** Thanh đáy ghim khi đã chọn đủ — web không có; dựng cùng ngôn ngữ (nút primary bo 10, chữ 14). */
@Composable
private fun ContinueBar(total: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .shadow(4.dp)
            .background(Color.White)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Chuyến bay của bạn · giá / khách", fontSize = 12.sp, lineHeight = 18.857.sp, color = WebMuted)
            Text(total, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = WebPrimary)
        }
        Box(
            Modifier
                .height(45.dp)
                .background(WebPrimary, RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Tiếp tục", fontSize = 14.sp, lineHeight = 22.sp, color = Color.White) }
    }
}

/** S12 phủ toàn màn; nút back đóng lớp phủ trước. */
@Composable
private fun DetailOverlay(ui: ResultsUi, d: Detail, vm: ResultsViewModel) {
    BackHandler(onBack = vm::closeDetail)
    val flight = when (d.leg) {
        Leg.OUTBOUND -> ui.snapshot?.outbound?.firstOrNull { it.id == d.flightId }
        Leg.INBOUND -> ui.legList.firstOrNull { it.id == d.flightId } ?: ui.snapshot?.inbound?.firstOrNull { it.id == d.flightId }
    }
    Box(Modifier.fillMaxSize().background(AppColors.Bg).clickable(enabled = false, role = Role.Image) {}) {
        if (flight == null) {
            // Snapshot mới không còn chuyến này → đóng chi tiết.
            LaunchedEffect(d) { vm.closeDetail() }
        } else {
            DetailScreen(ui, d, flight, vm)
        }
    }
}
