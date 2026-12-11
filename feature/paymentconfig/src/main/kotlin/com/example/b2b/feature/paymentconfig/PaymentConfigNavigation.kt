package com.example.b2b.feature.paymentconfig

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
import kotlinx.serialization.encodeToString
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.model.PermissionAction
import com.example.b2b.core.model.PermissionSet
import com.example.b2b.core.network.ApiJson
import com.example.b2b.feature.paymentconfig.fee.FeeListScreen
import com.example.b2b.feature.paymentconfig.fee.FeeListViewModel
import com.example.b2b.feature.paymentconfig.gateway.GatewayFormScreen
import com.example.b2b.feature.paymentconfig.gateway.GatewayFormViewModel
import com.example.b2b.feature.paymentconfig.gateway.GatewayListScreen
import com.example.b2b.feature.paymentconfig.gateway.GatewayListViewModel
import com.example.b2b.feature.paymentconfig.transaction.TransactionDetailScreen
import com.example.b2b.feature.paymentconfig.transaction.TransactionDetailViewModel
import com.example.b2b.feature.paymentconfig.transaction.TransactionListScreen
import com.example.b2b.feature.paymentconfig.transaction.TransactionListViewModel
import com.example.b2b.feature.paymentconfig.ui.RootTopBar

/** S46 Cấu hình cổng thanh toán (drawer `payment-config`). */
@Serializable
data object GatewayListRoute

/** S47 Thêm / sửa phương thức: [rowJson] = dòng `list` khi sửa (rỗng = thêm); [nextOrder] = "Thứ tự hiển thị" mặc định n+1. */
@Serializable
data class GatewayFormRoute(val rowJson: String = "", val nextOrder: Int = 1)

/** S48 Phí thanh toán (drawer `payment-fees`); tấm S49 nằm trong màn. */
@Serializable
data object FeeListRoute

/** S50 Lịch sử giao dịch (drawer `payment-transactions`). */
@Serializable
data object TransactionListRoute

/** S51 Chi tiết giao dịch. */
@Serializable
data class TransactionDetailRoute(val id: Long)

private const val GATEWAY = "PAYMENT_GATEWAY"
private const val FEE = "PAYMENT_FEE"
private const val PAYMENT = "FINANCE_PAYMENT"
private const val ORDER = "ORDER_MGMT"
private const val REFRESH_KEY = "v5_refresh"

