package com.example.b2b.feature.booking.confirm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import com.example.b2b.core.model.OrderLabels
import com.example.b2b.core.model.Validation
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.NOT_SENT_WRITE_MESSAGE
import com.example.b2b.feature.booking.data.BookingRepository
import com.example.b2b.feature.booking.data.InvoiceRequest
import com.example.b2b.feature.booking.data.OrderInfoDto

sealed interface OrderLoad {
    data object Loading : OrderLoad

    data class Ready(val order: OrderInfoDto) : OrderLoad

    data object NotFound : OrderLoad

    /** Mất mạng (`ApiException.Network`) — khuôn "Không có kết nối mạng" + Thử lại. */
    data object Failed : OrderLoad

    /** Máy chủ lỗi (5xx / nghiệp vụ không rõ) — khuôn "Máy chủ đang gặp lỗi", không nhắc mạng (AC-6). */
    data object ServerError : OrderLoad

    data class Forbidden(val functionCode: String?) : OrderLoad
}

/** Form S19 — giữ trong `SavedStateHandle` (xoay màn hình / 401 không mất). */
@Serializable
data class InvoiceForm(
    val country: String = "VN",
    val taxName: String = "",
    val taxNumber: String = "",
    val taxType: String = "Seikyusho",
    val address: String = "",
    val note: String = "",
    val receiveBy: String = "email",
    val email: String = "",
    val fullName: String = "",
    val phone: String = "",
    val receiveAddress: String = "",
)

data class ConfirmationUi(
    val load: OrderLoad = OrderLoad.Loading,
    val invoiceOpen: Boolean = false,
    val invoice: InvoiceForm = InvoiceForm(),
    val invoiceErrors: Map<String, String> = emptyMap(),
    val invoiceSending: Boolean = false,
    val invoiceError: String? = null,
    /** Tải lại thất bại khi đã có dữ liệu: giữ màn, hiện dải lỗi (dogfood edge vòng 3). */
    val refreshError: Boolean = false,
    /** Đang tải lại chờ BE giữ chỗ xong (`SeatStatus=None`, chưa hết hạn) — dải đầu hiện "đang xử lý", không hiện "thất bại". */
    val holdPolling: Boolean = false,
)

/** Trạng thái dải đầu S18 theo `SeatStatus` (DECISIONS 2026-09-30 "Trạng thái đơn"). */
enum class Banner { SUCCESS, ISSUED, FAILED, PROCESSING }

object ConfirmationRules {
    private val TAX_VN = Regex("^[0-9]{10}(-[0-9]{3})?$")

    fun banner(seatStatus: String?, holdPolling: Boolean = false): Banner = when (seatStatus) {
        "Common_SeatStatus_OK", "Common_SeatStatus_OK_PAID", "OK" -> Banner.SUCCESS
        "Common_SeatStatus_Issue" -> Banner.ISSUED
        "Common_SeatStatus_None" -> if (holdPolling) Banner.PROCESSING else Banner.FAILED
        else -> Banner.PROCESSING
    }

    /** Tải lại tối đa 10 lần × 3 giây (~30 giây) khi ghế chưa giữ và đơn chưa hết hạn. */
    const val MAX_HOLD_REFETCH = 10

    fun shouldRefetchHold(o: OrderInfoDto?, done: Int): Boolean {
        val s = o?.order ?: return false
        return done < MAX_HOLD_REFETCH && s.seatStatus == "Common_SeatStatus_None" && !s.isTimeoutTimeLimit
    }

    /** "Thanh toán ngay": chưa trả, chưa bị khoá, chưa hết hạn, không thất bại. */
    fun canPay(o: OrderInfoDto): Boolean {
        val s = o.order ?: return false
        return !OrderLabels.isPaid(s.paymentStatus) && !s.isDisablePayment && !s.isTimeoutTimeLimit &&
            banner(s.seatStatus) != Banner.FAILED &&
            banner(s.seatStatus) != Banner.ISSUED
    }

