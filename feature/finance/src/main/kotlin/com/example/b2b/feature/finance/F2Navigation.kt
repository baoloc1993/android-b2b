package com.example.b2b.feature.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable
import com.example.b2b.core.designsystem.CapsLabels
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.model.PermissionAction
import com.example.b2b.core.model.PermissionSet
import com.example.b2b.feature.finance.f2.agency.AgencyDetailScreen
import com.example.b2b.feature.finance.f2.agency.AgencyDetailViewModel
import com.example.b2b.feature.finance.f2.agency.AgencyFormScreen
import com.example.b2b.feature.finance.f2.agency.AgencyListScreen
import com.example.b2b.feature.finance.f2.agency.AgencyListViewModel
import com.example.b2b.feature.finance.f2.payhist.F2PaymentHistoryScreen
import com.example.b2b.feature.finance.f2.topup.TopupCreateScreen
import com.example.b2b.feature.finance.f2.topup.TopupDetailScreen
import com.example.b2b.feature.finance.f2.topup.TopupDetailViewModel
import com.example.b2b.feature.finance.f2.topup.TopupListScreen
import com.example.b2b.feature.finance.f2.topup.TopupListViewModel
import com.example.b2b.feature.finance.f2.ui.BackTopBar
import com.example.b2b.feature.finance.f2.ui.RootTopBar

// ── Route phần Đại lý F2 (S36–S43) ─────────────────────────────────────────────

/** S36 Danh mục đại lý F2. */
@Serializable
data object F2ListRoute

/** S37 Chi tiết đại lý F2. */
@Serializable
data class F2DetailRoute(val id: Long)

/** S38 Thêm (id = 0) / sửa đại lý F2. */
@Serializable
data class F2FormRoute(val id: Long = 0)

/** S40 Nạp tiền F2. */
@Serializable
data object F2TopupListRoute

/** S41 Chi tiết phiếu nạp F2. */
@Serializable
data class F2TopupDetailRoute(val id: Long)

/** S42 Thêm mới nạp tiền F2. */
@Serializable
data object F2TopupCreateRoute

/** S43 Lịch sử thanh toán F2. */
@Serializable
data object F2PaymentHistoryRoute

private const val SUPPLIER = "SUPPLIER"
private const val F2_DEPOSIT = "FINANCE_F2_DEPOSIT"
private const val F2_PAYMENT_HIST = "FINANCE_F2_PAYMENT_HIST"
private const val REFRESH = "v5_refresh"

/** Đăng ký S36–S43. Màn gốc (drawer) có "☰" khi [onOpenMenu] khác null, ngược lại "‹". */
fun NavGraphBuilder.f2Graph(
    nav: NavHostController,
    permissions: PermissionSet,
    onOpenMenu: (() -> Unit)?,
    onMessage: (String) -> Unit,
) {
    val supplierAdd = permissions.can(SUPPLIER, PermissionAction.ADD)
    val supplierEdit = permissions.can(SUPPLIER, PermissionAction.EDIT)
    val supplierDelete = permissions.can(SUPPLIER, PermissionAction.DELETE)
    val depositAdd = permissions.can(F2_DEPOSIT, PermissionAction.ADD)
    val depositEdit = permissions.can(F2_DEPOSIT, PermissionAction.EDIT)
    val depositDelete = permissions.can(F2_DEPOSIT, PermissionAction.DELETE)

    composable<F2ListRoute> { entry ->
        Gate(permissions, SUPPLIER, "Danh mục đại lý", onOpenMenu, nav) {
            val vm: AgencyListViewModel = hiltViewModel()
            RefreshOnReturn(entry) { vm.reload() }
            AgencyListScreen(
                vm = vm,
                canAdd = supplierAdd,
                onOpenMenu = onOpenMenu,
                onBack = dropUnlessResumed { nav.popSafely() },
                onOpen = { nav.navigateOnce(F2DetailRoute(it)) },
                onAdd = { nav.navigateOnce(F2FormRoute()) },
            )
        }
    }
    composable<F2DetailRoute> { entry ->
        Gate(permissions, SUPPLIER, "Chi tiết đại lý", null, nav) {
            val vm: AgencyDetailViewModel = hiltViewModel()
            RefreshOnReturn(entry) { vm.refresh() }
            AgencyDetailScreen(
                vm = vm,
                canEdit = supplierEdit,
                canDelete = supplierDelete,
                onBack = dropUnlessResumed { nav.popSafely() },
                onEdit = { nav.navigateOnce(F2FormRoute(vm.id)) },
                onDeleted = { nav.popWithRefresh() },
                onMessage = onMessage,
            )
        }
    }
    composable<F2FormRoute> {
        Gate(permissions, SUPPLIER, "Đại lý F2", null, nav) {
            AgencyFormScreen(
                vm = hiltViewModel(),
                onBack = dropUnlessResumed { nav.popSafely() },
                onSaved = { nav.popWithRefresh() },
                onMessage = onMessage,
            )
        }
    }
    composable<F2TopupListRoute> { entry ->
        Gate(permissions, F2_DEPOSIT, "Nạp tiền F2", onOpenMenu, nav) {
            val vm: TopupListViewModel = hiltViewModel()
            RefreshOnReturn(entry) { vm.reload() }
            TopupListScreen(
                vm = vm,
                canAdd = depositAdd,
                onOpenMenu = onOpenMenu,
                onBack = dropUnlessResumed { nav.popSafely() },
                onOpen = { nav.navigateOnce(F2TopupDetailRoute(it)) },
                onAdd = { nav.navigateOnce(F2TopupCreateRoute) },
            )
        }
    }
    composable<F2TopupDetailRoute> {
        Gate(permissions, F2_DEPOSIT, "Phiếu nạp tiền", null, nav) {
            val vm: TopupDetailViewModel = hiltViewModel()
            TopupDetailScreen(
                vm = vm,
                canEdit = depositEdit,
                canDelete = depositDelete,
                onBack = dropUnlessResumed { nav.popSafely() },
                onDeleted = { nav.popWithRefresh() },
                onChanged = { nav.previousBackStackEntry?.savedStateHandle?.set(REFRESH, true) },
                onMessage = onMessage,
            )
        }
    }
    composable<F2TopupCreateRoute> { entry ->
        Gate(permissions, F2_DEPOSIT, "Thêm mới nạp tiền F2", null, nav) {
            TopupCreateScreen(
                vm = hiltViewModel(),
                onBack = dropUnlessResumed { nav.popSafely() },
                onCreated = { id ->
                    if (entry.lifecycle.currentState == Lifecycle.State.RESUMED) {
                        // S40 tải lại khi quay về; S41 thay S42 trong back stack.
                        nav.previousBackStackEntry?.savedStateHandle?.set(REFRESH, true)
                        nav.navigate(F2TopupDetailRoute(id)) { popUpTo<F2TopupCreateRoute> { inclusive = true } }
                    }
                },
                onUnknown = { nav.popWithRefresh() },
                onMessage = onMessage,
            )
        }
    }
    composable<F2PaymentHistoryRoute> {
        Gate(permissions, F2_PAYMENT_HIST, "Lịch sử thanh toán F2", onOpenMenu, nav) {
            F2PaymentHistoryScreen(vm = hiltViewModel(), onOpenMenu = onOpenMenu, onBack = dropUnlessResumed { nav.popSafely() })
        }
    }
}

