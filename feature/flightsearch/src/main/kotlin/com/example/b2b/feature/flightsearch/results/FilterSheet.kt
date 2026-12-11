package com.example.b2b.feature.flightsearch.results

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.model.Money
import com.example.b2b.feature.flightsearch.WebBorder
import com.example.b2b.feature.flightsearch.WebMuted
import com.example.b2b.feature.flightsearch.WebPrimary
import com.example.b2b.feature.flightsearch.WebText
import com.example.b2b.feature.flightsearch.domain.CabinLabels
import com.example.b2b.feature.flightsearch.domain.FilterBounds
import com.example.b2b.feature.flightsearch.domain.Filters
import com.example.b2b.feature.flightsearch.domain.Flight
import com.example.b2b.feature.flightsearch.domain.FloatRange

private val DrawerBodyBg = Color(0xFFF8FAFB) // web: nền thân ngăn kéo lọc
private val AntLine = Color(0xFFF0F0F0) // web: viền dưới đầu ngăn kéo

/*
 * S11 dựng theo `FlightFilterPanel.tsx` (ngăn kéo đáy phủ kín 375×812): đầu cao 60 (18 / 600 + ✕), thân nền `#f8fafb`
 * gồm các thẻ trắng viền `#dbdbdb` bo 12 (padding 16, cách 12), chân hai nút cao 36 bo 8. Lọc trên máy, áp khi bấm "Áp dụng".
 */

/** Khung ngăn kéo: lớp phủ mờ + mặt trắng trượt từ đáy lên. */
@Composable
private fun DrawerFrame(onDismiss: () -> Unit, footer: (@Composable () -> Unit)?, content: @Composable () -> Unit) {
    BackHandler(onBack = onDismiss)
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    Box(Modifier.fillMaxSize().background(Color(0x73000000)).clickable(enabled = false, role = Role.Image) {}) {
        AnimatedVisibility(shown, enter = slideInVertically { it } + fadeIn()) {
            Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .drawBehind {
                            drawLine(
                                AntLine,
                                Offset(0f, size.height - 0.5f),
                                Offset(size.width, size.height - 0.5f),
                                1.dp.toPx()
                            )
                        }
                        .padding(start = 24.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Bộ lọc tìm kiếm",
                        Modifier.weight(1f).semantics { heading() },
                        fontSize = 18.sp,
                        lineHeight = 27.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WebText,
                    )
                    Box(
                        Modifier.size(44.dp).clickable(role = Role.Button, onClick = onDismiss).semantics { contentDescription = "Đóng" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Lucide.X, null, tint = WebText, modifier = Modifier.size(20.dp)) }
                }
                Box(Modifier.weight(1f).fillMaxWidth().background(DrawerBodyBg)) { content() }
                if (footer != null) Box(Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding()) { footer() }
            }
        }
    }
}

/** S11 Bộ lọc — lọc trên máy, áp khi bấm "Áp dụng". */
@Composable
internal fun FilterSheet(b: FilterBounds?, current: Filters, list: List<Flight>, onApply: (Filters) -> Unit, onDismiss: () -> Unit) {
    if (b == null) {
        // Chưa có dữ liệu lọc: mở ngăn NGAY với khuôn "Đang tải…" (AC-5), có dữ liệu thì thay bằng nội dung thật.
        DrawerFrame(onDismiss, footer = null) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                CircularProgressIndicator(Modifier.size(28.dp), color = WebPrimary, strokeWidth = 3.dp)
                Text("Đang tải…", Modifier.padding(top = 12.dp), fontSize = 14.sp, lineHeight = 21.sp, color = WebMuted)
            }
        }
        return
    }
    FilterSheetContent(b, current, list, onApply, onDismiss)
}

