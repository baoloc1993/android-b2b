package com.example.b2b.feature.flightsearch.results

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.model.Money
import com.example.b2b.feature.flightsearch.WebBorder
import com.example.b2b.feature.flightsearch.WebBorderLight
import com.example.b2b.feature.flightsearch.WebIcons
import com.example.b2b.feature.flightsearch.WebMuted
import com.example.b2b.feature.flightsearch.WebPrimary
import com.example.b2b.feature.flightsearch.WebText
import com.example.b2b.feature.flightsearch.domain.FareQuote
import com.example.b2b.feature.flightsearch.domain.FareRules
import com.example.b2b.feature.flightsearch.domain.Flight
import com.example.b2b.feature.flightsearch.domain.RuleKind
import com.example.b2b.feature.flightsearch.domain.RuleState
import com.example.b2b.feature.flightsearch.domain.baggageIncluded
import com.example.b2b.feature.flightsearch.domain.baggageText
import com.example.b2b.feature.flightsearch.domain.durationLabel
import com.example.b2b.feature.flightsearch.form.webDate

/*
 * S12 dựng theo `FlightDetailModal` + `FlightDetailTabs` + `FareClassColumn` của web (375px): đầu trắng, hàng tab 12 / 600
 * gạch chân 3, thân `#f4f4f4`, thẻ hạng vé rộng 350 cuộn ngang, nút "Đặt vé" ghim đáy cao 46. Authority 2026-10-02: hardcode theo web.
 */

private val Slate800 = Color(0xFF1E293B)
private val Slate600 = Color(0xFF334155)
private val Slate500 = Color(0xFF64748B)
private val Slate200 = Color(0xFFE2E8F0)
private val TabBodyBg = Color(0xFFF0F3FF) // web: bg-[#f0f3ff]

/** S12 Chi tiết chuyến + hạng vé + điều kiện vé (AC-4, AC-5). */
@Composable
internal fun DetailScreen(ui: ResultsUi, d: Detail, f: Flight, vm: ResultsViewModel) {
    val quote = f.quotes.firstOrNull { it.priceId == d.priceId } ?: f.price
    val action = if (d.leg == Leg.OUTBOUND && ui.query.roundTrip) "Chọn" else "Đặt vé"
    Column(Modifier.fillMaxSize().background(Color.White)) {
        AppTopBar(f.airlineName, "‹", "Đóng chi tiết", vm::closeDetail)
        Text(
            "${f.flightNumber} · ${f.depTime} → ${f.arrTime}",
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            fontSize = 12.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = WebMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Tabs(d.tab, vm::setDetailTab)
        Box(Modifier.weight(1f).fillMaxWidth().background(WebBorderLight), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
                when (d.tab) {
                    0 -> DetailTab(ui, d, f, vm)
                    else -> RulesTab(ui, d, f, quote, if (d.tab == 1) RuleKind.REFUND else RuleKind.CHANGE, vm)
                }
            }
        }
        // web: thanh ghim đáy p-4, nút 343×46 bo 10, chữ 17 / 700.
        Box(Modifier.fillMaxWidth().shadow(4.dp).background(Color.White).navigationBarsPadding().padding(16.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .background(WebPrimary, RoundedCornerShape(10.dp))
                    .clickable(enabled = quote != null, role = Role.Button) { quote?.let { vm.pick(d.leg, f, it) } },
                contentAlignment = Alignment.Center,
            ) { Text(action, fontSize = 17.sp, lineHeight = 25.5.sp, fontWeight = FontWeight.Bold, color = Color.White) }
        }
    }
}

/** Hàng tab trắng cao 40, viền dưới `#dbdbdb`; chữ 12 / 600, tab chọn primary + gạch chân 3. */
@Composable
private fun Tabs(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .drawBehind { drawLine(WebBorder, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1.dp.toPx()) },
    ) {
        listOf("Chi tiết", "Hoàn vé", "Đổi lịch").forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .drawBehind {
                        if (on) drawRect(WebPrimary, Offset(0f, size.height - 3.dp.toPx()), size.copy(height = 3.dp.toPx()))
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (on) WebPrimary else WebText,
                )
            }
        }
    }
}

@Composable
private fun DetailTab(ui: ResultsUi, d: Detail, f: Flight, vm: ResultsViewModel) {
    val action = if (d.leg == Leg.OUTBOUND && ui.query.roundTrip) "Chọn" else "Đặt vé"
    // web: thẻ hạng vé rộng 350, cuộn ngang, lề 13.
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        f.quotes.forEach { q ->
            QuoteCard(f, q, q.priceId == d.priceId && f.quotes.size > 1, action, ui.query.totalPax, onSelect = {
                vm.selectDetailQuote(q.priceId)
            }, onBook = { vm.pick(d.leg, f, q) })
        }
    }
}

