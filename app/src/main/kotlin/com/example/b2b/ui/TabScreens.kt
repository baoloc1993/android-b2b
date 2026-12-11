@file:Suppress("ktlint:standard:max-line-length")

package com.example.b2b.ui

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.CutoutGradient
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.ServerErrorPanel
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.loadable
import com.example.b2b.feature.flightsearch.form.FlightSearchForm
import com.example.b2b.feature.flightsearch.form.PlaceField
import com.example.b2b.feature.flightsearch.form.SearchFormViewModel
import com.example.b2b.feature.flightsearch.form.SearchStarted
import com.example.b2b.feature.home.AttractionsSection
import com.example.b2b.feature.home.SiteFooter
import com.example.b2b.feature.home.WhySection
import com.example.b2b.feature.order.data.OrderRepository
import com.example.b2b.feature.order.data.ReservationDto
import com.example.b2b.feature.order.domain.OrderRules
import com.example.b2b.feature.order.reservations.ReservationCard

/** Thanh tiêu đề của màn gốc một tab: có ☰ khi drawer không cố định. */
@Composable
private fun TabTopBar(title: String, onOpenMenu: (() -> Unit)?) {
    if (onOpenMenu != null) AppTopBar(title, "☰", "Mở menu", onOpenMenu) else AppTopBar(title, null, "", {})
}

/** Khối cuối chung của S73 / S74: "Vì sao…", "Điểm tham quan…", chân trang. */
@Composable
private fun TabTail() {
    Column(Modifier.padding(horizontal = 12.dp)) {
        WhySection()
        AttractionsSection()
    }
    SiteFooter()
}

// ── S71 Vé máy bay ───────────────────────────────────────────────────────────────────────────

private val HeroGradient = Brush.verticalGradient(
    0f to AppColors.Primary,
    0.12f to AppColors.Primary,
    0.9f to AppColors.Bg,
    1f to AppColors.Bg,
)

/** S71 — form tìm vé (rời S3 ở vòng 14, = web `/flights/search`): tiêu đề hero + form + chân trang. */
@Composable
fun FlightSearchScreen(
    vm: SearchFormViewModel,
    onBack: () -> Unit,
    onPickPlace: (PlaceField) -> Unit,
    onStarted: (SearchStarted) -> Unit,
) {
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar("Vé máy bay", "‹", "Quay lại", onBack)
        CutoutGradient(solid = 0.dp, gradient = 240.dp)
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(240.dp).background(HeroGradient))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                    Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "Đi khắp muôn nơi cùng DemoTravel",
                            Modifier.fillMaxWidth().semantics { heading() },
                            color = Color.White,
                            fontSize = 18.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
                            Badge(Lucide.ShieldCheck, "Thanh toán an toàn")
                            Badge(Lucide.Clock, "Hỗ trợ nhanh chóng")
                        }
                        FlightSearchForm(vm = vm, onPickPlace = onPickPlace, onStarted = onStarted)
                    }
                    Spacer(Modifier.height(8.dp))
                    SiteFooter()
                }
            }
        }
    }
}

