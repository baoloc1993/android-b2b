package com.example.b2b.feature.finance.f2

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.designsystem.statusKind
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.finance.f2.data.F2Api
import com.example.b2b.feature.finance.f2.data.F2Repository
import com.example.b2b.feature.finance.f2.data.SupplierDto
import com.example.b2b.feature.finance.f2.data.SupplierUpsertBody
import com.example.b2b.feature.finance.f2.data.TopupCreateBody
import com.example.b2b.feature.finance.f2.domain.F2Rules

class F2Test {
    private lateinit var server: MockWebServer
    private lateinit var repo: F2Repository

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        repo = F2Repository(
            Retrofit.Builder()
                .baseUrl(server.url("/api/"))
                .client(OkHttpClient.Builder().readTimeout(1, TimeUnit.SECONDS).build())
                .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(F2Api::class.java),
        )
    }

    @After
    fun tearDown() = server.shutdown()

    private val detail = SupplierDto(
        id = 42,
        supplierCode = "F2001",
        supplierName = "Đại lý Hà Đông",
        businessName = "Công ty TNHH Hà Đông",
        supplierType = "Đại lý cấp 2",
        contactName = "Trần Văn B",
        phone = "0912000111",
        email = "hadong@example.vn",
        address = "12 Quang Trung",
        debtLimit = 50_000_000.0,
        note = "Khách quen",
        status = "Ngưng hoạt động",
        loginAccount = "hadong.f2",
        balance = 3_000_000.0,
        guaranteeAmount = 20_000_000.0,
    )

    // ── Sửa F2 gửi đủ object ───────────────────────────────────────────────────

    @Test
    fun `sửa F2 - giữ đủ field từ detail, chỉ ghi đè ô form`() {
        val form = F2Rules.formFrom(detail).copy(phone = "0988777666")
        val b = F2Rules.upsertBody(detail, form)
        assertEquals(42L, b.id)
        assertEquals("0988777666", b.phone)
        assertEquals(50_000_000.0, b.debtLimit, 0.0)
        assertEquals(20_000_000.0, b.guaranteeAmount, 0.0)
        assertEquals("Ngưng hoạt động", b.status)
        assertEquals("Khách quen", b.note)
        assertEquals("hadong.f2", b.loginAccount)
        assertEquals("Đại lý cấp 2", b.supplierType)
        assertEquals("Công ty TNHH Hà Đông", b.businessName)
        assertNull("sửa không gửi mật khẩu", b.password)
    }

    @Test
    fun `sửa F2 - JSON có đủ khoá kể cả số 0 và chuỗi rỗng (encodeDefaults=false không làm rơi field)`() {
        val bare = detail.copy(note = null, guaranteeAmount = 0.0, debtLimit = 0.0)
        val json = ApiJson.encodeToJsonElement(
            SupplierUpsertBody.serializer(),
            F2Rules.upsertBody(bare, F2Rules.formFrom(bare))
        ) as JsonObject
        listOf(
            "Id", "SupplierName", "BusinessName", "ContactName", "Phone", "Email", "SupplierType", "ChildAgencyId", "Address",
            "DebtLimit", "GuaranteeAmount", "Note", "Status", "LoginAccount",
        ).forEach { assertTrue("thiếu $it", json.containsKey(it)) }
        assertEquals("0.0", json["GuaranteeAmount"]!!.jsonPrimitive.content)
        assertFalse(json.containsKey("Password"))
    }

    @Test
    fun `tạo F2 - Id 0, trạng thái Hoạt động, mật khẩu trống thì không gửi`() {
        val f = F2Rules.SupplierForm(name = "A", business = "B", login = "a.f2", phone = "0912", email = "a@b.vn", debtLimit = 10_000_000.0)
        val b = F2Rules.upsertBody(null, f)
        assertEquals(0L, b.id)
        assertEquals("Hoạt động", b.status)
        assertEquals("a.f2", b.loginAccount)
        assertNull(b.password)
        assertEquals("Abc@1234", F2Rules.upsertBody(null, f.copy(password = "Abc@1234")).password)
    }

    @Test
    fun `validate S38 - ô bắt buộc và email`() {
        val e = F2Rules.validateSupplier(F2Rules.SupplierForm(email = "sai@"), creating = true)
        assertEquals(setOf("name", "business", "login", "phone", "email"), e.keys)
        // Vòng 10 (dogfood picky #6): câu lỗi theo từng ô, không dùng chung một câu.
        assertEquals("Vui lòng nhập tên đại lý.", e["name"])
        assertEquals("Vui lòng nhập số điện thoại.", e["phone"])
        assertEquals(F2Rules.BAD_EMAIL, e["email"])
        assertFalse(
            "sửa không bắt tài khoản",
            F2Rules.validateSupplier(F2Rules.formFrom(detail).copy(login = ""), false).containsKey("login")
        )
    }

    // ── Luật nút Duyệt / Xoá ───────────────────────────────────────────────────

    @Test
    fun `nút Duyệt và Xóa chỉ cho phiếu Chưa duyệt và đúng quyền`() {
        assertTrue(F2Rules.canApprove("Chưa duyệt", canEdit = true))
        assertFalse(F2Rules.canApprove("Đã duyệt", canEdit = true))
        assertFalse(F2Rules.canApprove("Chưa duyệt", canEdit = false))
        assertTrue(F2Rules.canDelete("Chưa duyệt", canDelete = true))
        assertFalse("phiếu đã duyệt không xoá", F2Rules.canDelete("Đã duyệt", canDelete = true))
        assertFalse(F2Rules.canDelete(null, canDelete = true))
    }

    @Test
    fun `câu hộp duyệt - Thu tiền tăng, Hoàn tiền giảm`() {
        assertEquals(
            "Số dư của đại lý Hà Đông sẽ tăng 1.000.000 đ. Thao tác này không hoàn tác được.",
            F2Rules.approveMessage("Hà Đông", 1_000_000.0, "VND", "Thu tiền"),
        )
        assertTrue(F2Rules.approveMessage("Hà Đông", 500_000.0, "VND", "Hoàn tiền").contains("sẽ giảm 500.000 đ"))
        assertEquals("−500.000 đ", F2Rules.signedAmount(500_000.0, "VND", "Hoàn tiền"))
        assertEquals("+500.000 đ", F2Rules.signedAmount(500_000.0, "VND", "Thu tiền"))
    }

    // ── Repository approve: 200 / 400 / timeout — một lần gửi ──────────────────

    @Test
    fun `duyệt 200 - Ok kèm phiếu đã duyệt`() = runTest {
        server.enqueue(MockResponse().setBody("""{"Id":7,"TopupCode":"NT007","Status":"Đã duyệt","Amount":1000000,"Approver":"An"}"""))
        val r = repo.approve(7)
        assertTrue(r is WriteResult.Ok && r.value.status == "Đã duyệt")
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/api/supplier/agency/topup/approve/7", req.path)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `duyệt 400 - nguyên câu BE trong error`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(400).setBody("""{"error":"Chỉ có thể duyệt các giao dịch ở trạng thái Chưa duyệt."}""")
        )
        val r = repo.approve(7)
        assertEquals(WriteResult.Rejected("Chỉ có thể duyệt các giao dịch ở trạng thái Chưa duyệt.", 400), r)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `duyệt timeout - Unknown (chưa rõ), không gửi lại`() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        server.enqueue(MockResponse().setBody("""{"Id":7,"Status":"Đã duyệt"}"""))
        val r = repo.approve(7)
        assertEquals(WriteResult.Unknown, r)
        assertEquals("chỉ một lệnh tới máy chủ", 1, server.requestCount)
    }

    @Test
    fun `duyệt 403 - Forbidden kèm mã quyền`() = runTest {
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"error":"Permission denied: SUPPLIER.Edit"}"""))
        assertEquals(WriteResult.Forbidden("SUPPLIER"), repo.approve(7))
    }

    // ── Upsert: dịch câu BE, 500 generic ───────────────────────────────────────

    @Test
    fun `upsert 400 tiếng Anh được dịch, 500 thành ServerError`() = runTest {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"Message":"Agency name is required"}"""))
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"error":"An error has occurred."}"""))
        val body = F2Rules.upsertBody(null, F2Rules.SupplierForm(login = "x"))
        assertEquals(WriteResult.Rejected("Vui lòng nhập tên đại lý.", 400), repo.upsert(body))
        assertTrue(repo.upsert(body) is WriteResult.ServerError)
        assertEquals("Câu lạ giữ nguyên", F2Rules.translate("Câu lạ giữ nguyên"))
    }

    // ── S42 ────────────────────────────────────────────────────────────────────

    @Test
    fun `validate S42 - đại lý, số tiền, người thực hiện, ngày`() {
        val e = F2Rules.validateTopup(F2Rules.TopupForm(dateDigits = "31022026"))
        assertEquals(F2Rules.ERR_AGENT, e["agent"])
        assertEquals(F2Rules.ERR_AMOUNT, e["amount"])
        assertEquals(F2Rules.ERR_COLLECTOR, e["collector"])
        assertEquals(F2Rules.ERR_DATE, e["date"])
        val ok = F2Rules.TopupForm(agentId = 5, amountDigits = "2000000", collector = "Lan", dateDigits = "01102026")
        assertTrue(F2Rules.validateTopup(ok).isEmpty())
        assertTrue("ngày để trống được", F2Rules.validateTopup(ok.copy(dateDigits = "")).isEmpty())
    }

    @Test
    fun `body tạo phiếu - ngày yyyy-MM-dd, tài khoản tiền là Id dạng chuỗi, AutoApprove luôn gửi`() {
        val f = F2Rules.TopupForm(
            agentId = 5,
            amountDigits = "2000000",
            collector = " Lan ",
            fundId = 3,
            dateDigits = "01102026",
            transactionType = "Hoàn tiền",
        )
        val b = F2Rules.topupBody(f)
        assertEquals("2026-10-01", b.paymentDate)
        assertEquals("3", b.bankAccount)
        assertEquals("Lan", b.collector)
        assertEquals("Chuyển khoản", b.paymentMethod)
        val json = ApiJson.encodeToJsonElement(TopupCreateBody.serializer(), b) as JsonObject
        assertEquals("false", json["AutoApprove"]!!.jsonPrimitive.content)
        assertEquals("Hoàn tiền", json["TransactionType"]!!.jsonPrimitive.content)
    }

    // ── S39 ────────────────────────────────────────────────────────────────────

    @Test
    fun `luật mật khẩu S39 - 8-20 ký tự, hoa + thường, ký tự đặc biệt, khớp`() {
        val weak = F2Rules.passwordChecks("abc")
        assertFalse(weak.length || weak.cases || weak.special)
        val c = F2Rules.passwordChecks("Abcdefg1")
        assertTrue(c.length && c.cases)
        assertFalse(c.special)
        assertTrue(F2Rules.passwordChecks("Abcdef@1").all)
        assertFalse("quá 20 ký tự", F2Rules.passwordChecks("Abcdef@1".repeat(3)).length)
        assertEquals(F2Rules.MISMATCH, F2Rules.confirmError("Abcdef@1", "Abcdef@2"))
        assertNull(F2Rules.confirmError("Abcdef@1", ""))
        assertTrue(F2Rules.canSavePassword("Abcdef@1", "Abcdef@1"))
        assertFalse(F2Rules.canSavePassword("Abcdef@1", "Abcdef@"))
    }

    @Test
    fun `ngày BE ISO hiển thị dd-MM-yyyy, chuỗi lạ giữ nguyên`() {
        assertEquals("01/10/2026 09:30", F2Rules.dateTime("2026-10-01T09:30:12.53"))
        assertEquals("01/10/2026", F2Rules.date("2026-10-01T00:00:00"))
        assertEquals("—", F2Rules.dateTime("—"))
        assertNull(F2Rules.dateTime("0001-01-01T00:00:00"))
    }

    @Test
    fun `huy hiệu F2 - Hoạt động và Đã duyệt xanh lá, Chưa duyệt cam, Từ chối và Tạm dừng đỏ (vòng 7 AC-3)`() {
        assertEquals(TagKind.Success, statusKind("Hoạt động"))
        assertEquals(TagKind.Success, statusKind(F2Rules.STATUS_APPROVED))
        assertEquals(TagKind.Pending, statusKind(F2Rules.STATUS_PENDING))
        assertEquals(TagKind.Failed, statusKind("Từ chối"))
        assertEquals(TagKind.Failed, statusKind("Tạm dừng"))
        assertEquals(TagKind.Failed, statusKind("Ngưng hoạt động"))
    }
}
