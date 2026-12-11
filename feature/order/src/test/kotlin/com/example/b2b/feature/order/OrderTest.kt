package com.example.b2b.feature.order

import java.time.LocalDate
import kotlinx.coroutines.test.runTest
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
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.ApiJson
import com.example.b2b.feature.order.data.BookingContentDto
import com.example.b2b.feature.order.data.BookingRowDto
import com.example.b2b.feature.order.data.IssueGuard
import com.example.b2b.feature.order.data.OrderApi
import com.example.b2b.feature.order.data.OrderRepository
import com.example.b2b.feature.order.data.ReservationDto
import com.example.b2b.feature.order.data.Section
import com.example.b2b.feature.order.domain.OrderRules
import com.example.b2b.feature.order.domain.OrderRules.IssueProgress

class OrderTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: OrderRepository

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        repo = OrderRepository(
            Retrofit.Builder()
                .baseUrl(server.url("/api/"))
                .client(OkHttpClient())
                .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(OrderApi::class.java),
        )
    }

    @After
    fun tearDown() = server.shutdown()

    private fun pnr(id: Long, status: String) = BookingContentDto(id = id, pnrNumber = "P$id", status = status)

    // ── Luật ────────────────────────────────────────────────────────────────────

    @Test
    fun `xuất vé - nút chỉ hiện khi có quyền Add, có PNR chưa xuất, đơn không huỷ, không bị guard`() {
        val pending = listOf(pnr(1, "1"), pnr(2, "0"))
        assertTrue(OrderRules.canIssue(true, "2", pending, guarded = false))
        assertFalse("thiếu FLIGHT_TICKET Add (STAFF)", OrderRules.canIssue(false, "2", pending, guarded = false))
        assertFalse("đơn huỷ", OrderRules.canIssue(true, "4", pending, guarded = false))
        assertFalse("đã gửi trong 10 phút", OrderRules.canIssue(true, "2", pending, guarded = true))
        assertFalse("mọi PNR đã xuất / huỷ", OrderRules.canIssue(true, "2", listOf(pnr(1, "1"), pnr(2, "3")), guarded = false))
        assertFalse("chưa tải PNR", OrderRules.canIssue(true, "2", null, guarded = false))
    }

    @Test
    fun `theo dõi xuất vé - chỉ xét PNR chưa xuất lúc gửi, dừng khi tất cả về trạng thái cuối`() {
        val ids = setOf(2L, 3L)
        assertEquals(IssueProgress.Running, OrderRules.issueProgress(ids, listOf(pnr(1, "1"), pnr(2, "1"), pnr(3, "0"))))
        assertEquals(IssueProgress.AllIssued, OrderRules.issueProgress(ids, listOf(pnr(1, "1"), pnr(2, "1"), pnr(3, "1"))))
        val r = OrderRules.issueProgress(ids, listOf(pnr(2, "1"), pnr(3, "3")))
        assertTrue(r is IssueProgress.SomeFailed && r.failed.single().id == 3L)
        assertEquals("PNR biến mất khỏi danh sách → vẫn chờ", IssueProgress.Running, OrderRules.issueProgress(ids, emptyList()))
    }

    @Test
    fun `nút Thanh toán - chưa có giao dịch, đơn chưa hoàn thành hay huỷ`() {
        assertTrue(OrderRules.canPay("1", paymentsLoaded = true, paymentCount = 0))
        assertFalse(OrderRules.canPay("1", paymentsLoaded = false, paymentCount = 0))
        assertFalse(OrderRules.canPay("2", paymentsLoaded = true, paymentCount = 1))
        assertFalse(OrderRules.canPay("3", paymentsLoaded = true, paymentCount = 0))
        assertFalse(OrderRules.canPay("4", paymentsLoaded = true, paymentCount = 0))
    }

    @Test
    fun `lọc đặt chỗ S26 - mã đơn, số hiệu, sân bay, hãng`() {
        val r = ReservationDto(orderId = 100231, airline = "VN", flightNumber = "213", depAirport = "HAN", arrAirport = "SGN")
        listOf(
            "100231",
            "dh100231",
            "vn213",
            "213",
            "han",
            "sgn",
            "VN",
            ""
        ).forEach { assertTrue(it, OrderRules.matchesReservation(r, it)) }
        assertFalse(OrderRules.matchesReservation(r, "VJ"))
        assertFalse(OrderRules.matchesReservation(r, "100232"))
    }

    @Test
    fun `ngày giờ - ISO của dotNET, kiểu GDS, ô dd mm yyyy chặt`() {
        assertEquals("01/10/2026", OrderRules.date("2026-10-01T10:05:00.123"))
        assertEquals("10:05 01/10/2026", OrderRules.dateTime("2026-10-01T10:05:00Z"))
        assertEquals("06:40", OrderRules.time("20261015 0640"))
        assertEquals("—", OrderRules.date(null))
        assertEquals(LocalDate.of(2026, 2, 28), OrderRules.parseDmy("28/02/2026"))
        assertNull(OrderRules.parseDmy("31/02/2026"))
        assertNull(OrderRules.parseDmy("1/2/26"))
    }

    @Test
    fun `quản lý đặt chỗ - sắp trong trang theo ngày mua mới nhất`() {
        val rows = listOf(
            BookingRowDto(bookingCode = "A", timePurchase = "2026-09-01T10:00:00"),
            BookingRowDto(bookingCode = "B", timePurchase = null),
            BookingRowDto(bookingCode = "C", timePurchase = "2026-09-20T10:00:00"),
        )
        assertEquals(listOf("C", "A", "B"), OrderRules.sortBookings(rows).map { it.bookingCode })
    }

    @Test
    fun `tìm đơn - bỏ tiền tố DH vì BE chỉ khớp mã số`() {
        assertEquals("100219", com.example.b2b.feature.order.data.normalizeKeyword(" DH100219 "))
        assertEquals("100219", com.example.b2b.feature.order.data.normalizeKeyword("dh 100219"))
        assertEquals("KHFP3A", com.example.b2b.feature.order.data.normalizeKeyword("KHFP3A"))
        assertEquals("DHAKA", com.example.b2b.feature.order.data.normalizeKeyword("DHAKA"))
    }

    @Test
    fun `IssueGuard giữ đơn 10 phút`() {
        val store = com.example.b2b.feature.order.data.MemoryGuardStore()
        val g = IssueGuard(store)
        g.mark(5, nowMs = 1_000)
        // Tiến trình mới (app bị kill) đọc lại cùng nơi cất → khoá còn nguyên.
        assertEquals(1_000L, IssueGuard(store).active(5, nowMs = 2_000))
        assertEquals(1_000L, g.active(5, nowMs = 1_000 + IssueGuard.WINDOW_MS - 1))
        assertNull(g.active(5, nowMs = 1_000 + IssueGuard.WINDOW_MS))
        assertNull(g.active(6, nowMs = 1_000))
    }

    // ── Repository ──────────────────────────────────────────────────────────────

    @Test
    fun `danh sách - gửi Status ghép dấu phẩy, ngày ISO, PageSize 20, nhớ Statuses làm catalog`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"Items":[{"Stt":1,"OrderCode":"100245","Status":"1","StatusName":"Đơn mới","TotalPrice":3250000.0,"TotalPaid":0,"Remain":3250000,"Currency":"VND","OrderDate":"2026-10-01T09:00:00"}],
                   "Total":41,"Page":1,"PageSize":20,"Statuses":[{"Code":"1","Name":"Đơn mới"},{"Code":"2","Name":"Đang thực hiện"}]}"""
            )
        )
        val p = repo.list(setOf("2", "1"), LocalDate.of(2026, 9, 1), null, 1)
        assertEquals(41, p.total)
        assertEquals(3250000.0, p.rows.single().remain, 0.0)
        val url = server.takeRequest().requestUrl!!
        assertEquals("/api/flight/order/list", url.encodedPath)
        assertEquals("1,2", url.queryParameter("Status"))
        assertEquals("2026-09-01", url.queryParameter("DateFrom"))
        assertNull(url.queryParameter("DateTo"))
        assertEquals("20", url.queryParameter("PageSize"))
        // Catalog đã nạp từ trang đầu → không gọi thêm.
        assertEquals("Đang thực hiện", repo.orderStatusNames()["2"])
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `danh sách - không chọn trạng thái thì không gửi Status (BE mặc định 1,2)`() = runTest {
        server.enqueue(MockResponse().setBody("""{"Items":[],"Total":0,"Statuses":[]}"""))
        repo.list(emptySet(), null, null, 1)
        assertNull(server.takeRequest().requestUrl!!.queryParameter("Status"))
    }

    @Test
    fun `tìm đơn - Keyword cắt khoảng trắng, TopItem 20`() = runTest {
        server.enqueue(MockResponse().setBody("""{"Items":[{"OrderCode":"100245","StatusName":"Đơn mới","TotalPrice":1}]}"""))
        assertEquals("100245", repo.search("  KHFP3A ").single().orderCode)
        val url = server.takeRequest().requestUrl!!
        assertEquals("KHFP3A", url.queryParameter("Keyword"))
        assertEquals("20", url.queryParameter("TopItem"))
    }

    @Test
    fun `chi tiết - 404 NotFound, 403 Forbidden, 500 Failed, mỗi mục tách riêng`() = runTest {
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"error":"Không tìm thấy đơn hàng"}"""))
        server.enqueue(MockResponse().setResponseCode(403).setBody("Permission denied: ORDER_MGMT.View"))
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"error":"Could not find stored procedure","type":"SqlException"}"""))
        server.enqueue(
            MockResponse().setBody("""{"Items":[{"Id":7,"PNRNumber":"KHFP3A","Status":"0","TotalPrice":3250000,"Currency":"VND"}]}""")
        )
        assertEquals(Section.NotFound, repo.general(1))
        assertEquals(Section.Forbidden("ORDER_MGMT"), repo.itinerary(1))
        assertEquals(Section.Failed, repo.contact(1))
        val p = repo.pnrs(1) as Section.Ready
        assertEquals(7L, p.value.single().id)
    }

    @Test
    fun `hành khách - bỏ dòng IsActive false`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"Items":[{"Index":1,"LastName":"NGUYEN","FirstName":"AN","IsActive":true},
                   {"Index":2,"LastName":"X","IsActive":false}]}"""
            )
        )
        assertEquals(listOf("NGUYEN"), (repo.passengers(9) as Section.Ready).value.map { it.lastName })
    }

    @Test
    fun `xuất vé - POST OrderId, 400 hiện nguyên câu BE`() = runTest {
        server.enqueue(MockResponse().setBody("""{"Status":"processing","Message":"Đang xuất vé"}"""))
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":"Không có booking nào đủ điều kiện xuất vé tự động"}"""))
        assertEquals("processing", repo.issue(100245).status)
        val req = server.takeRequest()
        assertEquals("/api/flight/ticket/issue-ticket", req.path)
        assertEquals("""{"OrderId":100245}""", req.body.readUtf8())
        try {
            repo.issue(100245)
            fail()
        } catch (e: ApiException.Business) {
            assertEquals("Không có booking nào đủ điều kiện xuất vé tự động", e.message)
        }
    }

    @Test
    fun `lấy lại PNR - body OrderContentId, 502 là lỗi máy chủ`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"PNRNumber":"KHFP3A","HasScheduleChange":true,
                   "Old":{"TimeLimit":"2026-10-15T23:59:00","Booking":"1.1NGUYEN/AN"},
                   "New":{"TimeLimit":"2026-10-16T12:00:00","Booking":"1.1NGUYEN/AN MR"}}"""
            )
        )
        server.enqueue(MockResponse().setResponseCode(502).setBody("""{"error":"Không lấy được thông tin PNR từ hãng bay"}"""))
        val r = repo.retrieve(100245, 7)
        assertTrue(r.hasScheduleChange)
        assertEquals("1.1NGUYEN/AN MR", r.new?.booking)
        assertEquals("""{"OrderId":100245,"OrderContentId":7}""", server.takeRequest().body.readUtf8())
        try {
            repo.retrieve(100245, 7)
            fail()
        } catch (e: ApiException.Server) {
            assertTrue(e.detail.orEmpty().contains("hãng bay"))
        }
    }

    @Test
    fun `đặt chỗ của tôi - camelCase, 50 mỗi trang`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"items":[{"orderId":100231,"status":"pending","seatStatus":"0","airline":"VN","flightNumber":"213",
                   "depAirport":"HAN","arrAirport":"SGN","depDateTime":"2026-10-15T06:00:00","totalPrice":18640000,"currency":"VND"}],
                   "total":1,"page":1,"pageSize":50}"""
            )
        )
        val r = repo.reservations(1)
        assertEquals(100231L, r.items.single().orderId)
        assertEquals("50", server.takeRequest().requestUrl!!.queryParameter("pageSize"))
    }

    @Test
    fun `chi tiết đặt chỗ - JSON thô của proc, StatusList cho nhãn`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"OrderId":100231,"Status":"0","System":"1A","BookingCode":"QX8D2L","BookingImage":" 1.1TRAN/BICH MS\n 1 VN 213Y","TicketTotal":null,
                   "TotalPrice":{"Amount":9320000,"Currency":"VND"},
                   "FlightFare":{"FareInfo":{"ListFarePax":[{"PaxType":"ADT","Number":1,"TotalPrice":9320000}],"ListFlight":[{"Leg":2,"Airline":"VN","FlightNumber":"VN214"},{"Leg":1,"Airline":"VN","FlightNumber":"VN213","DepDateTime":"20261015 0600"}]}},
                   "ListPassenger":[{"Index":1,"Type":"ADT","FirstName":"BICH","LastName":"TRAN","ListBaggage":[{"Type":"FreeBaggage","Value":"23K"}]}],
                   "StatusList":[{"Status":"0","StatusText":"Giữ chỗ"}],"Agency":"AG001"}"""
            )
        )
        val d = (repo.bookingDetail(100231, "QX8D2L") as Section.Ready).value
        assertEquals("/api/flight/booking-management/100231/QX8D2L", server.takeRequest().path)
        assertEquals("Giữ chỗ", d.statusList.single().statusText)
        assertEquals("23K", d.passengers.single().baggage.single().value)
        assertEquals(listOf(1, 2), d.flightFare!!.fareInfo!!.flights.sortedBy { it.leg }.map { it.leg })
    }

    @Test
    fun `catalog trạng thái PNR - lỗi thì rỗng, không ném`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        assertTrue(repo.pnrStatusNames().isEmpty())
        server.enqueue(MockResponse().setBody("""{"Items":[{"Code":"1","Name":"Đã xuất"}]}"""))
        assertEquals("Đã xuất", repo.pnrStatusNames()["1"])
    }

    @Test
    fun `SĐT liên hệ S22 liền mã vùng như web, không thêm không bớt số 0`() {
        assertEquals("+84912345000", OrderRules.contactPhone("+84", "912345000"))
        assertEquals("+840912345000", OrderRules.contactPhone("+84", "0912345000"))
        assertEquals("0912345000", OrderRules.contactPhone(null, " 0912345000 "))
        assertEquals("", OrderRules.contactPhone("", null))
    }

    @Test
    fun `màu huy hiệu PNR theo mã - đã xuất xanh lá, giữ chỗ cam, void xám, huỷ đỏ, hoàn thông tin`() {
        assertEquals(TagKind.Success, OrderRules.pnrKind("1"))
        assertEquals(TagKind.Pending, OrderRules.pnrKind("0"))
        assertEquals(TagKind.Neutral, OrderRules.pnrKind("2"))
        assertEquals(TagKind.Failed, OrderRules.pnrKind("3"))
        assertEquals(TagKind.Info, OrderRules.pnrKind("5"))
        assertEquals(TagKind.Pending, OrderRules.pnrKind("9", "Giữ chỗ"))
    }

    @Test
    fun `màu huy hiệu đơn - hoàn thành xanh lá, huỷ đỏ, còn lại theo chữ`() {
        assertEquals(TagKind.Success, OrderRules.orderKind("3", "Hoàn thành"))
        assertEquals(TagKind.Failed, OrderRules.orderKind("4", "Đã đóng"))
        assertEquals(TagKind.Info, OrderRules.orderKind("1", "Đơn mới"))
        assertEquals(TagKind.Pending, OrderRules.orderKind("2", "Đang thực hiện"))
    }

    @Test
    fun `đơn quá hạn - còn mở, chưa có giao dịch, hạn đã qua`() {
        val now = java.time.LocalDateTime.of(2026, 10, 1, 12, 0)
        assertTrue(OrderRules.overdue("1", "2026-10-01T10:00:00", 0, now))
        assertFalse(OrderRules.overdue("1", "2026-10-01T10:00:00", 1, now))
        assertFalse(OrderRules.overdue("3", "2026-10-01T10:00:00", 0, now))
        assertFalse(OrderRules.overdue("1", "2026-10-02T10:00:00", 0, now))
        assertFalse(OrderRules.overdue("1", null, 0, now))
    }

    @Test
    fun `giờ bay S26 - đọc mọi dạng DateTime ToString của BE, không rơi về 00_00`() {
        // Báo cáo test 2026-10-01 A-01: `reservations` trả `ToStr(DateTime)` không phải ISO-T → app chỉ đọc được ngày.
        assertEquals("05:00", OrderRules.time("2026-10-04 05:00:00"))
        assertEquals("07:10", OrderRules.time("2026-10-04 07:10:00.000"))
        assertEquals("05:00", OrderRules.time("10/4/2026 5:00:00 AM"))
        assertEquals("19:35", OrderRules.time("10/4/2026 7:35:00 PM"))
        assertEquals("00:55", OrderRules.time("04/10/2026 00:55:00"))
        assertEquals("05:00", OrderRules.time("2026-10-04T05:00:00"))
        assertEquals("04/10/2026", OrderRules.date("2026-10-04 05:00:00"))
        assertEquals("04/10/2026", OrderRules.date("10/4/2026 5:00:00 AM"))
        assertEquals("00:00", OrderRules.time("2026-10-04")) // chỉ có ngày → nửa đêm như cũ
        assertEquals("—", OrderRules.time("abc"))
    }

    @Test
    fun `banner lịch bay - chỉ giờ chặng số hiệu đổi mới báo, khác chữ mặt booking thì không`() {
        val old = " 1  VJ 123 Y 05OCT 1 HANSGN HK1  0600 0810\nTK OK 04OCT/HANVN123"
        val sameFlightOtherText = " 1  VJ 123 Y 05OCT 1 HANSGN HX1  0600 0810\nTK OK 03OCT/HANVN999\nRMK THEM GHI CHU"
        val timeChanged = " 1  VJ 123 Y 05OCT 1 HANSGN HK1  0700 0910"
        val numberChanged = " 1  VJ 125 Y 05OCT 1 HANSGN HK1  0600 0810"
        // BE báo true vì chữ khác, nhưng chặng y hệt → không báo.
        assertFalse(OrderRules.scheduleChanged(true, old, sameFlightOtherText))
        assertTrue(OrderRules.scheduleChanged(false, old, timeChanged))
        assertTrue(OrderRules.scheduleChanged(false, old, numberChanged))
        // Không đọc được dòng chặng nào → tin cờ BE.
        assertTrue(OrderRules.scheduleChanged(true, "1.1NGUYEN/AN", "1.1NGUYEN/AN MR"))
        assertFalse(OrderRules.scheduleChanged(false, "1.1NGUYEN/AN", "1.1NGUYEN/AN MR"))
    }

    @Test
    fun `giá S22 theo web - giá vé là tổng BasePrice, tiền tệ của booking, không lấy tổng trừ thuế`() {
        val json = """{"OrderId":102595,"Status":"3","BookingCode":"ABC123",
          "TotalPrice":{"Amount":3570000,"Currency":"VND"},
          "FlightFare":{"FareInfo":{"TotalBasePrice":3060000,"TotalTaxAndFee":510000,"TotalPrice":3570000,
            "ListFarePax":[{"PaxType":"ADT","Number":2,"TotalPrice":3570000,"BasePrice":3060000,"TaxAndFee":510000}]}},
          "Agency":"AG0001"}"""
        val b = ApiJson.decodeFromString(com.example.b2b.feature.order.data.BookingDetailDto.serializer(), json)
        val p = OrderRules.bookingPrice(b)!!
        assertEquals(3060000.0, p.ticket, 0.0)
        assertEquals(510000.0, p.taxAndFee, 0.0)
        assertEquals(3570000.0, p.total, 0.0)
        assertEquals("VND", p.currency)
        assertEquals("AG0001", b.agency)
        // Thiếu tổng ở FareInfo → cộng các nhóm khách.
        val b2 = ApiJson.decodeFromString(
            com.example.b2b.feature.order.data.BookingDetailDto.serializer(),
            """{"TotalPrice":{"Amount":300,"Currency":"VND"},"FlightFare":{"FareInfo":{"ListFarePax":[
              {"PaxType":"ADT","Number":1,"BasePrice":100,"TaxAndFee":20},{"PaxType":"CHD","Number":1,"BasePrice":150,"TaxAndFee":30}]}}}"""
        )
        assertEquals(250.0, OrderRules.bookingPrice(b2)!!.ticket, 0.0)
        assertEquals(50.0, OrderRules.bookingPrice(b2)!!.taxAndFee, 0.0)
    }
}
