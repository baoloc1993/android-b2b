package com.example.b2b.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.b2b.core.designsystem.CutoutGradient
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.model.HomeService
import com.example.b2b.core.network.Loadable
import com.example.b2b.feature.home.domain.DealFlight
import com.example.b2b.feature.home.domain.HomeRules
import com.example.b2b.feature.home.domain.LandingItem

/** Một kết quả của ô tìm màn ở header (mục drawer đã lọc theo quyền). */
data class HomeSearchHit(val label: String, val group: String, val onOpen: () -> Unit)

/**
 * S3 Trang chủ (vòng 14 — theo web mobile `HomePageMobile`): slider dịch vụ → phiếu giảm giá → banner → chuyến bay ưa thích
 * → điểm đến → hoạt động → vì sao → điểm tham quan → chân trang. Mục có API lỗi / rỗng bị ẩn như web. Thanh đáy do
 * `MainScaffold` vẽ (C45).
 */
@Composable
fun HomeScreen(
    vm: HomeViewModel,
    /** null → không có nút ☰ (drawer đã cố định ở màn rộng). */
    onOpenMenu: (() -> Unit)?,
    onProfile: () -> Unit,
    onFeedback: () -> Unit,
    searchHits: (String) -> List<HomeSearchHit>,
    onService: (HomeService) -> Unit,
    onDeal: (DealFlight) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { vm.retryFailed() }
    val context = LocalContext.current
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar("Trang chủ", onOpenMenu?.let { "☰" }, "Mở menu", onOpenMenu ?: {}, logo = true) {
            BarButton(Lucide.Search, "Tìm màn hình") { searchOpen = !searchOpen }
            BarButton(Lucide.MessageSquareWarning, "Góp ý và báo lỗi", onFeedback)
            BarButton(Lucide.User, "Hồ sơ cá nhân", onProfile)
        }
        if (searchOpen) {
            Column(Modifier.fillMaxWidth().background(AppColors.Primary).padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm)) {
                AppTextField(label = "", value = query, onValueChange = { query = it }, placeholder = "Tìm màn hình…", clearable = true)
                val hits = searchHits(query).take(MAX_HITS)
                if (query.isNotBlank() && hits.isNotEmpty()) {
                    Column(
                        Modifier.padding(top = AppSpace.Sm).fillMaxWidth().background(AppColors.Surface, RoundedCornerShape(10.dp))
                    ) {
                        hits.forEach { h ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) {
                                    searchOpen = false
                                    query = ""
                                    h.onOpen()
                                }.padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm),
                            ) {
                                Text(h.label, Modifier.weight(1f), fontSize = 14.sp, color = AppColors.Text)
                                Text(h.group, fontSize = 12.sp, color = AppColors.TextMuted)
                            }
                        }
                    }
                }
            }
        }
        HomeBody(scroll) {
            ServiceSlider(onService)
            val v = ui.vouchers
            if (v is Loadable.Loading) SectionSkeleton(150.dp)
            if (v is Loadable.Ready && v.value.isNotEmpty()) VoucherSection(v.value)
            BannerSection()
            val d = ui.deals
            if (d is Loadable.Loading) SectionSkeleton(260.dp)
            if (d is Loadable.Ready && d.value.isNotEmpty()) DealSection(d.value, onDeal)
            val l = ui.landing
            if (l is Loadable.Loading) SectionSkeleton(260.dp)
            if (l is Loadable.Ready && l.value.isNotEmpty()) {
                LandingSection(l.value) { item: LandingItem -> HomeRules.landingUrl(item.pageUrl)?.let { openUrl(context, it) } }
            }
            val a = ui.activities
            if (a is Loadable.Loading) SectionSkeleton(380.dp)
            if (a is Loadable.Ready && a.value.isNotEmpty()) ActivitySection(a.value)
            WhySection()
            AttractionsSection()
            SiteFooter(inset = 0.dp)
        }
    }
}

private const val MAX_HITS = 8

@Composable
private fun BarButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = AppColors.OnPrimary, modifier = Modifier.size(22.dp)) }
}

/** Khung đang tải của S3 khi chưa có quyền (mở app nguội): chữ "Đang tải…" + skeleton slider, không màn trắng. */
@Composable
fun HomeSkeleton() {
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar("Trang chủ", null, "Mở menu", {}, logo = true)
        HomeBody(rememberScrollState()) {
            Text(
                "Đang tải…",
                fontSize = 14.sp,
                color = Color.White,
                modifier = Modifier.padding(bottom = AppSpace.Sm).semantics { liveRegion = LiveRegionMode.Polite },
            )
            SkeletonBox(Modifier.fillMaxWidth().height(200.dp))
            SectionSkeleton(150.dp)
            SectionSkeleton(260.dp)
        }
    }
}

/** web: `--background-image-homepage-mobile-header` (primary 12 % → bg-page 90 %), dải cao 240 cuộn cùng nội dung. */
private val HeaderBase = Brush.verticalGradient(
    0f to AppColors.Primary,
    0.12f to AppColors.Primary,
    0.9f to AppColors.Bg,
    1f to AppColors.Bg,
)

@Composable
private fun HomeBody(scroll: androidx.compose.foundation.ScrollState, content: @Composable () -> Unit) {
    // Xoay ngang: gradient đầu trang nối tới mép vùng cắt (vòng 12 AC-5).
    CutoutGradient(solid = 0.dp, gradient = 240.dp)
    Box(Modifier.fillMaxSize().background(AppColors.Bg).verticalScroll(scroll)) {
        Box(Modifier.fillMaxWidth().height(240.dp).background(HeaderBase))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 0.dp)) {
                content()
            }
        }
    }
}
