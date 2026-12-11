package com.example.b2b.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import com.example.b2b.core.auth.SessionState
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppShape
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.WideBreakpoint
import com.example.b2b.core.model.AirportChoice
import com.example.b2b.core.model.HomeService
import com.example.b2b.core.model.HomeServices
import com.example.b2b.core.model.MenuCatalog
import com.example.b2b.core.model.MenuItem
import com.example.b2b.core.model.PermissionAction
import com.example.b2b.core.model.VnDate
import com.example.b2b.feature.accountadmin.accountAdminGraph
import com.example.b2b.feature.accountadmin.accountAdminMenuKey
import com.example.b2b.feature.accountadmin.accountAdminMenuRoute
import com.example.b2b.feature.booking.confirm.ConfirmationScreen
import com.example.b2b.feature.booking.form.PassengerScreen
import com.example.b2b.feature.customer.customerGraph
import com.example.b2b.feature.customer.customerMenuKey
import com.example.b2b.feature.customer.customerMenuRoute
import com.example.b2b.feature.docs.FeedbackContext
import com.example.b2b.feature.docs.FeedbackSheet
import com.example.b2b.feature.docs.docsGraph
import com.example.b2b.feature.docs.docsMenuKey
import com.example.b2b.feature.docs.docsMenuRoute
import com.example.b2b.feature.finance.f2Graph
import com.example.b2b.feature.finance.f2MenuKey
import com.example.b2b.feature.finance.f2MenuRoute
import com.example.b2b.feature.finance.nccGraph
import com.example.b2b.feature.finance.nccMenuKey
import com.example.b2b.feature.finance.nccMenuRoute
import com.example.b2b.feature.flightinfo.schedule.ScheduleScreen
import com.example.b2b.feature.flightinfo.schedule.ScheduleViewModel
import com.example.b2b.feature.flightinfo.status.StatusScreen
import com.example.b2b.feature.flightsearch.airport.AirportPickerScreen
import com.example.b2b.feature.flightsearch.domain.StaticAirports
import com.example.b2b.feature.flightsearch.form.PlaceField
import com.example.b2b.feature.flightsearch.form.SearchFormViewModel
import com.example.b2b.feature.flightsearch.results.ResultsScreen
import com.example.b2b.feature.home.HomeScreen
import com.example.b2b.feature.home.HomeSearchHit
import com.example.b2b.feature.home.HomeViewModel
import com.example.b2b.feature.home.domain.DealFlight
import com.example.b2b.feature.home.profile.ChangePasswordScreen
import com.example.b2b.feature.home.profile.ProfileScreen
import com.example.b2b.feature.order.booking.BookingDetailScreen
import com.example.b2b.feature.order.booking.BookingMgmtScreen
import com.example.b2b.feature.order.detail.OrderDetailScreen
import com.example.b2b.feature.order.list.OrderListScreen
import com.example.b2b.feature.order.reservations.ReservationsScreen
import com.example.b2b.feature.payment.OnePayOutcome
import com.example.b2b.feature.payment.OnePayScreen
import com.example.b2b.feature.payment.PaymentScreen
import com.example.b2b.feature.paymentconfig.paymentConfigGraph
import com.example.b2b.feature.paymentconfig.paymentConfigMenuKey
import com.example.b2b.feature.paymentconfig.paymentConfigMenuRoute
import com.example.b2b.feature.settings.settingsGraph
import com.example.b2b.feature.settings.settingsMenuKey
import com.example.b2b.feature.settings.settingsMenuRoute
import com.example.b2b.feature.ticket.ETicketScreen

@Serializable object HomeRoute

/** S71 Vé máy bay (vòng 14) — form tìm vé; tham số khác rỗng = "Mua ngay" điền sẵn chặng + ngày (ISO). */
@Serializable data class FlightSearchRoute(val from: String = "", val to: String = "", val depart: String = "", val ret: String = "")

/** S73 Đặt chỗ của tôi · S74 Đã lưu (vòng 14). */
@Serializable object MyBookingsRoute

@Serializable object SavedRoute

/** Ô dịch vụ chưa có trang → "Màn hình đang phát triển" (web `MenuPlaceholderPage`). */
@Serializable data class DevRoute(val key: String)

@Serializable object ProfileRoute

@Serializable object ChangePasswordRoute

/** S7 — mục menu thuộc vòng sau, hoặc biến thể 403 khi không có quyền. */
@Serializable data class MenuItemRoute(val key: String, val checkPermission: Boolean = true)

/** S8 — chọn sân bay; kết quả trả về `savedStateHandle` của màn trước dưới khoá [target]. */
@Serializable data class AirportPickerRoute(val target: String, val title: String, val selected: String = "")

/** S10 — `SearchQuery` (JSON) + `sessionId` > 0. */
@Serializable data class SearchResultsRoute(val queryJson: String, val sessionId: Long)

/** S15 — bàn giao vòng 2 (`sessionId` + `currency` + `item`) + bản nháp khách mang qua "Tìm lại" (JSON, rỗng = không có). */
@Serializable data class BookingRoute(val sessionId: Long, val currency: String, val item: String, val carriedDraft: String = "")

/** S16 — đơn vừa tạo / đơn trùng / "Thanh toán ngay" từ S18. */
@Serializable data class PaymentRoute(val orderId: Long)

/** S17 — trang OnePay (`RedirectUrl` của `process`). */
@Serializable data class OnePayRoute(val orderId: Long, val url: String)

/** S18 — xác nhận đơn (+ tấm S19). */
@Serializable data class ConfirmationRoute(val orderId: Long)

/** S20 — vé điện tử. */
@Serializable data class ETicketRoute(val orderId: Long, val contactEmail: String = "")

/** Vòng 4 — S21 Quản lý đơn hàng. */
@Serializable object OrderListRoute

/** S22 Chi tiết đơn; [statusName] mang nhãn trạng thái từ S21 (rỗng = tự tra `OrderStatusCatalog`). */
@Serializable data class OrderDetailRoute(val orderId: Long, val statusName: String = "")

