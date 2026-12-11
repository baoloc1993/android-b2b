package com.example.b2b.feature.customer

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
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.model.PermissionAction
import com.example.b2b.core.model.PermissionSet
import com.example.b2b.feature.customer.detail.CustomerDetailScreen
import com.example.b2b.feature.customer.detail.CustomerDetailViewModel
import com.example.b2b.feature.customer.form.CustomerFormScreen
import com.example.b2b.feature.customer.group.GroupDetailScreen
import com.example.b2b.feature.customer.group.GroupDetailViewModel
import com.example.b2b.feature.customer.group.GroupListScreen
import com.example.b2b.feature.customer.group.GroupListViewModel
import com.example.b2b.feature.customer.list.CustomerListScreen
import com.example.b2b.feature.customer.list.CustomerListViewModel

/** S27 Danh sách khách hàng (mục drawer `customer-list`, lối tắt `CUSTOMER_LIST`). */
@Serializable
object CustomerListRoute

/** S28 Chi tiết khách hàng. */
@Serializable
data class CustomerDetailRoute(val id: Int)

/** S29 Thêm (`id = 0`) / sửa khách hàng. */
@Serializable
data class CustomerFormRoute(val id: Int = 0)

/** S30 Nhóm khách hàng (mục drawer `customer-group`). */
@Serializable
object CustomerGroupListRoute

/** S31 Chi tiết nhóm khách hàng (S32 là tấm trong S30 / S31, không có route). */
@Serializable
data class CustomerGroupDetailRoute(val id: Int)

private const val LIST_CODE = "CUSTOMER_LIST"
private const val GROUP_CODE = "CUSTOMER_GROUP"
private const val REFRESH = "v5_refresh"

/** Route của mục drawer / lối tắt thuộc phần khách hàng. */
fun customerMenuRoute(menuKey: String): Any? = when (menuKey) {
    "customer-list" -> CustomerListRoute
    "customer-group" -> CustomerGroupListRoute
    else -> null
}

/** Khoá menu đang chọn từ `NavDestination.route` — chỉ hai màn gốc. */
fun customerMenuKey(destinationRoute: String?): String? = when (destinationRoute) {
    CustomerListRoute::class.qualifiedName -> "customer-list"
    CustomerGroupListRoute::class.qualifiedName -> "customer-group"
    else -> null
}

/** S27–S32 (AC-1..AC-4). Quyền nút theo `CUSTOMER_LIST` / `CUSTOMER_GROUP` (canAdd / canEdit / canDelete — ẩn hẳn). */
fun NavGraphBuilder.customerGraph(
    nav: NavHostController,
    permissions: PermissionSet,
    onOpenMenu: (() -> Unit)?,
    onMessage: (String) -> Unit,
    onOpenOrder: ((Long) -> Unit)? = null,
) {
    composable<CustomerListRoute> { entry ->
        val back = rootBack(nav)
        Gate(permissions, LIST_CODE, "Danh sách khách hàng", onOpenMenu, back) {
            val vm: CustomerListViewModel = hiltViewModel()
            OnRefresh(entry) { vm.reload() }
            CustomerListScreen(
                vm = vm,
                canAdd = permissions.can(LIST_CODE, PermissionAction.ADD),
                onOpenMenu = onOpenMenu,
                onBack = back,
                onOpen = { nav.navigateOnce(CustomerDetailRoute(it)) },
                onAdd = { nav.navigateOnce(CustomerFormRoute()) },
            )
        }
    }
    composable<CustomerDetailRoute> { entry ->
        val vm: CustomerDetailViewModel = hiltViewModel()
        OnRefresh(entry) { vm.refresh() }
        CustomerDetailScreen(
            vm = vm,
            canEdit = permissions.can(LIST_CODE, PermissionAction.EDIT),
            canDelete = permissions.can(LIST_CODE, PermissionAction.DELETE),
            onBack = dropUnlessResumed { nav.popSafely() },
            onEdit = { nav.navigateOnce(CustomerFormRoute(it)) },
            onOpenOrder = onOpenOrder,
            onDeleted = {
                onMessage("Xóa khách hàng thành công")
                // Về S27 (hoặc S31 nếu mở từ thành viên nhóm) → tải lại.
                nav.previousBackStackEntry?.savedStateHandle?.set(REFRESH, true)
                markListsStale(nav)
                nav.popSafely()
            },
        )
    }
    composable<CustomerFormRoute> {
        CustomerFormScreen(
            vm = hiltViewModel(),
            onBack = dropUnlessResumed { nav.popSafely() },
            onSaved = { isEdit ->
                onMessage(if (isEdit) "Cập nhật khách hàng thành công" else "Thêm khách hàng thành công")
                // Thêm: BE không trả Id → về S27 tải lại; sửa → S28 tải lại (+ S27 khi quay về).
                nav.previousBackStackEntry?.savedStateHandle?.set(REFRESH, true)
                markListsStale(nav)
                nav.popSafely()
            },
        )
    }
    composable<CustomerGroupListRoute> { entry ->
        val back = rootBack(nav)
        Gate(permissions, GROUP_CODE, "Nhóm khách hàng", onOpenMenu, back) {
            val vm: GroupListViewModel = hiltViewModel()
            OnRefresh(entry) { vm.reload() }
            GroupListScreen(
                vm = vm,
                canAdd = permissions.can(GROUP_CODE, PermissionAction.ADD),
                onOpenMenu = onOpenMenu,
                onBack = back,
                onOpen = { nav.navigateOnce(CustomerGroupDetailRoute(it)) },
                onMessage = onMessage,
            )
        }
    }
    composable<CustomerGroupDetailRoute> { entry ->
        val vm: GroupDetailViewModel = hiltViewModel()
        OnRefresh(entry) { vm.load() }
        GroupDetailScreen(
            vm = vm,
            canEdit = permissions.can(GROUP_CODE, PermissionAction.EDIT),
            canDelete = permissions.can(GROUP_CODE, PermissionAction.DELETE),
            onBack = dropUnlessResumed { nav.popSafely() },
            onChanged = { nav.previousBackStackEntry?.savedStateHandle?.set(REFRESH, true) },
            onOpenMember = { nav.navigateOnce(CustomerDetailRoute(it)) },
            onDeleted = {
                onMessage("Xóa nhóm khách hàng thành công")
                nav.previousBackStackEntry?.savedStateHandle?.set(REFRESH, true)
                nav.popSafely()
            },
            onMessage = onMessage,
        )
    }
}

