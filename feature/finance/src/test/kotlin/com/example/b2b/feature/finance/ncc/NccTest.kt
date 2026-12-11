package com.example.b2b.feature.finance.ncc

import androidx.lifecycle.SavedStateHandle
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.finance.fund.data.FundAccountDto
import com.example.b2b.feature.finance.fund.domain.FundDraft
import com.example.b2b.feature.finance.fund.domain.FundField
import com.example.b2b.feature.finance.fund.domain.FundRules
import com.example.b2b.feature.finance.ncc.data.NccApi
import com.example.b2b.feature.finance.ncc.data.NccRepository
import com.example.b2b.feature.finance.ncc.data.SelfTopupSource
import com.example.b2b.feature.finance.ncc.data.TopupHistoryFilter
import com.example.b2b.feature.finance.ncc.domain.QrCreated
import com.example.b2b.feature.finance.ncc.domain.QrRequest
import com.example.b2b.feature.finance.ncc.domain.TopupBank
import com.example.b2b.feature.finance.ncc.domain.TopupRules
import com.example.b2b.feature.finance.ncc.topup.MemoryPendingQrStore
import com.example.b2b.feature.finance.ncc.topup.PendingQrStore
import com.example.b2b.feature.finance.ncc.topup.QrPhase
import com.example.b2b.feature.finance.ncc.topup.SelfTopupViewModel
import com.example.b2b.feature.finance.ncc.ui.displayDateTime

/** Nguồn giả của S33: trả lần lượt theo hàng đợi, đếm số lần gọi. */
private class FakeSource : SelfTopupSource {
    val statusQueue = ArrayDeque<Loadable<Boolean>>()
    var statusDefault: Loadable<Boolean> = Loadable.Ready(false)
    var statusCalls = 0
    var balanceCalls = 0
    val keys = mutableListOf<String>()
    var qrResult: (Long) -> WriteResult<QrCreated> = { now -> WriteResult.Ok(created(expireIso(now + 120_000))) }
    var clock: () -> Long = { 0L }

    override suspend fun balance(): Loadable<Double> {
        balanceCalls++
        return Loadable.Ready(1_000_000.0)
    }

    override suspend fun banks(): Loadable<List<TopupBank>> = Loadable.Ready(
        listOf(TopupBank("MB", "MB Bank", null, null), TopupBank("VCB", "Vietcombank", "001", "DEMO"))
    )

    override suspend fun requestQr(amount: Long, bankCode: String, idempotencyKey: String): WriteResult<QrCreated> {
        keys += idempotencyKey
        return qrResult(clock())
    }

    override suspend fun status(requestId: String): Loadable<Boolean> {
        statusCalls++
        return statusQueue.removeFirstOrNull() ?: statusDefault
    }

    override suspend fun qrImage(url: String): ByteArray? = null
}

private const val BASE = 1_790_000_000_000L // 2026-09-21

private fun expireIso(epochMs: Long): String =
    LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMs), TopupRules.SERVER_ZONE).toString()

private fun created(timeExpire: String?) = QrCreated("77", "QR-77", "Vietcombank", "001", "DEMO", 500_000.0, timeExpire, "http://x/qr.png")

private val NET_FAIL = Loadable.Failed("Không kết nối được máy chủ.", network = true)

