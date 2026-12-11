package com.example.b2b.feature.booking

import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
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
import com.example.b2b.core.network.ApiJson
import com.example.b2b.feature.booking.confirm.Banner
import com.example.b2b.feature.booking.confirm.ConfirmationRules
import com.example.b2b.feature.booking.confirm.ConfirmationViewModel
import com.example.b2b.feature.booking.confirm.InvoiceForm
import com.example.b2b.feature.booking.data.BaggageItemDto
import com.example.b2b.feature.booking.data.BaggageRouteDto
import com.example.b2b.feature.booking.data.BookingApi
import com.example.b2b.feature.booking.data.BookingRepository
import com.example.b2b.feature.booking.data.CreateOrderApi
import com.example.b2b.feature.booking.data.CreateResult
import com.example.b2b.feature.booking.data.OrderInfoDto
import com.example.b2b.feature.booking.data.OrderStateDto
import com.example.b2b.feature.booking.data.PassengerSlotDto
import com.example.b2b.feature.booking.data.PaxPriceDto
import com.example.b2b.feature.booking.data.SessionInfoDto
import com.example.b2b.feature.booking.data.SessionPriceDto
import com.example.b2b.feature.booking.data.VoucherDto
import com.example.b2b.feature.booking.domain.Booking
import com.example.b2b.feature.booking.domain.NameFormat
import com.example.b2b.feature.booking.domain.PaxFields

class BookingLogicTest {
    private val info = SessionInfoDto(
        price = SessionPriceDto(
            currency = "VND",
            totalPrice = 3_300_000.0,
            items = listOf(
                PaxPriceDto("ADT", 2, basePrice = 1_000_000.0, taxAndFee = 400_000.0, serviceFee = 50_000.0),
                PaxPriceDto("CHD", 1, basePrice = 300_000.0, taxAndFee = 100_000.0, discount = 0.0),
            ),
        ),
        passengers = listOf(
            PassengerSlotDto("ADT", 1, "1926-10-03", "2014-10-03"),
            PassengerSlotDto("ADT", 2, "1926-10-03", "2014-10-03"),
            PassengerSlotDto("CHD", 1, "2014-10-04", "2024-10-03"),
        ),
        isVJ = false,
        flightType = "INT",
    )

    @Test
    fun `tên tự bỏ dấu và viết hoa`() {
        assertEquals("NGUYEN VAN AN", NameFormat.passengerName("Nguyễn  Văn An"))
        assertEquals("DO DUC", NameFormat.passengerName("Đỗ Đức"))
        assertEquals("B12345", NameFormat.document("b 12-345"))
        // Ô ngày lưu chữ số, hiện mặt nạ — gõ liền 8 số không bị đảo (dogfood vòng 3).
        assertEquals("01011990", Booking.formatDateInput("01/01/1990x"))
        assertEquals(LocalDate.of(1990, 1, 1), Booking.parseDmy("01011990"))
        assertEquals(LocalDate.of(1990, 1, 1), Booking.parseDmy("01/01/1990"))
        assertNull(Booking.parseDmy("31022026")) // STRICT: không tự lùi về 28/02
    }

    @Test
    fun `ô theo hãng chép getPassengerFieldConfig`() {
        assertTrue(PaxFields.of(true, "DOMVN", "ADT").documentType)
        assertEquals("Số hộ chiếu", PaxFields.of(true, "INT", "ADT").documentLabel)
        assertTrue(PaxFields.of(true, "INT", "INF").passportExtras)
        assertFalse(PaxFields.of(false, "DOMVN", "ADT").birthday)
        assertTrue(PaxFields.of(false, "DOMVN", "CHD").birthday)
    }

    @Test
    fun `khách đánh số chạy 1 tới N qua mọi loại - không trùng Index của BE`() {
        val d = Booking.newDraft(info, null)
        assertEquals(listOf(1, 2, 3), d.passengers.map { it.index })
        assertEquals(listOf("ADT", "ADT", "CHD"), d.passengers.map { it.type })
        assertEquals(1, d.passengers[2].typeIndex)
    }

