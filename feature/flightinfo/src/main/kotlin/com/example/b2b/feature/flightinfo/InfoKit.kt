package com.example.b2b.feature.flightinfo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

/*
 * Bộ dựng chung của S13 / S14 theo `FlightStatusSearchFormMobile.tsx` / `ScheduleSearchFormMobile.tsx` (cùng ngôn ngữ với
 * form tìm vé: thẻ trắng bo 20, dòng cao 41, nút cao 45 bo 10). Authority 2026-10-02: hardcode theo web.
 */

/** web `formatDayjsDisplayDate` ở form tra cứu: `T6, 2 thg 10`. */
internal fun infoDate(d: LocalDate): String {
    val dow = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")[d.dayOfWeek.value - 1]
    return "$dow, ${d.dayOfMonth} thg ${d.monthValue}"
}

@Composable
internal fun InfoText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = WebText,
    size: Float = 12f,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = 1,
) {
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

/** Nền trang: dải gradient cao 240 như trang chủ (web `bg-homepage-mobile-header`) rồi `#f2f2f2`. */
@Composable
internal fun GradientPage(content: @Composable () -> Unit) {
    val base = Brush.verticalGradient(0.12f to WebPrimary, 0.9f to Color(0xFFF2F2F2))
    val overlay = Brush.verticalGradient(0f to WebPrimary, 0.45f to WebPrimary.copy(alpha = 0f))
    Box(Modifier.fillMaxSize().background(Color(0xFFF2F2F2))) {
        Box(Modifier.fillMaxWidth().height(240.dp).background(base).background(overlay))
        content()
    }
}

/** Thẻ form của web: trắng, bo 20, `shadow-lg`. */
@Composable
internal fun FormCard(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(8.dp, shape, ambientColor = Color(0x1A000000), spotColor = Color(0x1A000000))
            .background(Color.White, shape)
            .clip(shape),
    ) { content() }
}

/** Dòng cao 41 (40 + viền dưới 1 `#f0f0f0`). */
@Composable
internal fun InfoLine(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .height(41.dp)
            .drawBehind { drawLine(WebLine, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1.dp.toPx()) },
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
internal fun PlaceLine(icon: ImageVector, field: String, value: String?, placeholder: String, onClick: () -> Unit) {
    InfoLine(
        Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$field: ${value ?: placeholder}" },
    ) {
        Icon(icon, null, tint = Color(0xFF333333), modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(12.dp))
        InfoText(value ?: placeholder, Modifier.weight(1f).padding(end = 40.dp), color = if (value == null) WebMuted else WebText)
    }
}

@Composable
internal fun DateLine(label: String, date: LocalDate, onClick: () -> Unit) {
    InfoLine(
        Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$label: ${infoDate(date)}" },
    ) {
        Icon(WebIcons.Calendar, null, tint = Color(0xFF333333), modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(12.dp))
        InfoText(infoDate(date))
    }
}

/** Nút của form: cao 45, bo 10, chữ 14 / 400, bóng nhẹ; đang tải: vòng quay + chữ. */
@Composable
internal fun InfoButton(label: String, loadingLabel: String, loading: Boolean, onClick: () -> Unit) {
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
        Text(if (loading) loadingLabel else label, fontSize = 14.sp, lineHeight = 22.sp, color = Color.White)
    }
}

/** Nút đảo 30×30 bo 5 viền `#dbdbdb`, icon xoay 90. */
@Composable
internal fun InfoSwap(modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .size(30.dp)
            .background(Color.White, RoundedCornerShape(5.dp))
            .border(1.dp, WebBorder, RoundedCornerShape(5.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Đảo chiều" },
        contentAlignment = Alignment.Center,
    ) { Icon(WebIcons.Exchange, null, tint = WebPrimary, modifier = Modifier.size(20.dp).rotate(90f)) }
}

/** Khối rỗng / trạng thái của web: chữ 15 / 500 `slate-500` giữa vùng (py 64). */
@Composable
internal fun InfoEmpty(title: String, body: @Composable () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, fontSize = 15.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, color = Slate500)
        body()
    }
}

internal val Slate500 = Color(0xFF64748B)