@Composable
private fun Badge(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ── S73 Đặt chỗ của tôi ──────────────────────────────────────────────────────────────────────

@HiltViewModel
class MyBookingsViewModel @Inject constructor(private val repo: OrderRepository) : ViewModel() {
    private val _load = MutableStateFlow<Loadable<List<ReservationDto>>>(Loadable.Loading)
    val load: StateFlow<Loadable<List<ReservationDto>>> = _load.asStateFlow()

    /** 5 đặt chỗ gần nhất (web `FlightsTab`: trang 1, cỡ 5; app dùng trang 1 của S26 rồi lấy 5 đầu — cùng thứ tự). */
    fun reload() {
        _load.value = Loadable.Loading
        viewModelScope.launch { _load.value = loadable { repo.reservations(1).items.take(RECENT) } }
    }

    private companion object {
        const val RECENT = 5
    }
}

/** S73 — web `/account?tab=flights`: "Đặt chỗ gần đây" + hai nút tấm + 5 thẻ + "Xem tất cả" + khối cuối. */
@Composable
fun MyBookingsScreen(
    vm: MyBookingsViewModel,
    canView: Boolean,
    onOpenMenu: (() -> Unit)?,
    onHome: () -> Unit,
    onOpen: (Long) -> Unit,
    onSeeAll: () -> Unit,
    onSearchFlights: () -> Unit,
) {
    val load by vm.load.collectAsStateWithLifecycle()
    // Chỉ gọi API khi có quyền (reviewer T-2 vòng 14); mỗi lần vào tab tải lại.
    androidx.compose.runtime.LaunchedEffect(canView) { if (canView) vm.reload() }
    var peace by rememberSaveable { mutableStateOf(false) }
    var find by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        TabTopBar("Đặt chỗ của tôi", onOpenMenu)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                if (!canView) {
                    ForbiddenPanel(onBack = onHome, functionCode = "RESERVATION_MGMT")
                } else {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(
                            Modifier.fillMaxWidth().background(AppColors.Surface, RoundedCornerShape(10.dp)).padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                "Đặt chỗ gần đây",
                                Modifier.padding(start = 4.dp, top = 4.dp).semantics { heading() },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AppColors.Text,
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Pill("Yên tâm lên đường", Lucide.ShieldCheck, AppColors.Primary, Modifier.weight(1f)) { peace = true }
                                Pill("Cần tìm đơn?", Lucide.Search, AppColors.Text, Modifier.weight(1f)) { find = true }
                            }
                        }
                        when (val l = load) {
                            Loadable.Loading -> repeat(3) { SkeletonBox(Modifier.fillMaxWidth().height(96.dp)) }
                            is Loadable.Forbidden -> ForbiddenPanel(onBack = onHome, functionCode = l.code)
                            is Loadable.Failed ->
                                if (l.network) {
                                    NetworkErrorPanel(vm::reload, title = "Không thể tải đặt chỗ của bạn")
                                } else {
                                    ServerErrorPanel(
                                        vm::reload,
                                        title = "Không thể tải đặt chỗ của bạn",
                                        message = "Máy chủ đang gặp lỗi. Vui lòng thử lại sau."
                                    )
                                }
                            Loadable.NotFound -> EmptyPanel(
                                "Không có đơn đặt chỗ chuyến bay nào.",
                                null,
                                actionLabel = "Tìm vé",
                                onAction = onSearchFlights
                            )
                            is Loadable.Ready ->
                                if (l.value.isEmpty()) {
                                    EmptyPanel(
                                        "Không có đơn đặt chỗ chuyến bay nào.",
                                        null,
                                        actionLabel = "Tìm vé",
                                        onAction = onSearchFlights
                                    )
                                } else {
                                    l.value.forEach { r -> ReservationCard(r) { onOpen(r.orderId) } }
                                    LinkButton(
                                        "Xem tất cả đặt chỗ →",
                                        onSeeAll,
                                        Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)
                                    )
                                }
                        }
                    }
                }
                TabTail()
            }
        }
    }
    if (peace) PeaceOfMindSheet { peace = false }
    if (find) {
        FindBookingSheet((load as? Loadable.Ready)?.value.orEmpty(), onOpen = {
            find = false
            onOpen(it)
        }) { find = false }
    }
}

@Composable
private fun Pill(text: String, icon: ImageVector, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.heightIn(
            min = 48.dp
        ).background(AppColors.Bg, RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text(text, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = tint, textAlign = TextAlign.Center)
    }
}