@Composable
private fun FilterSheetContent(b: FilterBounds, current: Filters, list: List<Flight>, onApply: (Filters) -> Unit, onDismiss: () -> Unit) {
    // Nháp sống qua xoay màn hình (dogfood rushed vòng 2).
    var f by rememberSaveable(stateSaver = FiltersSaver) { mutableStateOf(current) }
    var allAirlines by remember { mutableStateOf(false) }
    val count = f.apply(list).size

    DrawerFrame(
        onDismiss,
        footer = {
            // web: hàng p-2 gap-4, hai nút cao 36 bo 8: "Xóa tất cả" (viền #d9d9d9) · "Áp dụng" (primary).
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(36.dp)
                        .background(Color.White, RoundedCornerShape(8.dp))
                        .border(1.dp, Color(0xFFD9D9D9), RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { f = Filters() },
                    contentAlignment = Alignment.Center,
                ) { Text("Xóa tất cả", fontSize = 14.sp, lineHeight = 21.sp, color = WebText) }
                Box(
                    Modifier
                        .weight(1f)
                        .height(36.dp)
                        .background(WebPrimary, RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { onApply(f) }
                        .semantics { contentDescription = "Áp dụng, $count chuyến bay" },
                    contentAlignment = Alignment.Center,
                ) { Text("Áp dụng", fontSize = 14.sp, lineHeight = 21.sp, color = Color.White) }
            }
        },
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (b.price.end > b.price.start) {
                FilterCard("Khoảng giá") {
                    Range("Khoảng giá", f.price ?: b.price, b.price, { f = f.copy(price = it.takeIf { r -> r != b.price }) }) {
                        Money.vnd(Math.round(it / 1000.0) * 1000)
                    }
                }
            }
            FilterCard("Điểm dừng") {
                b.stops.forEach { s ->
                    val label = when (s) {
                        0 -> "Bay thẳng"
                        1 -> "1 điểm dừng"
                        else -> "2+ điểm dừng"
                    }
                    CheckLine(label, s in f.stops, 30) { f = f.copy(stops = f.stops.toggle(s)) }
                }
            }
            FilterCard("Hãng hàng không") {
                if (b.airlines.isEmpty()) Text("Chưa có dữ liệu hãng bay", fontSize = 12.sp, color = WebMuted)
                val shown = if (allAirlines) b.airlines else b.airlines.take(AIRLINES_SHOWN)
                // Giá thấp nhất theo hãng: người bán hay được hỏi "hãng nào rẻ nhất" (dogfood newbie vòng 2).
                shown.forEach { (code, name) ->
                    CheckLine(name, code in f.airlines, 34, trailing = null) {
                        f = f.copy(airlines = f.airlines.toggle(code))
                    }
                }
                if (b.airlines.size > AIRLINES_SHOWN) {
                    Text(
                        if (allAirlines) "Thu gọn" else "Xem thêm",
                        Modifier.heightIn44().clickable(role = Role.Button) { allAirlines = !allAirlines },
                        fontSize = 13.sp,
                        lineHeight = 19.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WebPrimary,
                    )
                }
            }
            if (b.cabins.isNotEmpty()) {
                FilterCard("Hạng vé") {
                    b.cabins.forEach { c ->
                        CheckLine(
                            CabinLabels.of(c) ?: c,
                            c in f.cabins,
                            30
                        ) { f = f.copy(cabins = f.cabins.toggle(c)) }
                    }
                }
            }
            FilterCard("Thời gian") {
                Range(
                    "Giờ cất cánh",
                    f.depHours ?: b.depHours,
                    b.depHours,
                    { f = f.copy(depHours = it.takeIf { r -> r != b.depHours }) },
                    ::clock
                )
                Range(
                    "Giờ hạ cánh",
                    f.arrHours ?: b.arrHours,
                    b.arrHours,
                    { f = f.copy(arrHours = it.takeIf { r -> r != b.arrHours }) },
                    ::clock
                )
            }
            FilterCard("Thời gian bay") {
                Range(
                    "Thời gian bay",
                    f.duration ?: b.duration,
                    b.duration,
                    { f = f.copy(duration = it.takeIf { r -> r != b.duration }) },
                    ::hours
                )
            }
            if (b.ticketTypes.isNotEmpty()) {
                FilterCard("Loại vé", hint = "Lao động") {
                    b.ticketTypes.forEach { t ->
                        CheckLine(
                            t,
                            t in f.ticketTypes,
                            30
                        ) { f = f.copy(ticketTypes = f.ticketTypes.toggle(t)) }
                    }
                }
            }
        }
    }
}

private fun Modifier.heightIn44(): Modifier = this.then(Modifier.height(44.dp)).padding(top = 12.dp)

