package com.example.b2b.feature.payment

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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.example.b2b.core.network.ApiJson
import com.example.b2b.feature.payment.data.PaymentApi
import com.example.b2b.feature.payment.data.PaymentRepository

/**
 * Trả bằng Số dư (CREDIT) trừ tiền thật: app phải bảo đảm `process` chỉ gửi đúng một lần.
 * Các test giữ hàng rào ở `PaymentViewModel.process` (khoá `submitting`, đọc lại đơn trước khi gửi, kiểm tra lại sau lỗi mạng).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BalancePaymentGuardTest {
    private lateinit var server: MockWebServer
    private val processCalls = AtomicInteger()

    @Volatile private var paid = false

    @Volatile private var expired = false

    @Volatile private var balance = 5_000_000.0

    @Volatile private var processReply: () -> MockResponse = { direct() }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    return when {
                        path.startsWith("/api/flight/payment/order-info") -> MockResponse().setBody(orderJson())
                        path.startsWith("/api/flight/payment/payment-methods") ->
                            MockResponse().setBody(
                                "{\"Items\":[{\"Id\":\"CREDIT\",\"TotalPrice\":3000000,\"FeePayment\":0," +
                                    "\"TotalPayment\":3000000,\"CurrencyOrder\":\"VND\"}]}"
                            )
                        path.startsWith("/api/flight/payment/credit-balance") ->
                            MockResponse().setBody("""{"balance":$balance,"currency":"VND"}""")
                        path.startsWith("/api/flight/payment/process") -> {
                            processCalls.incrementAndGet()
                            processReply()
                        }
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

    private fun orderJson() = """{"Order":{"PaymentStatus":"${if (paid) "Common_PaymentStatus_1" else "Common_PaymentStatus_0"}",
        "SeatStatus":"Common_SeatStatus_OK","IsTimeoutTimeLimit":$expired,"IsShowPayment":true},"Price":{"Currency":"VND"}}"""

    private fun direct() = MockResponse().setBody("""{"RedirectUrl":"/flights/confirmation/DH100245.htm","IsDirectConfirmation":true}""")

    private fun newVm(): PaymentViewModel {
        val client = OkHttpClient.Builder().readTimeout(1, TimeUnit.SECONDS).build()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/api/"))
            .client(client)
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(PaymentApi::class.java)
        val vm = PaymentViewModel(PaymentRepository(api, client), SavedStateHandle(mapOf("orderId" to 100245L)))
        vm.ui.await { it.load == PayLoad.READY && it.methods.isNotEmpty() && it.balance != null }
        return vm
    }

    private fun <T> StateFlow<T>.await(cond: (T) -> Boolean): T = runBlocking { withTimeout(5_000) { first(cond) } }

    private fun PaymentViewModel.nextEvent(): PaymentEvent = runBlocking { withTimeout(5_000) { events.first() } }

    /** Bấm "Thanh toán" → hộp xác nhận → "Đồng ý". */
    private fun PaymentViewModel.payWithBalance() {
        confirm()
        confirmCredit()
    }

    // ── Chạm dồn ────────────────────────────────────────────────────────────────

    @Test
    fun `chạm Đồng ý nhiều lần khi lệnh trừ tiền còn đang bay chỉ gửi MỘT lệnh process`() {
        processReply = { direct().setBodyDelay(400, TimeUnit.MILLISECONDS) }
        val vm = newVm()
        vm.payWithBalance()
        vm.confirmCredit()
        vm.confirmCredit()
        vm.confirm()

        assertEquals(PaymentEvent.Confirmation, vm.nextEvent())
        assertEquals(1, processCalls.get())
    }

    @Test
    fun `trả xong sang màn xác nhận mà chưa rời màn - chạm thêm vẫn không trừ tiền lần hai`() {
        val vm = newVm()
        vm.payWithBalance()
        assertEquals(PaymentEvent.Confirmation, vm.nextEvent())

        vm.confirmCredit()
        vm.confirmCredit()
        assertTrue("khoá giữ tới khi rời màn", vm.ui.value.submitting)
        Thread.sleep(300)
        assertEquals(1, processCalls.get())
    }

    // ── Điều kiện trước khi trừ ─────────────────────────────────────────────────

    @Test
    fun `số dư thấp hơn tổng thì Thanh toán không mở hộp xác nhận và không gửi gì`() {
        balance = 100.0
        val vm = newVm()
        vm.confirm()
        vm.confirmCredit() // giả lập chạm dồn vào nút Đồng ý của hộp không có thật
        assertFalse(vm.ui.value.confirmCredit)
        assertEquals(0, processCalls.get())
    }

    @Test
    fun `đơn đã được trả ở nơi khác thì không gửi process, chuyển thẳng sang màn xác nhận`() {
        val vm = newVm()
        paid = true // người khác / tab web đã trả trong lúc màn này mở
        vm.payWithBalance()
        assertEquals(PaymentEvent.Confirmation, vm.nextEvent())
        assertEquals(0, processCalls.get())
    }

    @Test
    fun `đơn hết hạn khi bấm thì không gửi process, mở khoá nút`() {
        val vm = newVm()
        expired = true
        vm.payWithBalance()
        val s = vm.ui.await { !it.submitting }
        assertEquals(0, processCalls.get())
        assertTrue(s.expired)
    }

    // ── Lỗi giữa chừng ──────────────────────────────────────────────────────────

    @Test
    fun `402 thiếu số dư - mở khoá, báo thiếu tiền, tải lại số dư, không tự gửi lại`() {
        processReply = { MockResponse().setResponseCode(402).setBody("""{"error":"Insufficient balance","currentBalance":100}""") }
        val vm = newVm()
        balance = 100.0
        vm.payWithBalance()
        val s = vm.ui.await { !it.submitting && it.balance?.balance == 100.0 }
        assertTrue(s.submitError.orEmpty().startsWith("Số dư không đủ"))
        assertEquals(1, processCalls.get())
    }

    @Test
    fun `timeout sau khi gửi mà BE đã trừ tiền - đọc lại đơn thấy đã trả thì sang xác nhận, không trừ lần hai`() {
        processReply = {
            paid = true // BE đã ghi nhận thanh toán nhưng phản hồi không về kịp
            MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE)
        }
        val vm = newVm()
        vm.payWithBalance()
        assertEquals(PaymentEvent.Confirmation, vm.nextEvent())
        assertEquals(1, processCalls.get())
    }

    @Test
    fun `timeout sau khi gửi mà đơn chưa trả - mở khoá, báo chưa ghi nhận, không tự gửi lại`() {
        processReply = { MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE) }
        val vm = newVm()
        vm.payWithBalance()
        val s = vm.ui.await { !it.submitting }
        assertNotNull(s.submitError)
        assertTrue(s.submitError!!.contains("chưa được ghi nhận"))
        assertEquals("không tự gửi lại", 1, processCalls.get())
    }

    @Test
    fun `timeout rồi người dùng bấm lại sau khi BE đã trừ tiền - không gửi process lần hai`() {
        processReply = { MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE) }
        val vm = newVm()
        vm.payWithBalance()
        vm.ui.await { !it.submitting }

        paid = true // lần kiểm tra đầu chưa thấy, sau đó BE xử lý xong
        vm.payWithBalance()
        assertEquals(PaymentEvent.Confirmation, vm.nextEvent())
        assertEquals("process chỉ gửi đúng lần đầu", 1, processCalls.get())
    }
}