    fun canInvoice(o: OrderInfoDto): Boolean = o.invoice?.taxName.isNullOrBlank() && banner(o.order?.seatStatus) != Banner.FAILED

    fun validate(f: InvoiceForm): LinkedHashMap<String, String> {
        val e = LinkedHashMap<String, String>()
        if (f.taxName.isBlank()) e["taxName"] = "Vui lòng nhập tên"
        if (f.country == "VN") {
            when {
                f.taxNumber.isBlank() -> e["taxNumber"] = "Vui lòng nhập mã số thuế"
                // MST Việt Nam: 10 số, hoặc 10 số + "-" + 3 số chi nhánh (dogfood breaker vòng 3).
                !TAX_VN.matches(f.taxNumber.trim()) -> e["taxNumber"] = "Mã số thuế gồm 10 số (hoặc 10 số-3 số chi nhánh)"
            }
        }
        if (f.receiveBy == "email") {
            when {
                f.email.isBlank() -> e["email"] = "Vui lòng nhập email nhận"
                !Validation.isValidEmail(f.email) -> e["email"] = "Email không hợp lệ"
            }
        } else {
            if (f.fullName.isBlank()) e["fullName"] = "Vui lòng nhập họ tên"
            if (f.phone.isBlank()) e["phone"] = "Vui lòng nhập số điện thoại"
            if (f.receiveAddress.isBlank()) e["receiveAddress"] = "Vui lòng nhập địa chỉ"
        }
        return e
    }

    fun request(orderId: Long, f: InvoiceForm): InvoiceRequest {
        val byEmail = f.receiveBy == "email"
        return InvoiceRequest(
            orderId = orderId.toString(),
            taxCountry = f.country,
            taxName = f.taxName.trim(),
            taxType = if (f.country == "JP") f.taxType else "",
            taxNumber = if (f.country == "VN") f.taxNumber.trim() else "",
            taxAddress = f.address.trim(),
            note = f.note.trim(),
            receiveBy = f.receiveBy,
            fullNameReceive = if (byEmail) "" else f.fullName.trim(),
            phoneReceive = if (byEmail) "" else f.phone.trim(),
            emailReceive = if (byEmail) f.email.trim() else "",
            addressReceive = if (byEmail) "" else f.receiveAddress.trim(),
        )
    }
}

