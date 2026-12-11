package com.example.b2b.feature.payment

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.double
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
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.ApiJson
import com.example.b2b.feature.payment.data.BalanceDto
import com.example.b2b.feature.payment.data.ExchangeItemDto
import com.example.b2b.feature.payment.data.MethodDto
import com.example.b2b.feature.payment.data.PayOrderDto
import com.example.b2b.feature.payment.data.PayStateDto
import com.example.b2b.feature.payment.data.PaymentApi
import com.example.b2b.feature.payment.data.PaymentRepository
import com.example.b2b.feature.payment.domain.Countdown
import com.example.b2b.feature.payment.domain.PaymentRules

class PaymentRulesTest {
    private val credit = MethodDto("CREDIT", totalPrice = 3_000_000.0, feePayment = 0.0, totalPayment = 3_000_000.0, currency = "VND")
    private val qr = MethodDto("QR_MB", totalPrice = 3_000_000.0, feePayment = 15_000.0, totalPayment = 3_015_000.0, currency = "VND")
    private val card =
        MethodDto(
            "CARD_VN",
            totalPrice = 3_000_000.0,
            feePayment = 66_000.0,
            totalPayment = 3_066_000.0,
            currency = "VND",
            isMultiFee = true
        )

    @Test
    fun `CREDIT chỉ bật khi đơn VND và đủ số dư`() {
        assertNull(PaymentRules.creditLock(credit, BalanceDto(5_000_000.0, "VND")))
        assertTrue(PaymentRules.creditLock(credit, BalanceDto(100.0, "VND"))!!.startsWith("Số dư không đủ"))
        assertEquals(
            "Số dư chỉ thanh toán được đơn tính bằng VND",
            PaymentRules.creditLock(credit.copy(currency = "JPY"), BalanceDto(9e9, "VND"))
        )
        assertTrue(PaymentRules.creditLock(credit, null) != null)
    }

    private val exchanges = listOf(
        ExchangeItemDto("VND", total = 3_000_000.0, isActive = true),
        ExchangeItemDto("USD", total = 120.0),
        ExchangeItemDto("JPY", total = 17_647.06),
    )

    @Test
    fun `đổi tiền tệ chỉ quy đổi để xem - tỉ lệ theo Total của price-exchange`() {
        assertEquals(120.0 / 3_000_000.0, PaymentRules.exchangeRate(exchanges, "VND", "USD")!!, 1e-12)
        // Chọn đúng tiền tệ gốc / chưa chọn / chưa có danh sách / thiếu tiền tệ gốc → không quy đổi.
        assertNull(PaymentRules.exchangeRate(exchanges, "VND", "vnd"))
        assertNull(PaymentRules.exchangeRate(exchanges, "VND", null))
        assertNull(PaymentRules.exchangeRate(null, "VND", "USD"))
        assertNull(PaymentRules.exchangeRate(exchanges.drop(1), "VND", "USD"))
        assertNull(PaymentRules.exchangeRate(exchanges, "VND", "EUR"))
    }

    @Test
    fun `quy đổi làm tròn như web - JPY 0 số lẻ, USD 2 số lẻ`() {
        val usd = PaymentRules.exchangeRate(exchanges, "VND", "USD")!!
        assertEquals(120.6, PaymentRules.convert(3_015_000.0, usd, "USD"), 1e-9)
        val jpy = PaymentRules.exchangeRate(exchanges, "VND", "JPY")!!
        assertEquals(17_735.0, PaymentRules.convert(3_015_000.0, jpy, "JPY"), 1e-9)
    }

    @Test
    fun `FeeType thẻ quốc tế theo định dạng BE - không gạch dưới`() {
        assertEquals("VCVN", PaymentRules.feeType("CARD_VN", "VC", "VN"))
        assertEquals("AENN", PaymentRules.feeType("CARD_VN", "AE", "NN"))
        assertEquals("", PaymentRules.feeType("ATM_VN", "VC", "VN"))
        val body = PaymentRules.process(100245, card, "VC", "VN")
        assertEquals(3_000_000.0, body.totalPrice, 0.0)
        assertEquals(66_000.0, body.feePayment, 0.0)
        assertEquals("https://b2b.example.com/flights/confirmation/100245", body.returnUrl)
        assertEquals(body.returnUrl, body.paymentLink)
    }

