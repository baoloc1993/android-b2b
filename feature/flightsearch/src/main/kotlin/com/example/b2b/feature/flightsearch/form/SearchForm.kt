package com.example.b2b.feature.flightsearch.form

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppDatePickerDialog
import com.example.b2b.core.designsystem.isNarrowLayout
import com.example.b2b.feature.flightsearch.WebBorder
import com.example.b2b.feature.flightsearch.WebGray200
import com.example.b2b.feature.flightsearch.WebIcons
import com.example.b2b.feature.flightsearch.WebLine
import com.example.b2b.feature.flightsearch.WebMuted
import com.example.b2b.feature.flightsearch.WebPrimary
import com.example.b2b.feature.flightsearch.WebText
import com.example.b2b.feature.flightsearch.domain.Cabin
import com.example.b2b.feature.flightsearch.domain.PaxRules
import com.example.b2b.feature.flightsearch.domain.SearchValidation
import com.example.b2b.feature.flightsearch.domain.TicketType

/** web `formatDisplayDate`: `T2, 5 thg 10` (thứ + ngày + "thg" + tháng, không năm). */
internal fun webDate(d: LocalDate): String {
    val dow = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")[d.dayOfWeek.value - 1]
    return "$dow, ${d.dayOfMonth} thg ${d.monthValue}"
}