private const val AIRLINES_SHOWN = 9

private val FiltersSaver = androidx.compose.runtime.saveable.Saver<Filters, String>(
    save = { com.example.b2b.core.network.ApiJson.encodeToString(Filters.serializer(), it) },
    restore = { com.example.b2b.core.network.ApiJson.decodeFromString(Filters.serializer(), it) },
)

private fun <T> Set<T>.toggle(v: T): Set<T> = if (v in this) this - v else this + v

/** Thẻ nhóm lọc: trắng, viền `#dbdbdb`, bo 12, padding 16; tiêu đề 14 / 600 cách nội dung 12. */
@Composable
private fun FilterCard(title: String, hint: String? = null, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.fillMaxWidth().background(Color.White, shape).border(1.dp, WebBorder, shape).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = WebText)
            if (hint != null) InfoHint(hint)
        }
        Spacer(Modifier.height(if (hint != null) 4.dp else 12.dp))
        content()
    }
}

/** Ô tick antd: 16×16, bo 4, viền `#dbdbdb`; tick: nền primary. Nhãn 14, cách ô 8; hàng cao [pitch] đúng web (30 / 34) — Authority 2026-10-02: sát web, không nới vùng chạm. */
@Composable
private fun CheckLine(label: String, checked: Boolean, pitch: Int, trailing: String? = null, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(pitch.dp)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .semantics { contentDescription = label + if (checked) ", đã chọn" else "" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(16.dp)
                .background(if (checked) WebPrimary else Color.White, RoundedCornerShape(4.dp))
                .border(1.dp, if (checked) WebPrimary else WebBorder, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) { if (checked) Icon(Lucide.Check, null, tint = Color.White, modifier = Modifier.size(12.dp)) }
        Spacer(Modifier.width(8.dp))
        Text(label, Modifier.weight(1f), fontSize = 14.sp, lineHeight = 22.sp, color = WebText, maxLines = 1)
        if (trailing != null) Text(trailing, fontSize = 12.sp, color = WebMuted, maxLines = 1)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun Range(title: String, value: FloatRange, bounds: FloatRange, onChange: (FloatRange) -> Unit, format: (Float) -> String) {
    if (bounds.end <= bounds.start) return
    Column(Modifier.fillMaxWidth()) {
        Text(title, fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, color = WebMuted)
        // Lề hai bên: núm sát mép màn hình trúng cử chỉ Back của hệ thống (dogfood picky/edge vòng 2).
        RangeSlider(
            modifier = Modifier.padding(horizontal = 4.dp),
            value = value.start..value.end,
            onValueChange = { r -> onChange(FloatRange(r.start, r.endInclusive)) },
            valueRange = bounds.start..bounds.end,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = AppColors.Primary,
                inactiveTrackColor = AppColors.Skeleton,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
            startThumb = { Thumb() },
            endThumb = { Thumb() },
            track = { state ->
                SliderDefaults.Track(
                    rangeSliderState = state,
                    modifier = Modifier.height(4.dp),
                    thumbTrackGapSize = 0.dp,
                    trackInsideCornerSize = 0.dp,
                    drawStopIndicator = null,
                    colors = SliderDefaults.colors(activeTrackColor = AppColors.Primary, inactiveTrackColor = AppColors.Skeleton),
                )
            },
        )
        Row(Modifier.fillMaxWidth()) {
            Text(format(value.start), fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = WebText)
            Spacer(Modifier.weight(1f))
            Text(format(value.end), fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = WebText)
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** Núm C17 (vòng 12 AC-7): tròn 16 nền trắng viền 2 `--color-primary`, khung chạm 48×48dp (trước 40×20). */
@Composable
private fun Thumb() {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(16.dp).background(Color.White, CircleShape).border(2.dp, AppColors.Primary, CircleShape))
    }
}

private fun clock(h: Float): String {
    val total = (h * 60).roundToInt().coerceIn(0, 24 * 60)
    return "%02d:%02d".format(total / 60, total % 60)
}

private fun hours(h: Float): String {
    val total = (h * 60).roundToInt()
    return if (total % 60 == 0) "${total / 60}g" else "${total / 60}g ${total % 60}p"
}
