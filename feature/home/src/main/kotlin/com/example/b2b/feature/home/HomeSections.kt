package com.example.b2b.feature.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.RemoteImage
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppDialog
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.model.HomeService
import com.example.b2b.core.model.HomeServices
import com.example.b2b.feature.home.domain.Activity
import com.example.b2b.feature.home.domain.ActivityTag
import com.example.b2b.feature.home.domain.DealFlight
import com.example.b2b.feature.home.domain.LandingItem
import com.example.b2b.feature.home.domain.Voucher

/** Địa chỉ web đại lý — liên kết chân trang mở ở trình duyệt hệ thống (DECISIONS 2026-10-15). */
const val WEB_ORIGIN = "https://b2b.example.com"

/** Mở [url] ở trình duyệt hệ thống; không có trình duyệt → bỏ qua (ghi log). */
fun openUrl(context: Context, url: String) {
    // Chỉ https: không mở intent: / tel: / file: dù có người gọi bằng URL thô từ BE sau này (reviewer T-1 vòng 14).
    if (!url.startsWith("https://")) return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Timber.w(e, "không mở được %s", url)
    }
}

// Màu DỮ LIỆU chép từ cấu hình web (không phải token — `DECISIONS.md` 2026-10-15): viền phiếu, cam tag Hot / giảm giá, sao.
private val VoucherBorder = Color(0xFFFFD4A7)
private val HotOrange = Color(0xFFFD6500)
private val SectionGap = 12.dp

private fun serviceIcon(key: String): ImageVector = when (key) {
    "flight" -> Lucide.Plane
    "tour" -> Lucide.TentTree
    "hotel" -> Lucide.Hotel
    "train" -> Lucide.TramFront
    "car" -> Lucide.Car
    "sim" -> Lucide.CardSim
    "ticket" -> Lucide.TicketPercent
    "insurance" -> Lucide.HandCoins
    "piggy" -> Lucide.PiggyBank
    "landmark" -> Lucide.Landmark
    else -> Lucide.ContactRound
}

// ── C39 Tiêu đề mục ──────────────────────────────────────────────────────────────────────────

/** C39 — web `SectionHeading` mobile: 13px đậm, chevron › trang trí bên phải (web không gắn hành động). */
@Composable
fun HomeSectionTitle(title: String, chevron: Boolean = false, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(top = 24.dp, bottom = SectionGap), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            Modifier.weight(1f).semantics { heading() },
            fontSize = 13.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = AppColors.Text,
        )
        if (chevron) Icon(Lucide.ChevronRight, contentDescription = null, tint = AppColors.Text, modifier = Modifier.size(24.dp))
    }
}

// ── C38 Slider dịch vụ ───────────────────────────────────────────────────────────────────────