    @Test
    fun `QR - Amount chưa phí vì BE tự cộng Fee, trạng thái done`() {
        assertEquals(3_000_000.0 to 15_000.0, PaymentRules.qrAmount(qr))
        assertTrue(PaymentRules.qrPaid("done"))
        assertTrue(PaymentRules.qrPaid("PAID"))
        assertFalse(PaymentRules.qrPaid("waiting"))
        assertTrue(PaymentRules.qrExpired("expired"))
    }

    @Test
    fun `đơn đã trả hoặc bị khoá thì sang S18, chưa giữ chỗ thì poll`() {
        val o = PayOrderDto(
            order = PayStateDto(paymentStatus = "Common_PaymentStatus_0", isShowPayment = true, seatStatus = "Common_SeatStatus_None")
        )
        assertTrue(PaymentRules.needsHold(o))
        assertTrue(PaymentRules.goConfirmation(o.copy(order = o.order!!.copy(paymentStatus = "Common_PaymentStatus_1"))))
        assertTrue(PaymentRules.goConfirmation(o.copy(order = o.order!!.copy(isDisablePayment = true))))
        assertFalse(PaymentRules.needsHold(o.copy(order = o.order!!.copy(seatStatus = "Common_SeatStatus_OK"))))
        assertFalse(PaymentRules.needsHold(o.copy(order = o.order!!.copy(seatStatus = "Common_SeatStatus_Issue"))))
    }

    @Test
    fun `URL OnePay trả về`() {
        assertTrue(PaymentRules.isConfirmationUrl("https://b2b.example.com/flights/confirmation/DH100245.htm?vpc_TxnResponseCode=0"))
        assertTrue(PaymentRules.isPaymentUrl("https://example.com/flights/payment/DH100245.htm"))
        assertFalse(PaymentRules.isConfirmationUrl("https://mtf.onepay.vn/paygate/vpcpay.op"))
    }

    @Test
    fun `URL OnePay chỉ tin host đáng tin và path, không tin query`() {
        // Host lạ chứa chuỗi /flights/confirmation/ ở path hoặc query: KHÔNG phải thành công.
        assertFalse(PaymentRules.isConfirmationUrl("https://evil.attacker.test/flights/confirmation/DH1.htm"))
        assertFalse(PaymentRules.isConfirmationUrl("https://mtf.onepay.vn/paygate?next=/flights/confirmation/DH1.htm"))
        assertFalse(PaymentRules.isConfirmationUrl("https://example.com.evil.com/flights/confirmation/DH1.htm"))
        assertFalse(PaymentRules.isConfirmationUrl("http://b2b.example.com/flights/confirmation/DH1.htm")) // không phải https
        assertTrue(PaymentRules.isTrustedUrl("https://onepay.vn/paygate/vpcpay.op"))
        assertTrue(PaymentRules.isTrustedUrl("https://mtf.onepay.vn/paygate/vpcpay.op"))
        assertFalse(PaymentRules.isTrustedUrl("javascript:alert(1)"))
        assertFalse(PaymentRules.isTrustedUrl("file:///sdcard/x.html"))
        assertFalse(PaymentRules.isTrustedUrl("not a url"))
        // Server giả (debug): http://10.0.2.2 chỉ khi allowLocal.
        assertFalse(PaymentRules.isTrustedUrl("http://10.0.2.2:8765/onepay/ok"))
        assertTrue(PaymentRules.isTrustedUrl("http://10.0.2.2:8765/onepay/ok", allowLocal = true))
    }

    @Test
    fun `đếm ngược`() {
        assertEquals("01:02:03", Countdown.hms(3723))
        assertEquals("4:05", Countdown.mss(245))
        assertEquals("00:00:00", Countdown.hms(-5))
        val t = Countdown.parseDeadline("2026-10-03T08:30:00")!!
        assertEquals("08:30, 03/10/2026", Countdown.display("2026-10-03T08:30:00"))
        assertEquals(t, Countdown.parseDeadline("2026-10-03T08:30:00.457"))
        assertNull(Countdown.parseDeadline("abc"))
        assertEquals("abc", Countdown.display("abc"))
    }
}

