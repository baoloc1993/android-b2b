package com.example.b2b.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Vòng 13 AC-5e — chuỗi người dùng gõ trích lại trong câu "Không tìm thấy … khớp với “…”" không làm câu thành 5 dòng. */
class ShortQuoteTest {
    @Test
    fun `chuỗi ngắn giữ nguyên, chỉ cắt khoảng trắng hai đầu`() {
        assertEquals("KHFP3A", "  KHFP3A ".shortQuote())
        assertEquals("", "   ".shortQuote())
    }

    @Test
    fun `đúng 30 ký tự thì không thêm dấu ba chấm, 31 ký tự thì cắt`() {
        val exactly = "a".repeat(30)
        assertEquals(exactly, exactly.shortQuote())
        assertEquals("a".repeat(30) + "…", "a".repeat(31).shortQuote())
    }

    @Test
    fun `chuỗi dài bị cắt ở 30 ký tự, khoảng trắng cuối phần cắt bị bỏ trước dấu ba chấm`() {
        // Ký tự thứ 30 là khoảng trắng → "…" không đứng sau một dấu cách thừa.
        val s = "a".repeat(29) + " " + "b".repeat(20)
        assertEquals("a".repeat(29) + "…", s.shortQuote())
        val long = "Nguyễn Văn A đi Hà Nội rồi về Sài Gòn bằng máy bay sáng sớm"
        val q = long.shortQuote()
        assertTrue(q.endsWith("…"))
        assertTrue(q.length <= 31)
    }

    @Test
    fun `tham số max tuỳ chỉnh được tôn trọng`() {
        assertEquals("abc…", "abcdef".shortQuote(max = 3))
        assertEquals("abc", "abc".shortQuote(max = 3))
    }
}
