package com.example.b2b.feature.accountadmin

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
import com.example.b2b.feature.accountadmin.data.AccountAdminApi
import com.example.b2b.feature.accountadmin.data.AccountAdminRepository
import com.example.b2b.feature.accountadmin.data.AccountPermissionDto
import com.example.b2b.feature.accountadmin.data.FunctionDto
import com.example.b2b.feature.accountadmin.data.MatrixFunctionDto
import com.example.b2b.feature.accountadmin.domain.AccountDraft
import com.example.b2b.feature.accountadmin.domain.AccountRules
import com.example.b2b.feature.accountadmin.domain.Cell
import com.example.b2b.feature.accountadmin.domain.GroupDraft
import com.example.b2b.feature.accountadmin.domain.GroupRules
import com.example.b2b.feature.accountadmin.domain.MatrixColumn
import com.example.b2b.feature.accountadmin.domain.MatrixRules

class AccountAdminTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: AccountAdminRepository

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/api/"))
            .client(OkHttpClient())
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
            .build()
        repo = AccountAdminRepository(retrofit.create(AccountAdminApi::class.java), retrofit, OkHttpClient())
    }

    @After
    fun tearDown() = server.shutdown()

    private fun json(body: String, code: Int = 200) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    private fun sentBody(): JsonObject = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject

    private val valid =
        AccountDraft(fullName = "Nhân viên Mới", userName = "nv.moi", roleCode = "SL", phone = "0912345678", email = "nv@moi.vn")

    // ── 9 ô ghi đè (S54) ─────────────────────────────────────────────────────────

    @Test
    fun `chuỗi đặt vé - ô sau khoá khi ô trước chưa tick, bỏ ô cha thì con tự bỏ`() {
        var o = AccountDraft().overrides
        assertFalse(AccountRules.chainEnabled(o, "FLIGHT_BOOKING"))
        assertEquals("tick ô bị khoá không đổi gì", o, AccountRules.toggle(o, "FLIGHT_TICKET"))
        o = AccountRules.toggle(o, "FLIGHT_SEARCH")
        o = AccountRules.toggle(o, "FLIGHT_BOOKING")
        o = AccountRules.toggle(o, "FLIGHT_TICKET")
        o = AccountRules.toggle(o, "FLIGHT_VOID")
        assertTrue(AccountRules.CHAIN.all { o[it] == true })
        o = AccountRules.toggle(o, "FLIGHT_BOOKING")
        assertEquals(true, o["FLIGHT_SEARCH"])
        assertEquals(listOf(false, false, false), listOf("FLIGHT_BOOKING", "FLIGHT_TICKET", "FLIGHT_VOID").map { o[it] })
        // Ô ngoài chuỗi độc lập.
        assertEquals(true, AccountRules.toggle(o, "CREDIT_LIMIT_SET")["CREDIT_LIMIT_SET"])
    }

    @Test
    fun `mặc định tạo - 9 ô chưa tick, Kích hoạt bật (DECISIONS pha I vòng 6)`() {
        val d = AccountDraft()
        assertEquals(9, d.overrides.size)
        assertTrue(d.overrides.values.none { it })
        assertTrue(d.isActive)
    }

    @Test
    fun `validate - bắt buộc, điện thoại 10–12 số cho +84, email`() {
        val e = AccountRules.validate(AccountDraft(), isEdit = false)
        assertEquals("Vui lòng nhập họ và tên", e.fullName)
        assertEquals("Vui lòng nhập tên đăng nhập", e.userName)
        assertEquals("Chọn nhóm tài khoản", e.roleCode)
        assertEquals("Vui lòng nhập điện thoại", e.phone)
        assertEquals("Vui lòng nhập email", e.email)
        assertNull("sửa không đòi tên đăng nhập", AccountRules.validate(AccountDraft(), isEdit = true).userName)
        assertTrue(AccountRules.validate(valid, false).isEmpty)
        assertTrue(AccountRules.phoneValid("+84912345678"))
        assertFalse(AccountRules.phoneValid("091234"))
        assertEquals("Email không hợp lệ", AccountRules.validate(valid.copy(email = "a@b"), false).email)
    }

    @Test
    fun `huy hiệu S52 và 9 dòng S53 theo permissions`() {
        val perms =
            listOf(
                AccountPermissionDto("FLIGHT_SEARCH", "Cho phép tìm kiếm", true),
                AccountPermissionDto("RECEIPT_APPROVE", "Duyệt", false)
            )
        assertEquals(
            listOf("Tìm kiếm" to true, "Đặt chỗ" to false, "Xuất vé" to false, "Void vé" to false, "Duyệt CT" to false),
            AccountRules.badges(perms),
        )
        val rows = AccountRules.readOnlyRows(perms)
        assertEquals(9, rows.size)
        assertEquals("Cho phép tìm kiếm" to true, rows[0])
        assertEquals("nhãn thiếu → nhãn form", "Xem số dư đại lý", rows[7].first)
    }

    @Test
    fun `mật khẩu S55 - ba điều kiện`() {
        assertFalse(AccountRules.checkPassword("abc").ok)
        assertFalse(AccountRules.checkPassword("Abcdefg1").special)
        assertTrue(AccountRules.checkPassword("Abcdef1!").ok)
        assertFalse(AccountRules.checkPassword("Abcdef1!".repeat(3)).length)
    }

    // ── Repository ──────────────────────────────────────────────────────────────

    @Test
    fun `tạo - luôn gửi IsActive, không gửi Password, đủ 9 override, nhận mật khẩu sinh`() = runTest {
        server.enqueue(json("""{"success":true,"id":101,"userName":"nv.moi","generatedPassword":"Ab1!xyzQ","overridesError":null}"""))
        val r = repo.create(valid.copy(overrides = AccountRules.toggle(valid.overrides, "FLIGHT_SEARCH")))
        val body = sentBody()
        assertTrue(body["IsActive"]!!.jsonPrimitive.boolean)
        assertFalse("Password không gửi → BE sinh", body.containsKey("Password"))
        val ov = body["PermissionOverrides"]!!.jsonArray
        assertEquals(9, ov.size)
        assertEquals("FLIGHT_SEARCH", ov[0].jsonObject["FunctionCode"]!!.jsonPrimitive.content)
        assertTrue(ov[0].jsonObject["CanView"]!!.jsonPrimitive.boolean)
        assertFalse(ov[1].jsonObject["CanView"]!!.jsonPrimitive.boolean)
        val ok = r as WriteResult.Ok
        assertEquals(101, ok.value.id)
        assertEquals("Ab1!xyzQ", ok.value.generatedPassword)
    }

    @Test
    fun `tạo - trùng tên đăng nhập 200 success false → câu tiếng Việt`() = runTest {
        server.enqueue(json("""{"success":false,"message":"Username already exists."}"""))
        val r = repo.create(valid)
        assertEquals(AccountRules.DUPLICATE_USERNAME, (r as WriteResult.Rejected).message)
    }

    @Test
    fun `tạo - timeout không phải lỗi rõ ràng (Unknown)`() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.DISCONNECT_AFTER_REQUEST))
        assertEquals(WriteResult.Unknown, repo.create(valid))
    }

    @Test
    fun `chi tiết 404 rỗng → NotFound, xoá 500 khoá ngoại → ServerError`() = runTest {
        server.enqueue(MockResponse().setResponseCode(404))
        assertEquals(Loadable.NotFound, repo.detail(9))
        server.enqueue(json("""{"Message":"The DELETE statement conflicted…"}""", 500))
        assertTrue(repo.delete(9) is WriteResult.ServerError)
    }

    @Test
    fun `khoá gửi LockNote rỗng, đổi mật khẩu 400 policy → câu BE`() = runTest {
        server.enqueue(json("""{"success":true}"""))
        repo.setLocked(5, lock = true)
        val req = server.takeRequest()
        assertEquals("/api/agent-account/5/lock", req.path)
        assertEquals("""{"LockNote":""}""", req.body.readUtf8())
        server.enqueue(json("""{"Message":"Mật khẩu phải có ít nhất 1 ký tự đặc biệt."}""", 400))
        val r = repo.changePassword(5, "Abcdefg1")
        assertEquals("Mật khẩu phải có ít nhất 1 ký tự đặc biệt.", (r as WriteResult.Rejected).message.trim())
    }

    @Test
    fun `nhóm - trùng mã 200 success false, mã tự viết hoa ≤ 6`() = runTest {
        server.enqueue(json("""{"success":false,"message":"Code already exists."}"""))
        val r = repo.saveGroup(GroupDraft("MG", "Marketing"), isEdit = false)
        assertEquals(GroupRules.DUPLICATE_CODE, AccountRules.message((r as WriteResult.Rejected).message))
        assertEquals("ABCDEF", GroupRules.codeInput("ab cdefgh"))
        assertEquals("Vui lòng nhập Tên nhóm.", GroupRules.validate(GroupDraft("MG", "")).name)
    }

    @Test
    fun `URL ảnh tương đối ghép host API`() {
        assertEquals(server.url("/Uploads/EmailLogos/a.jpg").toString(), repo.absoluteUrl("/Uploads/EmailLogos/a.jpg"))
        assertEquals("https://files.example.com/x.png", repo.absoluteUrl("https://files.example.com/x.png"))
    }

    // ── Ma trận S59 ─────────────────────────────────────────────────────────────

    private val functions = listOf(
        FunctionDto("DOC_CONTACT", "Liên hệ", "SYSTEM_DOCS", 122, true),
        FunctionDto("SYSTEM_DOCS", "Tài liệu", null, 120, false),
        FunctionDto("USER_ACCOUNT", "Tài khoản", "ACCOUNT_PERMISSIONS", 61, true, supportsChangePassword = true),
        FunctionDto("DOC_GUIDE", "Hướng dẫn", "SYSTEM_DOCS", 121, true),
        FunctionDto("ACCOUNT_PERMISSIONS", "Tài khoản & PQ", null, 60, false),
        FunctionDto("ORPHAN", "Mồ côi", "KHONG_CO", 5, true),
    )

    @Test
    fun `cây - sắp sortOrder từng cấp, node mồ côi gắn gốc, hàng cha không có ô`() {
        val rows = MatrixRules.tree(functions)
        assertEquals(
            listOf("ORPHAN", "ACCOUNT_PERMISSIONS", "USER_ACCOUNT", "SYSTEM_DOCS", "DOC_GUIDE", "DOC_CONTACT"),
            rows.map { it.code }
        )
        assertEquals(listOf(0, 0, 1, 0, 1, 1), rows.map { it.depth })
        assertEquals(listOf(true, false, true, false, true, true), rows.map { it.leaf })
        val hidden = MatrixRules.visible(rows, setOf("SYSTEM_DOCS")).map { it.code }
        assertEquals(listOf("ORPHAN", "ACCOUNT_PERMISSIONS", "USER_ACCOUNT", "SYSTEM_DOCS"), hidden)
    }

    @Test
    fun `ô - Đổi MK chỉ khi hỗ trợ, chọn tất cả đảo cả cột, body chỉ gửi lá`() {
        val rows = MatrixRules.tree(functions)
        val cells = MatrixRules.cells(
            rows,
            listOf(
                MatrixFunctionDto("DOC_GUIDE", canView = true, canChangePassword = true),
                MatrixFunctionDto("USER_ACCOUNT", canChangePassword = true)
            ),
        )
        assertEquals(setOf("ORPHAN", "USER_ACCOUNT", "DOC_GUIDE", "DOC_CONTACT"), cells.keys)
        assertFalse("DOC_GUIDE không hỗ trợ Đổi MK", cells["DOC_GUIDE"]!!.changePassword)
        assertTrue(cells["USER_ACCOUNT"]!!.changePassword)
        val docRow = rows.first { it.code == "DOC_GUIDE" }
        assertEquals(cells, MatrixRules.toggle(cells, "DOC_GUIDE", MatrixColumn.CHANGE_PASSWORD, docRow.supportsChangePassword))
        val all = MatrixRules.toggleAll(cells, MatrixColumn.VIEW)
        assertTrue(all.values.all(Cell::view))
        assertTrue(MatrixRules.toggleAll(all, MatrixColumn.VIEW).values.none(Cell::view))
        val body = MatrixRules.body(all)
        assertEquals(4, body.size)
        assertTrue(body.none { it.functionCode == "SYSTEM_DOCS" || it.functionCode == "ACCOUNT_PERMISSIONS" })
    }

    @Test
    fun `S54 - không tự khoá, không cấp SuperAdmin khi thiếu quyền nhóm, mã nhóm chỉ A–Z 0–9`() {
        val roles =
            listOf(
                com.example.b2b.feature.accountadmin.data.RoleDto("SA", "SuperAdmin"),
                com.example.b2b.feature.accountadmin.data.RoleDto("SL", "Sales")
            )
        assertEquals(listOf("SL"), AccountRules.grantableRoles(roles, canGrantSuperAdmin = false, current = "").map { it.code })
        assertEquals("nhóm đang gán giữ nguyên", 2, AccountRules.grantableRoles(roles, false, "SA").size)
        assertEquals(2, AccountRules.grantableRoles(roles, true, "").size)
        assertTrue(AccountRules.isSelfName("AN.Nguyen", "an.nguyen"))
        assertFalse(AccountRules.isSelfName("an.nguyen", ""))
        assertEquals("ký tự có dấu bị bỏ", "MG1", GroupRules.codeInput("mđ g-1ạ"))
    }
}