/** S18 + tấm S19 (AC-7). Đơn luôn tải lại từ BE, không cache. */
@HiltViewModel
class ConfirmationViewModel @Inject constructor(
    private val repo: BookingRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    val orderId: Long = checkNotNull(saved.get<Long>("orderId"))

    private val _ui = MutableStateFlow(
        ConfirmationUi(
            invoice = saved.get<String>(KEY_FORM)?.let {
                runCatching { ApiJson.decodeFromString(InvoiceForm.serializer(), it) }.getOrNull()
            } ?: InvoiceForm(),
            invoiceOpen = saved.get<Boolean>(KEY_OPEN) ?: false,
        ),
    )
    val ui: StateFlow<ConfirmationUi> = _ui.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    init {
        load()
    }

    private var holdRefetches = 0

    fun load() {
        if (_ui.value.load !is OrderLoad.Ready) _ui.update { it.copy(load = OrderLoad.Loading) }
        viewModelScope.launch {
            val next = try {
                OrderLoad.Ready(repo.orderInfo(orderId))
            } catch (e: ApiException.Business) {
                if (e.status == 404 || e.status == 400) OrderLoad.NotFound else OrderLoad.ServerError
            } catch (e: ApiException.Forbidden) {
                OrderLoad.Forbidden(e.functionCode)
            } catch (e: ApiException.Network) {
                OrderLoad.Failed
            } catch (e: ApiException) {
                OrderLoad.ServerError
            }
            _ui.update {
                if ((next == OrderLoad.Failed || next == OrderLoad.ServerError) && it.load is OrderLoad.Ready) {
                    it.copy(
                        refreshError = true
                    )
                } else {
                    it.copy(load = next, refreshError = false)
                }
            }
            val order = (next as? OrderLoad.Ready)?.order
            if (ConfirmationRules.shouldRefetchHold(order, holdRefetches)) {
                holdRefetches++
                _ui.update { it.copy(holdPolling = true) }
                delay(HOLD_REFETCH_MS)
                load()
            } else {
                _ui.update { it.copy(holdPolling = false) }
            }
        }
    }

    fun openInvoice(open: Boolean) {
        if (!open && _ui.value.invoiceSending) return
        _ui.update { s ->
            // Mở lần đầu: điền sẵn email / tên / SĐT liên hệ của đơn.
            val order = (s.load as? OrderLoad.Ready)?.order
            val f = if (open && s.invoice == InvoiceForm() && order != null) {
                s.invoice.copy(
                    email = order.contact?.email.orEmpty(),
                    fullName = order.contact?.fullName.orEmpty(),
                    phone = cleanPhone(order.contact?.phone),
                )
            } else {
                s.invoice
            }
            s.copy(invoiceOpen = open, invoice = f, invoiceError = null, invoiceErrors = if (open) s.invoiceErrors else emptyMap())
        }
        persist()
    }

    fun editInvoice(field: String, change: (InvoiceForm) -> InvoiceForm) {
        if (_ui.value.invoiceSending) return
        _ui.update { it.copy(invoice = change(it.invoice), invoiceErrors = it.invoiceErrors - field, invoiceError = null) }
        persist()
    }

    fun submitInvoice() {
        val s = _ui.value
        if (s.invoiceSending) return
        val errors = ConfirmationRules.validate(s.invoice)
        if (errors.isNotEmpty()) {
            _ui.update { it.copy(invoiceErrors = errors) }
            return
        }
        _ui.update { it.copy(invoiceSending = true, invoiceError = null) }
        viewModelScope.launch {
            try {
                repo.requestInvoice(ConfirmationRules.request(orderId, s.invoice))
                _ui.update { it.copy(invoiceSending = false, invoiceOpen = false, invoice = InvoiceForm()) }
                persist()
                _messages.send("Đã gửi yêu cầu hóa đơn")
                load()
            } catch (e: ApiException.Network) {
                // `request-invoice` không tự gửi lặp: chưa gửi → gửi lại được; có thể đã gửi → báo "chưa rõ", tải lại đơn rồi mới gửi lại.
                val msg = if (e.sent) {
                    "Chưa rõ yêu cầu hóa đơn đã được ghi nhận hay chưa. Tải lại đơn để kiểm tra trước khi gửi lại."
                } else {
                    NOT_SENT_WRITE_MESSAGE
                }
                _ui.update { it.copy(invoiceSending = false, invoiceError = msg) }
            } catch (e: ApiException) {
                _ui.update { it.copy(invoiceSending = false, invoiceError = e.message) }
            }
        }
    }

    private fun persist() {
        val s = _ui.value
        saved[KEY_FORM] = ApiJson.encodeToString(InvoiceForm.serializer(), s.invoice)
        saved[KEY_OPEN] = s.invoiceOpen
    }

    companion object {
        private const val KEY_FORM = "invoice_form"
        private const val KEY_OPEN = "invoice_open"
        private const val HOLD_REFETCH_MS = 3_000L

        /** `order-info` trả `"+" + Area + Phone` = `"++84912…"` → `+84 912…`. */
        fun cleanPhone(raw: String?): String {
            val t = raw?.trim().orEmpty()
            if (t.isEmpty()) return ""
            val digits = t.trimStart('+')
            return if (digits.startsWith("84") && t.startsWith("+")) "+84 ${digits.removePrefix("84")}" else t
        }
    }
}
