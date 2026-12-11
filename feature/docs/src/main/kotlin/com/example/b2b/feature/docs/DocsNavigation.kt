package com.example.b2b.feature.docs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable
import com.example.b2b.core.designsystem.CapsLabels
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.model.PermissionSet

/** S68 Hướng dẫn sử dụng (mục drawer `docs-guide`, mã `DOC_GUIDE`). */
@Serializable
object DocsGuideRoute

/** S69 Thông tin liên hệ (mục drawer `docs-contact`, mã `DOC_CONTACT`). S70 là tấm [FeedbackSheet], không có route. */
@Serializable
object DocsContactRoute

private const val GUIDE_CODE = "DOC_GUIDE"
private const val CONTACT_CODE = "DOC_CONTACT"

/** Route của mục drawer thuộc "Tài liệu hệ thống". */
fun docsMenuRoute(menuKey: String): Any? = when (menuKey) {
    "docs-guide" -> DocsGuideRoute
    "docs-contact" -> DocsContactRoute
    else -> null
}

/** Khoá menu đang chọn từ `NavDestination.route`. */
fun docsMenuKey(destinationRoute: String?): String? = when (destinationRoute) {
    DocsGuideRoute::class.qualifiedName -> "docs-guide"
    DocsContactRoute::class.qualifiedName -> "docs-contact"
    else -> null
}

/** S68–S69 (AC-12, AC-13) — nội dung tĩnh, chỉ cần `canView`. */
fun NavGraphBuilder.docsGraph(
    nav: NavHostController,
    permissions: PermissionSet,
    onOpenMenu: (() -> Unit)?,
    onMessage: (String) -> Unit,
) {
    composable<DocsGuideRoute> {
        val back = rootBack(nav)
        Gate(permissions, GUIDE_CODE, "Hướng dẫn sử dụng", onOpenMenu, back) {
            GuideScreen(onOpenMenu = onOpenMenu, onBack = back)
        }
    }
    composable<DocsContactRoute> {
        val back = rootBack(nav)
        Gate(permissions, CONTACT_CODE, "Thông tin liên hệ", onOpenMenu, back) {
            ContactScreen(onOpenMenu = onOpenMenu, onBack = back, onMessage = onMessage)
        }
    }
}

/** Màn gốc: không có drawer nút ☰ → "‹" khi còn màn phía sau, không thì ẩn nút. */
@Composable
private fun rootBack(nav: NavHostController): (() -> Unit)? {
    val pop = dropUnlessResumed { nav.popSafely() }
    return if (nav.previousBackStackEntry != null) pop else null
}

/** Vào thẳng màn khi thiếu `canView` → khuôn 403 tại chỗ kèm mã quyền (như `Gate` của customer). */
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

/** Không bao giờ pop màn cuối (bản riêng của `MainScaffold.popSafely`). */
private fun NavHostController.popSafely() {
    if (previousBackStackEntry != null) popBackStack()
}
