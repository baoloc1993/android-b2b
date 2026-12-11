package com.example.b2b.feature.booking

import androidx.lifecycle.SavedStateHandle
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.example.b2b.core.network.ApiJson
import com.example.b2b.feature.booking.data.BookingApi
import com.example.b2b.feature.booking.data.BookingRepository
import com.example.b2b.feature.booking.data.CreateOrderApi
import com.example.b2b.feature.booking.data.MemoryDraftBackend
import com.example.b2b.feature.booking.data.PassengerDraftStore
import com.example.b2b.feature.booking.form.Load
import com.example.b2b.feature.booking.form.PassengerEvent
import com.example.b2b.feature.booking.form.PassengerUi
import com.example.b2b.feature.booking.form.PassengerViewModel

/**
 * Tạo đơn là lệnh GHI: app phải bảo đảm mỗi lần bấm chỉ gửi đúng một lần.
 * Hàng rào duy nhất nằm ở `PassengerViewModel.submit` — các test này giữ nó.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CreateOrderGuardTest {
    private lateinit var server: MockWebServer
    private val createCalls = AtomicInteger()

    /** Phản hồi của `create-order` theo thứ tự lần gọi; hết hàng đợi thì trả đơn mới. */
    private val createReplies = java.util.concurrent.ConcurrentLinkedQueue<() -> MockResponse>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    return when {
                        path.startsWith("/api/flight/passenger/session-info") -> MockResponse().setBody(SESSION_INFO)
                        path.startsWith("/api/flight/booking/create-order") -> {
                            createCalls.incrementAndGet()
                            (createReplies.poll() ?: { created(100245) })()
                        }
                        // form-config / baggages / voucher-list: lỗi → app dùng danh sách dự phòng (không chặn đặt vé).
                        else -> MockResponse().setResponseCode(404)
                    }
                }
            }
            start()
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        server.shutdown()
    }

    private fun created(id: Long) = MockResponse().setBody("""{"IsDuplicate":false,"OrderId":$id}""")

    private fun newVm(): PassengerViewModel {
        val client = OkHttpClient.Builder().readTimeout(1, TimeUnit.SECONDS).build()
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/api/"))
            .client(client)
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
            .build()
        val repo = BookingRepository(retrofit.create(BookingApi::class.java), retrofit.create(CreateOrderApi::class.java))
        val vm = PassengerViewModel(
            repo,
            PassengerDraftStore(MemoryDraftBackend()) { 0L },
            SavedStateHandle(mapOf("sessionId" to 1L, "currency" to "VND", "item" to "VN213")),
        )
        vm.ui.await { it.load == Load.Ready }
        return vm
    }

    private fun PassengerViewModel.fillValidForm() {
        setLastName(1, "Nguyen")
        setFirstName(1, "An")
        setContact("phone") { it.copy(phone = "912345678") }
        setContact("email") { it.copy(email = "an@gmail.com") }
        setAcceptTerms(true)
    }

    private fun <T> StateFlow<T>.await(cond: (T) -> Boolean): T = runBlocking { withTimeout(5_000) { first(cond) } }

    private fun PassengerViewModel.nextEvent(): PassengerEvent = runBlocking { withTimeout(5_000) { events.first() } }

    // ── Chạm đúp ────────────────────────────────────────────────────────────────

    @Test
    fun `bấm Tiếp tục hai lần liên tiếp chỉ gửi MỘT lệnh tạo đơn`() {
        createReplies += { created(100245).setBodyDelay(400, TimeUnit.MILLISECONDS) }
        val vm = newVm()
        vm.fillValidForm()

        vm.submit()
        vm.submit() // chạm thứ hai khi lệnh đầu còn đang bay
        vm.submit()

        val event = vm.nextEvent() as PassengerEvent.OrderCreated
        assertEquals(100245L, event.orderId)
        assertEquals(1, createCalls.get())
    }

    @Test
    fun `đơn đã tạo xong mà màn chưa kịp đổi - chạm thêm vẫn không tạo đơn thứ hai`() {
        val vm = newVm()
        vm.fillValidForm()
        vm.submit()
        vm.nextEvent()

        // Khe chuyển màn S15 → S16: khoá phải còn giữ (dogfood rushed vòng 3).
        vm.submit()
        vm.submit()
        assertTrue(vm.ui.value.submitting)
        Thread.sleep(300)
        assertEquals(1, createCalls.get())
    }

    @Test
    fun `form chưa hợp lệ thì không gửi lệnh nào, báo lỗi ô`() {
        val vm = newVm()
        vm.submit() // chưa gõ gì, chưa tick điều khoản
        val s: PassengerUi = vm.ui.value
        assertEquals(0, createCalls.get())
        assertFalse(s.submitting)
        assertNotNull(s.errors["terms"])
        assertNotNull(s.errors["c.phone"])
    }

    // ── Lỗi mạng giữa chừng ─────────────────────────────────────────────────────

    @Test
    fun `timeout sau khi gửi - không tự gửi lại, báo chưa rõ, bấm Thử lại gặp đơn đã có thì mở lại đơn đó chứ không tạo đơn mới`() {
        createReplies += { MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE) } // BE nhận nhưng không trả lời kịp
        createReplies += { MockResponse().setBody("""{"IsDuplicate":true,"OrderId":100245}""") }
        val vm = newVm()
        vm.fillValidForm()

        vm.submit()
        val unsure = vm.ui.await { !it.submitting }
        assertTrue("nút đáy chuyển sang Thử lại", unsure.uncertain)
        assertNotNull(unsure.submitError)
        assertEquals("không tự gửi lại", 1, createCalls.get())
        assertNull(unsure.duplicateOrderId)

        vm.submit() // người dùng bấm Thử lại
        val dup = vm.ui.await { it.duplicateOrderId != null }
        assertEquals(100245L, dup.duplicateOrderId)
        assertFalse("đơn trùng: hỏi người dùng, chưa tự chuyển màn", dup.submitting)
        assertEquals(2, createCalls.get())

        vm.openDuplicate()
        assertEquals(100245L, (vm.nextEvent() as PassengerEvent.OrderCreated).orderId)
        assertEquals("mở lại đơn cũ, không gửi lệnh thứ ba", 2, createCalls.get())
    }

    @Test
    fun `chưa có byte nào rời máy - nói không có mạng, mở khoá để bấm lại, không đánh dấu chưa rõ`() {
        val vm = newVm()
        vm.fillValidForm()
        server.shutdown() // cổng đóng → ConnectException, chắc chắn BE chưa nhận gì
        vm.submit()
        val s = vm.ui.await { !it.submitting }
        assertFalse("NotSent không phải trạng thái chưa rõ", s.uncertain)
        assertNotNull(s.submitError)
        assertEquals(0, createCalls.get())
    }

    @Test
    fun `máy chủ trả lỗi 500 thì mở khoá, hiện câu lỗi, nháp còn nguyên để bấm lại`() {
        createReplies += { MockResponse().setResponseCode(500).setBody("""{"error":"x"}""") }
        val vm = newVm()
        vm.fillValidForm()
        vm.submit()
        val s = vm.ui.await { !it.submitting }
        assertNotNull(s.submitError)
        assertEquals("NGUYEN", s.draft.passengers.single().lastName)
        assertTrue(s.draft.acceptTerms)
        assertEquals(1, createCalls.get())
    }

    private companion object {
        /** Một người lớn, hãng không phải VJ, chuyến quốc tế → chỉ cần tên + liên hệ + điều khoản. */
        const val SESSION_INFO = """{
            "Items":[{"TripIndex":1,"DepAirport":"HAN","ArrAirport":"SGN","DepDateTime":"2030-12-05T06:00:00","MarketingAirline":"VN","FlightNumber":"213"}],
            "Price":{"Currency":"VND","TotalPrice":1500000,"Items":[{"PaxType":"ADT","Number":1,"BasePrice":1000000,"TaxAndFee":500000}]},
            "Passengers":[{"Type":"ADT","Index":1}],"TimeOut":600,"IsVJ":false,"FlightType":"INT"}"""
    }
}
