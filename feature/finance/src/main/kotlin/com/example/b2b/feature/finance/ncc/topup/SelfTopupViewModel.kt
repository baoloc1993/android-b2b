package com.example.b2b.feature.finance.ncc.topup

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.forbiddenMessage
import com.example.b2b.feature.finance.ncc.data.SelfTopupSource
import com.example.b2b.feature.finance.ncc.domain.QrRequest
import com.example.b2b.feature.finance.ncc.domain.TopupBank
import com.example.b2b.feature.finance.ncc.domain.TopupRules

/** Idle (nhập) · Waiting (QR + đếm ngược + poll) · Credited · Expired (`ARCHITECTURE.md §6` `SelfTopup`). */
enum class QrPhase { Idle, Waiting, Credited, Expired }

sealed interface QrImage {
    data object Loading : QrImage

    data class Ready(val bytes: ByteArray) : QrImage

    data object Failed : QrImage
}

data class SelfTopupUi(
    val balance: Loadable<Double> = Loadable.Loading,
    val banks: Loadable<List<TopupBank>> = Loadable.Loading,
    val bankCode: String? = null,
    val amountDigits: String = "",
    val submitting: Boolean = false,
    val submitError: String? = null,
    val qr: QrRequest? = null,
    val phase: QrPhase = QrPhase.Idle,
    /** 3 lần poll lỗi liên tiếp → dải lỗi + Thử lại, QR giữ nguyên. */
    val pollFailed: Boolean = false,
    /** "Kiểm tra lại" ở màn hết hạn đang gọi. */
    val checking: Boolean = false,
    val checkNote: String? = null,
    val qrImage: QrImage = QrImage.Loading,
) {
    val amount: Long get() = amountDigits.toLongOrNull() ?: 0L
    val banksReady: Boolean get() = (banks as? Loadable.Ready)?.value?.isNotEmpty() == true
    val canCreate: Boolean get() = TopupRules.canCreate(amount, bankCode, banksReady)
}

/**
 * S33 Nạp quỹ xuất vé (AC-5, DECISIONS "Nạp quỹ QR (S33)"). Máy trạng thái QR:
 * - "Tạo mã QR": `Idempotency-Key` = UUID mới **mỗi lần bấm**; QR + key + hạn cất `SavedStateHandle`.
 * - Poll `status` 5 giây **chỉ khi màn đang hiện** ([onVisible] / [onHidden]); vào lại màn → gọi một lần rồi poll tiếp nếu còn hạn.
 * - Chỉ tin `isCredited` → Credited; quá hạn → Expired (dừng poll); 3 lần lỗi liên tiếp → dải lỗi; 404 → về Idle.
 */
