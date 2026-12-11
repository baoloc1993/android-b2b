package com.example.b2b.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Vòng 14 — 11 ô dịch vụ của slider trang chủ phải đúng web `homepageMobileServices.config.tsx` (2 trang, 6 + 5). */
class HomeServicesTest {
    @Test
    fun `đúng 11 ô chia hai trang 6 và 5`() {
        assertEquals(2, HomeServices.pages.size)
        assertEquals(6, HomeServices.page1.size)
        assertEquals(5, HomeServices.page2.size)
    }

    @Test
    fun `khoá và đường dẫn không trùng`() {
        val all = HomeServices.pages.flatten()
        assertEquals(all.size, all.map { it.key }.toSet().size)
        assertEquals(all.size, all.map { it.path }.toSet().size)
        assertTrue(all.all { it.path.startsWith("/") })
    }

    @Test
    fun `chỉ ô Vé máy bay có màn thật`() {
        val real = HomeServices.pages.flatten().filter { it.isFlight }
        assertEquals(listOf("flight"), real.map { it.key })
        assertEquals("/flights/search", real.single().path)
        assertEquals("Vé máy bay", real.single().label)
    }

    @Test
    fun `tìm theo khoá`() {
        assertEquals("/tour", HomeServices.find("tour")?.path)
        assertEquals("/about", HomeServices.find("about")?.path)
        assertNull(HomeServices.find("khong-co"))
    }
}
