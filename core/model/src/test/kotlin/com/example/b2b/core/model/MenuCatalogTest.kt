package com.example.b2b.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuCatalogTest {
    private fun leaf(code: String, view: Boolean = true) = Permission(code, true, view, false, false, false, false)

    private fun perms(vararg codes: String) = PermissionSet(codes.map { leaf(it) })

    @Test
    fun staffDefaultHidesFinanceAccountSettings() {
        val staff = perms(
            "ORDER_MGMT", "FLIGHT_BOOKING", "RESERVATION_MGMT", "FLIGHT_SEARCH", "FLIGHT_STATUS",
            "CUSTOMER_LIST", "CUSTOMER_GROUP", "DOC_GUIDE", "DOC_CONTACT",
        )
        val keys = MenuCatalog.visibleGroups(staff).map { it.key }
        assertEquals(listOf("orders", "flight", "service", "customers", "docs", "feedback", "about"), keys)
    }

    @Test
    fun noPermissionsLeavesOnlyPublicItems() {
        val keys = MenuCatalog.visibleGroups(PermissionSet.EMPTY).map { it.key }
        assertEquals(listOf("feedback", "about"), keys)
    }

    @Test
    fun groupNodeDoesNotOpenMenu() {
        val set = PermissionSet(listOf(Permission("FLIGHT_BOOKING", false, true, false, false, false, false)))
        assertFalse(set.can("FLIGHT_BOOKING"))
        assertTrue(MenuCatalog.visibleGroups(set).none { it.key == "flight" })
    }

    @Test
    fun canViewFalseHidesItem() {
        val set = PermissionSet(listOf(Permission("ORDER_MGMT", true, false, true, true, true, true)))
        assertTrue(MenuCatalog.visibleGroups(set).none { it.key == "orders" })
    }

    @Test
    fun emptyGroupIsPruned() {
        val set = perms("FLIGHT_STATUS")
        val flight = MenuCatalog.visibleGroups(set).first { it.key == "flight" }
        assertEquals(listOf("flight-status"), flight.items.map { it.key })
    }

    @Test
    fun shortcutsFollowPermissionAndOrder() {
        // Vòng 6: lối tắt "Tổng quan" bỏ (CAP-SET-04 rời vòng) — có DASHBOARD cũng không hiện.
        val set = perms("DASHBOARD", "FLIGHT_BOOKING", "USER_ACCOUNT", "PRICE_POLICY")
        assertEquals(listOf("flight-booking", "account-list", "settings-pricing"), MenuCatalog.shortcuts(set).map { it.key })
    }
}
