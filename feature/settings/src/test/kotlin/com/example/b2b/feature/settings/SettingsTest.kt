package com.example.b2b.feature.settings

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.settings.data.SettingsApi
import com.example.b2b.feature.settings.data.SettingsRepository
import com.example.b2b.feature.settings.domain.EmailDraft
import com.example.b2b.feature.settings.domain.FeeBlock
import com.example.b2b.feature.settings.domain.MailDraft
import com.example.b2b.feature.settings.domain.PricingRules
import com.example.b2b.feature.settings.domain.RuleDraft
import com.example.b2b.feature.settings.domain.TemplateRules
import com.example.b2b.feature.settings.domain.TicketDraft

class SettingsTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: SettingsRepository

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/api/"))
            .client(OkHttpClient())
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
            .build()
        repo = SettingsRepository(retrofit.create(SettingsApi::class.java), retrofit, OkHttpClient())
    }

    @After
    fun tearDown() = server.shutdown()

    private fun json(body: String, code: Int = 200) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    private fun sentBody(): JsonObject = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject

    private val service = PricingRules.newDraft(
        PricingRules.SERVICE
    ).copy(name = "Phí Tết", systemCode = "VN", effectiveDigits = "01102026")

    // ── chính sách giá ──────────────────────────────────────────────────────────

    @Test
    fun `validate - hết hạn phải SAU hiệu lực, trùng ngày là lỗi`() {
        assertTrue(PricingRules.validate(service).isEmpty)
        assertEquals(PricingRules.EXPIRY_AFTER, PricingRules.validate(service.copy(expiryDigits = "01102026")).expiry)
        assertNull(PricingRules.validate(service.copy(expiryDigits = "02102026")).expiry)
        assertEquals(PricingRules.REQUIRED, PricingRules.validate(service.copy(name = " ")).name)
        assertEquals("Ngày không hợp lệ (dd/mm/yyyy)", PricingRules.validate(service.copy(effectiveDigits = "31022026")).effective)
    }

    @Test
    fun `NCC - bắt buộc công thức, nhóm đối tác, phí % trong 0–100, đổi công thức → phí về 0`() {
        val ncc = PricingRules.newDraft(
            PricingRules.NCC
        ).copy(name = "N", systemCode = "VJ", effectiveDigits = "01102026", partnerScope = "GROUP")
        val e = PricingRules.validate(ncc)
        assertEquals(PricingRules.REQUIRED, e.partner)
        assertEquals(PricingRules.REQUIRED, e.dom.formulaType)
        assertFalse(PricingRules.canAddRule(ncc))
        var dom = PricingRules.setFormulaType(ncc.dom, "PER_TRIP")
        assertEquals("theo chuyến chỉ có một công thức", "DIRECT_TRIP", dom.formula)
        dom = PricingRules.setFormulaType(dom, "PER_TICKET")
        assertEquals("", dom.formula)
        dom = PricingRules.setFormula(dom.copy(adt = "50000"), "FB")
        assertEquals("0", dom.adt)
        assertEquals(PricingRules.PERCENT_RANGE, PricingRules.feeError("120", percent = true))
        assertNull(PricingRules.feeError("2.5", percent = true))
        assertEquals("12.5", PricingRules.feeInput("12,55", percent = true))
        assertEquals("50000", PricingRules.feeInput("0050.000", percent = false))
    }

    @Test
    fun `rule - đổi loại hành trình về 0, ngày đến không trước ngày từ`() {
        val r = RuleDraft(adt = "70000")
        assertEquals("0", PricingRules.setTripKind(r, "INT").adt)
        val block = FeeBlock("PER_TRIP", "DIRECT_TRIP", "1", "1", "1")
        assertEquals(
            "Ngày đến phải sau hoặc bằng ngày từ",
            PricingRules.validateRule(r.copy(fromDigits = "10102026", toDigits = "09102026"), block).to
        )
        assertTrue(PricingRules.validateRule(r.copy(fromDigits = "10102026", toDigits = "10102026"), block).isEmpty)
        assertEquals("*", PricingRules.setGeoType("REGION", "HAN"))
    }

    @Test
    fun `save - SERVICE gửi công thức khoá, ngày ISO, Id 0, rules đủ danh sách`() = runTest {
        server.enqueue(json("""{"success":true,"id":5}"""))
        val d = service.copy(
            dom = FeeBlock("PER_TICKET", "FB", "9", "9", "9"),
            rules = listOf(RuleDraft(id = 201, airline = "VN"), RuleDraft())
        )
        assertTrue(repo.savePolicy(d) is WriteResult.Ok)
        val b = sentBody()
        assertEquals(0, b["Id"]!!.jsonPrimitive.content.toInt())
        assertEquals("2026-10-01T00:00:00", b["EffectiveDate"]!!.jsonPrimitive.content)
        assertFalse("không hạn → không gửi", b.containsKey("ExpiryDate"))
        assertEquals("DIRECT_TRIP", b["DomFormula"]!!.jsonPrimitive.content)
        assertEquals("PER_TRIP", b["DomFormulaType"]!!.jsonPrimitive.content)
        assertEquals(2, b["Rules"]!!.jsonArray.size)
        assertEquals("ALL", b["PartnerScope"]!!.jsonPrimitive.content)
    }

    @Test
    fun `save 400 error tiếng Việt nguyên câu, xoá chính sách đang áp dụng 400`() = runTest {
        server.enqueue(json("""{"error":"Tên chính sách đã tồn tại."}""", 400))
        assertEquals("Tên chính sách đã tồn tại.", (repo.savePolicy(service) as WriteResult.Rejected).message)
        server.enqueue(json("""{"error":"Chỉ được xóa chính sách ở trạng thái Không áp dụng."}""", 400))
        assertEquals(PricingRules.DELETE_ONLY_INACTIVE, (repo.deletePolicy(1) as WriteResult.Rejected).message)
    }

    // ── mẫu vé / email / mail server ────────────────────────────────────────────

    @Test
    fun `mẫu vé - Success viết hoa là thành công, gửi đủ 20 field`() = runTest {
        server.enqueue(json("""{"Success":true}"""))
        assertTrue(repo.saveTicket(TicketDraft()) is WriteResult.Ok)
        assertEquals(20, sentBody().size)
        assertEquals(PricingRules.REQUIRED, TemplateRules.ticketError(TicketDraft(templateType = "Custom"), isCustom = true))
    }

    @Test
    fun `màu - hex lạ đánh dấu ô đầu nhưng giữ hex gốc, tên màu`() {
        assertEquals(0, TemplateRules.selectedIndex(TemplateRules.TICKET_COLORS, "#123456"))
        assertEquals(3, TemplateRules.selectedIndex(TemplateRules.TICKET_COLORS, "#7c3aed"))
        assertEquals("#123456", TemplateRules.colorName(TemplateRules.TICKET_COLORS, "#123456"))
        assertEquals("Tím", TemplateRules.colorName(TemplateRules.TICKET_COLORS, "#7C3AED"))
    }

    @Test
    fun `email - 404 là chưa cấu hình, khối tắt gửi Custom null`() = runTest {
        server.enqueue(json("""{"error":"x"}""", 404))
        assertEquals(Loadable.Ready(null), repo.emailConfig())
        server.takeRequest()
        server.enqueue(json("""{"success":true,"message":"Đã lưu!"}"""))
        repo.saveEmail(EmailDraft(customHeader = "bỏ", footerOn = true, customFooter = "Chân"))
        val b = sentBody()
        assertFalse(b.containsKey("CustomHeader"))
        assertEquals("Chân", b["CustomFooter"]!!.jsonPrimitive.content)
        assertTrue(b["ShowHeader"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun `mail server - Không sử dụng gửi UseSsl false, mật khẩu che gửi nguyên`() = runTest {
        server.enqueue(json("""{"success":true}"""))
        repo.saveMail(MailDraft(provider = "None", host = "x"))
        val none = sentBody()
        assertEquals("None", none["Provider"]!!.jsonPrimitive.content)
        assertFalse(none["UseSsl"]!!.jsonPrimitive.boolean)
        assertFalse(none.containsKey("Host"))
        server.enqueue(json("""{"success":true}"""))
        repo.saveMail(MailDraft(password = TemplateRules.MASK, port = "465"))
        val b = sentBody()
        assertEquals(TemplateRules.MASK, b["Password"]!!.jsonPrimitive.content)
        assertEquals(465, b["Port"]!!.jsonPrimitive.content.toInt())
    }

    @Test
    fun `mail server và Template URL - validate`() {
        assertEquals("Vui lòng nhập Host và Email gửi đi.", TemplateRules.mailError(MailDraft(provider = "Other", host = "")))
        assertEquals("Email gửi đi không hợp lệ.", TemplateRules.mailError(MailDraft(provider = "Other", email = "not-an-email")))
        assertEquals("Cổng phải trong khoảng 1–65535.", TemplateRules.mailError(MailDraft(port = "99999")))
        assertNull(TemplateRules.mailError(MailDraft(provider = "None", host = "")))
        assertNull(TemplateRules.mailError(MailDraft()))
        assertEquals(
            "URL phải bắt đầu bằng http:// hoặc https://",
            TemplateRules.ticketError(TicketDraft(templateType = "Custom", customTemplateUrl = "javascript:alert(1)"), isCustom = true),
        )
        assertNull(TemplateRules.ticketError(TicketDraft(customTemplateUrl = "https://x.vn/t.html"), isCustom = true))
    }

    @Test
    fun `lịch sử mẫu vé thay mã mẫu bằng tên hiển thị`() {
        val names = mapOf("ClassicBlue" to "Classic Blue", "Custom" to "Mẫu tùy chỉnh")
        assertEquals(
            "Đổi mẫu vé sang Classic Blue",
            TemplateRules.withTemplateNames("Đổi mẫu vé sang ClassicBlue", names),
        )
        assertEquals("Cập nhật logo", TemplateRules.withTemplateNames("Cập nhật logo", names))
        assertNull(TemplateRules.withTemplateNames(null, names))
    }
}
