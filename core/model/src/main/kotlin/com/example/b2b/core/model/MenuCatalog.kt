package com.example.b2b.core.model

/** Đích của một mục menu ở vòng hiện tại. */
sealed interface MenuDestination {
    /** Mục thuộc vòng sau → khuôn "Có ở vòng N" (S7). */
    data class ComingSoon(val round: Int) : MenuDestination

    /** Mục đã có màn thật trên app — `app/` map `key` sang route (vòng 2: Đặt vé, lịch bay, trạng thái; vòng 4: đơn hàng, hai danh sách đặt chỗ; vòng 5: khách hàng, tài chính, thanh toán; vòng 6: tài khoản, phân quyền, e-ticket, cài đặt, tài liệu, góp ý). */
    data object Screen : MenuDestination
}

data class MenuItem(
    val key: String,
    val label: String,
    /** `functionCode` lá; null = mục công khai, luôn hiện (như web). */
    val functionCode: String?,
    val destination: MenuDestination,
)

/** Nhóm cấp 1 của sidebar. `label == null` → mục cấp 1 đứng một mình, không có tiêu đề nhóm. */
data class MenuGroup(val key: String, val label: String?, val items: List<MenuItem>)

/**
 * Cây menu = sidebar web `web/src/shared/constants/sidebarMenuConfig.tsx`
 * + `menuPermissionMap.ts`, cùng thứ tự và nhãn. Khác web (DECISIONS 2026-09-29 pha I):
 * "Dịch vụ › Quản lý đặt chỗ" gắn RESERVATION_MGMT; bỏ "Cấu hình giao diện" (PRD §5).
 */
object MenuCatalog {
    private fun soon(round: Int) = MenuDestination.ComingSoon(round)