/** C38 — 2 trang × lưới 3 cột, 11 ô, chấm trang, tự chạy 5 giây và dừng khi đang kéo (web `HomepageMobileServicesSlider`). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ServiceSlider(onOpen: (HomeService) -> Unit, modifier: Modifier = Modifier) {
    val pager = rememberPagerState(pageCount = { HomeServices.pages.size })
    val scope = rememberCoroutineScope()
    val pressed by pager.interactionSource.collectIsPressedAsState()
    LaunchedEffect(pager.currentPage, pager.isScrollInProgress, pressed) {
        if (!pager.isScrollInProgress && !pressed) {
            delay(AUTOPLAY_MS)
            pager.animateScrollToPage((pager.currentPage + 1) % HomeServices.pages.size)
        }
    }
    val shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)
    val card = Brush.verticalGradient(0f to Color.White, 0.39f to Color.White, 0.89f to AppColors.Bg, 1f to AppColors.Bg)
    Column(modifier.fillMaxWidth().background(card, shape).padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 8.dp)) {
        HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) { page ->
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                HomeServices.pages[page].chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { s -> ServiceTile(s, { onOpen(s) }, Modifier.weight(1f)) }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            repeat(HomeServices.pages.size) { i ->
                // Vùng chạm 48dp quanh chấm 6dp (vòng 9: vùng chạm tối thiểu).
                Box(
                    Modifier.size(width = 36.dp, height = 48.dp)
                        .clickable(role = Role.Button, onClickLabel = "Trang ${i + 1}") { scope.launch { pager.animateScrollToPage(i) } },
                    contentAlignment = Alignment.Center,
                ) {
                    val on = pager.currentPage == i
                    Box(
                        Modifier.height(6.dp).width(if (on) 16.dp else 6.dp)
                            .background(if (on) AppColors.Primary else AppColors.Skeleton, CircleShape)
                    )
                }
            }
        }
    }
}

/** Ô dịch vụ: vòng tròn 46 (nền + viền 1 theo màu dữ liệu) + icon 24 + nhãn 12 đậm cách 8, cao tối thiểu 69. */
@Composable
private fun ServiceTile(s: HomeService, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier.heightIn(min = 69.dp).clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(46.dp).background(Color(s.bg), CircleShape).border(1.dp, Color(s.border), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(serviceIcon(s.key), contentDescription = null, tint = Color(s.tint), modifier = Modifier.size(24.dp))
        }
        Text(
            s.label,
            Modifier.padding(top = 8.dp),
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            color = AppColors.Text,
        )
    }
}

private const val AUTOPLAY_MS = 5000L

// ── Hàng thẻ cuộn ngang (web `CarouselRow` mobile) ──────────────────────────────────────────

/** Hàng thẻ cuộn ngang bắt dính, [perView] thẻ một màn, khoảng cách [gap]; web mobile: 1 phiếu / 2 thẻ ảnh một màn. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun <T> CardRow(items: List<T>, perView: Int, gap: Dp = 13.dp, content: @Composable (T, Modifier) -> Unit) {
    val state = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val itemW = (maxWidth - gap * (perView - 1)) / perView
        LazyRow(
            state = state,
            flingBehavior = rememberSnapFlingBehavior(state),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            items(items.size) { i -> content(items[i], Modifier.width(itemW)) }
        }
    }
}

/** Thẻ trắng p10 bo 10 bọc từng thẻ ở mobile (web `bg-white p-[10px] rounded-[10px] shadow-sm border`). */
@Composable
private fun WhiteWrap(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.background(AppColors.Surface, RoundedCornerShape(10.dp)).border(1.dp, AppColors.Divider, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) { content() }
}

// ── C40 Phiếu giảm giá ───────────────────────────────────────────────────────────────────────

@Composable
fun VoucherSection(vouchers: List<Voucher>) {
    var info by remember { mutableStateOf<Voucher?>(null) }
    HomeSectionTitle("Dành riêng cho người dùng mới")
    CardRow(vouchers, perView = 1) { v, m -> WhiteWrap(m) { VoucherCard(v, onInfo = { info = v }) } }
    info?.let { v ->
        AppDialog(onDismiss = { info = null }) {
            Column(Modifier.padding(AppSpace.Lg), verticalArrangement = Arrangement.spacedBy(AppSpace.Md)) {
                Text(v.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
                // Mô tả rất dài cuộn trong khung, nút "Đóng" luôn nhìn thấy (breaker vòng 14).
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    Text(v.description, fontSize = 14.sp, color = AppColors.Text)
                }
                LinkButton("Đóng", { info = null })
            }
        }
    }
}

