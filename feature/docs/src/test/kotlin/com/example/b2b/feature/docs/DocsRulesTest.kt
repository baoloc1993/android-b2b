package com.example.b2b.feature.docs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocsRulesTest {
    private val guides = DocsContent.guides

    @Test
    fun `nội dung tĩnh đủ 7 hướng dẫn và 4 văn phòng`() {
        assertEquals(7, guides.size)
        assertEquals(
            listOf("Hà Nội, Việt Nam", "Hồ Chí Minh, Việt Nam", "Osaka, Nhật Bản", "Paris, Pháp"),
            DocsContent.offices.map { it.name }
        )
        assertEquals(guides.size, guides.map { it.id }.toSet().size)
    }

    @Test
    fun `từ khoá rỗng hoặc toàn khoảng trắng trả đủ 7`() {
        assertEquals(guides, DocsRules.filterGuides(guides, ""))
        assertEquals(guides, DocsRules.filterGuides(guides, "   "))
    }

    @Test
    fun `khớp tiêu đề không phân biệt hoa thường`() {
        val r = DocsRules.filterGuides(guides, "PNR")
        // 7 = "Thuật ngữ thường gặp" có thuật ngữ PNR (vòng 7 AC-6).
        assertEquals(listOf(2, 7), r.map { it.id })
        assertEquals(listOf(6), DocsRules.filterGuides(guides, "mặt vé").map { it.id })
    }

    @Test
    fun `khớp tag`() {
        // "GDS": tag của mục 3 + thuật ngữ GDS ở mục 7.
        assertEquals(listOf(3, 7), DocsRules.filterGuides(guides, "gds").map { it.id })
        assertEquals(listOf(3, 4), DocsRules.filterGuides(guides, "Tài chính").map { it.id })
    }

    @Test
    fun `bỏ dấu vẫn khớp`() {
        assertEquals(listOf(3, 4), DocsRules.filterGuides(guides, "tai chinh").map { it.id })
        assertEquals(listOf(4), DocsRules.filterGuides(guides, "dai ly f2").map { it.id })
    }

    @Test
    fun `tìm thuật ngữ chỉ giữ các thuật ngữ khớp, khớp tiêu đề mục thì hiện đủ`() {
        val glossary = guides.single { it.glossary.isNotEmpty() }
        assertEquals(glossary.glossary, DocsRules.visibleGlossary(glossary, ""))
        assertEquals(glossary.glossary, DocsRules.visibleGlossary(glossary, "thuật ngữ"))
        val pnr = DocsRules.visibleGlossary(glossary, "pnr")
        assertTrue(pnr.isNotEmpty() && pnr.size < glossary.glossary.size)
        assertTrue(pnr.any { it.term == "PNR" })
        // Bí danh: "SL" là bí danh của mục "Mã nhóm quyền".
        assertTrue(DocsRules.visibleGlossary(glossary, "sl").any { it.term.startsWith("Mã nhóm quyền") })
    }

    @Test
    fun `chỉ đường S68 theo menu của app, không còn bước ngôn ngữ hoặc in thử`() {
        val text = guides.flatMap { it.steps + it.description }.joinToString("\n")
        assertTrue(!text.contains("Dịch vụ → Vé máy bay"))
        assertTrue(!text.contains("in thử"))
        assertTrue(!text.contains("ngôn ngữ"))
    }

    @Test
    fun `không khớp trả rỗng`() {
        assertTrue(DocsRules.filterGuides(guides, "khách sạn").isEmpty())
    }

    @Test
    fun `làm sạch số cho tel giữ dấu cộng`() {
        assertEquals("+842400000002", DocsRules.dialNumber("(+84) 24 0000 0002"))
        assertEquals("tel:+84900000001", DocsRules.telUri("Tel (+84) 900 000 001"))
        assertEquals("tel:0700000004", DocsRules.telUri("Tel 0700-000-004"))
        assertEquals("tel:+33100000007", DocsRules.telUri("Tel (+33) 100 000 007"))
    }

    @Test
    fun `tiêu đề góp ý và báo lỗi`() {
        assertEquals("[Góp ý] ", DocsRules.feedbackSubject(FeedbackKind.SUGGESTION))
        assertEquals("[Báo lỗi] ", DocsRules.feedbackSubject(FeedbackKind.BUG))
    }

    @Test
    fun `thân email điền sẵn bốn dòng ngữ cảnh`() {
        val body = DocsRules.feedbackBody(FeedbackContext("ngoc.tran", "Đại lý ABC (F1)", "0.6.0", "Danh sách khách hàng"))
        val lines = body.lines()
        assertEquals("Tài khoản: ngoc.tran", lines[0])
        assertEquals("Đại lý: Đại lý ABC (F1)", lines[1])
        assertEquals("Phiên bản app: 0.6.0", lines[2])
        assertEquals("Màn hình: Danh sách khách hàng", lines[3])
        assertEquals("", lines[4])
        // Trường trống → "—" chứ không để "Tài khoản: ".
        assertTrue(DocsRules.feedbackBody(FeedbackContext("", "", "", "")).startsWith("Tài khoản: —\n"))
    }

    @Test
    fun `mailto mã hoá phần trăm tiêu đề và thân`() {
        assertEquals("mailto:airticket@example.com", DocsRules.mailtoUri("airticket@example.com"))
        val uri = DocsRules.mailtoUri("airticket@example.com", "[Góp ý] ", "A b\nc")
        assertEquals("mailto:airticket@example.com?subject=%5BG%C3%B3p%20%C3%BD%5D%20&body=A%20b%0Ac", uri)
    }
}