/** S24 Quản lý đặt chỗ. */
@Serializable object BookingMgmtRoute

/** S25 Chi tiết đặt chỗ. */
@Serializable data class BookingDetailRoute(val orderId: Long, val pnr: String)

/** S26 Danh sách đặt chỗ. */
@Serializable object ReservationsRoute

@Serializable object ScheduleRoute

@Serializable object StatusRoute

@Composable
fun MainScaffold(ready: SessionState.Ready, onLogout: () -> Unit) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route.orEmpty()
    val currentKey = when {
        route.startsWith(MenuItemRoute::class.qualifiedName.orEmpty()) -> entry?.toRoute<MenuItemRoute>()?.key
        route == ProfileRoute::class.qualifiedName -> PROFILE_KEY
        route.startsWith(FlightSearchRoute::class.qualifiedName.orEmpty()) -> "flight-booking"
        route == ScheduleRoute::class.qualifiedName -> "flight-schedule"
        route == StatusRoute::class.qualifiedName -> "flight-status"
        route == OrderListRoute::class.qualifiedName -> "orders"
        route == ReservationsRoute::class.qualifiedName -> "flight-reservations"
        route == BookingMgmtRoute::class.qualifiedName -> "service-reservations"
        // Vòng 5: mỗi feature tự biết màn gốc nào ứng với mục drawer nào.
        else -> customerMenuKey(route) ?: nccMenuKey(route) ?: f2MenuKey(route) ?: paymentConfigMenuKey(route)
            ?: accountAdminMenuKey(route) ?: settingsMenuKey(route) ?: docsMenuKey(route)
    }
    // Thanh đáy (C45): chỉ ở 5 màn cấp 1 — trang chủ, Vé máy bay, Đã lưu, Đặt chỗ của tôi, Hồ sơ (DECISIONS 2026-10-15).
    val tab: BottomTab? = when {
        route.startsWith(HomeRoute::class.qualifiedName.orEmpty()) -> BottomTab.HOME
        route == SavedRoute::class.qualifiedName -> BottomTab.SAVED
        route == MyBookingsRoute::class.qualifiedName -> BottomTab.BOOKINGS
        route == ProfileRoute::class.qualifiedName -> BottomTab.ACCOUNT
        else -> null
    }
    val showTabs = tab != null || route.startsWith(FlightSearchRoute::class.qualifiedName.orEmpty())
    // S70 tấm góp ý mở trên màn đang xem (mục drawer cấp 1, không có route).
    var feedbackOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }

    // Đổi màn → cất bàn phím: chạm kết quả tìm ở S36 mở S37 mà bàn phím vẫn che thanh nút (dogfood newbie vòng 5).
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    var drawerOpenedAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(entry?.id) {
        val navAt = SystemClock.uptimeMillis()
        keyboard?.hide()
        focus.clearFocus(force = true)
        // Đổi màn thì drawer phải đóng: chạm hai mục liên tiếp rất nhanh từng làm hai lệnh `close()` chồng nhau, drawer kẹt mở
        // sau khi đã sang màn mới (dogfood rushed vòng 8).
        // `close()` chạy trong coroutine con: chạm thứ hai chen vào làm hiệu ứng đóng bị huỷ (ném CancellationException) — nếu gọi
        // thẳng ở đây thì cả hiệu ứng này chết theo và không còn ai kiểm lại.
        if (drawerState.currentValue != DrawerValue.Closed || drawerState.targetValue != DrawerValue.Closed) launch { drawerState.close() }
        // Lưới an toàn (vòng 13, dogfood rushed TB-1): chạm hai mục menu cách nhau ~100 ms từng thả drawer về MỞ sau khi đã sang
        // màn mới — trong 1,2 giây đầu cứ 150 ms kiểm lại, còn mở mà không đang trượt thì đóng tiếp.
        repeat(8) {
            kotlinx.coroutines.delay(150)
            if (drawerState.currentValue == DrawerValue.Closed) return@LaunchedEffect
            // Người dùng vừa BẤM ☰ SAU khi đổi màn thì để yên (bug-hunter #4). Chỉ tính cú bấm ☰ — KHÔNG tính lần `targetValue`
            // đổi sang MỞ, vì chính cú "thả drawer về mở" sau chạm dồn cũng làm `targetValue` thành MỞ: bản 0.13.0 tính nhầm nó là
            // người dùng mở nên lưới an toàn bỏ qua và menu vẫn kẹt (báo cáo 2026-10-05, tái hiện 3/3 trên bản ký release).
            if (drawerOpenedAt > navAt) return@LaunchedEffect
            if (!drawerState.isAnimationRunning) launch { drawerState.close() }
        }
    }

    // Mở menu (bấm ☰ hay vuốt) → cất bàn phím, không để menu co còn ~6 dòng (vòng 13 AC-5b, dogfood edge #4).
    LaunchedEffect(drawerState.targetValue) {
        if (drawerState.targetValue == DrawerValue.Open) {
            keyboard?.hide()
            focus.clearFocus(force = true)
        }
    }

    // Bấm dồn hai mục (drawer / lối tắt) chỉ tính lần đầu — lần sau từng làm drawer kẹt mở (dogfood rushed 2026-09-30).
    var lastNavAt by remember { mutableLongStateOf(0L) }

    fun debounced(): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - lastNavAt < NAV_DEBOUNCE_MS) return false
        lastNavAt = now
        return true
    }

    fun open(item: MenuItem) {
        // Chạm dồn: lệnh sau bỏ qua nhưng vẫn đóng drawer — trước đây drawer kẹt mở (dogfood rushed vòng 2).
        scope.launch { drawerState.close() }
        if (!debounced()) return
        when (item.key) {
            // Vòng 2: ba mục có màn thật (MenuDestination.Screen). "Đặt vé" = form ở trang chủ.
            "flight-booking" -> nav.navigateFromHome(FlightSearchRoute())
            "flight-schedule" -> nav.navigate(ScheduleRoute) { launchSingleTop = true }
            "flight-status" -> nav.navigate(StatusRoute) { launchSingleTop = true }
            // Vòng 4: ba mục đơn hàng / đặt chỗ đổi đích từ S7 sang màn thật (DECISIONS 2026-10-01).
            "orders" -> nav.navigateFromHome(OrderListRoute)
            "flight-reservations" -> nav.navigateFromHome(ReservationsRoute)
            "service-reservations" -> nav.navigateFromHome(BookingMgmtRoute)
            // Vòng 6: "Góp ý & Báo lỗi" là tấm S70 trên màn hiện tại, không đổi màn.
            "feedback" -> feedbackOpen = true
            // Vòng 5–6: mục khách hàng / tài chính / thanh toán / quản trị / cài đặt / tài liệu đổi đích sang màn thật.
            else -> nav.navigateFromHome(featureRoute(item.key) ?: MenuItemRoute(item.key))
        }
    }

    fun openProfile() {
        scope.launch { drawerState.close() }
        if (!debounced()) return
        nav.navigate(ProfileRoute) { launchSingleTop = true }
    }

    fun openTab(t: BottomTab) {
        if (!debounced()) return
        when (t) {
            BottomTab.HOME -> if (!nav.popBackStack(HomeRoute, inclusive = false)) nav.navigate(HomeRoute)
            BottomTab.SAVED -> nav.navigateFromHome(SavedRoute)
            BottomTab.BOOKINGS -> nav.navigateFromHome(MyBookingsRoute)
            BottomTab.ACCOUNT -> nav.navigateFromHome(ProfileRoute)
        }
    }

    fun openService(s: HomeService) {
        if (!debounced()) return
        if (s.isFlight) nav.navigateFromHome(FlightSearchRoute()) else nav.navigateOnce(DevRoute(s.key))
    }

    fun openDeal(d: DealFlight) {
        if (!debounced()) return
        val q = d.search
        nav.navigateFromHome(if (q == null) FlightSearchRoute() else FlightSearchRoute(q.from, q.to, q.departIso, q.returnIso.orEmpty()))
    }

    // Ô tìm màn ở header trang chủ: mục drawer đã lọc theo quyền, khớp không dấu (web `getSidebarSearchItems`).
    val searchHits: (String) -> List<HomeSearchHit> = { q ->
        val needle = foldVn(q)
        if (needle.isBlank()) {
            emptyList()
        } else {
            MenuCatalog.visibleGroups(ready.permissions).flatMap { g ->
                g.items.filter {
                    foldVn(
                        it.label
                    ).contains(needle)
                }.map { item -> HomeSearchHit(item.label, g.label.orEmpty(), { open(item) }) }
            }
        }
    }

    // Đăng xuất hỏi lại: chạm nhầm mục cuối drawer từng mất phiên + nháp (vòng 8 AC-2).
    var confirmLogout by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }

    fun logout() {
        scope.launch { drawerState.close() }
        confirmLogout = true
    }

    val drawer: @Composable (Boolean) -> Unit = { permanent ->
        // Đang trượt mở/đóng thì chưa nhận chạm: chạm đúp ☰ từng rơi vào tên ở đầu drawer → mở nhầm hồ sơ.
        val interactive = permanent || !drawerState.isAnimationRunning
        MenuDrawer(
            ready,
            currentKey,
            ::open,
            ::openProfile,
            ::logout,
            onHome = {
                scope.launch { drawerState.close() }
                if (!nav.popBackStack(HomeRoute, inclusive = false)) nav.navigate(HomeRoute)
            },
            permanent = permanent,
            interactive = interactive,
        )
    }

    // clipToBounds: drawer đóng nằm âm ngoài khung; không cắt thì lộ vào vùng đệm tai thỏ khi xoay ngang (dogfood mobile vòng 2).
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        // Drawer cố định chỉ cho máy tính bảng; điện thoại xoay ngang (cao < 480dp) vẫn dùng drawer trượt (dogfood mobile vòng 2).
        val wide = maxWidth >= WideBreakpoint && maxHeight >= 480.dp
        val content: @Composable () -> Unit = {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    AppNavHost(
                        nav = nav,
                        ready = ready,
                        onOpenMenu = {
                            drawerOpenedAt = SystemClock.uptimeMillis()
                            scope.launch { drawerState.open() }
                        },
                        showMenuButton = !wide,
                        onOpenItem = ::open,
                        onProfile = ::openProfile,
                        onMessage = { scope.launch { snackbar.showSnackbar(it) } },
                        onFeedback = { feedbackOpen = true },
                        searchHits = searchHits,
                        onService = ::openService,
                        onDeal = ::openDeal,
                    )
                    if (confirmLogout) {
                        com.example.b2b.core.designsystem.AppConfirmDialog(
                            title = "Đăng xuất?",
                            message = "Bạn sẽ cần đăng nhập lại để tiếp tục. Thông tin hành khách đang nhập dở sẽ bị xoá.",
                            confirmLabel = "Đăng xuất",
                            dismissLabel = "Hủy",
                            onConfirm = {
                                confirmLogout = false
                                onLogout()
                            },
                            onDismiss = { confirmLogout = false },
                            destructive = true,
                        )
                    }
                    if (feedbackOpen) {
                        FeedbackSheet(
                            context = FeedbackContext(
                                userName = ready.user.userName,
                                agencyLabel = ready.user.agencyLabel,
                                appVersion = com.example.b2b.BuildConfig.VERSION_NAME,
                                screen = currentKey?.let { MenuCatalog.find(it)?.label } ?: screenLabel(route),
                            ),
                            onDismiss = { feedbackOpen = false },
                            onMessage = { scope.launch { snackbar.showSnackbar(it) } },
                        )
                    }
                    // Snackbar M3 tự cộng lề 12dp. Đáy host nâng 60dp → tổng 72dp: neo TRÊN thanh nút đáy (C21 ≈ 61dp) của màn,
                    // không che nút (AC-5 vòng 7). Bàn phím mở thì gốc app đã co màn nên host vẫn nằm trên bàn phím.
                    SnackbarHost(
                        snackbar,
                        Modifier.align(
                            Alignment.BottomCenter
                        ).padding(start = AppSpace.Xs, end = AppSpace.Xs, bottom = SNACKBAR_BAR_CLEARANCE),
                    ) {
                        Snackbar(
                            it,
                            shape = RoundedCornerShape(AppShape.Radius),
                            containerColor = AppColors.Text,
                            contentColor = AppColors.Surface,
                        )
                    }
                }
                if (showTabs && !imeShown()) BottomTabs(tab, ::openTab)
            }
        }
        if (wide) {
            // ≥600dp (máy tính bảng): drawer cố định (DESIGN-SYSTEM §2.4).
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(DRAWER_MAX_WIDTH).fillMaxHeight()) { drawer(true) }
                Box(Modifier.width(1.dp).fillMaxHeight().background(AppColors.Divider))
                Box(Modifier.weight(1f)) { content() }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = { drawer(false) },
                scrimColor = AppColors.Text.copy(alpha = 0.4f)
            ) {
                content()
                // BACK khi drawer mở: đóng drawer TRƯỚC khi điều hướng. Dispatcher chọn callback đăng ký SAU CÙNG, nên chỉ
                // dựng BackHandler khi drawer mở — mỗi lần mở là một lần đăng ký mới, luôn đè lên BackHandler của màn
                // vừa điều hướng tới (trước đây đăng ký một lần ở đầu nên màn sau thắng — dogfood rushed vòng 3 / 4).
                if (drawerState.targetValue == DrawerValue.Open || drawerState.isOpen) {
                    BackHandler { scope.launch { drawerState.close() } }
                }
            }
        }
    }
}

