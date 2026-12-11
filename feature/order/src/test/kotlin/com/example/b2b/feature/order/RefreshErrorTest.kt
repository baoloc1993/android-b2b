package com.example.b2b.feature.order

import androidx.lifecycle.SavedStateHandle
import java.util.concurrent.TimeUnit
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.example.b2b.core.network.ApiJson
import com.example.b2b.feature.order.booking.BookingMgmtViewModel
import com.example.b2b.feature.order.data.OrderApi
import com.example.b2b.feature.order.data.OrderRepository
import com.example.b2b.feature.order.list.ListLoad
import com.example.b2b.feature.order.list.OrderListViewModel
import com.example.b2b.feature.order.reservations.ReservationsViewModel

/**
 * Vòng 13 (dogfood edge TB-2 / rushed): kéo-làm-mới thất bại khi đã có danh sách thì GIỮ dữ liệu cũ + bật dải "Chưa cập nhật được",
 * lần tải kế tiếp thành công thì dải tắt. Lỗi ở lần tải đầu (chưa có gì để giữ) vẫn là khuôn lỗi toàn màn, không bật dải.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RefreshErrorTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: OrderRepository

    /** Phản hồi hiện tại của MỌI endpoint danh sách (đơn / đặt chỗ / quản lý đặt chỗ); test đổi giữa các lần gọi. */
    @Volatile private var listReply: () -> MockResponse = { ok() }

    private fun ok() = MockResponse().setBody(OK_BODY)

    private fun serverError() = MockResponse().setResponseCode(500).setBody("""{"error":"x"}""")

    private fun networkDown() = MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    return when {
                        path.startsWith("/api/flight/booking-management/status-options") -> MockResponse().setBody("""{"Items":[]}""")
                        else -> listReply()
                    }
                }
            }
            start()
        }
        repo = OrderRepository(
            Retrofit.Builder()
                .baseUrl(server.url("/api/"))
                .client(OkHttpClient.Builder().readTimeout(2, TimeUnit.SECONDS).build())
                .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(OrderApi::class.java),
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        server.shutdown()
    }

    private fun <T> StateFlow<T>.await(cond: (T) -> Boolean): T = runBlocking { withTimeout(5_000) { first(cond) } }

    // ── Danh sách đơn (S21) ─────────────────────────────────────────────────────

    @Test
    fun `đơn hàng - kéo làm mới lỗi máy chủ thì giữ danh sách cũ và bật dải, tải lại thành công thì tắt dải`() {
        val vm = OrderListViewModel(repo, SavedStateHandle())
        vm.ui.await { it.load == ListLoad.Ready }
        assertEquals(1, vm.ui.value.rows.size)

        listReply = { serverError() }
        vm.reload(pull = true)
        val failed = vm.ui.await { !it.refreshing }
        assertTrue("phải bật dải lỗi", failed.refreshError)
        assertEquals("giữ danh sách cũ, không xoá trắng", 1, failed.rows.size)
        assertEquals(ListLoad.Ready, failed.load)

        listReply = { ok() }
        vm.reload(pull = true)
        val healed = vm.ui.await { !it.refreshing }
        assertFalse("tải thành công thì dải tự tắt", healed.refreshError)
        assertEquals(1, healed.rows.size)
    }

    @Test
    fun `đơn hàng - kéo làm mới mất mạng cũng giữ danh sách và bật dải, không đổi sang khuôn mất mạng toàn màn`() {
        val vm = OrderListViewModel(repo, SavedStateHandle())
        vm.ui.await { it.load == ListLoad.Ready }

        listReply = { networkDown() }
        vm.reload(pull = true)
        val s = vm.ui.await { !it.refreshing }
        assertTrue(s.refreshError)
        assertEquals(ListLoad.Ready, s.load)
        assertEquals(1, s.rows.size)
    }

    @Test
    fun `đơn hàng - lần tải đầu lỗi thì hiện khuôn lỗi toàn màn, không bật dải làm mới`() {
        listReply = { serverError() }
        val vm = OrderListViewModel(repo, SavedStateHandle())
        val s = vm.ui.await { it.load != ListLoad.Loading }
        assertEquals(ListLoad.Failed, s.load)
        assertFalse(s.refreshError)
        assertTrue(s.rows.isEmpty())
    }

    @Test
    fun `đơn hàng - bấm Thử lại trên dải lỗi xoá dải ngay khi bắt đầu tải`() {
        val vm = OrderListViewModel(repo, SavedStateHandle())
        vm.ui.await { it.load == ListLoad.Ready }
        listReply = { serverError() }
        vm.reload(pull = true)
        vm.ui.await { it.refreshError }

        // Lần thử lại treo (đọc quá hạn): trong lúc chờ, dải đã tắt và danh sách còn nguyên.
        listReply = { MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE) }
        vm.reload(pull = true)
        val during = vm.ui.value
        assertTrue(during.refreshing)
        assertFalse(during.refreshError)
        assertEquals(1, during.rows.size)
    }

    // ── Đặt chỗ của tôi (S26) ───────────────────────────────────────────────────

    @Test
    fun `đặt chỗ của tôi - kéo làm mới lỗi thì giữ dòng cũ + bật dải, thành công thì tắt dải`() {
        val vm = ReservationsViewModel(repo, SavedStateHandle())
        vm.ui.await { it.load == ListLoad.Ready }
        assertEquals(1, vm.ui.value.rows.size)

        listReply = { serverError() }
        vm.reload(pull = true)
        val failed = vm.ui.await { !it.refreshing }
        assertTrue(failed.refreshError)
        assertEquals(1, failed.rows.size)

        listReply = { ok() }
        vm.reload(pull = true)
        val healed = vm.ui.await { !it.refreshing }
        assertFalse(healed.refreshError)
        assertEquals(1, healed.rows.size)
    }

    @Test
    fun `đặt chỗ của tôi - lần tải đầu mất mạng thì khuôn mất mạng toàn màn, không bật dải`() {
        listReply = { networkDown() }
        val vm = ReservationsViewModel(repo, SavedStateHandle())
        val s = vm.ui.await { it.load != ListLoad.Loading }
        assertEquals(ListLoad.NetworkFailed, s.load)
        assertFalse(s.refreshError)
    }

    // ── Quản lý đặt chỗ (S24) ───────────────────────────────────────────────────

    @Test
    fun `quản lý đặt chỗ - kéo làm mới lỗi thì giữ dòng cũ + bật dải, thành công thì tắt dải`() {
        val vm = BookingMgmtViewModel(repo, SavedStateHandle())
        vm.ui.await { it.load == ListLoad.Ready }
        assertEquals(1, vm.ui.value.rows.size)

        listReply = { serverError() }
        vm.reload(pull = true)
        val failed = vm.ui.await { !it.refreshing }
        assertTrue(failed.refreshError)
        assertEquals(1, failed.rows.size)

        listReply = { ok() }
        vm.reload(pull = true)
        val healed = vm.ui.await { !it.refreshing }
        assertFalse(healed.refreshError)
    }

    @Test
    fun `quản lý đặt chỗ - đổi bộ lọc sau lỗi làm mới thì dải tắt (không kéo dải cũ sang kết quả mới)`() {
        val vm = BookingMgmtViewModel(repo, SavedStateHandle())
        vm.ui.await { it.load == ListLoad.Ready }
        listReply = { serverError() }
        vm.reload(pull = true)
        vm.ui.await { it.refreshError }

        listReply = { ok() }
        vm.setStatus("1")
        val s = vm.ui.await { it.load == ListLoad.Ready }
        assertFalse(s.refreshError)
    }

    private companion object {
        /** Một thân đủ cho cả ba endpoint: mỗi DTO chỉ đọc khoá của nó, khoá lạ bị bỏ qua. */
        const val OK_BODY = """{
            "Items":[{"Stt":1,"OrderCode":"100245","OrderId":100245,"BookingCode":"ABC123","Status":"1","StatusName":"Đơn mới","TotalPrice":3250000.0}],
            "Total":1,"Page":1,"PageSize":20,"Statuses":[{"Code":"1","Name":"Đơn mới"}],
            "items":[{"orderId":100231,"status":"pending","airline":"VN","flightNumber":"213","depAirport":"HAN","arrAirport":"SGN"}],
            "total":1,"page":1,"pageSize":50}"""
    }
}
