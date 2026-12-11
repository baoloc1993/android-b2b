package com.example.b2b.feature.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.model.PermissionAction
import com.example.b2b.core.model.PermissionSet
import com.example.b2b.feature.finance.fund.FundScreen
import com.example.b2b.feature.finance.ncc.history.TopupHistoryScreen
import com.example.b2b.feature.finance.ncc.payment.RetailPaymentScreen
import com.example.b2b.feature.finance.ncc.topup.SelfTopupScreen

/** S33 Nạp quỹ xuất vé (drawer "Nhà cung cấp › Topup quỹ"). */
@Serializable
object SelfTopupRoute

/** S34 Lịch sử nạp tiền NCC. */
@Serializable
object TopupHistoryRoute

/** S35 Lịch sử thanh toán NCC. */
@Serializable
object RetailPaymentRoute

/** S44 Quỹ tiền (drawer "Đại lý F2 › Quỹ tiền"; S45 là tấm trong màn). */
@Serializable
object FundRoute

private const val CODE_DEPOSIT = "FINANCE_SUPPLIER_DEPOSIT"
private const val CODE_DEPOSIT_HIST = "FINANCE_SUPPLIER_DEPOSIT_HIST"
private const val CODE_PAYMENT_HIST = "FINANCE_SUPPLIER_PAYMENT_HIST"
private const val CODE_FUND = "FINANCE_F2_FUND"

/** Phần nhà cung cấp + quỹ tiền (S33–S35, S44–S45) — mọi màn là màn gốc mở từ drawer / lối tắt. */
fun NavGraphBuilder.nccGraph(
    nav: NavHostController,
    permissions: PermissionSet,
    onOpenMenu: (() -> Unit)?,
    onMessage: (String) -> Unit,
) {
    composable<SelfTopupRoute> {
        Root(nav, permissions, CODE_DEPOSIT, "Nạp quỹ xuất vé", onOpenMenu) { glyph, onNav, _ ->
            SelfTopupScreen(
                vm = hiltViewModel(),
                canAdd = permissions.can(CODE_DEPOSIT, PermissionAction.ADD),
                navGlyph = glyph,
                onNav = onNav,
                onMessage = onMessage,
            )
        }
    }
    composable<TopupHistoryRoute> {
        Root(nav, permissions, CODE_DEPOSIT_HIST, "Lịch sử nạp tiền", onOpenMenu) { glyph, onNav, onBack ->
            TopupHistoryScreen(
                vm = hiltViewModel(),
                canDelete = permissions.can(CODE_DEPOSIT_HIST, PermissionAction.DELETE),
                navGlyph = glyph,
                onNav = onNav,
                onBack = onBack,
                onMessage = onMessage,
                // Rỗng thật: lối sang "Topup quỹ" khi có quyền tạo mã QR (vòng 12 AC-2, dogfood edge #4).
                onTopup = if (permissions.can(CODE_DEPOSIT, PermissionAction.ADD)) {
                    { nav.navigate(SelfTopupRoute) { launchSingleTop = true } }
                } else {
                    null
                },
            )
        }
    }
    composable<RetailPaymentRoute> {
        Root(nav, permissions, CODE_PAYMENT_HIST, "Lịch sử thanh toán", onOpenMenu) { glyph, onNav, onBack ->
            RetailPaymentScreen(vm = hiltViewModel(), navGlyph = glyph, onNav = onNav, onBack = onBack)
        }
    }
    composable<FundRoute> {
        Root(nav, permissions, CODE_FUND, "Quỹ tiền", onOpenMenu) { glyph, onNav, onBack ->
            FundScreen(
                vm = hiltViewModel(),
                canAdd = permissions.can(CODE_FUND, PermissionAction.ADD),
                canEdit = permissions.can(CODE_FUND, PermissionAction.EDIT),
                canDelete = permissions.can(CODE_FUND, PermissionAction.DELETE),
                navGlyph = glyph,
                onNav = onNav,
                onBack = onBack,
                onMessage = onMessage,
            )
        }
    }
}

/** Route của mục drawer / lối tắt (khoá ở `core/model/MenuCatalog.kt`); null nếu không thuộc phần này. */
fun nccMenuRoute(menuKey: String): Any? = when (menuKey) {
    "supplier-deposit" -> SelfTopupRoute
    "supplier-deposit-history" -> TopupHistoryRoute
    "supplier-payment-history" -> RetailPaymentRoute
    "f2-fund" -> FundRoute
    else -> null
}

/** Khoá menu để tô mục drawer đang chọn, từ `NavDestination.route`. */
fun nccMenuKey(destinationRoute: String?): String? = when (destinationRoute) {
    null -> null
    SelfTopupRoute::class.qualifiedName -> "supplier-deposit"
    TopupHistoryRoute::class.qualifiedName -> "supplier-deposit-history"
    RetailPaymentRoute::class.qualifiedName -> "supplier-payment-history"
    FundRoute::class.qualifiedName -> "f2-fund"
    else -> null
}

/**
 * Khung màn gốc: "☰" khi có drawer, ngược lại "‹" (pop, khi còn màn trước) — bọc `dropUnlessResumed`.
 * Thiếu `canView` → khuôn 403 tại chỗ kèm mã quyền.
 */
@Composable
private fun Root(
    nav: NavHostController,
    permissions: PermissionSet,
    code: String,
    title: String,
    onOpenMenu: (() -> Unit)?,
    content: @Composable (glyph: String?, onNav: () -> Unit, onBack: () -> Unit) -> Unit,
) {
    val back = dropUnlessResumed { nav.popSafely() }
    val glyph = when {
        onOpenMenu != null -> "☰"
        nav.previousBackStackEntry != null -> "‹"
        else -> null
    }
    val onNav: () -> Unit = onOpenMenu ?: back
    // "Quay lại" của khuôn 403 / lỗi: còn màn trước thì pop, không thì mở drawer.
    val onBack: () -> Unit = if (nav.previousBackStackEntry != null) back else onOpenMenu ?: back
    if (!permissions.can(code, PermissionAction.VIEW)) {
        Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
            AppTopBar(title, glyph, if (glyph == "☰") "Menu" else "Quay lại", onNav)
            ForbiddenPanel(onBack = onBack, functionCode = code)
        }
        return
    }
    content(glyph, onNav, onBack)
}

private fun NavHostController.popSafely() {
    if (previousBackStackEntry != null) popBackStack()
}
