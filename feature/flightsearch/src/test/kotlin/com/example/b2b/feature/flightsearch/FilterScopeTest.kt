package com.example.b2b.feature.flightsearch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import com.example.b2b.feature.flightsearch.results.Leg
import com.example.b2b.feature.flightsearch.results.filterScope

/** Vòng 11 AC-3 (QC A-02) — chọn chuyến đi không làm mất bộ lọc chặng đi. */
class FilterScopeTest {
    @Test
    fun `chọn chuyến đi không đổi phạm vi chặng đi`() {
        val before = filterScope(7L, Leg.OUTBOUND, null)
        val after = filterScope(7L, Leg.OUTBOUND, "VJ1157")
        assertEquals(before, after)
    }

    @Test
    fun `chặng về phụ thuộc chuyến đi đã chọn`() {
        assertNotEquals(filterScope(7L, Leg.INBOUND, "VJ1157"), filterScope(7L, Leg.INBOUND, "VN7267"))
    }

    @Test
    fun `phiên mới hoặc chặng khác là phạm vi khác`() {
        assertNotEquals(filterScope(7L, Leg.OUTBOUND, null), filterScope(8L, Leg.OUTBOUND, null))
        assertNotEquals(filterScope(7L, Leg.OUTBOUND, "VJ1157"), filterScope(7L, Leg.INBOUND, "VJ1157"))
    }
}