/** C40 — cao ≥ 150 (web 140 + nút chạm 48), hai khuyết tròn + kẻ đứt chia cột icon 74 bên phải. */
@Composable
private fun VoucherCard(v: Voucher, onInfo: () -> Unit) {
    var claimed by remember { mutableStateOf(false) }
    // Bấm dồn chỉ tính lần đầu: đang "Đã nhận" thì bỏ qua mọi chạm (dogfood rushed vòng 14 — nút từng đảo qua lại).
    var pending by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val shape = RoundedCornerShape(8.dp)
    val side = 74.dp
    Box(
        Modifier.fillMaxWidth().heightIn(min = 150.dp).background(AppColors.Surface, shape).border(1.dp, VoucherBorder, shape)
            .drawBehind {
                val x = size.width - side.toPx()
                val r = 8.dp.toPx()
                val pad = 2.dp.toPx()
                drawLine(
                    VoucherBorder,
                    Offset(x, r + pad * 2),
                    Offset(x, size.height - r - pad * 2),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.dp.toPx())),
                )
                // Khuyết: tô nền thẻ bọc rồi vẽ nửa vòng viền phía trong thẻ.
                drawCircle(Color.White, r, Offset(x, 0f))
                drawCircle(Color.White, r, Offset(x, size.height))
                drawArc(VoucherBorder, 0f, 180f, false, Offset(x - r, -r), Size(r * 2, r * 2), style = Stroke(1.dp.toPx()))
                drawArc(VoucherBorder, 180f, 180f, false, Offset(x - r, size.height - r), Size(r * 2, r * 2), style = Stroke(1.dp.toPx()))
            },
    ) {
        Column(Modifier.padding(start = 20.dp, top = 24.dp, bottom = 4.dp, end = side + 48.dp)) {
            Text(
                v.name,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                v.description,
                Modifier.padding(top = 8.dp),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = AppColors.TextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            // Vùng chạm 48dp bao nút 30dp (web 30).
            Box(
                Modifier.width(180.dp).heightIn(min = 48.dp).clickable(enabled = !claimed, role = Role.Button) {
                    if (pending?.isActive == true) return@clickable
                    clipboard.setText(AnnotatedString(v.code))
                    claimed = true
                    pending = scope.launch {
                        delay(2000)
                        claimed = false
                    }
                },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.fillMaxWidth().height(
                        30.dp
                    ).background(if (claimed) AppColors.Skeleton else AppColors.Primary, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (claimed) "Đã nhận" else "Nhận tất cả",
                        fontSize = 12.sp,
                        color = if (claimed) AppColors.Text else AppColors.OnPrimary,
                    )
                }
            }
        }
        Box(
            Modifier.align(Alignment.CenterEnd).padding(end = side).size(48.dp).clickable(role = Role.Button, onClick = onInfo)
                .semantics { contentDescription = "Điều kiện chương trình" },
            contentAlignment = Alignment.Center,
        ) { Icon(Lucide.Info, contentDescription = null, tint = AppColors.TextMuted, modifier = Modifier.size(20.dp)) }
        Box(Modifier.align(Alignment.CenterEnd).width(side).height(48.dp), contentAlignment = Alignment.Center) {
            Icon(Lucide.Plane, contentDescription = null, tint = AppColors.Primary, modifier = Modifier.size(40.dp))
        }
    }
}

// ── Banner ───────────────────────────────────────────────────────────────────────────────────

private const val BANNER_URL =
    "https://files.example.com/posts/vi-vn/2026/10/01/1824/thumbs/san-ve-0-tren-livestream-demotravel-co-hoi-bay-nhat-gia-0.webp"

@Composable
fun BannerSection() {
    HomeSectionTitle("Các ưu đãi mới nhất", chevron = true)
    RemoteImage(
        BANNER_URL,
        Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp))
            .semantics { contentDescription = "Săn vé 0đ trên các phiên livestream của DemoTravel" },
    )
}

// ── C41 Thẻ ảnh phủ chữ ──────────────────────────────────────────────────────────────────────

