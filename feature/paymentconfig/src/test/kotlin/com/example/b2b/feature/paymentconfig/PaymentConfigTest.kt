package com.example.b2b.feature.paymentconfig

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.write
import com.example.b2b.feature.paymentconfig.data.FeeDto
import com.example.b2b.feature.paymentconfig.data.GatewayDto
import com.example.b2b.feature.paymentconfig.data.PaymentConfigApi
import com.example.b2b.feature.paymentconfig.data.PaymentConfigRepository
import com.example.b2b.feature.paymentconfig.domain.FeeDraft
import com.example.b2b.feature.paymentconfig.domain.FeeRules
import com.example.b2b.feature.paymentconfig.domain.FeeUnit
import com.example.b2b.feature.paymentconfig.domain.GatewayDraft
import com.example.b2b.feature.paymentconfig.domain.GatewayField
import com.example.b2b.feature.paymentconfig.domain.GatewayKind
import com.example.b2b.feature.paymentconfig.domain.GatewayRules
import com.example.b2b.feature.paymentconfig.domain.ImageRules
import com.example.b2b.feature.paymentconfig.domain.MultiLang
import com.example.b2b.feature.paymentconfig.domain.TransactionRules

class PaymentConfigTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: PaymentConfigRepository

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        repo = PaymentConfigRepository(
            Retrofit.Builder()
                .baseUrl(server.url("/api/"))
                .client(OkHttpClient())
                .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(PaymentConfigApi::class.java),
        )
    }

    @After
    fun tearDown() = server.shutdown()

    // ── Tiêu đề JSON đa ngôn ngữ ────────────────────────────────────────────────

    @Test
    fun `tiêu đề đa ngôn ngữ - phần tử đầu, chuỗi thường giữ nguyên, JSON hỏng hiện chuỗi thô`() {
        assertEquals("Văn phòng Hà Nội", MultiLang.first("""[{"Id":1,"Name":"Văn phòng Hà Nội"},{"Id":2,"Name":"Hanoi office"}]"""))
        assertEquals("Vietcombank", MultiLang.first("Vietcombank"))
        assertEquals("[{\"Id\":1,\"Name\":", MultiLang.first("[{\"Id\":1,\"Name\":"))
        assertEquals("", MultiLang.first(null))
        assertEquals(mapOf(1 to "A", 2 to "B"), MultiLang.parse("""[{"Id":1,"Name":"A"},{"id":2,"name":"B"}]"""))
    }

    @Test
    fun `sửa tiền mặt - giữ mọi ngôn ngữ, lưu gửi TitleLang theo LanguageId số`() {
        val row = GatewayDto(
            id = 7,
            paymentTypeId = 2,
            paymentTypeName = "OFFICE",
            title = """[{"Id":1,"Name":"VP Hà Nội"},{"Id":2,"Name":"Hanoi office"}]""",
            address = """[{"Id":1,"Name":"12 Láng Hạ"}]""",
            sortOrder = 3,
            isActive = true,
        )
        val d = GatewayRules.fromRow(row, null)
        assertEquals(GatewayKind.OFFICE, d.kind)
        assertEquals("VP Hà Nội", d.officeTitle)
        val edited = d.copy(lang = 2, titles = d.titles + (2 to "Hanoi HQ"))
        val body = GatewayRules.toBody(edited, 2, 9)
        assertEquals(listOf(1 to "VP Hà Nội", 2 to "Hanoi HQ"), body.titleLang!!.map { it.id to it.name })
        assertEquals(3, body.sortOrder)
        assertEquals(7L, body.id)
    }

    // ── Validate S47 ────────────────────────────────────────────────────────────

    @Test
    fun `validate S47 - kiểm đủ ô có dấu sao theo từng kiểu`() {
        val bank = GatewayDraft(kind = GatewayKind.BANK)
        assertEquals(setOf(GatewayField.BANK, GatewayField.ACCOUNT_NAME, GatewayField.ACCOUNT_NUMBER), GatewayRules.missing(bank))
        assertTrue(GatewayRules.missing(bank.copy(bank = "ACB", accountName = "CTY A", accountNumber = "123")).isEmpty())

        val office = GatewayDraft(kind = GatewayKind.OFFICE, titles = mapOf(1 to "VP"))
        assertEquals(setOf(GatewayField.ADDRESS), GatewayRules.missing(office))
        assertEquals(
            "ngôn ngữ đang chọn chưa có tiêu đề",
            setOf(GatewayField.TITLE, GatewayField.ADDRESS),
            GatewayRules.missing(office.copy(lang = 2))
        )

        assertEquals(setOf(GatewayField.TITLE), GatewayRules.missing(GatewayDraft(kind = GatewayKind.CARD)))
        val qr = GatewayDraft(kind = GatewayKind.QR, bank = "MB Bank", accountName = "A", accountNumber = "1")
        assertEquals("web bỏ sót tham số QR — app kiểm", setOf(GatewayField.QR_PARAM), GatewayRules.missing(qr))
        assertTrue(GatewayRules.missing(qr.copy(qrParameter = "x")).isEmpty())
    }

    @Test
    fun `body upsert theo kiểu - cổng ghi loại thẻ vào BankName, thứ tự trống lấy mặc định`() {
        val card = GatewayRules.toBody(
            GatewayDraft(kind = GatewayKind.CARD, gatewayTitle = "OnePay", cardType = "DOM", sortOrder = ""),
            3,
            5
        )
        assertEquals("DOM", card.bankName)
        assertEquals("VNPay", card.gatewayName)
        assertEquals(5, card.sortOrder)
        assertNull(card.accountNumber)
        val bank = GatewayRules.toBody(
            GatewayDraft(bank = "ACB", accountName = " CTY ", accountNumber = "1", qrImage = "http://x/q.png"),
            1,
            1
        )
        assertEquals("CTY", bank.title)
        assertEquals("http://x/q.png", bank.qrCodeImage)
    }

    // ── Phí S49 ─────────────────────────────────────────────────────────────────

    @Test
    fun `validate phí - thứ tự câu lỗi của AC-15`() {
        val ok = FeeDraft(paymentTypeId = 3, payCustomer = "1.5", payProvider = "0", txCustomer = "2200", txProvider = "1000")
        assertNull(FeeRules.validate(ok))
        assertEquals("Vui lòng chọn phương thức thanh toán!", FeeRules.validate(ok.copy(paymentTypeId = null)))
        assertEquals("Vui lòng nhập đủ 4 ô loại phí.", FeeRules.validate(ok.copy(txProvider = "")))
        assertEquals("Phí phần trăm không được vượt quá 100%.", FeeRules.validate(ok.copy(payProvider = "100.5")))
        assertNull("đ không bị trần 100", FeeRules.validate(ok.copy(txCustomer = "500000")))
    }

    @Test
    fun `ô phí - phần trăm 1 số thập phân, đ chỉ chữ số, đổi đơn vị xoá trắng 2 ô`() {
        assertEquals("12.5", FeeRules.sanitize("12,56", FeeUnit.PERCENT))
        assertEquals("0.5", FeeRules.sanitize(".5", FeeUnit.PERCENT))
        assertEquals("100", FeeRules.sanitize("1000", FeeUnit.PERCENT))
        assertEquals("1234000", FeeRules.sanitize("1.234.000", FeeUnit.VND))
        assertEquals("1.234.000", FeeRules.fieldText("1234000", FeeUnit.VND))
        assertEquals("1,5", FeeRules.fieldText("1.5", FeeUnit.PERCENT))
        val d = FeeDraft(payCustomer = "1", payProvider = "2", txCustomer = "3", txProvider = "4")
        val s = FeeRules.switchPayUnit(d)
        assertEquals(FeeUnit.VND, s.payUnit)
        assertEquals("" to "", s.payCustomer to s.payProvider)
        assertEquals("khối kia giữ nguyên", "3" to "4", s.txCustomer to s.txProvider)
    }

    @Test
    fun `hiển thị phí - PERCENT ra phần trăm, VND ra tiền`() {
        assertEquals("1,1%", FeeRules.display(1.1, "PERCENT"))
        assertEquals("2%", FeeRules.display(2.0, "percent"))
        assertEquals("2.200 đ", FeeRules.display(2200.0, "VND"))
        val f =
            FeeDto(
                id = 1,
                paymentTypeId = 3,
                salesChannel = "app",
                paymentFeeCollectCustomer = 1.5,
                paymentFeeUnit = "PERCENT",
                transactionFeePayProvider = 2200.0,
                transactionFeeUnit = "VND"
            )
        val d = FeeRules.fromRow(f, "Cổng thanh toán")
        assertEquals("APP", d.channel)
        assertEquals("1.5", d.payCustomer)
        assertEquals("2200", d.txProvider)
    }

    // ── Ảnh ─────────────────────────────────────────────────────────────────────

    @Test
    fun `nén ảnh - cạnh dài tối đa 1600, giữ tỉ lệ, không phóng to`() {
        assertEquals(1600 to 1200, ImageRules.targetSize(4000, 3000))
        assertEquals(900 to 1600, ImageRules.targetSize(1800, 3200))
        assertEquals(800 to 600, ImageRules.targetSize(800, 600))
        assertEquals(2, ImageRules.sampleSize(4000, 3000))
        assertEquals(1, ImageRules.sampleSize(1600, 1200))
        assertEquals("Ảnh quá lớn — tối đa 2048 KB.", ImageRules.uploadError("File too large — max 2048 KB"))
        assertEquals("Định dạng tệp .gif không được hỗ trợ.", ImageRules.uploadError("File extension .gif is not allowed"))
    }

    @Test
    fun `giao dịch - ToDate cuối ngày, mã đơn ra id`() {
        assertEquals("2026-10-01T23:59:59", TransactionRules.toDate(java.time.LocalDate.of(2026, 10, 1)))
        assertEquals(100231L, TransactionRules.orderId("100231"))
        assertNull(TransactionRules.orderId("ABC"))
    }

    // ── Repository (MockWebServer) ──────────────────────────────────────────────

    @Test
    fun `upload ảnh - multipart part file, 400 trả nguyên câu để dịch`() = runTest {
        server.enqueue(MockResponse().setBody("""{"Url":"http://h/Content/a.jpg"}"""))
        val ok = write { repo.uploadImage(byteArrayOf(1, 2, 3)) }
        assertEquals("http://h/Content/a.jpg", (ok as WriteResult.Ok).value)
        val req = server.takeRequest()
        assertEquals("/api/payment-gateway/upload-image", req.path)
        assertTrue(req.getHeader("Content-Type")!!.startsWith("multipart/form-data"))
        assertTrue(req.body.readUtf8().contains("name=\"file\"; filename=\"image.jpg\""))

        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"Message":"File too large — max 2048 KB"}"""))
        val bad = write { repo.uploadImage(byteArrayOf(1)) }
        assertEquals("Ảnh quá lớn — tối đa 2048 KB.", ImageRules.uploadError((bad as WriteResult.Rejected).message))
    }

    @Test
    fun `fee upsert gửi đủ 10 field kể cả số 0 và IsActive false`() = runTest {
        server.enqueue(MockResponse().setBody("""{"Id":12}"""))
        val d =
            FeeDraft(
                paymentTypeId = 4,
                channel = "API",
                payCustomer = "0",
                payProvider = "0",
                txCustomer = "0",
                txProvider = "0",
                active = false
            )
        assertEquals(12L, repo.saveFee(d))
        val json = ApiJson.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals(
            setOf(
                "Id", "PaymentTypeId", "SalesChannel", "PaymentFeeCollectCustomer", "PaymentFeePayProvider", "PaymentFeeUnit",
                "TransactionFeeCollectCustomer", "TransactionFeePayProvider", "TransactionFeeUnit", "IsActive",
            ),
            json.keys,
        )
        assertEquals("false", json["IsActive"]!!.jsonPrimitive.content)
        assertEquals("PERCENT", json["PaymentFeeUnit"]!!.jsonPrimitive.content)
    }

    @Test
    fun `fee upsert trùng phương thức và kênh - 400 nguyên câu BE`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(400).setBody("""{"Message":"Phương thức thanh toán và kênh bán này đã được cấu hình phí."}""")
        )
        val r =
            write { repo.saveFee(FeeDraft(paymentTypeId = 1, payCustomer = "1", payProvider = "1", txCustomer = "1", txProvider = "1")) }
        assertEquals("Phương thức thanh toán và kênh bán này đã được cấu hình phí.", (r as WriteResult.Rejected).message)
    }

    @Test
    fun `gateway upsert tiền mặt gửi TitleLang và AddressLang`() = runTest {
        server.enqueue(MockResponse().setBody("""{"Id":30}"""))
        val d =
            GatewayDraft(kind = GatewayKind.OFFICE, lang = 3, titles = mapOf(3 to "東京"), addresses = mapOf(3 to "Tokyo"), sortOrder = "2")
        repo.saveGateway(d, 2, 1)
        val json = ApiJson.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals(2, json["PaymentTypeId"]!!.jsonPrimitive.content.toInt())
        val lang = json["TitleLang"]!!.jsonArray.single().jsonObject
        assertEquals("3", lang["Id"]!!.jsonPrimitive.content)
        assertEquals("Tokyo", json["AddressLang"]!!.jsonArray.single().jsonObject["Name"]!!.jsonPrimitive.content)
        assertTrue("không gửi field null", "AccountNumber" !in json.keys)
    }

    @Test
    fun `payment-types nạp một lần, lỗi trả null rồi lần sau thử lại`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        assertNull(repo.paymentTypes())
        server.enqueue(MockResponse().setBody("""{"Items":[{"Id":2,"Name":"OFFICE","DisplayName":"Thanh toán tiền mặt","SortOrder":2}]}"""))
        val cat = repo.paymentTypes()!!
        assertEquals(2, cat.idOf(GatewayKind.OFFICE))
        assertEquals("id dự phòng khi danh mục thiếu kiểu", 1, cat.idOf(GatewayKind.BANK))
        assertEquals("Thanh toán tiền mặt", cat.label(2))
        assertEquals("Mã 9", cat.label(9))
        repo.paymentTypes()
        assertEquals("không gọi lại khi đã có", 2, server.requestCount)
    }

    @Test
    fun `huy hiệu giao dịch - đã TT xanh lá, chờ cam, lỗi đỏ, hoàn xám (vòng 7 AC-3)`() {
        assertEquals(TagKind.Success, TransactionRules.kind("Đã thanh toán"))
        assertEquals(TagKind.Pending, TransactionRules.kind("Chờ thanh toán"))
        assertEquals(TagKind.Failed, TransactionRules.kind("Lỗi kết nối"))
        assertEquals(TagKind.Failed, TransactionRules.kind("Thất bại"))
        assertEquals(TagKind.Failed, TransactionRules.kind("Đã hủy"))
        assertEquals(TagKind.Neutral, TransactionRules.kind("Đã hoàn tiền"))
        assertEquals(TagKind.Neutral, TransactionRules.kind(null))
    }
}