    val groups: List<MenuGroup> = listOf(
        MenuGroup("orders", null, listOf(MenuItem("orders", "Quản lý đơn hàng", "ORDER_MGMT", MenuDestination.Screen))),
        MenuGroup(
            "flight",
            "Vé máy bay",
            listOf(
                MenuItem("flight-booking", "Đặt vé", "FLIGHT_BOOKING", MenuDestination.Screen),
                MenuItem("flight-reservations", "Danh sách đặt chỗ", "RESERVATION_MGMT", MenuDestination.Screen),
                MenuItem("flight-schedule", "Tra cứu lịch bay", "FLIGHT_SEARCH", MenuDestination.Screen),
                MenuItem("flight-status", "Trạng thái chuyến bay", "FLIGHT_STATUS", MenuDestination.Screen),
            ),
        ),
        MenuGroup(
            "service",
            "Dịch vụ",
            listOf(MenuItem("service-reservations", "Quản lý đặt chỗ", "RESERVATION_MGMT", MenuDestination.Screen)),
        ),
        MenuGroup(
            "customers",
            "Khách hàng",
            listOf(
                MenuItem("customer-list", "Danh sách khách hàng", "CUSTOMER_LIST", MenuDestination.Screen),
                MenuItem("customer-group", "Nhóm khách hàng", "CUSTOMER_GROUP", MenuDestination.Screen),
            ),
        ),
        MenuGroup(
            "payment",
            "Thanh toán",
            listOf(
                MenuItem("payment-config", "Cấu hình", "PAYMENT_GATEWAY", MenuDestination.Screen),
                MenuItem("payment-fees", "Phí thanh toán", "PAYMENT_FEE", MenuDestination.Screen),
                MenuItem("payment-transactions", "Lịch sử giao dịch", "FINANCE_PAYMENT", MenuDestination.Screen),
            ),
        ),
        MenuGroup(
            "supplier",
            "Nhà cung cấp",
            listOf(
                MenuItem("supplier-deposit", "Topup quỹ", "FINANCE_SUPPLIER_DEPOSIT", MenuDestination.Screen),
                MenuItem("supplier-deposit-history", "Lịch sử nạp tiền", "FINANCE_SUPPLIER_DEPOSIT_HIST", MenuDestination.Screen),
                MenuItem("supplier-payment-history", "Lịch sử thanh toán", "FINANCE_SUPPLIER_PAYMENT_HIST", MenuDestination.Screen),
            ),
        ),
        MenuGroup(
            "financeF2",
            "Đại lý F2",
            listOf(
                MenuItem("f2-list", "Danh mục đại lý", "SUPPLIER", MenuDestination.Screen),
                MenuItem("f2-deposit", "Topup tiền", "FINANCE_F2_DEPOSIT", MenuDestination.Screen),
                MenuItem("f2-payment-history", "Lịch sử thanh toán", "FINANCE_F2_PAYMENT_HIST", MenuDestination.Screen),
                MenuItem("f2-fund", "Quỹ tiền", "FINANCE_F2_FUND", MenuDestination.Screen),
            ),
        ),
        MenuGroup(
            "accountAndPermissions",
            "Tài khoản & Phân quyền",
            listOf(
                MenuItem("account-list", "Danh sách tài khoản", "USER_ACCOUNT", MenuDestination.Screen),
                MenuItem("account-groups", "Nhóm quyền", "ROLE_GROUP", MenuDestination.Screen),
                MenuItem("account-permissions", "Phân quyền", "PERMISSION_MATRIX", MenuDestination.Screen),
            ),
        ),
        MenuGroup(
            "eticket",
            "E-ticket",
            listOf(
                MenuItem("eticket-template", "Mặt vé", "ETICKET_CONFIG", MenuDestination.Screen),
                MenuItem("email-template", "Email mẫu", "EMAIL_CONFIG", MenuDestination.Screen),
            ),
        ),
        MenuGroup("settings", "Cài đặt", listOf(MenuItem("settings-pricing", "Chính sách giá", "PRICE_POLICY", MenuDestination.Screen))),
        MenuGroup(
            "docs",
            "Tài liệu hệ thống",
            listOf(
                MenuItem("docs-guide", "Hướng dẫn sử dụng", "DOC_GUIDE", MenuDestination.Screen),
                MenuItem("docs-contact", "Thông tin liên hệ", "DOC_CONTACT", MenuDestination.Screen),
            ),
        ),
        MenuGroup("feedback", null, listOf(MenuItem("feedback", "Góp ý & Báo lỗi", null, MenuDestination.Screen))),
        MenuGroup("about", null, listOf(MenuItem("about", "Về chúng tôi", null, soon(7)))),
    )

    private val shortcutKeys = listOf(
        "flight-booking",
        "orders",
        "flight-reservations",
        "customer-list",
        "supplier-deposit",
        "f2-deposit",
        "account-list",
        // "dashboard" bỏ ở vòng 6: CAP-SET-04 rời vòng, web ẩn "Tổng quan" (DECISIONS pha V vòng 6).
        "settings-pricing",
    )

    private val allItems: Map<String, MenuItem> =
        groups.flatMap { it.items }.associateBy { it.key }

    /** Cây menu đã lọc theo quyền; nhóm rỗng bị bỏ (như `pruneMenu` của web). */
    fun visibleGroups(permissions: PermissionSet): List<MenuGroup> = groups
        .map { g -> g.copy(items = g.items.filter { isVisible(it, permissions) }) }
        .filter { it.items.isNotEmpty() }

    /** Lối tắt trang chủ (C9) — ẩn khi không có `canView`, thứ tự như prototype S3. */
    fun shortcuts(permissions: PermissionSet): List<MenuItem> =
        shortcutKeys.mapNotNull { allItems[it] }.filter { isVisible(it, permissions) }

    fun find(key: String): MenuItem? = allItems[key]

    private fun isVisible(item: MenuItem, permissions: PermissionSet): Boolean =
        item.functionCode == null || permissions.can(item.functionCode)
}