@Composable
private fun QuoteCard(f: Flight, q: FareQuote, selected: Boolean, action: String, pax: Int, onSelect: () -> Unit, onBook: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    // Thẻ rộng 350 của web: máy ≤ 382dp thì thu theo màn (trừ lề 2 × 16) — không dính mép phải (vòng 13, dogfood mobile #5).
    val cardWidth = minOf(350.dp, androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - 32.dp)
    Column(
        Modifier
            .width(cardWidth)
            .background(Color.White, shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) WebPrimary else Slate200, shape)
            .clickable(role = Role.RadioButton, onClick = onSelect)
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                q.label,
                Modifier.weight(1f, fill = false),
                fontSize = 14.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Bold,
                color = Slate800
            )
            if (q.showSeats && q.seats != null) {
                Text(
                    "Còn ${q.seats}",
                    Modifier.padding(start = 8.dp).background(Color(0xFFFEE2E2), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp),
                    fontSize = 11.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFCB221B),
                )
            }
            if (q.isBestPrice) {
                Text(
                    "Giá tốt nhất",
                    Modifier.padding(start = 6.dp).background(AppColors.Warning, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp),
                    fontSize = 11.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Heading("Chi tiết chuyến bay")
        Spacer(Modifier.height(4.dp))
        f.segments.forEachIndexed { i, s ->
            val depDate = parseFlightDate(f.depDate)
            val first = i == 0
            val last = i == f.segments.lastIndex
            Timeline(
                depTime = s.depTime,
                depDate = if (first) depDate?.let(::webDate) else null,
                depAirport = "${s.depCity.ifEmpty { s.depAirport }} (${s.depAirport})" + (s.depTerminal?.let { " · Nhà ga $it" } ?: ""),
                depName = s.depAirportName.ifEmpty { s.depCity },
                duration = durationLabel(s.elapsedMinutes),
                airline = s.airlineName,
                flightLine = s.flightNumber + (q.ticketClass?.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""),
                equipment = s.equipment.takeIf { it.isNotBlank() },
                arrTime = s.arrTime,
                arrDate = if (last) depDate?.plusDays(f.nextDay.toLong())?.let(::webDate) else null,
                arrAirport = "${s.arrCity.ifEmpty { s.arrAirport }} (${s.arrAirport})" + (s.arrTerminal?.let { " · Nhà ga $it" } ?: ""),
                arrName = s.arrAirportName.ifEmpty { s.arrCity },
            )
            if (!last && s.waitMinutes > 0) {
                Text(
                    "Nối chuyến tại ${s.arrCity.ifEmpty { s.arrAirport }} · chờ ${durationLabel(s.waitMinutes)}",
                    Modifier.padding(
                        vertical = 8.dp
                    ).background(WebBorderLight, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
                    fontSize = 11.sp,
                    lineHeight = 16.5.sp,
                    color = Slate600,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Heading("Hành lý")
        Spacer(Modifier.height(4.dp))
        BaggageLine(WebIcons.Briefcase, "Hành lý xách tay:", baggageText(q.carryOn), baggageIncluded(q.carryOn))
        BaggageLine(WebIcons.Luggage, "Hành lý ký gửi:", baggageText(q.checked), baggageIncluded(q.checked))
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Slate200))
        Spacer(Modifier.height(8.dp))
        if (q.totalBasePrice > 0) PriceLine("Giá cơ bản", Money.vnd(q.totalBasePrice), false)
        PriceLine("Giá / khách", Money.vnd(q.pricePerPax), false)
        // Giá / khách là trung bình cả đoàn (kể cả em bé) như BE tính; ghi rõ tổng là của cả đoàn (dogfood newbie vòng 2).
        if (q.totalPrice > 0) PriceLine("Tổng giá vé ($pax khách)", Money.vnd(q.totalPrice), true)
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(32.dp)
                .background(WebPrimary, RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onBook)
                .semantics { contentDescription = "$action hạng ${q.label}" },
            contentAlignment = Alignment.Center,
        ) { Text(action, fontSize = 13.sp, lineHeight = 19.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = Slate600)
}

/** web: cột giờ (64) · trục dọc có hai chấm · cột chữ; chấm đầu rỗng, chấm cuối đặc primary; thời lượng giữa trục. */
@Composable
private fun Timeline(
    depTime: String,
    depDate: String?,
    depAirport: String,
    depName: String,
    duration: String,
    airline: String,
    flightLine: String,
    equipment: String?,
    arrTime: String,
    arrDate: String?,
    arrAirport: String,
    arrName: String,
) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.width(64.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(depTime, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, color = Slate800)
                if (depDate != null) Text(depDate, fontSize = 11.sp, lineHeight = 16.5.sp, color = Slate500)
            }
            Text(duration, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = Slate500)
            Column {
                Text(arrTime, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, color = Slate800)
                if (arrDate != null) Text(arrDate, fontSize = 11.sp, lineHeight = 16.5.sp, color = Slate500)
            }
        }
        Canvas(Modifier.width(28.dp).fillMaxHeight()) {
            val x = size.width / 2
            val r = 6.dp.toPx()
            val top = r + 2.dp.toPx()
            val bottom = size.height - 33.dp.toPx() + 7.5.dp.toPx()
            drawLine(Slate600, Offset(x, top), Offset(x, bottom), 2.dp.toPx())
            drawCircle(Color.White, r, Offset(x, top))
            drawCircle(Slate600, r, Offset(x, top), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            drawCircle(WebPrimary, r, Offset(x, bottom))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text(depAirport, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, color = Slate800)
                Text(depName, fontSize = 12.sp, lineHeight = 18.sp, color = Slate500)
            }
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(airline, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = Slate800)
                }
                Text(flightLine, fontSize = 12.sp, lineHeight = 18.sp, color = Slate500)
                if (equipment != null) Text("Máy bay $equipment", fontSize = 12.sp, lineHeight = 18.sp, color = Slate500)
            }
            Column {
                Text(arrAirport, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, color = Slate800)
                Text(arrName, fontSize = 12.sp, lineHeight = 18.sp, color = Slate500)
            }
        }
    }
}