/**
 * Mục drawer / lối tắt mở **ngay trên Trang chủ**: không chồng màn này lên màn kia — trước đây phải Back ~6 lần mới về
 * trang chủ (dogfood newbie vòng 5).
 */
private fun NavHostController.navigateFromHome(route: Any) {
    navigate(route) {
        popUpTo(HomeRoute) { inclusive = false }
        launchSingleTop = true
    }
}

/** Route màn gốc vòng 5 của một mục menu / lối tắt, null nếu mục không thuộc feature vòng 5. */
private fun featureRoute(key: String): Any? =
    customerMenuRoute(key) ?: nccMenuRoute(key) ?: f2MenuRoute(key) ?: paymentConfigMenuRoute(key)
        ?: accountAdminMenuRoute(key) ?: settingsMenuRoute(key) ?: docsMenuRoute(key)

/** Tên màn cho thân email góp ý khi màn không ứng với mục drawer: tên route ngắn ("OrderDetailRoute" → "OrderDetail"). */
private fun screenLabel(route: String): String =
    if (route.isBlank() || route.startsWith(HomeRoute::class.qualifiedName.orEmpty())) {
        "Trang chủ"
    } else {
        route.substringBefore('/').substringBefore('?').substringAfterLast('.').removeSuffix("Route")
    }

