package com.example.b2b.feature.customer

import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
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
import com.example.b2b.feature.customer.data.CustomerApi
import com.example.b2b.feature.customer.data.CustomerRepository
import com.example.b2b.feature.customer.data.GROUP_DELETE_FAILED
import com.example.b2b.feature.customer.domain.CustomerDraft
import com.example.b2b.feature.customer.domain.CustomerFilter
import com.example.b2b.feature.customer.domain.CustomerRules
import com.example.b2b.feature.customer.domain.CustomerType
import com.example.b2b.feature.customer.domain.GroupColors
import com.example.b2b.feature.customer.domain.GroupDraft

class CustomerTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: CustomerRepository

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        repo = CustomerRepository(
            Retrofit.Builder()
                .baseUrl(server.url("/api/"))
                .client(OkHttpClient())
                .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(CustomerApi::class.java),
        )
    }

    @After
    fun tearDown() = server.shutdown()

    private fun json(body: String, code: Int = 200) = MockResponse().setResponseCode(
        code
    ).setHeader("Content-Type", "application/json").setBody(body)

    private val today = LocalDate.of(2026, 10, 1)

    // ── Luật form S29 ───────────────────────────────────────────────────────────

    @Test
    fun `validate - bắt buộc tên theo loại, SĐT, email đúng định dạng khi có`() {
        val e = CustomerRules.validate(CustomerDraft(), today)
        assertEquals("Vui lòng nhập họ và tên", e.fullName)
        assertEquals("Vui lòng nhập số điện thoại", e.phone)
        assertNull("email rỗng không lỗi", e.email)
        assertEquals("Vui lòng nhập tên công ty", CustomerRules.validate(CustomerDraft(type = CustomerType.BUSINESS), today).fullName)
        val ok = CustomerDraft(fullName = "An", phone = "0912345678", email = "an@gmail.com")
        assertTrue(CustomerRules.validate(ok, today).isEmpty)
        assertEquals("Email không hợp lệ", CustomerRules.validate(ok.copy(email = "an@"), today).email)
    }

    @Test
    fun `validate - ngày sinh STRICT, không sau hôm nay, chỉ xét với cá nhân`() {
        val base = CustomerDraft(fullName = "An", phone = "0912345678")
        assertEquals("Ngày sinh không hợp lệ (dd/mm/yyyy)", CustomerRules.validate(base.copy(dobDigits = "31022000"), today).dob)
        assertEquals("Ngày sinh không hợp lệ (dd/mm/yyyy)", CustomerRules.validate(base.copy(dobDigits = "0102"), today).dob)
        assertEquals("Ngày sinh không được sau hôm nay", CustomerRules.validate(base.copy(dobDigits = "02102026"), today).dob)
        assertNull(CustomerRules.validate(base.copy(dobDigits = "01102026"), today).dob)
        assertNull(
            "doanh nghiệp bỏ qua ngày sinh",
            CustomerRules.validate(base.copy(type = CustomerType.BUSINESS, dobDigits = "99"), today).dob
        )
    }

    @Test
    fun `ô SĐT chỉ giữ chữ số, tối đa 15`() {
        assertEquals("0912345678", CustomerRules.phoneInput("091 234-5678"))
        assertEquals(15, CustomerRules.phoneInput("1234567890123456789").length)
    }

    // ── Body upsert ─────────────────────────────────────────────────────────────

    private val fields = setOf(
        "Id", "FullName", "Phone", "Email", "CustomerType", "TaxCode",
        "ContactPerson", "DateOfBirth", "Address", "Note", "CustomerGroupId",
    )

    @Test
    fun `body cá nhân - đúng 11 field, không F2UserId, MST và người liên hệ null, ngày sinh yyyy-MM-dd`() {
        val d = CustomerDraft(
            fullName = " Nguyễn Văn An ",
            phone = "0912345678",
            dobDigits = "05031990",
            taxCode = "0101234567",
            contactPerson = "Còn sót từ lúc chọn Doanh nghiệp",
            groupId = 3,
        )
        val b = CustomerRules.upsertBody(d)
        assertEquals(fields, b.keys)
        assertFalse(b.containsKey("F2UserId"))
        assertEquals("Nguyễn Văn An", b["FullName"]!!.jsonPrimitive.content)
        assertEquals("Cá nhân", b["CustomerType"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, b["TaxCode"])
        assertEquals(JsonNull, b["ContactPerson"])
        assertEquals("1990-03-05", b["DateOfBirth"]!!.jsonPrimitive.content)
        assertEquals("3", b["CustomerGroupId"]!!.jsonPrimitive.content)
        assertEquals("0", b["Id"]!!.jsonPrimitive.content)
    }

    @Test
    fun `body doanh nghiệp - ngày sinh null, giữ MST + người liên hệ, bỏ nhóm gửi null`() {
        val d = CustomerDraft(
            id = 1025,
            type = CustomerType.BUSINESS,
            fullName = "Công ty Ánh Dương",
            phone = "02438251000",
            dobDigits = "05031990",
            taxCode = "0101234567",
            contactPerson = "Chị Hạnh",
        )
        val b = CustomerRules.upsertBody(d)
        assertEquals(JsonNull, b["DateOfBirth"])
        assertEquals("0101234567", b["TaxCode"]!!.jsonPrimitive.content)
        assertEquals("Chị Hạnh", b["ContactPerson"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, b["CustomerGroupId"])
        assertEquals("1025", b["Id"]!!.jsonPrimitive.content)
        // Ngày sinh rỗng ở cá nhân → null.
        assertEquals(JsonNull, CustomerRules.upsertBody(d.copy(type = CustomerType.PERSONAL, dobDigits = ""))["DateOfBirth"])
    }

    @Test
    fun `sửa - nháp lấy đủ field từ detail, ngày ISO thành chữ số`() = runTest {
        server.enqueue(
            json(
                """{"Id":1001,"CustomerCode":"KH-1","FullName":"An","CustomerType":"Cá nhân","Phone":"0912","Email":"a@b.vn",
                "TaxCode":"","ContactPerson":"","DateOfBirth":"1990-03-05T00:00:00","Address":"Hà Nội","Note":"n","Status":"1",
                "CustomerGroupId":2,"CustomerGroupName":"Gold","RewardPoints":1250.0}""",
            ),
        )
        val d = (repo.detail(1001) as Loadable.Ready).value
        val draft = CustomerRules.draftOf(d)
        assertEquals(1001, draft.id)
        assertEquals("05031990", draft.dobDigits)
        assertEquals(2, draft.groupId)
        assertEquals("Gold", draft.groupName)
        assertEquals("Hà Nội", draft.address)
    }

    @Test
    fun `upsert gửi JSON có null tường minh, Success=true là Ok`() = runTest {
        server.enqueue(json("""{"Success":true}"""))
        val r = repo.upsert(CustomerDraft(fullName = "An", phone = "0912345678"))
        assertTrue(r is WriteResult.Ok)
        val req = server.takeRequest()
        assertEquals("/api/customer/upsert", req.path)
        val sent = Json.parseToJsonElement(req.body.readUtf8()).jsonObject
        assertEquals(fields, sent.keys)
        assertEquals(JsonNull, sent["TaxCode"])
        assertEquals(JsonNull, sent["DateOfBirth"])
    }

    @Test
    fun `upsert 500 là ServerError, 403 là Forbidden kèm mã`() = runTest {
        server.enqueue(json("""{"Message":"An error has occurred."}""", 500))
        assertTrue(repo.upsert(CustomerDraft(id = 9)) is WriteResult.ServerError)
        server.enqueue(json("""{"error":"Permission denied: CUSTOMER_LIST.Add"}""", 403))
        assertEquals(WriteResult.Forbidden("CUSTOMER_LIST"), repo.upsert(CustomerDraft()))
    }

    // ── Parse danh sách ─────────────────────────────────────────────────────────

    @Test
    fun `parse customer list - summary, dòng mất mã KH, query gửi đúng tên`() = runTest {
        server.enqueue(
            json(
                """{"Summary":{"TotalCustomers":35,"ActiveCustomers":31,"BusinessCustomers":8,"TotalRewardPoints":"54,500"},
                "Customers":[{"Id":1001,"CustomerCode":"KH-1","FullName":"An","CustomerType":"Cá nhân","Phone":"0912","Status":"1",
                "TotalOrders":14,"TotalRevenue":31000000.0,"CustomerGroupName":"VIP","CustomerGroupId":null,"StatusEnum":"Hoạt động"},
                {"Id":1040,"CustomerCode":null,"FullName":"Cũ","CustomerType":null,"Status":0,"TotalOrders":0,"TotalRevenue":0}],
                "TotalCount":35,"PageNumber":1,"PageSize":20}""",
            ),
        )
        val filter = CustomerFilter(keyword = " an ", type = CustomerType.BUSINESS, status = "1", groupId = 3)
        val p = (repo.list(filter, 2) as Loadable.Ready).value
        assertEquals(35, p.total)
        assertEquals("54,500", p.summary?.totalRewardPoints)
        assertEquals(2, p.rows.size)
        assertEquals("—", CustomerRules.codeLabel(p.rows[1].customerCode))
        assertFalse(CustomerRules.isActive(p.rows[1].status))
        assertEquals("14 đơn · 31.000.000 đ", CustomerRules.ordersLine(p.rows[0].totalOrders, p.rows[0].totalRevenue))
        val path = server.takeRequest().requestUrl!!
        assertEquals("an", path.queryParameter("keyword"))
        assertEquals("Doanh nghiệp", path.queryParameter("customerType"))
        assertEquals("1", path.queryParameter("status"))
        assertEquals("3", path.queryParameter("customerGroupId"))
        assertEquals("2", path.queryParameter("pageNumber"))
        assertEquals("20", path.queryParameter("pageSize"))
    }

    @Test
    fun `detail 404 rỗng là NotFound, tab đơn phân trang theo TotalOrders`() = runTest {
        server.enqueue(MockResponse().setResponseCode(404))
        assertEquals(Loadable.NotFound, repo.detail(1040))
        server.enqueue(json("""{"TotalOrders":14,"TotalRevenue":1.0,"Orders":[{"Id":1,"OrderCode":"DH1","TotalPrice":100.0}]}"""))
        val o = (repo.orders(1001, 2) as Loadable.Ready).value
        assertEquals(14, o.total)
        server.takeRequest() // detail
        assertEquals("PageNumber=2&PageSize=10", server.takeRequest().requestUrl!!.query)
    }

    @Test
    fun `nhóm - delete Success=false thành Rejected với câu cố định`() = runTest {
        server.enqueue(json("""{"Success":false}"""))
        val r = repo.deleteGroup(4)
        assertTrue(r is WriteResult.Rejected && r.message == GROUP_DELETE_FAILED)
        server.enqueue(json("""{"Success":true}"""))
        assertTrue(repo.deleteGroup(2) is WriteResult.Ok)
    }

    // ── Nhóm S32 ────────────────────────────────────────────────────────────────

    @Test
    fun `validate nhóm - tên, tiêu chí, chiết khấu 0 đến 100 (rỗng = 0)`() {
        val e = CustomerRules.validateGroup(GroupDraft(discount = "101"))
        assertEquals("Vui lòng nhập tên nhóm", e.name)
        assertEquals("Vui lòng nhập tiêu chí phân loại", e.criteria)
        assertEquals("Chiết khấu phải từ 0 đến 100", e.discount)
        val ok = GroupDraft(name = "VIP", criteria = "x")
        assertTrue(CustomerRules.validateGroup(ok.copy(discount = "")).isEmpty)
        assertTrue(CustomerRules.validateGroup(ok.copy(discount = "12,5")).isEmpty)
        assertEquals("Chiết khấu phải từ 0 đến 100", CustomerRules.validateGroup(ok.copy(discount = "1.2.3")).discount)
    }

    @Test
    fun `body nhóm - tạo không GroupCode, sửa giữ mã, màu hex, chiết khấu số`() {
        val create: JsonObject = CustomerRules.groupBody(GroupDraft(name = " Silver ", criteria = "x", discount = "7,5"))
        assertFalse(create.containsKey("GroupCode"))
        assertEquals("Silver", create["GroupName"]!!.jsonPrimitive.content)
        assertEquals("#1D4ED8", create["GroupColor"]!!.jsonPrimitive.content)
        assertEquals("7.5", create["Discount"]!!.jsonPrimitive.content)
        val edit = CustomerRules.groupDraftOf(1, "VIP", "VIP", "c", "15%", "#d97706", null)
        assertEquals("15", edit.discount)
        assertEquals("Vàng", edit.color.name)
        val b = CustomerRules.groupBody(edit)
        assertEquals("VIP", b["GroupCode"]!!.jsonPrimitive.content)
        assertEquals("15", b["Discount"]!!.jsonPrimitive.content)
        assertEquals("Xanh", GroupColors.of("#007bff").name)
        assertNull(GroupColors.argb("xyz"))
        assertEquals(0xFF1D4ED8L, GroupColors.argb("#1D4ED8"))
    }

    @Test
    fun `điểm BE trả en-US hoặc vi-VN đều về một định dạng N0`() {
        assertEquals("54.500", CustomerRules.pointsText("54,500"))
        assertEquals("20.125", CustomerRules.pointsText("20.125"))
        assertEquals("1.234.567", CustomerRules.pointsText("1,234,567"))
        assertEquals("0", CustomerRules.pointsText(null))
        assertEquals("0", CustomerRules.pointsText(" "))
        assertEquals("120", CustomerRules.pointsText("120"))
        // Không phải nhóm nghìn (thập phân) → giữ nguyên chuỗi BE.
        assertEquals("12,5", CustomerRules.pointsText("12,5"))
    }

    @Test
    fun `họ tên dài hơn 100 ký tự báo lỗi tại ô`() {
        val d = CustomerDraft(fullName = "A".repeat(101), phone = "0901234567")
        assertEquals("Tối đa 100 ký tự", CustomerRules.validate(d).fullName)
        assertNull(CustomerRules.validate(d.copy(fullName = "A".repeat(100))).fullName)
    }
}