/** Tấm "Tìm đơn đặt chỗ": lọc tại chỗ trong các đặt chỗ đã tải (web `SearchBookingModal`). */
@Composable
private fun FindBookingSheet(rows: List<ReservationDto>, onOpen: (Long) -> Unit, onDismiss: () -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    AppBottomSheet(title = "Tìm đơn đặt chỗ", onDismiss = onDismiss) {
        AppTextField(
            label = "",
            value = q,
            onValueChange = { q = it },
            clearable = true,
            placeholder = "Mã đơn, chuyến bay, điểm đi, hãng bay",
        )
        val hits = if (q.isBlank()) emptyList() else rows.filter { OrderRules.matchesReservation(it, q) }
        if (q.isNotBlank() && hits.isEmpty()) {
            Text(
                "Không tìm thấy đơn đặt chỗ phù hợp.",
                Modifier.fillMaxWidth().padding(vertical = 24.dp),
                textAlign = TextAlign.Center,
                fontSize = 14.sp,
                color = AppColors.TextMuted
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { hits.forEach { r -> ReservationCard(r) { onOpen(r.orderId) } } }
    }
}

private enum class Peace(val label: String) { SERVICE("Dịch vụ"), HOTEL("Khách sạn"), FLIGHT("Chuyến bay"), COMBO("Combo") }

private data class PeaceItem(val icon: ImageVector, val title: String, val body: String)

private val peaceItems: Map<Peace, List<PeaceItem>> = mapOf(
    Peace.SERVICE to listOf(
        PeaceItem(Lucide.Clock, "Hỗ trợ toàn cầu trong 30 giây", "Chúng tôi thường trả lời điện thoại trong vòng 30 giây"),
        PeaceItem(Lucide.MessageSquareWarning, "Đến Với Chúng Tôi Theo Cách Của Bạn", "Liên hệ với chúng tôi qua điện thoại hoặc tính năng trò chuyện"),
        PeaceItem(Lucide.Link, "Được Hỗ Trợ Chỉ Với Một Cú Click", "Bạn có thể liên hệ với chúng tôi thật dễ dàng"),
        PeaceItem(Lucide.Phone, "Cuộc Gọi Internet Miễn Phí", "Liên lạc với chúng tôi bằng chức năng gọi internet miễn phí trong ứng dụng"),
    ),
    Peace.HOTEL to listOf(
        PeaceItem(Lucide.ShieldCheck, "Bảo Đảm Hủy", "Bạn thay đổi kế hoạch? Trong thời gian có hạn, bạn có thể hủy đặt phòng khách sạn đối với một số loại phòng – hoàn toàn miễn phí."),
        PeaceItem(Lucide.ShieldCheck, "Bảo Đảm Đặt Vé Máy Bay & Đặt Phòng Khách Sạn", "Đối với gói chuyến bay + khách sạn được đặt trên DemoTravel, bạn có thể hủy đặt phòng khách sạn miễn phí nếu không thể đến khách sạn vào đúng ngày nhận phòng do đổi chuyến bay"),
        PeaceItem(Lucide.ShieldCheck, "Bảo Đảm Lưu Trú Khách Sạn", "Nếu bạn không lấy được phòng đã sắp xếp sau khi đến cơ sở lưu trú, DemoTravel sẽ cố gắng hết sức để điều phối chỗ ở cho bạn."),
        PeaceItem(Lucide.ShieldCheck, "Bảo Đảm Đặt Phòng Khách Sạn", "Nếu có thay đổi sau khi kỳ nghỉ của bạn đã được xác nhận, DemoTravel sẽ cố gắng hết sức để điều phối chỗ ở cho bạn."),
    ),
    Peace.FLIGHT to listOf(
        PeaceItem(Lucide.ShieldCheck, "Bảo Đảm Giá Vé", "DemoTravel bảo đảm giá vé máy bay của bạn sẽ không thay đổi sau khi khoản thanh toán đã được xác nhận."),
        PeaceItem(Lucide.ShieldCheck, "Bảo Đảm Đặt Vé Máy Bay", "An tâm du lịch – vé máy bay của bạn được DemoTravel bảo vệ hoàn toàn."),
        PeaceItem(Lucide.ShieldCheck, "Bảo Đảm Đặt Vé Máy Bay & Đặt Phòng Khách Sạn", "Đối với gói chuyến bay + khách sạn được đặt trên DemoTravel, bạn có thể hủy đặt phòng khách sạn miễn phí nếu không thể đến khách sạn vào đúng ngày nhận phòng do đổi chuyến bay."),
    ),
    Peace.COMBO to listOf(
        PeaceItem(Lucide.ShieldCheck, "Bảo Đảm Đặt Vé Máy Bay & Đặt Phòng Khách Sạn", "Đối với gói chuyến bay + khách sạn được đặt trên DemoTravel, bạn có thể hủy đặt phòng khách sạn miễn phí nếu không thể đến khách sạn vào đúng ngày nhận phòng do đổi chuyến bay."),
    ),
)

/** Tấm "Yên tâm lên đường" (web `PeaceOfMindModal`): 4 tab, nội dung tĩnh. */
@Composable
private fun PeaceOfMindSheet(onDismiss: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Peace.SERVICE) }
    AppBottomSheet(title = "Yên tâm lên đường", onDismiss = onDismiss) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Peace.entries.forEach { p ->
                val on = p == tab
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).semantics { selected = on }.clickable(role = Role.Tab) { tab = p }
                        .background(if (on) AppColors.PrimarySoft else Color.Transparent, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        p.label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (on) AppColors.Primary else AppColors.Text,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        peaceItems.getValue(tab).forEach { it ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(it.icon, contentDescription = null, tint = AppColors.Primary, modifier = Modifier.size(24.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(it.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
                    Text(it.body, fontSize = 12.sp, lineHeight = 18.sp, color = AppColors.TextMuted)
                }
            }
        }
    }
}

// ── S74 Đã lưu · khuôn "đang phát triển" ─────────────────────────────────────────────────────

/** S74 — web `/account?tab=saved`: thẻ "Tính năng đang được phát triển" + khối cuối. */
@Composable
fun SavedScreen(onOpenMenu: (() -> Unit)?) {
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        TabTopBar("Đã lưu", onOpenMenu)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                Column(
                    Modifier.padding(
                        12.dp
                    ).fillMaxWidth().background(
                        AppColors.Surface,
                        RoundedCornerShape(10.dp)
                    ).border(1.dp, AppColors.Divider, RoundedCornerShape(10.dp)).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(40.dp).background(AppColors.Bg, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Lucide.Wrench, contentDescription = null, tint = AppColors.TextMuted, modifier = Modifier.size(20.dp))
                    }
                    Text(
                        "Tính năng đang được phát triển",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.Text,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        "Chúng tôi đang nỗ lực hoàn thiện giao diện này trong thời gian sớm nhất.",
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = AppColors.TextMuted,
                        textAlign = TextAlign.Center,
                    )
                }
                TabTail()
            }
        }
    }
}

/** Ô dịch vụ chưa có trang (web `MenuPlaceholderPage`): "Màn hình đang phát triển" + "Đường dẫn: /<path>". */
@Composable
fun DevPlaceholderScreen(label: String, path: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar(label, "‹", "Quay lại", onBack)
        EmptyPanel("Màn hình đang phát triển", "Đường dẫn: $path", icon = Lucide.Wrench)
    }
}