@Composable
private fun BaggageLine(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String, included: Boolean) {
    Row(Modifier.fillMaxWidth().height(22.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (included) WebPrimary else WebMuted, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, Modifier.weight(1f), fontSize = 12.sp, lineHeight = 18.sp, color = Slate600)
        Text(value, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = Slate800)
    }
}

@Composable
private fun PriceLine(label: String, value: String, strong: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            Modifier.weight(1f),
            fontSize = 12.sp,
            lineHeight = 18.sp,
            fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal,
            color = if (strong) Slate800 else Slate600,
        )
        Text(value, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = WebPrimary)
    }
}

@Composable
private fun RulesTab(ui: ResultsUi, d: Detail, f: Flight, quote: FareQuote?, kind: RuleKind, vm: ResultsViewModel) {
    val shape = RoundedCornerShape(10.dp)
    Column(Modifier.padding(horizontal = 13.dp).fillMaxWidth().background(Color.White, shape).clip(shape)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(f.airlineName, fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = WebText)
        }
        Text(
            "${f.depCity}→${f.arrCity}" + (quote?.let { " • ${it.label}" } ?: ""),
            Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp),
            fontSize = 11.sp,
            lineHeight = 16.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = WebMuted,
        )
        when (val r = ui.rules[vm.ruleKey(d)]) {
            null, RuleLoad.Loading -> Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), color = WebPrimary, strokeWidth = 2.5.dp)
            }
            is RuleLoad.Failed -> Box(Modifier.padding(12.dp)) {
                ErrorStrip(
                    if (r.offline) "Không có kết nối mạng. Kiểm tra mạng và thử lại." else "Máy chủ đang gặp lỗi. Vui lòng thử lại sau.",
                    "Thử lại",
                    vm::retryRules,
                )
            }
            is RuleLoad.Ready -> {
                val v = FareRules.view(r.dto, kind)
                if (v.state == RuleState.NO_DATA) {
                    Text(
                        FareRules.NO_DATA,
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 32.dp),
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        color = WebMuted,
                    )
                } else {
                    // web: dải xám `#dbdbdb` (icon + câu 16 / 600), rồi thẻ chính sách: tiêu đề 14 / 600, dòng phụ 12, gạch đầu dòng 13.
                    Row(
                        Modifier.fillMaxWidth().background(WebBorder).padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Lucide.CircleAlert, null, tint = WebText, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            v.headline,
                            Modifier.weight(1f),
                            fontSize = 16.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WebText
                        )
                    }
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            if (kind == RuleKind.REFUND) "Chính sách hoàn vé của bạn" else "Chính sách đổi lịch của bạn",
                            fontSize = 14.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WebText,
                        )
                        quote?.let { Text("Áp dụng cho hạng vé ${it.label}", fontSize = 12.sp, lineHeight = 18.sp, color = WebMuted) }
                        v.lines.forEach { Text("• $it", fontSize = 13.sp, lineHeight = 19.5.sp, color = WebText) }
                        if (v.state == RuleState.AIRLINE_POLICY) {
                            Text(
                                "Phí và điều kiện sẽ phụ thuộc vào chính sách của hãng hàng không " +
                                    "và được thông báo sau khi bạn gửi yêu cầu.",
                                Modifier.padding(top = 6.dp),
                                fontSize = 13.sp,
                                lineHeight = 21.125.sp,
                                color = WebText,
                            )
                        }
                        v.serviceFee?.let { Text(it, fontSize = 12.sp, lineHeight = 18.sp, color = WebMuted) }
                    }
                }
            }
        }
    }
}

/** `DepDate` của BE: `yyyy-MM-dd[Thh:mm:ss]` hoặc `dd/MM/yyyy` — nhận cả hai, sai dạng → null. */
internal fun parseFlightDate(s: String): LocalDate? {
    val t = s.trim().take(10)
    return runCatching { LocalDate.parse(t) }.getOrNull()
        ?: runCatching { LocalDate.parse(t, java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrNull()
}
