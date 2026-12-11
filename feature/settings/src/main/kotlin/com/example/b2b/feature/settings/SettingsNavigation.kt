package com.example.b2b.feature.settings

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
import com.example.b2b.feature.settings.email.EmailTemplateScreen
import com.example.b2b.feature.settings.email.MailServerScreen
import com.example.b2b.feature.settings.eticket.TicketTemplateScreen
import com.example.b2b.feature.settings.preview.PreviewScreen
import com.example.b2b.feature.settings.pricing.PolicyFormScreen
import com.example.b2b.feature.settings.pricing.PolicyListScreen
import com.example.b2b.feature.settings.pricing.PolicyListViewModel

/** S60 Chính sách giá (mục drawer `settings-pricing`, lối tắt `PRICE_POLICY`). */
@Serializable
object PolicyListRoute

/** S61 Thêm (`id = 0`) / sửa chính sách; [kind] = SERVICE | NCC (S62 là tấm). */
@Serializable
data class PolicyFormRoute(val id: Int = 0, val kind: String = "SERVICE")

/** S63 Mẫu vé điện tử (S65 / lịch sử là tấm). */
@Serializable
object TicketTemplateRoute

/** S66 Email mẫu. */
@Serializable
object EmailTemplateRoute

/** S67 Thông số mail server. */
@Serializable
object MailServerRoute

/** S64 Xem trước: [kind] "ticket" | "email"; [template] = TemplateType / Template; [format] = TicketFormat (email). */
@Serializable
data class SettingsPreviewRoute(val kind: String, val template: String, val name: String = "", val format: String = "PDF")

private fun emailTemplateName(tpl: String): String =
    com.example.b2b.feature.settings.domain.PricingRules.label(com.example.b2b.feature.settings.domain.TemplateRules.EMAIL_TEMPLATES, tpl)

private const val PRICE = "PRICE_POLICY"
private const val TICKET = "ETICKET_CONFIG"
private const val EMAIL = "EMAIL_CONFIG"
private const val REFRESH = "v6s_refresh"

fun settingsMenuRoute(menuKey: String): Any? = when (menuKey) {
    "settings-pricing" -> PolicyListRoute
    "eticket-template" -> TicketTemplateRoute
    "email-template" -> EmailTemplateRoute
    else -> null
}

fun settingsMenuKey(destinationRoute: String?): String? = when (destinationRoute) {
    PolicyListRoute::class.qualifiedName -> "settings-pricing"
    TicketTemplateRoute::class.qualifiedName -> "eticket-template"
    EmailTemplateRoute::class.qualifiedName -> "email-template"
    else -> null
}

/** S60–S67 (AC-7..AC-11). Nút theo `PRICE_POLICY` / `ETICKET_CONFIG` / `EMAIL_CONFIG` (canAdd / canEdit / canDelete — ẩn hẳn). */
fun NavGraphBuilder.settingsGraph(
    nav: NavHostController,
    permissions: PermissionSet,
    onOpenMenu: (() -> Unit)?,
    onMessage: (String) -> Unit,
) {
    composable<PolicyListRoute> { entry ->
        val back = rootBack(nav)
        Gate(permissions, PRICE, "Chính sách giá", onOpenMenu, back) {
            val vm: PolicyListViewModel = hiltViewModel()
            OnRefresh(entry) { vm.reload() }
            PolicyListScreen(
                vm = vm,
                canAdd = permissions.can(PRICE, PermissionAction.ADD),
                onOpenMenu = onOpenMenu,
                onBack = back,
                onOpen = { id, kind -> nav.navigateOnce(PolicyFormRoute(id, kind)) },
                onAdd = { kind -> nav.navigateOnce(PolicyFormRoute(0, kind)) },
            )
        }
    }
    composable<PolicyFormRoute> {
        PolicyFormScreen(
            vm = hiltViewModel(),
            canEdit = permissions.can(PRICE, PermissionAction.EDIT),
            canDelete = permissions.can(PRICE, PermissionAction.DELETE),
            onBack = dropUnlessResumed { nav.popSafely() },
            onDone = { msg ->
                onMessage(msg)
                nav.previousBackStackEntry?.savedStateHandle?.set(REFRESH, true)
                nav.popSafely()
            },
            onToList = {
                nav.previousBackStackEntry?.savedStateHandle?.set(REFRESH, true)
                nav.popSafely()
            },
        )
    }
    composable<TicketTemplateRoute> {
        val back = rootBack(nav)
        Gate(permissions, TICKET, "Mẫu vé điện tử", onOpenMenu, back) {
            TicketTemplateScreen(
                vm = hiltViewModel(),
                canEdit = permissions.can(TICKET, PermissionAction.EDIT),
                onOpenMenu = onOpenMenu,
                onBack = back,
                onPreview = { type, name -> nav.navigateOnce(SettingsPreviewRoute("ticket", type, name)) },
                onMessage = onMessage,
            )
        }
    }
    composable<EmailTemplateRoute> {
        val back = rootBack(nav)
        Gate(permissions, EMAIL, "Email mẫu", onOpenMenu, back) {
            EmailTemplateScreen(
                vm = hiltViewModel(),
                canEdit = permissions.can(EMAIL, PermissionAction.EDIT),
                onOpenMenu = onOpenMenu,
                onBack = back,
                onPreview = { tpl, format -> nav.navigateOnce(SettingsPreviewRoute("email", tpl, emailTemplateName(tpl), format)) },
                onMailServer = { nav.navigateOnce(MailServerRoute) },
                onMessage = onMessage,
            )
        }
    }
    composable<MailServerRoute> {
        MailServerScreen(
            vm = hiltViewModel(),
            canEdit = permissions.can(EMAIL, PermissionAction.EDIT),
            onBack = dropUnlessResumed { nav.popSafely() },
            onMessage = onMessage,
        )
    }
    composable<SettingsPreviewRoute> {
        PreviewScreen(vm = hiltViewModel(), onBack = dropUnlessResumed { nav.popSafely() })
    }
}

@Composable
private fun rootBack(nav: NavHostController): (() -> Unit)? {
    val pop = dropUnlessResumed { nav.popSafely() }
    return if (nav.previousBackStackEntry != null) pop else null
}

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

private fun NavHostController.popSafely() {
    if (previousBackStackEntry != null) popBackStack()
}

private fun <T : Any> NavHostController.navigateOnce(route: T) {
    if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
        navigate(route) { launchSingleTop = true }
    }
}