/** C41 — 240dp, ảnh phủ kín, chữ trắng trên dải gradient tối; cả thẻ là một nút (web: nút "Mua ngay" / "Khám phá" chỉ là hình). */
@Composable
fun PhotoCard(
    imageUrl: String,
    action: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    top: String? = null,
    pre: String? = null,
    name: String? = null,
    sub: String? = null,
) {
    val shape = RoundedCornerShape(10.dp)
    val label = listOfNotNull(top, pre, name, sub, action).joinToString(", ")
    WhiteWrap(modifier) {
        Box(
            Modifier.fillMaxWidth().height(240.dp).clip(shape).clickable(role = Role.Button, onClick = onClick).semantics {
                contentDescription = label
            }
        ) {
            RemoteImage(imageUrl, Modifier.fillMaxSize())
            if (top != null) {
                Text(
                    top,
                    Modifier.fillMaxWidth().padding(top = 15.dp, start = 12.dp, end = 12.dp),
                    color = Color.White, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(min = 90.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, AppColors.Text.copy(alpha = 0.75f))))
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                    val line = listOfNotNull(pre, name).joinToString(" ")
                    if (line.isNotEmpty()) {
                        Text(
                            line,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.End,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (sub != null) Text(sub, color = Color.White, fontSize = 12.sp, textAlign = TextAlign.End)
                }
                Box(
                    Modifier.width(100.dp).height(30.dp).border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center,
                ) { Text(action, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
fun DealSection(deals: List<DealFlight>, onDeal: (DealFlight) -> Unit) {
    HomeSectionTitle("Các chuyến bay được ưa thích nhất", chevron = true)
    CardRow(deals, perView = 2) { d, m ->
        PhotoCard(d.imageUrl, "Mua ngay", { onDeal(d) }, m, top = d.title, pre = "Từ", name = d.price, sub = d.dates)
    }
}

@Composable
fun LandingSection(items: List<LandingItem>, onOpen: (LandingItem) -> Unit) {
    HomeSectionTitle("Bạn muốn đi đâu", chevron = true)
    CardRow(items, perView = 2) { it, m -> PhotoCard(it.imageUrl, "Khám phá", { onOpen(it) }, m, name = it.name) }
}

// ── C42 Thẻ hoạt động ────────────────────────────────────────────────────────────────────────

@Composable
fun ActivitySection(items: List<Activity>) {
    HomeSectionTitle("Các hoạt động phổ biến nhất", chevron = true)
    CardRow(items, perView = 2) { a, m -> WhiteWrap(m) { ActivityCard(a) } }
}

@Composable
private fun ActivityCard(a: Activity) {
    val shape = RoundedCornerShape(10.dp)
    Column(Modifier.fillMaxWidth().heightIn(min = 360.dp).clip(shape).border(1.dp, AppColors.Divider, shape)) {
        Box(Modifier.fillMaxWidth().height(150.dp)) {
            RemoteImage(a.imageUrl, Modifier.fillMaxSize())
            val (bg, fg) = when (a.tag) {
                ActivityTag.HOT -> AppColors.Orange to AppColors.OnPrimary
                ActivityTag.SALE -> AppColors.Danger to AppColors.OnPrimary
                ActivityTag.TRAVEL -> AppColors.WarningSoft to AppColors.Warning
            }
            Text(
                a.tag.label,
                Modifier.align(Alignment.TopStart).background(bg, RoundedCornerShape(bottomEnd = 10.dp)).padding(5.dp),
                color = fg,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                a.location,
                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, AppColors.Text.copy(alpha = 0.7f))))
                    .padding(start = 15.dp, end = 15.dp, top = 16.dp, bottom = 10.dp),
                color = Color.White,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(Modifier.padding(horizontal = 10.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                a.name,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Text,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Lucide.Star, contentDescription = null, tint = AppColors.Warning, modifier = Modifier.size(15.dp))
                Text(a.rating, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Warning)
                Text("(${a.reviews})", fontSize = 12.sp, color = AppColors.TextMuted)
            }
            Text(a.booked, fontSize = 12.sp, color = AppColors.TextMuted)
            Text("Từ ${a.price}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
            if (a.discount > 0) {
                Row(
                    Modifier.height(26.dp).border(1.dp, HotOrange, RoundedCornerShape(2.dp)).padding(horizontal = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Lucide.BadgePercent, contentDescription = null, tint = AppColors.Orange, modifier = Modifier.size(16.dp))
                    Text("Giảm ${a.discount}%", fontSize = 12.sp, color = AppColors.Orange)
                }
            }
        }
    }
}

// ── C43 Mục xếp · mục "Vì sao" · điểm tham quan ──────────────────────────────────────────────

/** C43 — hàng ≥ 48dp: icon + tiêu đề 12 đậm + mũi tên xoay khi mở; thân thụt 38dp (web `<details>`). */
@Composable
fun AccordionRow(title: String, icon: ImageVector?, modifier: Modifier = Modifier, body: @Composable () -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    val angle by animateFloatAsState(if (open) 180f else 0f, label = "accordion")
    Column(
        modifier.fillMaxWidth().drawBehind {
            drawLine(AppColors.Divider, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1.dp.toPx())
        }
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { open = !open }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = AppColors.Primary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(14.dp))
            }
            Text(title, Modifier.weight(1f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
            Icon(
                Lucide.ChevronDown,
                contentDescription = if (open) "Thu gọn" else "Mở rộng",
                tint = AppColors.Text,
                modifier = Modifier.size(20.dp).rotate(angle)
            )
        }
        if (open) Box(Modifier.padding(start = if (icon != null) 38.dp else 0.dp, bottom = 8.dp)) { body() }
    }
}

private data class WhyItem(val icon: ImageVector, val title: String, val body: String)

private val whyItems = listOf(
    WhyItem(
        Lucide.MapPin,
        "Vô vàn lựa chọn",
        "Với hàng trăm ngàn điểm tham quan, khách sạn & nhiều hơn nữa, chắc chắn bạn sẽ tìm thấy niềm vui."
    ),
    WhyItem(Lucide.BadgePercent, "Chơi vui, giá tốt", "Trải nghiệm chất lượng với giá tốt nhất."),
    WhyItem(
        Lucide.ShieldCheck,
        "Đáng tin cậy",
        "Tham khảo đánh giá chân thực. Dịch vụ hỗ trợ tận tình, đồng hành cùng bạn mọi lúc, mọi nơi."
    ),
    WhyItem(
        Lucide.CircleCheck,
        "Dễ dàng và tiện lợi",
        "Đặt vé xác nhận ngay, miễn xếp hàng, miễn phí hủy, tiện lợi cho bạn tha hồ khám phá."
    ),
)

/** "Vì sao bạn nên chọn DemoTravel" (web `WhyChooseUs`, chữ i18n `vi/homepage.json`). */
@Composable
fun WhySection() {
    HomeSectionTitle("Vì sao bạn nên chọn DemoTravel")
    whyItems.forEach { w ->
        AccordionRow(w.title, w.icon) { Text(w.body, fontSize = 12.sp, lineHeight = 19.sp, color = AppColors.TextMuted) }
    }
}

/** "Các điểm tham quan hàng đầu Việt Nam": web production đang hiện "Đang cập nhật..." (không có dữ liệu). */
@Composable
fun AttractionsSection() {
    HomeSectionTitle("Các điểm tham quan hàng đầu Việt Nam")
    Text("Đang cập nhật...", fontSize = 14.sp, fontStyle = FontStyle.Italic, color = AppColors.TextMuted)
}

// ── C44 Chân trang ───────────────────────────────────────────────────────────────────────────

private val footerGroups = listOf(
    "Về DemoTravel" to listOf(
        "Về chúng tôi" to "/about?tab=about",
        "Cơ hội nghề nghiệp" to "/about?tab=careers",
        "Du lịch bền vững" to "/about?tab=sustainability",
    ),
    "Đối Tác" to listOf(
        "Đăng ký nhà cung cấp" to "/partner?tab=supplier",
        "Đối tác đăng nhập" to "/partner?tab=login",
        "Đối tác liên kết" to "/partner?tab=network",
        "Chương trình cho đại lý" to "/partner?tab=agent",
        "Hợp tác với DemoTravel" to "/partner?tab=partner",
    ),
    "Điều khoản sử dụng" to listOf(
        "Điều khoản sử dụng" to "/docs/terms?tab=terms",
        "Chính sách bảo mật của DemoTravel" to "/docs/terms?tab=privacy",
        "Chính sách Cookie" to "/docs/terms?tab=cookie",
        "Chính sách và quy định" to "/docs/terms?tab=rules",
    ),
)

private val socials = listOf(
    Triple("Facebook", "f", 0xFF1877F2) to "https://www.facebook.com/",
    Triple("TikTok", "♪", 0xFF000000) to "https://www.tiktok.com/",
    Triple("Zalo", "Z", 0xFF0068FF) to "https://zalo.me/",
)

/** C44 — 3 nhóm liên kết xếp, kênh thanh toán, dải bản quyền, dải mạng xã hội (web `Footer` mobile). Liên kết mở trình duyệt. */
@Composable
fun SiteFooter(modifier: Modifier = Modifier, inset: Dp = 12.dp) {
    val context = LocalContext.current
    Column(modifier.fillMaxWidth().padding(top = 24.dp)) {
        Column(Modifier.padding(horizontal = inset)) {
            footerGroups.forEach { (title, links) ->
                AccordionRow(title, null) {
                    Column {
                        links.forEach { (label, path) ->
                            Text(
                                label,
                                Modifier.fillMaxWidth().heightIn(
                                    min = 48.dp
                                ).clickable(role = Role.Button) { openUrl(context, WEB_ORIGIN + path) }
                                    .padding(vertical = 14.dp),
                                fontSize = 12.sp,
                                color = AppColors.Text,
                            )
                        }
                    }
                }
            }
            Text(
                "Kênh thanh toán",
                Modifier.padding(top = 16.dp),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Text
            )
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PayLogo { // Mastercard: hai vòng giao nhau (màu thương hiệu — dữ liệu)
                    Box(Modifier.size(width = 24.dp, height = 16.dp)) {
                        Box(Modifier.size(16.dp).background(Color(0xFFEB001B), CircleShape))
                        Box(Modifier.padding(start = 8.dp).size(16.dp).background(Color(0xFFF79E1B).copy(alpha = 0.85f), CircleShape))
                    }
                }
                PayLogo {
                    Text(
                        "VISA",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontStyle = FontStyle.Italic,
                        color = Color(0xFF1A1F71)
                    )
                }
            }
        }
        Text(
            "© 2022 example.com. All rights reserved | GPKD số 0000000000 (demo)",
            Modifier.padding(top = 16.dp).fillMaxWidth().background(AppColors.Skeleton).padding(horizontal = 16.dp, vertical = 8.dp),
            fontSize = 11.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.Center,
            color = AppColors.Text,
        )
        Row(
            Modifier.fillMaxWidth().background(AppColors.Border.copy(alpha = 0.5f)).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            socials.forEach { (info, url) ->
                val (name, glyph, color) = info
                Box(
                    Modifier.size(48.dp).clickable(role = Role.Button, onClickLabel = "Mở $name") { openUrl(context, url) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(25.dp).background(Color(color), CircleShape), contentAlignment = Alignment.Center) {
                        Text(glyph, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PayLogo(content: @Composable () -> Unit) {
    Box(
        Modifier.size(
            width = 40.dp,
            height = 31.dp
        ).background(AppColors.Surface, RoundedCornerShape(6.dp)).border(1.dp, AppColors.Border, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) { content() }
}

// ── Khung đang tải ───────────────────────────────────────────────────────────────────────────

/** Skeleton một mục có tiêu đề (giữ chỗ, không nhảy layout). */
@Composable
fun SectionSkeleton(height: Dp) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp)) {
        SkeletonBox(Modifier.width(160.dp).height(16.dp))
        Spacer(Modifier.height(SectionGap))
        SkeletonBox(Modifier.fillMaxWidth().height(height))
    }
}