    @Test
    fun `tìm lại cùng số khách - điền lại khách và liên hệ, bỏ hành lý`() {
        val old = Booking.newDraft(info, null).let { d ->
            d.copy(
                passengers = d.passengers.map { it.copy(lastName = "TEST", firstName = "DOGFOOD ${it.index}") },
                contact = d.contact.copy(phone = "912345678", email = "a@b.vn"),
                baggages = mapOf("1|HAN-SGN" to "X|20"),
                acceptTerms = true,
            )
        }.carry()
        val again = Booking.newDraft(info, old)
        assertEquals("DOGFOOD 3", again.passengers[2].firstName)
        assertEquals("912345678", again.contact.phone)
        assertTrue(again.baggages.isEmpty())
        assertFalse(again.acceptTerms)
        // Khác số khách → không điền lại.
        val fewer = info.copy(passengers = info.passengers.take(2))
        assertEquals("", Booking.newDraft(fewer, old).passengers[0].lastName)
    }

    @Test
    fun `validate - thiếu ô, ngày sinh ngoài khoảng, email sai, chưa tick`() {
        val d = Booking.newDraft(info, null).let { d ->
            d.copy(
                passengers = d.passengers.mapIndexed { i, p ->
                    if (i == 2) {
                        p.copy(
                            lastName = "A",
                            firstName = "B",
                            birthday = "01/01/2000"
                        )
                    } else {
                        p
                    }
                }
            )
                .copy(contact = d.contact.copy(phone = "123", email = "x@"))
        }
        val e = Booking.validate(d, false, "INT", LocalDate.of(2026, 10, 3))
        assertEquals("p1.lastName", e.keys.first())
        assertEquals("Ngày sinh không hợp với loại hành khách (từ 04/10/2014 đến 03/10/2024)", e["p3.birthday"])
        assertEquals("Số điện thoại không hợp lệ", e["c.phone"])
        assertEquals("Email không hợp lệ", e["c.email"])
        assertEquals("Bạn cần đồng ý với điều khoản trước khi đặt vé", e["terms"])
        assertNull(e["p1.birthday"]) // người lớn hãng khác: không có ô ngày sinh
    }

    @Test
    fun `giá - dòng khách nhân số khách, tổng = TotalPrice + hành lý - voucher`() {
        val v = VoucherDto(isValid = true, totalDiscount = 100_000.0, voucher = "DEMO50", promoId = 7, currency = "VND")
        val p = Booking.pricing(info, 200_000.0, v)
        assertEquals("Người lớn x2", p.lines[0].first)
        assertEquals(2_900_000.0, p.lines[0].second, 0.0)
        assertEquals(400_000.0, p.lines[1].second, 0.0)
        assertEquals("Giảm giá (DEMO50)", p.lines.last().first)
        assertEquals(3_400_000.0, p.total, 0.0)
    }