@HiltViewModel
class SelfTopupViewModel internal constructor(
    private val source: SelfTopupSource,
    private val saved: SavedStateHandle,
    private val clock: () -> Long,
    private val newKey: () -> String,
    private val store: PendingQrStore = MemoryPendingQrStore(),
) : ViewModel() {
    @Inject
    constructor(source: SelfTopupSource, saved: SavedStateHandle, @ApplicationContext context: Context) :
        this(source, saved, System::currentTimeMillis, { UUID.randomUUID().toString() }, PrefsPendingQrStore(context))

    private val _ui = MutableStateFlow(restore())
    val ui: StateFlow<SelfTopupUi> = _ui.asStateFlow()

    private var visible = false
    private var pollJob: Job? = null
    private var expiryJob: Job? = null
    private var balanceJob: Job? = null

    init {
        loadBalance()
        loadBanks()
        _ui.value.qr?.let(::loadImage)
    }

    private fun restore(): SelfTopupUi {
        // SavedStateHandle (xoay / Android dọn tiến trình) trước; không có → đĩa (kill app — dogfood edge vòng 5).
        val disk = if (saved.get<String>(K_QR) == null) store.load() else null
        val qrJson = saved.get<String>(K_QR) ?: disk?.first
        val qr = qrJson?.let { runCatching { ApiJson.decodeFromString(QrRequest.serializer(), it) }.getOrNull() }
            ?.takeUnless { disk != null && clock() - it.expireAt > STALE_MS }
        val phase = (saved.get<String>(K_PHASE) ?: disk?.second)?.let { runCatching { QrPhase.valueOf(it) }.getOrNull() }
        if (disk != null && qr == null) store.clear()
        if (disk != null && qr != null) {
            saved[K_QR] = qrJson
            saved[K_PHASE] = disk.second
        }
        return SelfTopupUi(
            bankCode = saved.get<String>(K_BANK),
            amountDigits = saved.get<String>(K_AMOUNT).orEmpty(),
            qr = qr,
            phase = if (qr == null) QrPhase.Idle else phase?.takeIf { it != QrPhase.Idle } ?: QrPhase.Waiting,
        )
    }

    // ── Số dư + ngân hàng ───────────────────────────────────────────────────────

    fun loadBalance() {
        balanceJob?.cancel()
        _ui.update { it.copy(balance = Loadable.Loading) }
        balanceJob = viewModelScope.launch {
            val r = source.balance()
            _ui.update { it.copy(balance = r) }
        }
    }

    fun loadBanks() {
        _ui.update { it.copy(banks = Loadable.Loading) }
        viewModelScope.launch {
            val r = source.banks()
            _ui.update {
                val list = (r as? Loadable.Ready)?.value.orEmpty()
                val code = TopupRules.defaultBank(list, it.bankCode)
                it.copy(banks = r, bankCode = code ?: it.bankCode)
            }
            saved[K_BANK] = _ui.value.bankCode
        }
    }

    fun selectBank(code: String) {
        if (_ui.value.qr != null) return
        _ui.update { it.copy(bankCode = code, submitError = null) }
        saved[K_BANK] = code
    }

    fun setAmount(text: String) {
        if (_ui.value.qr != null) return
        val d = TopupRules.digits(text)
        _ui.update { it.copy(amountDigits = d, submitError = null) }
        saved[K_AMOUNT] = d
    }

    fun quickAmount(value: Long) = setAmount(value.toString())

    // ── Tạo QR ──────────────────────────────────────────────────────────────────

    fun submit() {
        val s = _ui.value
        if (s.submitting || s.qr != null || !s.canCreate) return
        val bank = s.bankCode ?: return
        val amount = s.amount
        val key = newKey()
        saved[K_KEY] = key
        _ui.update { it.copy(submitting = true, submitError = null) }
        viewModelScope.launch {
            val createdAt = clock()
            when (val r = source.requestQr(amount, bank, key)) {
                is WriteResult.Ok -> {
                    val c = r.value
                    val bankName = (s.banks as? Loadable.Ready)?.value?.firstOrNull { it.code == bank }
                    val qr = QrRequest(
                        requestId = c.requestId,
                        idempotencyKey = key,
                        reqCode = c.reqCode.orEmpty(),
                        bankName = c.bankName?.takeIf { it.isNotBlank() } ?: bankName?.name ?: bank,
                        bankAccount = c.bankAccount?.takeIf { it.isNotBlank() } ?: bankName?.account.orEmpty(),
                        bankAccountName = c.bankAccountName?.takeIf { it.isNotBlank() } ?: bankName?.accountName.orEmpty(),
                        amount = c.amount?.takeIf { it > 0 } ?: amount.toDouble(),
                        qrCodeUrl = c.qrCodeUrl.orEmpty(),
                        expireAt = TopupRules.expireAt(c.timeExpire, createdAt),
                    )
                    val json = ApiJson.encodeToString(QrRequest.serializer(), qr)
                    saved[K_QR] = json
                    saved[K_PHASE] = QrPhase.Waiting.name
                    store.save(json, QrPhase.Waiting.name)
                    _ui.update { it.copy(submitting = false, qr = qr, phase = QrPhase.Waiting, pollFailed = false, checkNote = null) }
                    loadImage(qr)
                    if (visible) startPolling()
                }
                is WriteResult.Forbidden -> fail(forbiddenMessage(r.code))
                is WriteResult.Rejected -> fail(r.message)
                // Chưa gửi: gửi lại an toàn. Có thể đã gửi: tạo QR không trừ tiền và mỗi lần bấm một khoá mới, nói rõ để không sợ trùng.
                WriteResult.NotSent -> fail(NETWORK)
                WriteResult.Unknown -> fail(CREATE_UNKNOWN)
                // 502 / 409 PayGate: câu cố định tiếng Việt dưới nút; chi tiết BE ("PayGate error …") chỉ vào log (vòng 12 AC-3, dogfood edge #7).
                is WriteResult.ServerError -> {
                    Timber.w("request-qr lỗi: %s", r.detail)
                    fail(if (r.detail.isNullOrBlank()) SERVER else QR_FAILED)
                }
            }
        }
    }

    private fun fail(message: String) = _ui.update { it.copy(submitting = false, submitError = message) }

    private fun loadImage(qr: QrRequest) {
        if (qr.qrCodeUrl.isBlank()) {
            _ui.update { it.copy(qrImage = QrImage.Failed) }
            return
        }
        _ui.update { it.copy(qrImage = QrImage.Loading) }
        viewModelScope.launch {
            val bytes = source.qrImage(qr.qrCodeUrl)
            if (_ui.value.qr?.requestId == qr.requestId) {
                _ui.update { it.copy(qrImage = if (bytes != null) QrImage.Ready(bytes) else QrImage.Failed) }
            }
        }
    }

    fun retryImage() = _ui.value.qr?.let(::loadImage)

    // ── Poll ────────────────────────────────────────────────────────────────────

    /** Màn hiện (ON_RESUME): còn QR đang chờ → gọi `status` ngay rồi poll tiếp. */
    fun onVisible() {
        visible = true
        val s = _ui.value
        if (s.qr != null && s.phase == QrPhase.Waiting && !s.pollFailed) startPolling()
    }

    /** Màn xuống nền / rời màn (ON_PAUSE): dừng poll. */
    fun onHidden() {
        visible = false
        pollJob?.cancel()
        pollJob = null
    }

    private fun startPolling() {
        pollJob?.cancel()
        expiryJob?.cancel()
        pollJob = viewModelScope.launch {
            var failures = 0
            while (true) {
                val qr = _ui.value.qr ?: return@launch
                if (_ui.value.phase != QrPhase.Waiting) return@launch
                when (val r = source.status(qr.requestId)) {
                    is Loadable.Ready -> {
                        failures = 0
                        if (r.value) {
                            credited()
                            return@launch
                        }
                    }
                    Loadable.NotFound -> {
                        dropQr(NOT_FOUND)
                        return@launch
                    }
                    else -> {
                        failures++
                        if (failures >= MAX_FAILURES) {
                            _ui.update { it.copy(pollFailed = true) }
                            watchExpiry(qr)
                            return@launch
                        }
                    }
                }
                val left = qr.expireAt - clock()
                if (left <= 0) {
                    setPhase(QrPhase.Expired)
                    return@launch
                }
                delay(minOf(POLL_MS, left))
            }
        }
    }

    /** Poll đã dừng vì lỗi: tới hạn vẫn chuyển Expired (đếm ngược không treo ở 00:00). */
    private fun watchExpiry(qr: QrRequest) {
        expiryJob?.cancel()
        expiryJob = viewModelScope.launch {
            val left = qr.expireAt - clock()
            if (left > 0) delay(left)
            if (_ui.value.phase == QrPhase.Waiting && _ui.value.pollFailed && _ui.value.qr?.requestId == qr.requestId) {
                _ui.update { it.copy(pollFailed = false) }
                setPhase(QrPhase.Expired)
            }
        }
    }

    /** Dải lỗi "Thử lại": poll lại từ đầu (đếm lỗi về 0). */
    fun retryPoll() {
        expiryJob?.cancel()
        _ui.update { it.copy(pollFailed = false) }
        if (visible) startPolling()
    }

    /** Màn hết hạn "Kiểm tra lại": gọi `status` một lần — tiền về muộn vẫn thành Credited. */
    fun checkAgain() {
        val s = _ui.value
        val qr = s.qr ?: return
        if (s.checking || s.phase != QrPhase.Expired) return
        _ui.update { it.copy(checking = true, checkNote = null) }
        viewModelScope.launch {
            when (val r = source.status(qr.requestId)) {
                is Loadable.Ready -> if (r.value) {
                    _ui.update { it.copy(checking = false) }
                    credited()
                } else {
                    _ui.update { it.copy(checking = false, checkNote = NOT_CREDITED) }
                }
                Loadable.NotFound -> {
                    _ui.update { it.copy(checking = false) }
                    dropQr(NOT_FOUND)
                }
                is Loadable.Forbidden -> _ui.update { it.copy(checking = false, checkNote = forbiddenMessage(r.code)) }
                is Loadable.Failed -> _ui.update { it.copy(checking = false, checkNote = if (r.network) NETWORK else SERVER) }
                Loadable.Loading -> _ui.update { it.copy(checking = false) }
            }
        }
    }

    private fun credited() {
        setPhase(QrPhase.Credited)
        loadBalance()
    }

    private fun setPhase(p: QrPhase) {
        saved[K_PHASE] = p.name
        // Đã cộng tiền → không cần mở lại sau kill; Waiting / Expired giữ trên đĩa ("Kiểm tra lại" vẫn dùng được).
        val json = saved.get<String>(K_QR)
        if (p == QrPhase.Credited || json == null) store.clear() else store.save(json, p.name)
        _ui.update { it.copy(phase = p) }
    }

    private fun dropQr(message: String) {
        clearQr()
        _ui.update { it.copy(submitError = message) }
    }

    private fun clearQr() {
        pollJob?.cancel()
        expiryJob?.cancel()
        saved.remove<String>(K_QR)
        saved.remove<String>(K_PHASE)
        saved.remove<String>(K_KEY)
        store.clear()
        _ui.update {
            it.copy(
                qr = null,
                phase = QrPhase.Idle,
                pollFailed = false,
                checking = false,
                checkNote = null,
                submitError = null,
                qrImage = QrImage.Loading,
            )
        }
    }

    /** "Tạo QR khác": bỏ QR hiện tại, giữ ngân hàng + số tiền để chỉnh. */
    fun newQr() = clearQr()

    /** "Nạp quỹ khác" sau thành công: về form trống số tiền. */
    fun again() {
        clearQr()
        setAmount("")
    }

    internal companion object {
        const val K_QR = "st_qr"
        const val K_PHASE = "st_phase"
        const val K_KEY = "st_key"
        const val K_BANK = "st_bank"
        const val K_AMOUNT = "st_amount"
        const val POLL_MS = 5_000L

        /** QR trên đĩa quá hạn hơn 24 giờ thì bỏ — mở app tuần sau không hiện lại mã cũ. */
        const val STALE_MS = 24 * 60 * 60 * 1000L
        const val MAX_FAILURES = 3
        const val NETWORK = "Không có kết nối mạng. Kiểm tra mạng và thử lại."
        const val SERVER = "Máy chủ đang gặp lỗi. Vui lòng thử lại sau."
        const val QR_FAILED = "Chưa tạo được mã QR. Vui lòng thử lại."
        const val CREATE_UNKNOWN =
            "Chưa rõ yêu cầu tạo mã QR đã được ghi nhận hay chưa. Bấm \"Tạo mã QR\" để thử lại — tạo mã không trừ tiền."
        const val NOT_FOUND = "Không tìm thấy yêu cầu nạp quỹ. Vui lòng tạo mã QR mới."
        const val NOT_CREDITED = "Chưa ghi nhận tiền về cho mã này."
    }
}
