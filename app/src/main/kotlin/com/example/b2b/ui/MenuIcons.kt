package com.example.b2b.ui

import androidx.compose.ui.graphics.vector.ImageVector
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.model.MenuCatalog

/**
 * Bảng khoá menu ↔ icon **Lucide** — đúng icon sidebar web (`sidebarMenuConfig.tsx`, vòng 7 theo web 2026-10-02).
 * Đặt ở `app/` vì `core/model` không được kéo Compose vào.
 */
internal object MenuIcons {
    /** Icon mục cấp 1 theo khoá nhóm của [MenuCatalog.groups]. */
    private val groupIcons: Map<String, ImageVector> = mapOf(
        "orders" to Lucide.ClipboardList,
        "flight" to Lucide.Plane,
        "service" to Lucide.Grid3x3,
        "customers" to Lucide.Users,
        "payment" to Lucide.CreditCard,
        "supplier" to Lucide.Building2,
        "financeF2" to Lucide.Wallet,
        // Web dùng chung `Users` với Khách hàng; theo web 100 % nên giữ nguyên (đổi lại DECISIONS 2026-10-02).
        "accountAndPermissions" to Lucide.Users,
        "eticket" to Lucide.Ticket,
        "settings" to Lucide.Settings,
        "docs" to Lucide.BookOpen,
        "feedback" to Lucide.MessageSquareWarning,
        "about" to Lucide.ContactRound,
    )

    /** Lối tắt trang chủ cần icon riêng hơn icon nhóm cha. */
    private val itemOverrides: Map<String, ImageVector> = mapOf(
        "flight-reservations" to Lucide.Layers,
    )

    fun forGroup(groupKey: String): ImageVector? = groupIcons[groupKey]

    /** Icon của một mục (lối tắt): riêng nếu có, không thì icon nhóm chứa nó. */
    fun forItem(itemKey: String): ImageVector? {
        itemOverrides[itemKey]?.let { return it }
        val group = MenuCatalog.groups.firstOrNull { g -> g.items.any { it.key == itemKey } } ?: return null
        return groupIcons[group.key]
    }
}
