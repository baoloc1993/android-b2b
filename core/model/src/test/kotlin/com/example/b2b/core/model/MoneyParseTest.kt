package com.example.b2b.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Vòng 11 AC-1 — chuỗi tiền BE (`ToString("N0").Replace(",", ".")` và biến thể) đọc đúng; "33.000" không bao giờ là 33. */
class MoneyParseTest {
    private fun p(s: String?) = Money.parse(s)

    @Test
    fun `chuỗi N0 kiểu Việt - nhóm nghìn bằng dấu chấm`() {
        assertEquals(33000.0, p("33.000")!!, 0.0)
        assertEquals(1234567.0, p("1.234.567")!!, 0.0)
        assertEquals(32500000.0, p("32.500.000")!!, 0.0)
        assertEquals(999.0, p("999")!!, 0.0)
    }

    @Test
    fun `chuỗi N0 kiểu en-US - nhóm nghìn bằng dấu phẩy`() {
        assertEquals(33000.0, p("33,000")!!, 0.0)
        assertEquals(1234.0, p("1,234")!!, 0.0)
        assertEquals(54500.0, p("54,500")!!, 0.0)
        assertEquals(1234567.0, p("1,234,567")!!, 0.0)
    }

    @Test
    fun `có cả hai dấu thì dấu đứng sau là thập phân`() {
        assertEquals(33000.5, p("33.000,50")!!, 0.0)
        assertEquals(33000.5, p("33,000.50")!!, 0.0)
        assertEquals(1234567.89, p("1.234.567,89")!!, 0.0)
        assertEquals(33000.0, p("33.000,00")!!, 0.0)
    }

    @Test
    fun `thập phân - không phải nhóm nghìn`() {
        assertEquals(33000.0, p("33000.00")!!, 0.0)
        assertEquals(12.5, p("12,5")!!, 0.0)
        assertEquals(12.5, p("12.5")!!, 0.0)
        assertEquals(0.5, p("0.500")!!, 0.0)
        assertEquals(0.5, p("0,500")!!, 0.0)
        assertEquals(1.2345, p("1.2345")!!, 0.0)
    }

    @Test
    fun `số âm, đuôi đơn vị, khoảng trắng`() {
        assertEquals(-2000.0, p("-2.000")!!, 0.0)
        assertEquals(33000.0, p("33.000 đ")!!, 0.0)
        assertEquals(33000.0, p("33.000" + Money.NBSP + "đ")!!, 0.0)
        assertEquals(33000.0, p(" 33.000 VND ")!!, 0.0)
        assertEquals(33000.0, p("33000")!!, 0.0)
        assertEquals(0.0, p("0")!!, 0.0)
    }

    @Test
    fun `không phải số thì null`() {
        assertNull(p(null))
        assertNull(p(""))
        assertNull(p("  "))
        assertNull(p("abc"))
        assertNull(p("12a"))
        assertNull(p("1.2.3,4,5"))
        assertNull(p("."))
        assertNull(p("-"))
        assertNull(p("1..000"))
    }

    @Test
    fun `vndFromText - thẻ Tổng nạp hiện 33_000 đ chứ không phải 33 đ`() {
        assertEquals("33.000" + Money.NBSP + "đ", Money.vndFromText("33.000"))
        assertEquals("0" + Money.NBSP + "đ", Money.vndFromText("0"))
        assertEquals("1.619.000" + Money.NBSP + "đ", Money.vndFromText("1,619,000"))
        assertEquals("—", Money.vndFromText(null))
        assertEquals("—", Money.vndFromText(" "))
        assertEquals("không rõ", Money.vndFromText("không rõ"))
    }
}