/** S46–S51 (AC-14 · AC-15 · AC-16). Vào màn khi thiếu `canView` → khuôn 403 tại chỗ. */
fun NavGraphBuilder.paymentConfigGraph(
    nav: NavHostController,
    permissions: PermissionSet,
    onOpenMenu: (() -> Unit)?,
    onMessage: (String) -> Unit,
    onOpenOrder: (orderId: Long) -> Unit,
) {
    composable<GatewayListRoute> { entry ->
        val back = dropUnlessResumed { nav.popSafely() }
        if (!permissions.can(GATEWAY)) return@composable Denied("Cấu hình cổng thanh toán", GATEWAY, onOpenMenu, back)
        val vm: GatewayListViewModel = hiltViewModel()
        RefreshOnReturn(entry) { vm.reload() }
        GatewayListScreen(
            vm = vm,
            canAdd = permissions.can(GATEWAY, PermissionAction.ADD),
            canEdit = permissions.can(GATEWAY, PermissionAction.EDIT),
            onOpenMenu = onOpenMenu,
            onBack = back,
            onOpenForm = { row, next ->
                nav.navigateOnce(GatewayFormRoute(row?.let { ApiJson.encodeToString(it) }.orEmpty(), next))
            },
            onMessage = onMessage,
        )
    }
    composable<GatewayFormRoute> {
        val back = dropUnlessResumed { nav.popSafely() }
        val allowed = permissions.can(GATEWAY, PermissionAction.ADD) || permissions.can(GATEWAY, PermissionAction.EDIT)
        if (!allowed) return@composable Denied("Phương thức thanh toán", GATEWAY, null, back)
        GatewayFormScreen(
            vm = hiltViewModel<GatewayFormViewModel>(),
            canDelete = permissions.can(GATEWAY, PermissionAction.DELETE),
            onBack = back,
            onDone = { msg ->
                onMessage(msg)
                nav.previousBackStackEntry?.savedStateHandle?.set(REFRESH_KEY, true)
                nav.popSafely()
            },
        )
    }
    composable<FeeListRoute> {
        val back = dropUnlessResumed { nav.popSafely() }
        if (!permissions.can(FEE)) return@composable Denied("Cấu hình phí thanh toán", FEE, onOpenMenu, back)
        FeeListScreen(
            vm = hiltViewModel<FeeListViewModel>(),
            canAdd = permissions.can(FEE, PermissionAction.ADD),
            canEdit = permissions.can(FEE, PermissionAction.EDIT),
            canDelete = permissions.can(FEE, PermissionAction.DELETE),
            onOpenMenu = onOpenMenu,
            onBack = back,
            onMessage = onMessage,
        )
    }
    composable<TransactionListRoute> {
        val back = dropUnlessResumed { nav.popSafely() }
        if (!permissions.can(PAYMENT)) return@composable Denied("Lịch sử giao dịch", PAYMENT, onOpenMenu, back)
        TransactionListScreen(
            vm = hiltViewModel<TransactionListViewModel>(),
            onOpenMenu = onOpenMenu,
            onBack = back,
            onOpen = { nav.navigateOnce(TransactionDetailRoute(it)) },
        )
    }
    composable<TransactionDetailRoute> {
        val back = dropUnlessResumed { nav.popSafely() }
        if (!permissions.can(PAYMENT)) return@composable Denied("Giao dịch", PAYMENT, null, back)
        TransactionDetailScreen(
            vm = hiltViewModel<TransactionDetailViewModel>(),
            canOpenOrder = permissions.can(ORDER),
            onBack = back,
            onOpenOrder = { id -> if (nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) onOpenOrder(id) },
            onMessage = onMessage,
        )
    }
}

/** Route màn gốc của mục drawer / lối tắt thuộc phần cấu hình thanh toán; null nếu không thuộc. */
fun paymentConfigMenuRoute(menuKey: String): Any? = when (menuKey) {
    "payment-config" -> GatewayListRoute
    "payment-fees" -> FeeListRoute
    "payment-transactions" -> TransactionListRoute
    else -> null
}

/** Khoá menu để tô mục drawer đang chọn, từ `NavDestination.route`; null nếu không phải màn gốc của phần. */
fun paymentConfigMenuKey(destinationRoute: String?): String? = when (destinationRoute) {
    null -> null
    GatewayListRoute::class.qualifiedName -> "payment-config"
    FeeListRoute::class.qualifiedName -> "payment-fees"
    TransactionListRoute::class.qualifiedName -> "payment-transactions"
    else -> null
}

/** Thiếu `canView` → top bar + khuôn 403 kèm mã quyền. */
@Composable
private fun Denied(title: String, code: String, onOpenMenu: (() -> Unit)?, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        RootTopBar(title, onOpenMenu, onBack)
        ForbiddenPanel(onBack = onBack, functionCode = code)
    }
}

/** Màn form lưu xong đặt cờ `v5_refresh` trên entry này → tải lại rồi hạ cờ. */
@Composable
private fun RefreshOnReturn(entry: NavBackStackEntry, reload: () -> Unit) {
    val flag by entry.savedStateHandle.getStateFlow(REFRESH_KEY, false).collectAsStateWithLifecycle()
    LaunchedEffect(flag) {
        if (flag) {
            reload()
            entry.savedStateHandle[REFRESH_KEY] = false
        }
    }
}

private fun NavHostController.popSafely() {
    if (previousBackStackEntry != null) popBackStack()
}

/** Chỉ điều hướng khi màn hiện tại đang RESUMED — chạm dồn không đẩy hai màn giống nhau. */
private fun <T : Any> NavHostController.navigateOnce(route: T) {
    if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
        navigate(route) { launchSingleTop = true }
    }
}