/** Bỏ dấu + hạ chữ thường để khớp tìm không dấu ("dat ve" ↔ "Đặt vé"). */
private fun foldVn(text: String): String =
    java.text.Normalizer.normalize(text.trim().lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").replace('đ', 'd')

private const val PROFILE_KEY = "profile"
private const val NAV_DEBOUNCE_MS = 700L

/** Lề đáy snackbar để nổi trên thanh nút đáy của màn (60dp + 12dp lề M3 = 72dp). */
private val SNACKBAR_BAR_CLEARANCE = 60.dp

/** Drawer rộng tối đa 300dp, và không quá 80 % chiều rộng máy hẹp (AC-2 vòng 7). */
private val DRAWER_MAX_WIDTH = 300.dp

/** Bề rộng ô "Đăng xuất" trong hàng ghim của menu ngang (icon 20 + chữ "Đăng xuất" + đệm). */
private val DRAWER_LOGOUT_WIDTH = 148.dp

/** S4 Menu điều hướng — cây menu = sidebar web lọc theo `canView` (AC-4). */
@Composable
private fun MenuDrawer(
    ready: SessionState.Ready,
    currentKey: String?,
    onOpen: (MenuItem) -> Unit,
    onProfile: () -> Unit,
    onLogout: () -> Unit,
    onHome: () -> Unit,
    permanent: Boolean,
    interactive: Boolean,
) {
    val body: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize()) {
            // Bản sắc native (Authority 2026-10-02: không để giống web bọc): drawer vuốt, nền màu thương hiệu, logo + menu +
            // hồ sơ / đăng xuất như các mục thường — không nút ✕, không nút tròn kiểu web.
            Column(Modifier.fillMaxHeight().background(AppColors.Sidebar)) {
                // web: logo `w-full max-w-[230px]` (737×267 → 230×83); web có nút ✕ phía trên (bỏ — drawer vuốt), nên chỉ chừa 16dp đầu.
                // Màn thấp (ngang): logo thu còn 40dp cao để danh sách menu còn chỗ (vòng 8 AC-3).
                val compact = com.example.b2b.core.designsystem.isCompactHeight()
                Box(
                    Modifier.fillMaxWidth().padding(top = if (compact) 4.dp else 16.dp, bottom = if (compact) 0.dp else 8.dp)
                        .clickable(enabled = interactive, role = Role.Button, onClickLabel = "Về trang chủ", onClick = onHome),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(com.example.b2b.core.designsystem.R.drawable.logo_drawer),
                        contentDescription = "DemoTravel",
                        modifier = if (compact) {
                            Modifier.height(40.dp).aspectRatio(737f / 267f)
                        } else {
                            Modifier.widthIn(max = 230.dp).fillMaxWidth().aspectRatio(737f / 267f)
                        },
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    )
                }
                // Hồ sơ + Đăng xuất: màn cao ghim dưới danh sách; màn thấp (ngang) nằm cuối vùng cuộn — ghim hai dòng 48dp + kẻ
                // chiếm hơn nửa chiều cao, chỉ còn ~3 mục menu (vòng 9).
                val footer: @Composable () -> Unit = {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.2f)))
                    WebNavItem(
                        ready.user.displayName,
                        { if (interactive) onProfile() },
                        selected = currentKey == PROFILE_KEY,
                        icon = Lucide.User,
                    )
                    WebNavItem("Đăng xuất", { if (interactive) onLogout() }, icon = Lucide.LogOut)
                    Box(Modifier.height(AppSpace.Sm))
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    MenuCatalog.visibleGroups(ready.permissions).forEach { group ->
                        val groupIcon = MenuIcons.forGroup(group.key)
                        if (group.label == null) {
                            // Mục cấp 1 đứng một mình (Quản lý đơn hàng, Góp ý & Báo lỗi, Về chúng tôi): icon nhóm, không thụt.
                            group.items.forEach { item ->
                                WebNavItem(
                                    label = item.label,
                                    onClick = { if (interactive) onOpen(item) },
                                    selected = item.key == currentKey,
                                    icon = groupIcon,
                                )
                            }
                        } else {
                            WebNavGroupTitle(group.label.orEmpty(), groupIcon)
                            group.items.forEach { item ->
                                WebNavItem(
                                    label = item.label,
                                    onClick = { if (interactive) onOpen(item) },
                                    selected = item.key == currentKey,
                                    child = true,
                                )
                            }
                        }
                    }
                    Box(Modifier.height(AppSpace.Sm))
                }
                if (compact) {
                    // Màn thấp: MỘT hàng ghim — tên (chạm mở hồ sơ) + "Đăng xuất" — cao bằng một mục menu nên danh sách giữ chỗ
                    // (vòng 13 AC-5a; vòng 9 / 12 chỉ ghim "Đăng xuất" vì hai hàng 48dp chiếm hơn nửa chiều cao ngang).
                    Box(Modifier.fillMaxWidth().height(1.dp).background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.2f)))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        WebNavItem(
                            ready.user.displayName,
                            { if (interactive) onProfile() },
                            Modifier.weight(1f),
                            selected = currentKey == PROFILE_KEY,
                            icon = Lucide.User,
                        )
                        WebNavItem(
                            "Đăng xuất",
                            {
                                if (interactive) onLogout()
                            },
                            Modifier.width(
                                DRAWER_LOGOUT_WIDTH * maxOf(1f, androidx.compose.ui.platform.LocalDensity.current.fontScale)
                            ),
                            icon = Lucide.LogOut
                        )
                    }
                } else {
                    footer()
                }
            }
            // Đang chạy hiệu ứng đóng: nuốt mọi chạm. Chạm thứ hai trong lúc drawer đang trượt từng chặn hiệu ứng rồi thả drawer về
            // vị trí MỞ — kẹt mở sau khi đã sang màn mới (vòng 13, dogfood rushed TB-1).
            if (!interactive) {
                Box(
                    Modifier.fillMaxSize().pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    },
                )
            }
        }
    }
    if (permanent) {
        Box(Modifier.fillMaxSize().background(AppColors.Sidebar)) { body() }
    } else {
        ModalDrawerSheet(
            drawerContainerColor = AppColors.Sidebar,
            drawerShape = RectangleShape,
            // Gốc app đã safeDrawingPadding; inset cộng thêm ở đây làm drawer đóng lộ mép khi xoay ngang (tai thỏ).
            windowInsets = androidx.compose.foundation.layout.WindowInsets(0),
            modifier = Modifier.fillMaxWidth(0.8f).widthIn(max = DRAWER_MAX_WIDTH),
        ) { body() }
    }
}

