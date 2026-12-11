package com.example.b2b.feature.accountadmin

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
import com.example.b2b.feature.accountadmin.detail.AccountDetailScreen
import com.example.b2b.feature.accountadmin.detail.AccountDetailViewModel
import com.example.b2b.feature.accountadmin.form.AccountFormScreen
import com.example.b2b.feature.accountadmin.group.RoleGroupScreen
import com.example.b2b.feature.accountadmin.list.AccountListScreen
import com.example.b2b.feature.accountadmin.list.AccountListViewModel
import com.example.b2b.feature.accountadmin.matrix.PermissionMatrixScreen

/** S52 Danh sách tài khoản (mục drawer `account-list`, lối tắt `USER_ACCOUNT`). */
@Serializable
object AccountListRoute

/** S53 Chi tiết tài khoản (S55 / S56 là tấm, không có route). */
@Serializable
data class AccountDetailRoute(val id: Int)

/** S54 Thêm (`id = 0`) / sửa tài khoản. */
@Serializable
data class AccountFormRoute(val id: Int = 0)

/** S57 Nhóm quyền (S58 là tấm). */
@Serializable
object RoleGroupRoute

/** S59 Phân quyền. */
@Serializable
object PermissionMatrixRoute

private const val ACCOUNT = "USER_ACCOUNT"
private const val GROUP = "ROLE_GROUP"
private const val MATRIX = "PERMISSION_MATRIX"
private const val REFRESH = "v6_refresh"

fun accountAdminMenuRoute(menuKey: String): Any? = when (menuKey) {
    "account-list" -> AccountListRoute
    "account-groups" -> RoleGroupRoute
    "account-permissions" -> PermissionMatrixRoute
    else -> null
}

fun accountAdminMenuKey(destinationRoute: String?): String? = when (destinationRoute) {
    AccountListRoute::class.qualifiedName -> "account-list"
    RoleGroupRoute::class.qualifiedName -> "account-groups"
    PermissionMatrixRoute::class.qualifiedName -> "account-permissions"
    else -> null
}

/**
 * S52–S59 (AC-1..AC-6). Quyền nút theo `USER_ACCOUNT` / `ROLE_GROUP` / `PERMISSION_MATRIX` (canAdd / canEdit / canDelete /
 * canChangePassword — ẩn hẳn); [currentUserName] = tài khoản đang đăng nhập (ẩn khoá / xoá chính mình).
 */
fun NavGraphBuilder.accountAdminGraph(
    nav: NavHostController,
    permissions: PermissionSet,
    currentUserName: String,
    onOpenMenu: (() -> Unit)?,
    onMessage: (String) -> Unit,
) {
    composable<AccountListRoute> { entry ->
        val back = rootBack(nav)
        Gate(permissions, ACCOUNT, "Danh sách tài khoản", onOpenMenu, back) {
            val vm: AccountListViewModel = hiltViewModel()
            OnRefresh(entry) { vm.reload() }
            AccountListScreen(
                vm = vm,
                canAdd = permissions.can(ACCOUNT, PermissionAction.ADD),
                onOpenMenu = onOpenMenu,
                onBack = back,
                onOpen = { nav.navigateOnce(AccountDetailRoute(it)) },
                onAdd = { nav.navigateOnce(AccountFormRoute()) },
            )
        }
    }
    composable<AccountDetailRoute> { entry ->
        val vm: AccountDetailViewModel = hiltViewModel()
        OnRefresh(entry) { vm.refresh() }
        AccountDetailScreen(
            vm = vm,
            currentUserName = currentUserName,
            canEdit = permissions.can(ACCOUNT, PermissionAction.EDIT),
            canDelete = permissions.can(ACCOUNT, PermissionAction.DELETE),
            canChangePassword = permissions.can(ACCOUNT, PermissionAction.CHANGE_PASSWORD),
            onBack = dropUnlessResumed { nav.popSafely() },
            onEdit = { nav.navigateOnce(AccountFormRoute(it)) },
            onDeleted = {
                onMessage("Xóa tài khoản thành công!")
                markListStale(nav)
                nav.popSafely()
            },
            onMessage = { msg ->
                // Khoá / mở / đổi ảnh đổi dòng ở S52.
                markListStale(nav)
                onMessage(msg)
            },
        )
    }
    composable<AccountFormRoute> {
        AccountFormScreen(
            vm = hiltViewModel(),
            currentUserName = currentUserName,
            canGrantSuperAdmin = permissions.can(GROUP),
            onBack = dropUnlessResumed { nav.popSafely() },
            onSaved = {
                onMessage("Cập nhật tài khoản thành công!")
                nav.previousBackStackEntry?.savedStateHandle?.set(REFRESH, true)
                markListStale(nav)
                nav.popSafely()
            },
            onOpenCreated = { id ->
                // Thay S54 bằng S53 của tài khoản vừa tạo — ‹ ở S53 về S52 (đã đánh dấu tải lại).
                markListStale(nav)
                nav.popSafely()
                nav.navigate(AccountDetailRoute(id)) { launchSingleTop = true }
            },
            onToList = {
                markListStale(nav)
                if (!nav.popBackStack<AccountListRoute>(inclusive = false)) nav.popSafely()
            },
        )
    }
    composable<RoleGroupRoute> {
        val back = rootBack(nav)
        Gate(permissions, GROUP, "Nhóm quyền", onOpenMenu, back) {
            RoleGroupScreen(
                vm = hiltViewModel(),
                canAdd = permissions.can(GROUP, PermissionAction.ADD),
                canEdit = permissions.can(GROUP, PermissionAction.EDIT),
                onOpenMenu = onOpenMenu,
                onBack = back,
                onMessage = onMessage,
            )
        }
    }
    composable<PermissionMatrixRoute> {
        val back = rootBack(nav)
        Gate(permissions, MATRIX, "Phân quyền", onOpenMenu, back) {
            PermissionMatrixScreen(
                vm = hiltViewModel(),
                canEdit = permissions.can(MATRIX, PermissionAction.EDIT),
                onOpenMenu = onOpenMenu,
                onBack = back,
                onMessage = onMessage,
            )
        }
    }
}

@Composable
private fun rootBack(nav: NavHostController): (() -> Unit)? {
    val pop = dropUnlessResumed { nav.popSafely() }
    return if (nav.previousBackStackEntry != null) pop else null
}

/** Vào thẳng màn gốc khi thiếu `canView` → khuôn 403 tại chỗ kèm mã quyền ("Vòng 6: … 403"). */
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

private fun markListStale(nav: NavHostController) {
    runCatching { nav.getBackStackEntry<AccountListRoute>() }.getOrNull()?.savedStateHandle?.set(REFRESH, true)
}

private fun NavHostController.popSafely() {
    if (previousBackStackEntry != null) popBackStack()
}

private fun <T : Any> NavHostController.navigateOnce(route: T) {
    if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
        navigate(route) { launchSingleTop = true }
    }
}