/** Mục drawer / lối tắt → route (khoá ở `core/model/MenuCatalog.kt`). */
fun f2MenuRoute(menuKey: String): Any? = when (menuKey) {
    "f2-list" -> F2ListRoute
    "f2-deposit" -> F2TopupListRoute
    "f2-payment-history" -> F2PaymentHistoryRoute
    else -> null
}

/** Khoá menu đang chọn từ `NavDestination.route` (qualifiedName của route); chỉ màn gốc. */
fun f2MenuKey(destinationRoute: String?): String? = when (destinationRoute?.substringBefore('/')?.substringBefore('?')) {
    F2ListRoute::class.qualifiedName -> "f2-list"
    F2TopupListRoute::class.qualifiedName -> "f2-deposit"
    F2PaymentHistoryRoute::class.qualifiedName -> "f2-payment-history"
    else -> null
}

/** Vào thẳng khi thiếu `canView` → khuôn 403 tại chỗ kèm mã quyền (`ARCHITECTURE.md §6` "Vòng 5"). */
@Composable
private fun Gate(
    permissions: PermissionSet,
    code: String,
    title: String,
    onOpenMenu: (() -> Unit)?,
    nav: NavHostController,
    content: @Composable () -> Unit,
) {
    if (permissions.can(code)) {
        // Vòng 10: form / chi tiết quản trị theo web mobile — nhãn in hoa nhỏ.
        CapsLabels { content() }
        return
    }
    val back = dropUnlessResumed { nav.popSafely() }
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        if (onOpenMenu != null) RootTopBar(title, onOpenMenu, back) else BackTopBar(title, back)
        ForbiddenPanel(onBack = back, functionCode = code)
    }
}

/** Màn form / chi tiết đặt `v5_refresh` trước khi pop → màn này tải lại một lần rồi xoá cờ. */
@Composable
private fun RefreshOnReturn(entry: NavBackStackEntry, onRefresh: () -> Unit) {
    val handle = entry.savedStateHandle
    val flag by handle.getStateFlow(REFRESH, false).collectAsStateWithLifecycle()
    LaunchedEffect(flag) {
        if (flag) {
            handle[REFRESH] = false
            onRefresh()
        }
    }
}

private fun NavHostController.popSafely() {
    if (previousBackStackEntry != null) popBackStack()
}

/** Lưu / xoá xong: báo màn trước tải lại rồi pop (chỉ khi màn hiện tại RESUMED — chạm dồn không pop hai lần). */
private fun NavHostController.popWithRefresh() {
    if (currentBackStackEntry?.lifecycle?.currentState != Lifecycle.State.RESUMED) return
    previousBackStackEntry?.savedStateHandle?.set(REFRESH, true)
    popSafely()
}

/** Chỉ điều hướng khi màn hiện tại đang RESUMED — chạm dồn không đẩy hai màn giống nhau. */
private fun <T : Any> NavHostController.navigateOnce(route: T) {
    if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
        navigate(route) { launchSingleTop = true }
    }
}