/** Chữ 12 / 400 / line 18.857 của form web mobile. */
@Composable
internal fun FormText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = WebText,
    size: Float = 12f,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = if (isNarrowLayout()) 2 else 1,
) {
    // Màn hẹp / chữ lớn: ngày, điểm đi / đến xuống 2 dòng thay vì "CN, 11 thg …" (vòng 13 AC-5c, dogfood mobile / edge).
    Text(
        text,
        modifier,
        fontSize = size.sp,
        lineHeight = (size * 1.5714f).sp,
        fontWeight = weight,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Dòng cao 41 (40 + viền dưới 1 `#f0f0f0`) — `h-[41px] border-b border-[#f0f0f0]`. */
@Composable
private fun FormLine(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 41.dp)
            .drawBehind {
                drawLine(WebLine, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1.dp.toPx())
            },
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * S3 form tìm vé (AC-1) — dựng theo `FlightSearchFormMobile.tsx` của web (thẻ trắng bo 20, tab, chip, dòng, nút).
 * Chạm điểm → [onPickPlace] (app mở S8, trả kết quả về [SearchFormViewModel.setPlace]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlightSearchForm(
    vm: SearchFormViewModel,
    onPickPlace: (PlaceField) -> Unit,
    onStarted: (SearchStarted) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val q = ui.query
    var dateDialog by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(vm) { vm.started.collect { onStarted(it) } }

    val cardShape = RoundedCornerShape(20.dp) // web: rounded-[20px] shadow-lg
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(8.dp, cardShape, ambientColor = Color(0x1A000000), spotColor = Color(0x1A000000))
            .background(Color.White, cardShape)
            .clip(cardShape),
    ) {
        // Tab Một chiều (104) / Khứ hồi (92), px-4, gạch chân 2.5 primary trượt.
        val indicatorX by animateDpAsState(if (q.roundTrip) 112.dp else 0.dp, label = "tripIndicator")
        Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TripTab("Một chiều", 104, !q.roundTrip) { vm.setRoundTrip(false) }
                TripTab("Khứ hồi", 92, q.roundTrip) { vm.setRoundTrip(true) }
            }
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = indicatorX)
                    .width(if (q.roundTrip) 92.dp else 104.dp)
                    .height(2.5.dp)
                    .background(WebPrimary, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
            )
        }
        // Chip loại vé: pt-3, gap 6, cao 32, bo 8, chữ 11 / 500, icon 14.
        // Vòng 11 AC-7 (QC N-17): rộng khả dụng (dp ÷ cỡ chữ) < 380 (`isNarrowLayout`) → lưới 2 × 2, chip không còn cắt chữ ("Lao đ…").
        val perRow = if (isNarrowLayout()) 2 else TicketType.entries.size
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TicketType.entries.chunked(perRow).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { t -> TicketChip(t, t in q.ticketTypes, Modifier.weight(1f)) { vm.toggleTicketType(t) } }
                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) {
            // Chú giải hai nhóm chữ chuyên ngành (AC-6) — web không có, giữ nhỏ.
            // Chữ + ⓘ đi thành một khối: ⓘ không rơi xuống dòng riêng, tách khỏi nhãn (QC N-17).
            FlowRow(itemVerticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FormText("Loại vé: Lao động · Du học", color = WebMuted, size = 11f)
                    InfoHint("Lao động")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FormText("Block · Charter", color = WebMuted, size = 11f)
                    InfoHint("Block")
                }
            }
            Box(Modifier.fillMaxWidth()) {
                Column {
                    PlaceLine(WebIcons.PlaneTakeoff, "Điểm đi", q.from?.label, "Chọn điểm đi") { onPickPlace(PlaceField.FROM) }
                    PlaceLine(WebIcons.PlaneLanding, "Điểm đến", q.to?.label, "Chọn điểm đến") { onPickPlace(PlaceField.TO) }
                }
                // Nút đảo 30×30, bo 5, viền #dbdbdb, icon 20 primary xoay 90 — nằm mép phải, giữa hai dòng.
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .size(30.dp)
                        .background(Color.White, RoundedCornerShape(5.dp))
                        .border(1.dp, WebBorder, RoundedCornerShape(5.dp))
                        .clickable(role = Role.Button, onClick = vm::swap)
                        .semantics { contentDescription = "Đảo chiều điểm đi và điểm đến" },
                    contentAlignment = Alignment.Center,
                ) { Icon(WebIcons.Exchange, null, tint = WebPrimary, modifier = Modifier.size(20.dp).rotate(90f)) }
            }
            // Lỗi điểm đi / đến hiện ngay dưới cặp dòng sân bay (web: toast).
            val placeError = ui.error?.takeIf { it == SearchValidation.MISSING_PLACE || it == SearchValidation.SAME_PLACE }
            placeError?.let { InlineError(it) }
            FormLine {
                DateCell("Ngày đi", q.depart, Modifier.weight(1f)) { dateDialog = "depart" }
                if (q.roundTrip) {
                    Box(Modifier.width(1.dp).height(20.dp).background(WebGray200))
                    DateCell("Ngày về", q.ret, Modifier.weight(1f).padding(start = 16.dp)) { dateDialog = "return" }
                }
            }
            // Bay thẳng: web mobile không có (gửi isDirect=false); app giữ ô — hàng gọn 41 như các dòng khác.
            FormLine(
                Modifier
                    .clickable(role = Role.Checkbox) { vm.setDirect(!q.isDirect) }
                    .semantics { contentDescription = "Bay thẳng" },
            ) {
                Box(
                    Modifier
                        .size(16.dp)
                        .background(if (q.isDirect) WebPrimary else Color.White, RoundedCornerShape(3.dp))
                        .border(1.dp, if (q.isDirect) WebPrimary else WebMuted, RoundedCornerShape(3.dp)),
                    contentAlignment = Alignment.Center,
                ) { if (q.isDirect) Icon(Lucide.Check, null, tint = Color.White, modifier = Modifier.size(12.dp)) }
                Spacer(Modifier.width(12.dp))
                FormText("Bay thẳng")
            }
            // Số khách + hạng ghế: [icon 16 + số] ×3 cách 12, vạch dọc mx 8, hạng ghế, chevron 18 #666.
            FormLine(
                Modifier
                    .clickable(role = Role.Button, onClick = vm::openPax)
                    .semantics { contentDescription = "Số khách, hạng ghế: ${q.paxSummary}" },
            ) {
                PaxCount(WebIcons.Adult, q.adult)
                Spacer(Modifier.width(12.dp))
                PaxCount(WebIcons.Child, q.child)
                Spacer(Modifier.width(12.dp))
                PaxCount(WebIcons.Baby, q.infant)
                Box(Modifier.padding(horizontal = 12.dp).width(1.dp).height(20.dp).background(WebGray200))
                FormText(
                    q.cabins.sortedBy { it.ordinal }.joinToString(", ") { it.label },
                    Modifier.weight(1f),
                )
                Icon(Lucide.ChevronDown, null, tint = Color(0xFF666666), modifier = Modifier.size(18.dp))
            }
            ui.error?.takeIf { it != placeError }?.let { InlineError(it) }
            Spacer(Modifier.height(8.dp))
            SearchButton(ui.submitting, vm::search)
        }
    }

    when (dateDialog) {
        "depart" -> AppDatePickerDialog(q.depart, LocalDate.now(), {
            vm.setDepart(it)
            dateDialog = null
        }, { dateDialog = null })
        "return" -> AppDatePickerDialog(q.ret ?: q.depart, q.depart, {
            vm.setReturn(it)
            dateDialog = null
        }, { dateDialog = null })
    }
    ui.paxDraft?.let { draft -> PaxSheet(draft, vm) }
}

