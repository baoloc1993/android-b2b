package com.example.b2b.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import com.example.b2b.core.designsystem.AppTheme
import com.example.b2b.core.model.MenuDestination
import com.example.b2b.core.model.MenuItem
import com.example.b2b.core.model.Permission
import com.example.b2b.core.model.PermissionSet

/** Smoke S7: mục chỉ có trên web → "Mở trên web"; không quyền → khuôn 403 (ô ✗ PERSONAS §2). */
class ComingSoonScreenTest {
    @get:Rule val rule = createComposeRule()

    // Mọi mục có mã quyền đã có màn thật — mục giả giữ phép thử khuôn S7 / 403.
    private val accountList = MenuItem("later", "Mục chỉ có trên web", "USER_ACCOUNT", MenuDestination.ComingSoon(7))

    @Test
    fun itemWithPermissionShowsOpenOnWeb() {
        val perms = PermissionSet(listOf(Permission("USER_ACCOUNT", true, true, true, true, true, false)))
        rule.setContent { AppTheme { ComingSoonScreen(accountList, perms, onBack = {}, onMessage = {}) } }
        rule.onNodeWithText("Tính năng này hiện chỉ có trên web.").assertIsDisplayed()
        rule.onNodeWithText("Mở trên web").assertIsDisplayed()
    }

    @Test
    fun staffWithoutPermissionGetsForbidden() {
        rule.setContent { AppTheme { ComingSoonScreen(accountList, PermissionSet.EMPTY, onBack = {}, onMessage = {}) } }
        rule.onNodeWithText("Bạn không có quyền dùng chức năng này").assertIsDisplayed()
        rule.onNodeWithText("Quay lại").assertIsDisplayed()
    }
}