@OptIn(ExperimentalCoroutinesApi::class)
class NccTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var server: MockWebServer
    private lateinit var repo: NccRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        server = MockWebServer().apply { start() }
        repo = NccRepository(
            Retrofit.Builder()
                .baseUrl(server.url("/api/"))
                .client(OkHttpClient())
                .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(NccApi::class.java),
            OkHttpClient(),
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        server.shutdown()
    }

    private fun TestScope.vm(
        source: FakeSource,
        saved: SavedStateHandle = SavedStateHandle(),
        store: PendingQrStore = MemoryPendingQrStore(),
    ): SelfTopupViewModel {
        val clock = { BASE + testScheduler.currentTime }
        source.clock = clock
        var n = 0
        return SelfTopupViewModel(source, saved, clock, { "key-${++n}" }, store)
    }

    private fun TestScope.createQr(vm: SelfTopupViewModel) {
        runCurrent()
        vm.setAmount("500000")
        vm.submit()
        runCurrent()
    }

    // ── Máy trạng thái QR ───────────────────────────────────────────────────────

    @Test
    fun `QR - poll 5 giây tới isCredited thì Credited và tải lại số dư`() = runTest(dispatcher) {
        val src = FakeSource().apply { statusQueue += Loadable.Ready(false) }
        val vm = vm(src)
        vm.onVisible()
        createQr(vm)
        assertEquals(QrPhase.Waiting, vm.ui.value.phase)
        assertEquals("gọi status ngay sau khi tạo", 1, src.statusCalls)
        src.statusQueue += Loadable.Ready(true)
        advanceTimeBy(5_001)
        assertEquals(2, src.statusCalls)
        assertEquals(QrPhase.Credited, vm.ui.value.phase)
        assertEquals("số dư tải lại sau khi cộng tiền", 2, src.balanceCalls)
        advanceTimeBy(60_000)
        assertEquals("Credited thì dừng poll", 2, src.statusCalls)
        vm.onHidden()
    }

    @Test
    fun `QR - quá timeExpire thì Expired, dừng poll — Kiểm tra lại gọi status một lần`() = runTest(dispatcher) {
        val src = FakeSource().apply { qrResult = { now -> WriteResult.Ok(created(expireIso(now + 12_000))) } }
        val vm = vm(src)
        vm.onVisible()
        createQr(vm)
        advanceTimeBy(30_000)
        assertEquals(QrPhase.Expired, vm.ui.value.phase)
        val calls = src.statusCalls
        assertEquals("t=0, 5, 10, 12 giây", 4, calls)
        advanceTimeBy(60_000)
        assertEquals("Expired không poll nữa", calls, src.statusCalls)
        assertNotNull("QR vẫn giữ để đối chiếu", vm.ui.value.qr)

        src.statusQueue += Loadable.Ready(true)
        vm.checkAgain()
        runCurrent()
        assertEquals(calls + 1, src.statusCalls)
        assertEquals("tiền về muộn sau hết hạn vẫn Credited", QrPhase.Credited, vm.ui.value.phase)
        vm.onHidden()
    }

    @Test
    fun `QR - 3 lần lỗi mạng liên tiếp thì dừng, dải lỗi, QR giữ — Thử lại poll tiếp`() = runTest(dispatcher) {
        val src = FakeSource().apply { statusDefault = NET_FAIL }
        val vm = vm(src)
        vm.onVisible()
        createQr(vm)
        advanceTimeBy(20_000)
        assertEquals(3, src.statusCalls)
        assertTrue(vm.ui.value.pollFailed)
        assertEquals(QrPhase.Waiting, vm.ui.value.phase)
        assertNotNull(vm.ui.value.qr)

        src.statusDefault = Loadable.Ready(false)
        src.statusQueue += Loadable.Ready(true)
        vm.retryPoll()
        runCurrent()
        assertFalse(vm.ui.value.pollFailed)
        assertEquals(QrPhase.Credited, vm.ui.value.phase)
        vm.onHidden()
    }

    @Test
    fun `QR - lỗi mạng xen kẽ thành công thì đếm lại từ 0`() = runTest(dispatcher) {
        val src = FakeSource()
        src.statusQueue.addAll(listOf(NET_FAIL, NET_FAIL, Loadable.Ready(false), NET_FAIL, NET_FAIL))
        val vm = vm(src)
        vm.onVisible()
        createQr(vm)
        advanceTimeBy(25_001)
        assertFalse(vm.ui.value.pollFailed)
        vm.onHidden()
    }

    @Test
    fun `QR - xuống nền dừng poll, quay lại gọi status ngay`() = runTest(dispatcher) {
        val src = FakeSource()
        val vm = vm(src)
        vm.onVisible()
        createQr(vm)
        vm.onHidden()
        advanceTimeBy(30_000)
        assertEquals("không poll khi ẩn", 1, src.statusCalls)
        vm.onVisible()
        runCurrent()
        assertEquals("vào lại gọi một lần", 2, src.statusCalls)
        vm.onHidden()
    }

    @Test
    fun `QR - process death khôi phục từ SavedState, không tạo QR mới, gọi status rồi poll tiếp`() = runTest(dispatcher) {
        val qr = QrRequest("77", "key-old", "QR-77", "Vietcombank", "001", "DEMO", 500_000.0, "u", BASE + 120_000)
        val saved = SavedStateHandle(
            mapOf(
                "st_qr" to ApiJson.encodeToString(QrRequest.serializer(), qr),
                "st_phase" to QrPhase.Waiting.name,
                "st_amount" to "500000",
            ),
        )
        val src = FakeSource()
        val vm = vm(src, saved)
        runCurrent()
        assertEquals(qr, vm.ui.value.qr)
        assertEquals(QrPhase.Waiting, vm.ui.value.phase)
        vm.onVisible()
        runCurrent()
        assertEquals(1, src.statusCalls)
        advanceTimeBy(5_001)
        assertEquals("còn hạn → poll tiếp", 2, src.statusCalls)
        assertTrue("không gửi lại request-qr", src.keys.isEmpty())
        vm.onHidden()
    }

    @Test
    fun `QR - kill app - SavedState rỗng thì mở lại QR từ đĩa, Credited thì xoá đĩa`() = runTest(dispatcher) {
        val store = MemoryPendingQrStore()
        val first = vm(FakeSource(), store = store)
        createQr(first)
        assertNotNull("tạo QR xong phải ghi đĩa", store.load())
        first.onHidden()

        // Tiến trình bị kill: SavedStateHandle mới tinh, chỉ còn đĩa.
        val src = FakeSource()
        val again = vm(src, SavedStateHandle(), store)
        runCurrent()
        assertEquals(first.ui.value.qr, again.ui.value.qr)
        assertEquals(QrPhase.Waiting, again.ui.value.phase)
        assertTrue("không gửi lại request-qr", src.keys.isEmpty())
        again.newQr()
        assertNull("Tạo QR khác → xoá đĩa", store.load())
    }

    @Test
    fun `QR - đĩa quá hạn hơn 24 giờ thì bỏ`() = runTest(dispatcher) {
        val store = MemoryPendingQrStore()
        val old = QrRequest("9", "k", "QR-9", "VCB", "001", "DEMO", 500_000.0, "u", BASE - 25 * 3_600_000L)
        store.save(ApiJson.encodeToString(QrRequest.serializer(), old), QrPhase.Expired.name)
        val vm = vm(FakeSource(), SavedStateHandle(), store)
        runCurrent()
        assertNull(vm.ui.value.qr)
        assertNull(store.load())
    }

    @Test
    fun `QR - khôi phục khi đã quá hạn thì gọi status một lần rồi Expired`() = runTest(dispatcher) {
        val qr = QrRequest("77", "k", "QR-77", "VCB", "001", "DEMO", 500_000.0, "u", BASE - 1_000)
        val saved = SavedStateHandle(mapOf("st_qr" to ApiJson.encodeToString(QrRequest.serializer(), qr)))
        val src = FakeSource()
        val vm = vm(src, saved)
        vm.onVisible()
        advanceUntilIdle()
        assertEquals(1, src.statusCalls)
        assertEquals(QrPhase.Expired, vm.ui.value.phase)
    }

    @Test
    fun `QR - Idempotency-Key mới mỗi lần bấm, bấm khi đang gửi bị bỏ qua`() = runTest(dispatcher) {
        val src = FakeSource()
        val vm = vm(src)
        runCurrent()
        vm.setAmount("500000")
        vm.submit()
        vm.submit()
        runCurrent()
        assertEquals("bấm hai lần chỉ gửi một", 1, src.keys.size)
        vm.newQr()
        vm.submit()
        runCurrent()
        assertEquals(2, src.keys.size)
        assertNotEquals(src.keys[0], src.keys[1])
        assertEquals(src.keys[1], vm.ui.value.qr?.idempotencyKey)
    }

    @Test
    fun `QR - status 404 thì về Idle kèm câu lỗi, xoá SavedState`() = runTest(dispatcher) {
        val src = FakeSource().apply { statusDefault = Loadable.NotFound }
        val saved = SavedStateHandle()
        val vm = vm(src, saved)
        vm.onVisible()
        createQr(vm)
        assertEquals(QrPhase.Idle, vm.ui.value.phase)
        assertNull(vm.ui.value.qr)
        assertNotNull(vm.ui.value.submitError)
        assertNull(saved.get<String>("st_qr"))
    }

    @Test
    fun `QR - dưới 2000 hoặc chưa có ngân hàng thì không gửi — lỗi 502 hiện câu tiếng Việt cố định`() = runTest(dispatcher) {
        val src = FakeSource().apply { qrResult = { WriteResult.ServerError("PayGate error Không tạo được mã QR") } }
        val vm = vm(src)
        runCurrent()
        assertEquals("mặc định VCB", "VCB", vm.ui.value.bankCode)
        vm.setAmount("1999")
        vm.submit()
        runCurrent()
        assertTrue(src.keys.isEmpty())
        vm.setAmount("2000")
        vm.submit()
        runCurrent()
        assertEquals(SelfTopupViewModel.QR_FAILED, vm.ui.value.submitError)
        assertNull(vm.ui.value.qr)
    }

    // ── Luật thuần ──────────────────────────────────────────────────────────────

    @Test
    fun `hạn QR - ISO không timezone là giờ VN, thiếu thì +15 phút`() {
        val created = BASE
        assertEquals(BASE + 120_000, TopupRules.expireAt(expireIso(BASE + 120_000), created))
        assertEquals(created + 15 * 60_000, TopupRules.expireAt(null, created))
        assertEquals(created + 15 * 60_000, TopupRules.expireAt("không phải ngày", created))
        assertEquals(Instant.parse("2026-10-01T03:00:00Z").toEpochMilli(), TopupRules.expireAt("2026-10-01T10:00:00", created))
        assertEquals(
            Instant.parse("2026-10-01T03:00:00Z").toEpochMilli(),
            TopupRules.expireAt("2026-10-01T10:00:00.1234567".take(23), created) - 123
        )
        assertEquals("02:00", TopupRules.countdown(120_000))
        assertEquals("00:00", TopupRules.countdown(-5))
    }

    @Test
    fun `ngân hàng - parse phòng thủ mọi shape, bỏ phần tử không có mã`() {
        fun parse(json: String) = TopupRules.parseBanks(ApiJson.parseToJsonElement(json)).map { it.code }
        assertEquals(listOf("VCB", "MB"), parse("""[{"bankCode":"VCB","bankName":"Vietcombank"},{"BankCode":"MB"}]"""))
        assertEquals(listOf("VCB"), parse("""{"data":[{"Code":"VCB"},{"bankName":"không mã"}]}"""))
        assertEquals(listOf("TCB"), parse("""{"Data":{"banks":[{"code":"TCB"}]}}"""))
        assertEquals(listOf("ACB"), parse("""{"Items":[{"BankCode":"ACB"},{"BankCode":"acb"}]}"""))
        assertEquals(emptyList<String>(), parse("""{"error":"x"}"""))
        assertEquals(emptyList<String>(), parse("\"chuỗi\""))
        val b = TopupRules.parseBanks(
            ApiJson.parseToJsonElement("""[{"BankCode":"VCB","BankName":"","bankAccount":"001","bankAccountName":"DEMO"}]""")
        ).single()
        assertEquals("VCB", b.name)
        assertEquals("001", b.account)
        assertEquals("VCB", TopupRules.defaultBank(listOf(TopupBank("MB", "MB", null, null), TopupBank("VCB", "V", null, null)), null))
        assertEquals("MB", TopupRules.defaultBank(listOf(TopupBank("MB", "MB", null, null), TopupBank("VCB", "V", null, null)), "MB"))
        assertEquals("ACB", TopupRules.defaultBank(listOf(TopupBank("ACB", "ACB", null, null)), "MB"))
    }

    @Test
    fun `số tiền - chỉ chữ số, phân cách nghìn, tối thiểu 2000`() {
        assertEquals("1234567", TopupRules.digits("1.234.567đ"))
        assertEquals("5", TopupRules.digits("005"))
        assertEquals("1.234.567", TopupRules.group("1234567"))
        assertEquals("500", TopupRules.group("500"))
        assertFalse(TopupRules.canCreate(1_999, "VCB", true))
        assertTrue(TopupRules.canCreate(500_000_000, "VCB", true))
        assertFalse(TopupRules.canCreate(500_000_001, "VCB", true)) // trần vòng 11 (QC C-02)
        assertFalse(TopupRules.canCreate(99_999_999_999, "VCB", true))
        assertFalse(TopupRules.canCreate(2_000, null, true))
        assertFalse(TopupRules.canCreate(2_000, "VCB", false))
        assertTrue(TopupRules.canCreate(2_000, "VCB", true))
    }

    @Test
    fun `lịch sử nạp - Xóa chỉ khi canDelete và chưa Thành công`() {
        assertTrue(TopupRules.canDeleteTopup(true, "Chờ thanh toán"))
        assertTrue(TopupRules.canDeleteTopup(true, null))
        assertFalse(TopupRules.canDeleteTopup(true, "Thành công"))
        assertFalse(TopupRules.canDeleteTopup(true, " Thành công "))
        assertFalse(TopupRules.canDeleteTopup(false, "Chờ thanh toán"))
    }

    @Test
    fun `lịch sử nạp - số tiền chuỗi BE hiện nguyên, số thì format`() {
        assertEquals("1.500.000 VND", TopupRules.amountText(JsonPrimitive("1.500.000"), "Vietnam"))
        assertEquals("1.500.000 đ", TopupRules.amountText(JsonPrimitive(1_500_000), "Vietnam"))
        assertEquals("1.000 JPY", TopupRules.amountText(JsonPrimitive(1000), "Japan"))
        assertEquals("—", TopupRules.amountText(null, "Vietnam"))
    }

    // ── Repository (MockWebServer) ──────────────────────────────────────────────

    @Test
    fun `lịch sử nạp - ToDate gửi cuối ngày, đọc Summary chuỗi`() = runTest(dispatcher) {
        server.enqueue(
            MockResponse().setBody(
                """{"TotalRecords":25,"Summary":{"TotalTransactions":25,"TotalDeposit":"100.000.000","TotalWithdraw":"0"},
                  "Transactions":[{"Id":1,"TopupCode":"NT001","Amount":"1.000.000","Currency":"Vietnam","Status":"Thành công"}]}""",
            ),
        )
        val r = repo.history(TopupHistoryFilter(from = LocalDate.of(2026, 9, 1), to = LocalDate.of(2026, 9, 30), status = "Thành công"), 2)
        val url = server.takeRequest().requestUrl!!
        assertEquals("2026-09-01", url.queryParameter("FromDate"))
        assertEquals("2026-09-30T23:59:59", url.queryParameter("ToDate"))
        assertEquals("2", url.queryParameter("PageNumber"))
        assertEquals("20", url.queryParameter("PageSize"))
        assertNull("từ khoá rỗng không gửi", url.queryParameter("Keyword"))
        val page = (r as Loadable.Ready).value
        assertEquals(25, page.total)
        assertEquals("100.000.000", page.summary?.totalDeposit)
        assertEquals("25", page.summary?.totalTransactions)
    }

    @Test
    fun `lịch sử nạp - xoá Success=false thì câu lỗi riêng`() = runTest(dispatcher) {
        server.enqueue(MockResponse().setBody("""{"Success":false}"""))
        val r = repo.deleteTopup(9)
        assertEquals("/api/agent-topup/delete-transaction/9", server.takeRequest().path)
        assertEquals(NccRepository.DELETE_FAILED, (r as WriteResult.Rejected).message)
    }

    @Test
    fun `request-qr - gửi header Idempotency-Key + body Amount, BankCode — 400 dịch tiếng Việt`() = runTest(dispatcher) {
        server.enqueue(
            MockResponse().setBody(
                """{"requestId":123,"reqCode":"QR-123","bankName":"VCB","bankAccount":"1","bankAccountName":"A",
                  "amount":5000,"timeExpire":null,"qrCodeUrl":"u"}""",
            ),
        )
        val ok = repo.requestQr(5000, "VCB", "abc")
        val req = server.takeRequest()
        assertEquals("abc", req.getHeader("Idempotency-Key"))
        assertEquals("""{"Amount":5000,"BankCode":"VCB"}""", req.body.readUtf8())
        assertEquals("123", (ok as WriteResult.Ok).value.requestId)

        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":"Amount and BankCode are required"}"""))
        val bad = repo.requestQr(0, "", "k")
        assertEquals("Vui lòng nhập số tiền và chọn ngân hàng.", (bad as WriteResult.Rejected).message)
    }

    @Test
    fun `status - chỉ tin isCredited, 404 là NotFound`() = runTest(dispatcher) {
        server.enqueue(MockResponse().setBody("""{"id":1,"requestedAmount":5000,"paidAmount":5000,"isCredited":false}"""))
        assertEquals(Loadable.Ready(false), repo.status("1"))
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"error":"Not found"}"""))
        assertEquals(Loadable.NotFound, repo.status("2"))
    }

    // ── Quỹ tiền ────────────────────────────────────────────────────────────────

    @Test
    fun `quỹ - validate câu lỗi AC, Tiền mặt không bắt ngân hàng`() {
        val empty = FundRules.validate(FundDraft(accountType = ""))
        assertEquals("Vui lòng chọn loại tài khoản", empty[FundField.TYPE])
        assertEquals("Vui lòng nhập mã tài khoản", empty[FundField.CODE])
        assertEquals("Vui lòng nhập tên tài khoản", empty[FundField.NAME])
        assertEquals("Vui lòng chọn ngân hàng", empty[FundField.BANK])
        val cash = FundDraft(accountType = FundRules.TYPE_CASH, accountCode = "TM01", accountName = "Két")
        assertTrue(FundRules.validate(cash).isEmpty())
        assertEquals(setOf(FundField.BANK), FundRules.validate(cash.copy(accountType = FundRules.TYPE_BANK)).keys)
    }

    @Test
    fun `quỹ - đổi sang Tiền mặt xoá 3 ô ngân hàng, body gửi đủ field`() {
        val d = FundDraft(accountCode = " CK01 ", accountName = "VCB", bankName = "Vietcombank", bankBranch = "HN", accountNumber = "001")
        val cash = FundRules.withType(d, FundRules.TYPE_CASH)
        assertEquals("", cash.bankName + cash.bankBranch + cash.accountNumber)
        val json = ApiJson.encodeToString(com.example.b2b.feature.finance.fund.data.FundUpsertBody.serializer(), FundRules.body(d))
        assertTrue(json.contains(""""Id":0"""))
        assertTrue(json.contains(""""AccountCode":"CK01""""))
        assertTrue(json.contains(""""Note":"""""))
        assertTrue(json.contains(""""Currency":"Vietnam""""))
    }

    @Test
    fun `quỹ - lọc trên máy theo từ khoá, loại, trạng thái`() {
        val all = listOf(
            FundAccountDto(1, "Tiền mặt", "Vietnam", "TM01", "Két văn phòng", status = "Hoạt động"),
            FundAccountDto(2, "Chuyển khoản ngân hàng", "Vietnam", "CK01", "VCB chính", "Vietcombank", "HN", "0011", status = "Hoạt động"),
            FundAccountDto(3, "Chuyển khoản ngân hàng", "Japan", "CK02", "MUFG", "MUFG", null, "9988", status = "Ngưng hoạt động"),
        )
        assertEquals(listOf(2L), FundRules.filter(all, "vietcom", null, null).map { it.id })
        assertEquals(listOf(3L), FundRules.filter(all, "9988", null, null).map { it.id })
        assertEquals(listOf(2L, 3L), FundRules.filter(all, "", "Chuyển khoản ngân hàng", null).map { it.id })
        assertEquals(listOf(3L), FundRules.filter(all, "", null, "Ngưng hoạt động").map { it.id })
        assertEquals(40, FundRules.BANKS.size)
        assertEquals(40, FundRules.BANKS.toSet().size)
    }

    @Test
    fun `ngày giờ BE yyyy-MM-dd HH-mm hiển thị dd-MM-yyyy (vòng 7 AC-4), chuỗi lạ giữ nguyên`() {
        assertEquals("01/10/2026 09:30", displayDateTime("2026-10-01 09:30"))
        assertEquals("01/10/2026 09:30", displayDateTime("2026-10-01T09:30:12"))
        assertEquals("01/10/2026", displayDateTime("2026-10-01"))
        assertEquals("—", displayDateTime("—"))
        assertEquals("01/10/2026 09:30", displayDateTime("01/10/2026 09:30"))
        assertNull(displayDateTime(null))
        assertNull(displayDateTime("  "))
    }
}