/** Màn gốc: không có drawer nút ☰ → "‹" khi còn màn phía sau, không thì ẩn nút. */
@Composable
private fun rootBack(nav: NavHostController): (() -> Unit)? {
    val pop = dropUnlessResumed { nav.popSafely() }
    return if (nav.previousBackStackEntry != null) pop else null
}

/** Vào thẳng màn gốc khi thiếu `canView` → khuôn 403 tại chỗ kèm mã quyền (ca biên "Vòng 5: vào thẳng khi thiếu canView"). */
@Composable
private fun Gate(
    permissions: PermissionSet,
    code: String,
    title: String,
    onOpenMenu: (() -> Unit)?,
    onBack: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    if (permissions.can(code)) {
        // Vòng 10: form / chi tiết quản trị theo web mobile — nhãn in hoa nhỏ.
        CapsLabels { content() }
        return
    }
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        when {
            onOpenMenu != null -> AppTopBar(title, "☰", "Menu", onOpenMenu)
            onBack != null -> AppTopBar(title, "‹", "Quay lại", onBack)
            else -> AppTopBar(title, null, "", {})
        }
        ForbiddenPanel(onBack = { onBack?.invoke() ?: onOpenMenu?.invoke() }, functionCode = code)
    }
}

/** Màn trước đặt `v5_refresh` = true (sau lưu / xoá) → tải lại một lần rồi đặt lại false. */
@Composable
private fun OnRefresh(entry: NavBackStackEntry, reload: () -> Unit) {
    val flag by entry.savedStateHandle.getStateFlow(REFRESH, false).collectAsStateWithLifecycle()
    LaunchedEffect(flag) {
        if (flag) {
            entry.savedStateHandle[REFRESH] = false
            reload()
        }
    }
}

/** S27 (nếu có trong back stack) tải lại khi quay về — danh sách đã cũ sau thêm / sửa / xoá. */
private fun markListsStale(nav: NavHostController) {
    runCatching { nav.getBackStackEntry<CustomerListRoute>() }.getOrNull()?.savedStateHandle?.set(REFRESH, true)
}

/** Không bao giờ pop màn cuối (bản riêng của `MainScaffold.popSafely`). */
private fun NavHostController.popSafely() {
    if (previousBackStackEntry != null) popBackStack()
}

/** Chỉ điều hướng khi màn hiện tại RESUMED — chạm dồn không đẩy hai màn giống nhau. */
private fun <T : Any> NavHostController.navigateOnce(route: T) {
    if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
        navigate(route) { launchSingleTop = true }
    }
}