@Composable
private fun TripTab(label: String, width: Int, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .width(width.dp)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 12.sp,
            lineHeight = 18.857.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) WebPrimary else WebMuted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun TicketChip(type: TicketType, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    val icon: ImageVector = when (type) {
        TicketType.LABOR -> Lucide.User
        TicketType.STUDENT -> WebIcons.GraduationCap
        TicketType.BLOCK -> Lucide.Users
        TicketType.CHARTER -> Lucide.Plane
    }
    Row(
        modifier
            .height(32.dp)
            .background(if (active) WebPrimary.copy(alpha = 0.05f) else Color.White, shape)
            .border(1.dp, if (active) WebPrimary else WebBorder, shape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics { contentDescription = type.label + if (active) ", đã chọn" else "" }
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (active) WebPrimary else WebText, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            type.label,
            fontSize = 11.sp,
            lineHeight = 17.286.sp,
            fontWeight = FontWeight.Medium,
            color = if (active) WebPrimary else WebText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PlaceLine(icon: ImageVector, field: String, value: String?, placeholder: String, onClick: () -> Unit) {
    FormLine(
        Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$field: ${value ?: placeholder}" },
    ) {
        Icon(icon, null, tint = Color(0xFF333333), modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(12.dp))
        FormText(value ?: placeholder, Modifier.weight(1f).padding(end = 40.dp), color = if (value == null) WebMuted else WebText)
    }
}

@Composable
private fun DateCell(label: String, date: LocalDate?, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .heightIn(min = 41.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$label: ${date?.let(::webDate) ?: label}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(WebIcons.Calendar, null, tint = Color(0xFF333333), modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(12.dp))
        FormText(date?.let(::webDate) ?: label, Modifier.weight(1f), color = if (date == null) WebMuted else WebText)
    }
}

@Composable
private fun PaxCount(icon: ImageVector, n: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Color(0xFF333333), modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        FormText(n.toString())
    }
}

/** Nút "Tìm kiếm": cao 45, bo 10, chữ 14 / 400 (antd primary + `shadow-md`). */
@Composable
private fun SearchButton(loading: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(45.dp)
            .shadow(2.dp, shape)
            .background(if (loading) WebPrimary.copy(alpha = 0.65f) else WebPrimary, shape)
            .clip(shape)
            .clickable(enabled = !loading, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(14.dp), color = Color.White, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(if (loading) "Đang tìm…" else "Tìm kiếm", fontSize = 14.sp, lineHeight = 22.sp, color = Color.White)
    }
}

/** S9 — tấm trượt số khách, hạng ghế (web: Popover rộng 340, ô tick 26, hàng đếm 16); chỉ áp khi bấm Hoàn thành. */
@Composable
private fun PaxSheet(d: com.example.b2b.feature.flightsearch.domain.SearchQuery, vm: SearchFormViewModel) {
    AppBottomSheet("Số khách, hạng ghế", onDismiss = vm::closePax, footer = { PaxDone(vm::applyPax) }) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Cabin.entries.forEach { c ->
                // Hạng cuối cùng đang tick: khoá, không bỏ được.
                val on = c in d.cabins
                val locked = on && d.cabins.size == 1
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !locked, role = Role.Checkbox) { vm.toggleCabin(c) }
                        .semantics { contentDescription = c.label + if (on) ", đã chọn" else "" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(26.dp)
                            .background(if (on) WebPrimary else Color.White, RoundedCornerShape(5.dp))
                            .border(1.dp, if (on) WebPrimary else WebMuted, RoundedCornerShape(5.dp)),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Icon(Lucide.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        c.label,
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        color = WebText,
                    )
                }
            }
            // web: khoảng từ ô hạng ghế cuối tới "Người lớn" = 24 (16 của spacedBy + 8).
            Column(Modifier.padding(top = 8.dp)) {
                PaxCounter(
                    "Người lớn",
                    "+12 tuổi",
                    d.adult,
                    vm::removeAdult,
                    vm::addAdult,
                    PaxRules.canRemoveAdult(d),
                    PaxRules.canAddAdult(d)
                )
                PaxCounter(
                    "Trẻ em",
                    "2 - 11 tuổi",
                    d.child,
                    vm::removeChild,
                    vm::addChild,
                    PaxRules.canRemoveChild(d),
                    PaxRules.canAddChild(d)
                )
                PaxCounter(
                    "Em bé",
                    "< 24 tháng",
                    d.infant,
                    vm::removeInfant,
                    vm::addInfant,
                    PaxRules.canRemoveInfant(d),
                    PaxRules.canAddInfant(d)
                )
            }
            FormText(
                "Tối đa ${PaxRules.MAX} khách (người lớn + trẻ em); mỗi em bé đi kèm một người lớn.",
                color = WebMuted,
                maxLines = 3,
            )
        }
    }
}

@Composable
private fun PaxDone(onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
        Box(
            Modifier
                .height(44.dp)
                .background(WebPrimary, RoundedCornerShape(5.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Hoàn thành", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
    }
}

/** Hàng đếm của web: nhãn 16 + phụ 12 xám, hai nút tròn 20 (viền primary / xám khi tắt), số 16 ở giữa, gap 20. */
@Composable
private fun PaxCounter(
    label: String,
    sub: String,
    value: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    canMinus: Boolean,
    canPlus: Boolean,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 16.sp, lineHeight = 24.sp, color = WebText)
            Spacer(Modifier.width(12.dp))
            Text(sub, fontSize = 12.sp, color = WebMuted)
        }
        CounterButton("Giảm $label", false, canMinus, onMinus)
        Text(
            value.toString(),
            Modifier.width(40.dp),
            fontSize = 16.sp,
            lineHeight = 24.sp,
            color = WebText,
            textAlign = TextAlign.Center,
        )
        CounterButton("Tăng $label", true, canPlus, onPlus)
    }
}

@Composable
private fun CounterButton(description: String, plus: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = if (enabled) WebPrimary else WebMuted
    // nút 20 (web 20×20), hàng cao 41 như web; vùng chạm rộng 44
    Box(
        Modifier
            .size(width = 44.dp, height = 41.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(20.dp).border(1.dp, c, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(width = 8.dp, height = 1.5.dp).background(c))
            if (plus) Box(Modifier.size(width = 1.5.dp, height = 8.dp).background(c))
        }
    }
}
