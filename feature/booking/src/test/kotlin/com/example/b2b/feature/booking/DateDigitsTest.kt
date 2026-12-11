package com.example.b2b.feature.booking

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import com.example.b2b.core.designsystem.DmyDate

/**
 * Ô ngày chọn bằng lịch (vòng 10, AC-1) vẫn lưu chuỗi chữ số `ddMMyyyy` như bản `0.9.0-l9`: nháp cũ phải mở lại đúng,
 * chuỗi gõ dở / không ra ngày thật coi là chưa chọn (không văng lỗi, không đoán ngày).
 */
class DateDigitsTest {
    @Test
    fun `nháp cũ đủ tám chữ số mở lại đúng ngày`() {
        assertEquals(LocalDate.of(2026, 10, 3), DmyDate.parseDigits("03102026"))
        assertEquals(LocalDate.of(1955, 1, 31), DmyDate.parseDigits("31011955"))
    }

    @Test
    fun `chuỗi gõ dở coi là chưa chọn`() {
        assertNull(DmyDate.parseDigits(""))
        assertNull(DmyDate.parseDigits("1203"))
        assertNull(DmyDate.parseDigits("0310202"))
    }

    @Test
    fun `ngày không có thật coi là chưa chọn`() {
        assertNull(DmyDate.parseDigits("31022026"))
        assertNull(DmyDate.parseDigits("00012026"))
        assertNull(DmyDate.parseDigits("32012026"))
    }

    @Test
    fun `chọn từ lịch rồi đọc lại ra đúng chữ số`() {
        val d = LocalDate.of(2026, 2, 9)
        assertEquals("09022026", DmyDate.digits(d))
        assertEquals(d, DmyDate.parseDigits(DmyDate.digits(d)))
        assertEquals("", DmyDate.digits(null))
    }
}