    @Test
    fun `request - voucher lấy nguyên từ check-voucher, hành lý theo index chạy, title theo giới tính khách 1`() {
        val route = BaggageRouteDto("HAN", "SGN", listOf(BaggageItemDto("CBAG", "20", "BG20", 10.0, "USD", 250_000.0, "VND")))
        val d = Booking.newDraft(info, null).let { d ->
            d.copy(
                passengers = d.passengers.map {
                    it.copy(gender = if (it.index == 1) "F" else "M", lastName = "TEST", firstName = "DOGFOOD", birthday = "01/01/2020")
                },
                contact = d.contact.copy(phone = "912345678", email = "a@b.vn"),
                baggages = mapOf("3|HAN-SGN" to "BG20|20"),
            )
        }
        val v = VoucherDto(isValid = true, totalDiscount = 50_000.0, voucher = "DEMO50", promoId = 9, currency = "VND")
        val r = Booking.request(42, "VND", "VJ-1:2", d, info, listOf(route), v)
        assertEquals("MS", r.contact.title)
        assertEquals("TEST DOGFOOD", r.contact.fullName)
        assertEquals(3, r.baggages.single().index)
        assertEquals(250_000.0, r.baggages.single().price, 0.0)
        assertEquals(10.0, r.baggages.single().priceOrigin, 0.0)
        assertEquals(9, r.voucher?.promoId)
        assertEquals("", r.passengers[0].birthday) // người lớn hãng khác không gửi ngày sinh
        assertEquals("2020-01-01", r.passengers[2].birthday)
        val json = ApiJson.parseToJsonElement(
            ApiJson.encodeToString(com.example.b2b.feature.booking.data.CreateOrderRequest.serializer(), r)
        ).jsonObject
        assertEquals("DEMO50", json["Voucher"]!!.jsonObject["Voucher"]!!.jsonPrimitive.content)
        assertEquals(3, json["Passengers"]!!.jsonArray.size)
    }

    @Test
    fun `S18 - banner và nút theo trạng thái`() {
        assertEquals(Banner.SUCCESS, ConfirmationRules.banner("Common_SeatStatus_OK"))
        assertEquals(Banner.ISSUED, ConfirmationRules.banner("Common_SeatStatus_Issue"))
        assertEquals(Banner.FAILED, ConfirmationRules.banner("Common_SeatStatus_None"))
        assertEquals(Banner.PROCESSING, ConfirmationRules.banner("Common_SeatStatus_Weird"))
        val unpaid =
            OrderInfoDto(
                order = OrderStateDto(seatStatus = "Common_SeatStatus_OK", paymentStatus = "Common_PaymentStatus_0", isShowPayment = true)
            )
        assertTrue(ConfirmationRules.canPay(unpaid))
        assertFalse(ConfirmationRules.canPay(unpaid.copy(order = unpaid.order!!.copy(paymentStatus = "Common_PaymentStatus_1"))))
        assertFalse(ConfirmationRules.canPay(unpaid.copy(order = unpaid.order!!.copy(isTimeoutTimeLimit = true))))
        assertEquals("+84 912345678", ConfirmationViewModel.cleanPhone("++84912345678"))
    }

    @Test
    fun `S19 - lỗi hoá đơn theo quốc gia và phương thức nhận`() {
        val e = ConfirmationRules.validate(InvoiceForm())
        assertEquals(listOf("taxName", "taxNumber", "email"), e.keys.toList())
        val jp = ConfirmationRules.validate(InvoiceForm(country = "JP", taxName = "ABC", receiveBy = "address"))
        assertEquals(listOf("fullName", "phone", "receiveAddress"), jp.keys.toList())
        val req = ConfirmationRules.request(5, InvoiceForm(country = "JP", taxName = "ABC", taxNumber = "123", email = "a@b.vn"))
        assertEquals("", req.taxNumber)
        assertEquals("Seikyusho", req.taxType)
        assertEquals("5", req.orderId)
    }
}

class CreateOrderRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: BookingRepository

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/api/"))
            .client(OkHttpClient.Builder().readTimeout(1, TimeUnit.SECONDS).build())
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
            .build()
        repo = BookingRepository(retrofit.create(BookingApi::class.java), retrofit.create(CreateOrderApi::class.java))
    }

    @After
    fun tearDown() = server.shutdown()

    private val body = com.example.b2b.feature.booking.data.CreateOrderRequest(
        1,
        "VND",
        "VJ-1:2",
        com.example.b2b.feature.booking.data.ContactRequest("MR", "TEST DOGFOOD", "+84", "912345678", "a@b.vn"),
        emptyList(),
        emptyList(),
    )

    @Test
    fun `HoldStatus ERROR đánh dấu holdFailed, DONE và WAITING sang thanh toán`() = runTest {
        server.enqueue(MockResponse().setBody("""{"OrderId":7,"HoldStatus":"ERROR"}"""))
        server.enqueue(MockResponse().setBody("""{"OrderId":8,"HoldStatus":"DONE","PNRNumber":"ABC123"}"""))
        server.enqueue(MockResponse().setBody("""{"OrderId":9,"HoldStatus":"WAITING"}"""))
        assertEquals(CreateResult.Created(7, holdFailed = true), repo.createOrder(body))
        assertEquals(CreateResult.Created(8), repo.createOrder(body))
        assertEquals(CreateResult.Created(9), repo.createOrder(body))
    }

    @Test
    fun `S18 tải lại chờ giữ chỗ chỉ khi None, chưa hết hạn, chưa quá 10 lần`() {
        fun order(seat: String, expired: Boolean = false) = com.example.b2b.feature.booking.data.OrderInfoDto(
            order = com.example.b2b.feature.booking.data.OrderStateDto(seatStatus = seat, isTimeoutTimeLimit = expired),
        )
        assertTrue(ConfirmationRules.shouldRefetchHold(order("Common_SeatStatus_None"), 0))
        assertTrue(ConfirmationRules.shouldRefetchHold(order("Common_SeatStatus_None"), 9))
        assertFalse(ConfirmationRules.shouldRefetchHold(order("Common_SeatStatus_None"), 10))
        assertFalse(ConfirmationRules.shouldRefetchHold(order("Common_SeatStatus_None", expired = true), 0))
        assertFalse(ConfirmationRules.shouldRefetchHold(order("Common_SeatStatus_OK"), 0))
        assertEquals(Banner.PROCESSING, ConfirmationRules.banner("Common_SeatStatus_None", holdPolling = true))
        assertEquals(Banner.FAILED, ConfirmationRules.banner("Common_SeatStatus_None"))
    }

    @Test
    fun `tạo đơn mới và trùng đơn`() = runTest {
        server.enqueue(MockResponse().setBody("""{"IsDuplicate":false,"OrderId":100245}"""))
        server.enqueue(MockResponse().setBody("""{"IsDuplicate":true,"OrderId":100245,"DupInfo":null}"""))
        assertEquals(CreateResult.Created(100245), repo.createOrder(body))
        assertEquals(CreateResult.Duplicate(100245), repo.createOrder(body))
        assertEquals("/api/flight/booking/create-order", server.takeRequest().path)
    }

    @Test
    fun `phiên không thuộc đại lý, Booking not allowed, 500`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(400).setBody("""{"error":"Phiên tìm kiếm đã hết hạn","code":"SESSION_AGENT_MISMATCH"}""")
        )
        server.enqueue(MockResponse().setResponseCode(400).setBody("\"Booking not allowed\""))
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"error":"x","type":"y"}"""))
        assertEquals(CreateResult.SessionExpired, repo.createOrder(body))
        assertTrue((repo.createOrder(body) as CreateResult.Failed).message.startsWith("Đại lý hiện không được phép"))
        assertEquals(CreateResult.Failed(BookingRepository.GENERIC_FAIL), repo.createOrder(body))
    }

    @Test
    fun `không kết nối được máy chủ - chắc chắn chưa gửi, nói không có mạng (AC-6 vòng 7)`() = runTest {
        // Cổng đóng → ConnectException: chưa có byte nào rời máy → NotSent (gửi lại được), không phải Uncertain.
        server.shutdown()
        assertEquals(CreateResult.NotSent, repo.createOrder(body))
    }

    @Test
    fun `timeout - chưa rõ đơn, không tự gửi lại`() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        assertEquals(CreateResult.Uncertain, repo.createOrder(body))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `session-info 500 là phiên hết hạn`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"error":"Session not found","type":"X"}"""))
        var expired = false
        try {
            repo.sessionInfo(1, "VND", "x")
        } catch (e: com.example.b2b.feature.booking.data.SessionExpiredException) {
            expired = true
        }
        assertTrue(expired)
    }
}