/** Bước trả tiền kiểm bằng server giả — dogfood trên production KHÔNG bấm trả (DECISIONS 2026-09-30). */
class PaymentRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: PaymentRepository

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val client = OkHttpClient.Builder().readTimeout(1, TimeUnit.SECONDS).build()
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/api/"))
            .client(client)
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
            .build()
        repo = PaymentRepository(retrofit.create(PaymentApi::class.java), client)
    }

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun `CREDIT - body lấy nguyên số của payment-methods, trả về xác nhận trực tiếp`() = runTest {
        server.enqueue(MockResponse().setBody("""{"RedirectUrl":"/flights/confirmation/DH100245.htm","IsDirectConfirmation":true}"""))
        val m = MethodDto("CREDIT", 3_000_000.0, 0.0, 3_000_000.0, "VND")
        val r = repo.process(PaymentRules.process(100245, m, null, null))
        assertTrue(r.isDirectConfirmation)
        val sent = ApiJson.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals("CREDIT", sent["PaymentMethod"]!!.jsonPrimitive.content)
        assertEquals(3_000_000.0, sent["TotalPrice"]!!.jsonPrimitive.double, 0.0)
        assertEquals("100245", sent["OrderId"]!!.jsonPrimitive.content)
        assertEquals("", sent["FeeType"]!!.jsonPrimitive.content)
    }

    @Test
    fun `CREDIT thiếu số dư - 402, lỗi sau khi trừ - 500 kèm câu hoàn ví`() = runTest {
        server.enqueue(MockResponse().setResponseCode(402).setBody("""{"error":"Insufficient balance","currentBalance":100}"""))
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"error":"Lỗi xử lý,","detail":"đã hoàn vào ví"}"""))
        val m = MethodDto("CREDIT", 3_000_000.0, 0.0, 3_000_000.0, "VND")
        try {
            repo.process(PaymentRules.process(1, m, null, null))
            fail()
        } catch (e: ApiException.Business) {
            assertEquals(402, e.status)
        }
        try {
            repo.process(PaymentRules.process(1, m, null, null))
            fail()
        } catch (e: ApiException.Server) {
            assertTrue(e.detail!!.contains("hoàn vào ví"))
        }
    }

    @Test
    fun `OnePay - process trả RedirectUrl, không xác nhận trực tiếp`() = runTest {
        server.enqueue(MockResponse().setBody("""{"RedirectUrl":"https://onepay.vn/paygate/vpcpay.op?x=1","IsDirectConfirmation":false}"""))
        val card = MethodDto("CARD_VN", 3_000_000.0, 66_000.0, 3_066_000.0, "VND", isMultiFee = true)
        val r = repo.process(PaymentRules.process(7, card, "AE", "VN"))
        assertFalse(r.isDirectConfirmation)
        assertTrue(r.redirectUrl!!.startsWith("https://onepay.vn"))
        assertEquals("AEVN", ApiJson.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject["FeeType"]!!.jsonPrimitive.content)
    }

    @Test
    fun `QR MB - tạo rồi poll tới done`() = runTest {
        server.enqueue(MockResponse().setBody("""{"QRUrl":"https://mb.example/qr.png","OrderReference":"REF1","ExpireTime":0}"""))
        server.enqueue(MockResponse().setBody("""{"Status":"waiting","Url":""}"""))
        server.enqueue(MockResponse().setBody("""{"Status":"done","Url":"/flights/confirmation/DH7.htm"}"""))
        val q = repo.createQr(7, 3_000_000.0, 15_000.0)
        assertEquals("REF1", q.orderReference)
        val sent = ApiJson.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals(3_000_000.0, sent["Amount"]!!.jsonPrimitive.double, 0.0)
        assertEquals(15_000.0, sent["Fee"]!!.jsonPrimitive.double, 0.0)
        assertFalse(PaymentRules.qrPaid(repo.queryQr(7, "REF1")))
        assertTrue(PaymentRules.qrPaid(repo.queryQr(7, "REF1")))
    }

    @Test
    fun `credit-balance khoá chữ thường, lỗi thì null`() = runTest {
        server.enqueue(MockResponse().setBody("""{"balance":1250000.5,"currency":"VND"}"""))
        server.enqueue(MockResponse().setResponseCode(500))
        assertEquals(1_250_000.5, repo.balance()!!.balance, 0.0)
        assertNull(repo.balance())
    }

    @Test
    fun `ảnh tương đối ghép file_demotravel_vn`() {
        assertEquals("https://files.example.com/Uploads/qr.png", PaymentRepository.absolute("/Uploads/qr.png"))
        assertEquals("https://x.vn/a.png", PaymentRepository.absolute("https://x.vn/a.png"))
    }
}
