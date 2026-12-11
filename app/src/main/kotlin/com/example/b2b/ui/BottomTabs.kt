package com.example.b2b.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.AppColors

/** Bốn tab của thanh đáy (web `Footer` mobile: Trang chủ · Đã lưu · Đặt chỗ của tôi · Tài khoản). */
enum class BottomTab(val label: String, val icon: ImageVector) {
    HOME("Trang chủ", Lucide.House),
    SAVED("Đã lưu", Lucide.Heart),
    BOOKINGS("Đặt chỗ của tôi", Lucide.Copy),
    ACCOUNT("Tài khoản", Lucide.IdCard),
}

/** Bàn phím đang mở → thanh đáy ẩn (nằm lơ lửng trên bàn phím chỉ ăn chỗ, như web trên trình duyệt di động). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun imeShown(): Boolean = WindowInsets.isImeVisible

/** Cỡ chữ hệ thống tối đa mà thanh đáy theo (chữ 1.5 làm nhãn "Đặt chỗ của tôi" xuống 2 dòng bị cắt — dogfood mobile vòng 14). */
private const val BAR_MAX_FONT_SCALE = 1.2f

/** C45 — thanh 4 nút dính đáy: cao ≥ 60, nền surface, kẻ trên; mục đang xem màu primary, còn lại màu chữ. */
@Composable
fun BottomTabs(selected: BottomTab?, onSelect: (BottomTab) -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, BAR_MAX_FONT_SCALE))) {
        Column(modifier.fillMaxWidth().background(AppColors.Surface)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Divider))
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.SpaceAround) {
                BottomTab.entries.forEach { tab ->
                    val on = tab == selected
                    val tone = if (on) AppColors.Primary else AppColors.Text
                    Column(
                        Modifier.weight(1f).fillMaxHeight().heightIn(min = 60.dp).semantics { this.selected = on }
                            .clickable(role = Role.Tab) { onSelect(tab) }.padding(top = 10.dp, bottom = 6.dp, start = 2.dp, end = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Top),
                    ) {
                        Icon(tab.icon, contentDescription = null, tint = tone, modifier = Modifier.size(20.dp))
                        Text(
                            tab.label,
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tone,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