/**
 * Mục menu theo antd `Menu` dark của web (`MobileNavDrawer.tsx`): bo 12, lề 4; cao 48 (vùng chạm tối thiểu, web 40; vòng 9) cách nhau 2, padding trái 24 (mục con
 * 48 + chấm 6), icon 20, tên cách icon 10, chữ 14 thường trắng; đang chọn nền trắng 12 %.
 */
@Composable
private fun WebNavItem(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    icon: ImageVector? = null,
    child: Boolean = false,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 1.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            // Mục đang chọn nền `--color-primary-pressed`: trắng trên đó 8,2:1 (trắng 12 % chỉ 4,06:1) — vòng 12 AC-7, picky (d).
            .background(if (selected) AppColors.PrimaryPressed else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = if (child) 44.dp else 24.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = AppColors.SidebarIcon, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        } else if (child) {
            Box(Modifier.size(6.dp).background(AppColors.SidebarDot.copy(alpha = 0.6f), CircleShape))
            Spacer(Modifier.width(8.dp))
        }
        // Nhãn xuống dòng (tối đa 3, mục cao theo chữ) thay vì "…" ở chữ lớn (vòng 12 AC-4, dogfood mobile #16).
        Text(label, modifier = Modifier.weight(1f), fontSize = 14.sp, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

/** Tiêu đề nhóm cấp 1 (web: `ant-menu-submenu-title` — cùng khuôn mục menu, không bấm). */
@Composable
private fun WebNavGroupTitle(text: String, icon: ImageVector?) {
    WebNavItem(text, onClick = {}, icon = icon)
}

@Composable
private fun AppNavHost(
    nav: NavHostController,
    ready: SessionState.Ready,
    onOpenMenu: () -> Unit,
    showMenuButton: Boolean,
    onOpenItem: (MenuItem) -> Unit,
    onProfile: () -> Unit,
    onMessage: (String) -> Unit,
    onFeedback: () -> Unit,
    searchHits: (String) -> List<HomeSearchHit>,
    onService: (HomeService) -> Unit,
    onDeal: (DealFlight) -> Unit,
) {
    NavHost(nav, startDestination = HomeRoute) {
        composable<HomeRoute> {
            // Trang chủ theo web mobile (vòng 14): form tìm vé đã sang S71, lối tắt = drawer.
            HomeScreen(
                vm = hiltViewModel<HomeViewModel>(),
                onOpenMenu = if (showMenuButton) onOpenMenu else null,
                onProfile = onProfile,
                onFeedback = onFeedback,
                searchHits = searchHits,
                onService = onService,
                onDeal = onDeal,
            )
        }
        composable<FlightSearchRoute> { backStack ->
            // Form tìm vé (S71): chọn sân bay S8 trả về `savedStateHandle` của màn này; "Mua ngay" điền sẵn một lần.
            // Form gắn vào entry Trang chủ (luôn có trong back stack): "Tìm lại" từ S15 quay về S71 vẫn giữ chặng + ngày vừa nhập,
            // như khi form còn nằm ở trang chủ (bug-hunter vòng 14).
            val homeEntry = remember(backStack) { nav.getBackStackEntry(HomeRoute) }
            val formVm: SearchFormViewModel = hiltViewModel(homeEntry)
            val args = backStack.toRoute<FlightSearchRoute>()
            var applied by androidx.compose.runtime.saveable.rememberSaveable(args) { androidx.compose.runtime.mutableStateOf(false) }
            LaunchedEffect(args, applied) {
                val depart = VnDate.parseIso(args.depart)
                if (!applied && args.from.isNotEmpty() && depart != null) {
                    formVm.prefill(StaticAirports.byCode(args.from), StaticAirports.byCode(args.to), depart, VnDate.parseIso(args.ret))
                }
                applied = true
            }
            PickedAirport(backStack, "from") { formVm.setPlace(PlaceField.FROM, it) }
            PickedAirport(backStack, "to") { formVm.setPlace(PlaceField.TO, it) }
            FlightSearchScreen(
                vm = formVm,
                onBack = dropUnlessResumed { nav.popSafely() },
                onPickPlace = { field ->
                    val target = if (field == PlaceField.FROM) "from" else "to"
                    val title = if (field == PlaceField.FROM) "Chọn điểm đi" else "Chọn điểm đến"
                    val q = formVm.ui.value.query
                    nav.navigateOnce(AirportPickerRoute(target, title, (if (field == PlaceField.FROM) q.fromCode else q.toCode).orEmpty()))
                },
                onStarted = { nav.navigateOnce(SearchResultsRoute(it.queryJson, it.sessionId)) },
            )
        }
        composable<MyBookingsRoute> {
            val canOrder = ready.permissions.can("ORDER_MGMT")
            MyBookingsScreen(
                vm = hiltViewModel(),
                canView = ready.permissions.can("RESERVATION_MGMT"),
                onOpenMenu = if (showMenuButton) onOpenMenu else null,
                onHome = { nav.popBackStack(HomeRoute, inclusive = false) },
                onOpen = { id -> nav.navigateOnce(if (canOrder) OrderDetailRoute(id) else ConfirmationRoute(id)) },
                onSeeAll = { nav.navigateOnce(ReservationsRoute) },
                onSearchFlights = { nav.navigateFromHome(FlightSearchRoute()) },
            )
        }
        composable<SavedRoute> { SavedScreen(onOpenMenu = if (showMenuButton) onOpenMenu else null) }
        composable<DevRoute> { backStack ->
            val svc = HomeServices.find(backStack.toRoute<DevRoute>().key)
            DevPlaceholderScreen(svc?.label.orEmpty(), svc?.path.orEmpty(), onBack = dropUnlessResumed { nav.popSafely() })
        }
        composable<AirportPickerRoute> { backStack ->
            val r = backStack.toRoute<AirportPickerRoute>()
            AirportPickerScreen(
                vm = hiltViewModel(),
                title = r.title,
                selectedCode = r.selected,
                onBack = dropUnlessResumed { nav.popSafely() },
                onPick = { a ->
                    if (backStack.lifecycle.currentState == Lifecycle.State.RESUMED) {
                        nav.previousBackStackEntry?.savedStateHandle?.set(PICK_PREFIX + r.target, "${a.code}|${a.name}")
                        nav.popSafely()
                    }
                },
            )
        }
        composable<SearchResultsRoute> {
            ResultsScreen(
                vm = hiltViewModel(),
                onBack = dropUnlessResumed { nav.popSafely() },
                onHandoff = {
                    // Bản nháp khách từ lần "Tìm lại" trước (DECISIONS pha I vòng 3) — lấy một lần rồi xoá.
                    val home = runCatching { nav.getBackStackEntry(HomeRoute) }.getOrNull()?.savedStateHandle
                    val carried = home?.get<String>(CARRY_KEY).orEmpty()
                    home?.set(CARRY_KEY, null)
                    nav.navigateOnce(BookingRoute(it.sessionId, it.currency, it.item, carried))
                },
            )
        }
        bookingFlow(nav, ready, onMessage)
        orderFlow(nav, ready, if (showMenuButton) onOpenMenu else null, onMessage)
        // Vòng 5: S27–S32 · S33–S35 + S44–S45 · S36–S43 · S46–S51 — route do từng feature đăng ký.
        val menu = if (showMenuButton) onOpenMenu else null
        // Chỉ nối "mở đơn" khi có ORDER_MGMT — khách hàng xem được nhưng không có quyền đơn thì dòng đơn không bấm được
        // (reviewer pha P vòng 13, TB-4a; `PERSONAS.md §2` "ô ✗ nút không hiện").
        val openOrder: ((Long) -> Unit)? =
            if (ready.permissions.can("ORDER_MGMT")) ({ id: Long -> nav.navigateOnce(OrderDetailRoute(id)) }) else null
        customerGraph(nav, ready.permissions, menu, onMessage, onOpenOrder = openOrder)
        nccGraph(nav, ready.permissions, menu, onMessage)
        f2Graph(nav, ready.permissions, menu, onMessage)
        paymentConfigGraph(nav, ready.permissions, menu, onMessage, onOpenOrder = { nav.navigateOnce(OrderDetailRoute(it)) })
        // Vòng 6: S52–S59 · S60–S67 · S68–S69.
        accountAdminGraph(nav, ready.permissions, ready.user.userName, menu, onMessage)
        settingsGraph(nav, ready.permissions, menu, onMessage)
        docsGraph(nav, ready.permissions, menu, onMessage)
        composable<ScheduleRoute> { backStack ->
            PermissionGate("flight-schedule", ready, onBack = dropUnlessResumed { nav.popSafely() }, onMessage = onMessage) {
                val vm: ScheduleViewModel = hiltViewModel()
                PickedAirport(backStack, "sch-from") { vm.setFrom(it) }
                PickedAirport(backStack, "sch-to") { vm.setTo(it) }
                ScheduleScreen(
                    vm = vm,
                    onBack = dropUnlessResumed { nav.popSafely() },
                    onPickPlace = { from ->
                        nav.navigateOnce(
                            if (from) {
                                AirportPickerRoute(
                                    "sch-from",
                                    "Chọn điểm khởi hành"
                                )
                            } else {
                                AirportPickerRoute("sch-to", "Chọn điểm đến")
                            },
                        )
                    },
                )
            }
        }
        composable<StatusRoute> {
            PermissionGate("flight-status", ready, onBack = dropUnlessResumed { nav.popSafely() }, onMessage = onMessage) {
                StatusScreen(vm = hiltViewModel(), onBack = dropUnlessResumed { nav.popSafely() })
            }
        }
        composable<ProfileRoute> {
            ProfileScreen(
                vm = hiltViewModel(),
                agencyLabel = ready.user.agencyLabel,
                onBack = dropUnlessResumed { nav.popSafely() },
                onChangePassword = dropUnlessResumed { nav.navigate(ChangePasswordRoute) { launchSingleTop = true } },
                onMessage = onMessage,
            )
        }
        composable<ChangePasswordRoute> {
            ChangePasswordScreen(
                vm = hiltViewModel(),
                onBack = dropUnlessResumed { nav.popSafely() },
                onDone = {
                    nav.popSafely()
                    onMessage("Đã đổi mật khẩu.")
                },
            )
        }
        composable<MenuItemRoute> { backStack ->
            val route = backStack.toRoute<MenuItemRoute>()
            val key = route.key
            ComingSoonScreen(
                checkPermission = route.checkPermission,
                item = MenuCatalog.find(key),
                permissions = ready.permissions,
                onBack = dropUnlessResumed { nav.popSafely() },
                onMessage = onMessage,
            )
        }
    }
}

/**
 * Không bao giờ pop màn cuối: bấm dồn "Về trang chủ" rồi "‹" trong lúc chuyển màn từng làm
 * back stack rỗng → màn trắng (dogfood 2026-09-30). Kết hợp `dropUnlessResumed` ở từng màn.
 */
private fun NavHostController.popSafely() {
    if (previousBackStackEntry != null) popBackStack()
}

/** Chỉ điều hướng khi màn hiện tại đang RESUMED — chạm dồn không đẩy hai màn giống nhau. */
private fun <T : Any> NavHostController.navigateOnce(route: T) {
    if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
        navigate(route) { launchSingleTop = true }
    }
}

private const val PICK_PREFIX = "picked_airport_"
private const val CARRY_KEY = "booking_carry"
private const val ONEPAY_RESULT = "onepay_result"

/** Vòng 3: S15 → S16 → (S17) → S18 → S20. Đơn đã tạo thì back stack chỉ còn Trang chủ phía dưới (S16 ‹ → S3). */
private fun androidx.navigation.NavGraphBuilder.bookingFlow(
    nav: NavHostController,
    ready: SessionState.Ready,
    onMessage: (String) -> Unit
) {
    fun home() {
        nav.popBackStack(HomeRoute, inclusive = false)
    }

    fun afterOrder(route: Any) {
        nav.navigate(route) {
            popUpTo(HomeRoute) { inclusive = false }
            launchSingleTop = true
        }
    }

    fun searchAgain(carried: String?) {
        runCatching { nav.getBackStackEntry(HomeRoute) }.getOrNull()?.savedStateHandle?.set(CARRY_KEY, carried)
        home()
        // Form tìm vé nằm ở S71 từ vòng 14 (trang chủ không còn form).
        nav.navigate(FlightSearchRoute()) { launchSingleTop = true }
    }

    composable<BookingRoute> {
        PassengerScreen(
            vm = hiltViewModel(),
            onBack = { carried ->
                runCatching { nav.getBackStackEntry(HomeRoute) }.getOrNull()?.savedStateHandle?.set(CARRY_KEY, carried)
                nav.popSafely()
            },
            onSearchAgain = { searchAgain(it) },
            onOrder = { id, holdFailed -> afterOrder(if (holdFailed) ConfirmationRoute(id) else PaymentRoute(id)) },
        )
    }
    composable<PaymentRoute> { backStack ->
        val orderId = backStack.toRoute<PaymentRoute>().orderId
        val handle = backStack.savedStateHandle
        val result by handle.getStateFlow<String?>(ONEPAY_RESULT, null).collectAsStateWithLifecycle()
        // Vào từ S22 (vòng 4) → "‹" về chi tiết đơn; luồng đặt vé vòng 3 giữ nguyên "‹" về trang chủ.
        val fromOrder = nav.previousBackStackEntry?.destination?.route?.startsWith(OrderDetailRoute::class.qualifiedName.orEmpty()) == true
        PaymentScreen(
            vm = hiltViewModel(),
            onHome = dropUnlessResumed { home() },
            onBack = dropUnlessResumed { if (fromOrder) nav.popSafely() else home() },
            onSearchAgain = { searchAgain(null) },
            onConfirmation = { afterOrder(ConfirmationRoute(orderId)) },
            onOnePay = { nav.navigateOnce(OnePayRoute(orderId, it)) },
            onMessage = onMessage,
            onePayResult = result,
            consumeOnePayResult = { handle[ONEPAY_RESULT] = null },
        )
    }
    composable<OnePayRoute> { backStack ->
        val orderId = backStack.toRoute<OnePayRoute>().orderId
        OnePayScreen(
            vm = hiltViewModel(),
            onOutcome = { out ->
                if (out == OnePayOutcome.SUCCESS) {
                    afterOrder(ConfirmationRoute(orderId))
                } else {
                    nav.previousBackStackEntry?.savedStateHandle?.set(ONEPAY_RESULT, if (out == OnePayOutcome.FAILED) "failed" else "left")
                    nav.popSafely()
                }
            },
        )
    }
    composable<ConfirmationRoute> {
        ConfirmationScreen(
            vm = hiltViewModel(),
            canTicket = ready.permissions.can("FLIGHT_TICKET"),
            onHome = dropUnlessResumed { home() },
            onPay = { afterOrder(PaymentRoute(it)) },
            onTicket = { id, email -> nav.navigateOnce(ETicketRoute(id, email)) },
            onMessage = onMessage,
        )
    }
    composable<ETicketRoute> {
        ETicketScreen(vm = hiltViewModel(), onBack = dropUnlessResumed { nav.popSafely() }, onMessage = onMessage)
    }
}

/** Vòng 4: S21 → S22 (→ S16 / S20 của vòng 3) · S24 → S25 → S22 · S26 → S22 / S18. */
private fun androidx.navigation.NavGraphBuilder.orderFlow(
    nav: NavHostController,
    ready: SessionState.Ready,
    onOpenMenu: (() -> Unit)?,
    onMessage: (String) -> Unit,
) {
    val canOrder = ready.permissions.can("ORDER_MGMT")
    composable<OrderListRoute> {
        PermissionGate("orders", ready, onBack = dropUnlessResumed { nav.popSafely() }, onMessage = onMessage) {
            OrderListScreen(
                vm = hiltViewModel(),
                onOpenMenu = onOpenMenu,
                onBack = dropUnlessResumed { nav.popSafely() },
                onOpen = { id, name -> nav.navigateOnce(OrderDetailRoute(id, name.orEmpty())) },
                onBookTicket = { nav.navigateFromHome(FlightSearchRoute()) },
            )
        }
    }
    composable<OrderDetailRoute> {
        OrderDetailScreen(
            vm = hiltViewModel(),
            canIssue = ready.permissions.can("FLIGHT_TICKET", PermissionAction.ADD),
            canTicket = ready.permissions.can("FLIGHT_TICKET"),
            onBack = dropUnlessResumed { nav.popSafely() },
            onPay = { nav.navigateOnce(PaymentRoute(it)) },
            onTicket = { id, email -> nav.navigateOnce(ETicketRoute(id, email)) },
            onOpenPnr = { id, pnr -> nav.navigateOnce(BookingDetailRoute(id, pnr)) },
            onMessage = onMessage,
        )
    }
    composable<BookingMgmtRoute> {
        PermissionGate("service-reservations", ready, onBack = dropUnlessResumed { nav.popSafely() }, onMessage = onMessage) {
            BookingMgmtScreen(
                vm = hiltViewModel(),
                onOpenMenu = onOpenMenu,
                onBack = dropUnlessResumed { nav.popSafely() },
                onOpen = { id, pnr -> nav.navigateOnce(BookingDetailRoute(id, pnr)) },
            )
        }
    }
    composable<BookingDetailRoute> {
        BookingDetailScreen(
            vm = hiltViewModel(),
            canOpenOrder = canOrder,
            onBack = dropUnlessResumed { nav.popSafely() },
            onOpenOrder = { nav.navigateOnce(OrderDetailRoute(it)) },
            onMessage = onMessage,
        )
    }
    composable<ReservationsRoute> {
        PermissionGate("flight-reservations", ready, onBack = dropUnlessResumed { nav.popSafely() }, onMessage = onMessage) {
            ReservationsScreen(
                vm = hiltViewModel(),
                onOpenMenu = onOpenMenu,
                onBack = dropUnlessResumed { nav.popSafely() },
                onOpen = { id -> nav.navigateOnce(if (canOrder) OrderDetailRoute(id) else ConfirmationRoute(id)) },
                onSearchFlights = { nav.navigateFromHome(FlightSearchRoute()) },
            )
        }
    }
}

/** Nhận sân bay S8 trả về (`code|name`) rồi xoá khoá để không áp lại khi xoay màn hình. */
@Composable
private fun PickedAirport(backStack: NavBackStackEntry, target: String, onPicked: (AirportChoice) -> Unit) {
    val handle = backStack.savedStateHandle
    val picked by handle.getStateFlow<String?>(PICK_PREFIX + target, null).collectAsStateWithLifecycle()
    LaunchedEffect(picked) {
        val v = picked ?: return@LaunchedEffect
        val parts = v.split("|", limit = 2)
        if (parts.size == 2) onPicked(AirportChoice(parts[0], parts[1]))
        handle[PICK_PREFIX + target] = null
    }
}

/** Vào thẳng Lịch bay / Trạng thái khi thiếu `canView` → khuôn 403 tại chỗ, cùng luật ẩn / chặn như web. */
@Composable
private fun PermissionGate(
    key: String,
    ready: SessionState.Ready,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    content: @Composable () -> Unit,
) {
    val item = MenuCatalog.find(key)
    val code = item?.functionCode
    if (code != null && !ready.permissions.can(code)) {
        ComingSoonScreen(item = item, permissions = ready.permissions, onBack = onBack, onMessage = onMessage)
    } else {
        content()
    }
}
