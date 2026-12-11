package com.example.b2b.feature.ticket

import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.ServerErrorPanel
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.NOT_SENT_WRITE_MESSAGE

enum class SendMode { RESEND, BOOKING }

data class TicketUi(
    val load: TicketLoad = TicketLoad.Loading,
    val sheet: SendMode? = null,
    val email: String = "",
    val sending: Boolean = false,
    val sendError: String? = null,
)

/** S20 Vé điện tử (AC-8). */
@HiltViewModel
class ETicketViewModel @Inject constructor(
    private val repo: TicketRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    val orderId: Long = checkNotNull(saved.get<Long>("orderId"))

    private val _ui =
        MutableStateFlow(
            TicketUi(
                email = saved.get<String>(KEY_EMAIL).orEmpty(),
                sheet = saved.get<String>(KEY_SHEET)?.let {
                    runCatching { SendMode.valueOf(it) }.getOrNull()
                }
            )
        )
    val ui: StateFlow<TicketUi> = _ui.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    init {
        load()
    }

    fun load() {
        _ui.update { it.copy(load = TicketLoad.Loading) }
        viewModelScope.launch {
            val r = try {
                repo.load(orderId)
            } catch (e: ApiException) {
                TicketLoad.Failed
            }
            _ui.update { it.copy(load = r) }
        }
    }

    /** Email liên hệ của đơn (S18 truyền sang) — điền sẵn tấm gửi (dogfood newbie vòng 3). */
    val contactEmail: String = saved.get<String>("contactEmail").orEmpty()

    fun openSheet(mode: SendMode?) {
        if (_ui.value.sending) return
        _ui.update { it.copy(sheet = mode, sendError = null, email = if (mode == null) "" else it.email.ifBlank { contactEmail }) }
        saved[KEY_SHEET] = mode?.name
        saved[KEY_EMAIL] = _ui.value.email
    }

    fun setEmail(v: String) {
        _ui.update { it.copy(email = v, sendError = null) }
        saved[KEY_EMAIL] = v
    }

    fun send() {
        val s = _ui.value
        val mode = s.sheet ?: return
        if (s.sending) return
        val emails = TicketRules.parseEmails(s.email)
        when {
            emails == null -> return _ui.update { it.copy(sendError = "Email không hợp lệ") }
            mode == SendMode.BOOKING && emails.isEmpty() -> return _ui.update { it.copy(sendError = "Vui lòng nhập ít nhất một email") }
            mode == SendMode.RESEND && emails.size > 1 -> return _ui.update { it.copy(sendError = "Chỉ nhập một email") }
        }
        _ui.update { it.copy(sending = true, sendError = null) }
        viewModelScope.launch {
            try {
                val to = (emails ?: emptyList()).ifEmpty { listOfNotNull(contactEmail.takeIf { it.isNotBlank() }) }.joinToString(", ")
                if (mode == SendMode.RESEND) repo.resend(orderId, emails!!.firstOrNull()) else repo.sendBookingEmail(orderId, emails!!)
                val msg = if (mode == SendMode.RESEND) {
                    "Đã yêu cầu gửi lại vé điện tử" + (if (to.isNotBlank()) " tới $to" else "") + "."
                } else {
                    "Đã gửi email đặt chỗ tới $to."
                }
                _ui.update { it.copy(sending = false, sheet = null, email = "") }
                saved[KEY_SHEET] = null
                saved[KEY_EMAIL] = ""
                _messages.send(msg)
            } catch (e: ApiException.Network) {
                // Gửi email là lệnh ghi (không tự gửi lại): chưa rời máy → "không có mạng", gửi lại được; có thể đã gửi → "chưa rõ" (AC-6).
                val msg = if (e.sent) {
                    "Chưa rõ email đã được gửi hay chưa. Hỏi khách kiểm tra hộp thư (kể cả thư rác) trước khi gửi lại."
                } else {
                    NOT_SENT_WRITE_MESSAGE
                }
                _ui.update { it.copy(sending = false, sendError = msg) }
            } catch (e: ApiException.Server) {
                _ui.update { it.copy(sending = false, sendError = e.detail?.takeIf { d -> d.isNotBlank() } ?: e.message) }
            } catch (e: ApiException) {
                _ui.update { it.copy(sending = false, sendError = e.message) }
            }
        }
    }

    private companion object {
        const val KEY_EMAIL = "send_email"
        const val KEY_SHEET = "send_sheet"
    }
}

@Composable
fun ETicketScreen(vm: ETicketViewModel, onBack: () -> Unit, onMessage: (String) -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(vm) { vm.messages.collect(onMessage) }
    val code = (ui.load as? TicketLoad.Ready)?.ticket?.eticketCode

    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar("Vé điện tử", "‹", "Quay lại", onBack)
        Row(
            Modifier.fillMaxWidth().background(AppColors.Surface).padding(start = AppSpace.Md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                listOfNotNull("DH${vm.orderId}", code?.takeIf { it.isNotBlank() }).joinToString(" · "),
                modifier = Modifier.padding(vertical = AppSpace.Xs),
                fontSize = AppType.Sm,
                color = AppColors.TextMuted,
            )
            // Mã vé điện tử (ET…) là chữ chuyên ngành: ⓘ giải nghĩa cạnh dòng mã (AC-6).
            if (!code.isNullOrBlank()) InfoHint("ET")
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (val l = ui.load) {
                TicketLoad.Loading -> Column(Modifier.padding(AppSpace.Md), verticalArrangement = Arrangement.spacedBy(AppSpace.Md)) {
                    Text("Đang tải…", fontSize = AppType.Sm, color = AppColors.TextMuted)
                    SkeletonBox(Modifier.fillMaxWidth().height(320.dp))
                }
                is TicketLoad.Ready -> TicketHtml(l.ticket.html.orEmpty())
                TicketLoad.NotIssued -> EmptyPanel(
                    "Vé điện tử chưa được xuất cho đơn hàng này",
                    "Bạn vẫn có thể gửi email thông tin đặt chỗ cho khách.",
                    actionLabel = "Tải lại",
                    onAction = vm::load,
                )
                is TicketLoad.Forbidden -> ForbiddenPanel(onBack = onBack, functionCode = l.code)
                // Mất mạng và lỗi máy chủ hai khuôn khác nhau — 5xx không bao giờ bảo "kiểm tra mạng" (AC-6).
                TicketLoad.Failed -> NetworkErrorPanel(onRetry = vm::load, title = "Không tải được vé điện tử")
                TicketLoad.ServerError -> ServerErrorPanel(onRetry = vm::load, title = "Đã xảy ra lỗi khi tải vé điện tử")
            }
        }
        if (ui.load is TicketLoad.Ready || ui.load == TicketLoad.NotIssued) {
            // Hai nút xếp dọc, mỗi nút cả bề ngang — xếp ngang thì máy nhỏ chữ to xuống 2 dòng (dogfood mobile vòng 3).
            Column(
                Modifier.fillMaxWidth().background(AppColors.Surface).padding(AppSpace.Md),
                verticalArrangement = Arrangement.spacedBy(AppSpace.Sm)
            ) {
                if (ui.load is TicketLoad.Ready) {
                    TicketButton(
                        "Gửi lại vé điện tử",
                        { vm.openSheet(SendMode.RESEND) },
                        Modifier.fillMaxWidth()
                    )
                }
                TicketButton("Gửi email đặt chỗ", { vm.openSheet(SendMode.BOOKING) }, Modifier.fillMaxWidth())
            }
        }
    }

    ui.sheet?.let { mode ->
        AppBottomSheet(
            title = if (mode == SendMode.RESEND) "Gửi lại vé điện tử" else "Gửi email đặt chỗ",
            onDismiss = { vm.openSheet(null) },
            footer = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                    PrimaryButton("Gửi", vm::send, loading = ui.sending, loadingText = "Đang gửi...")
                }
            },
        ) {
            if (mode == SendMode.RESEND) {
                AppTextField(
                    "Email nhận vé",
                    ui.email,
                    vm::setEmail,
                    placeholder = "Để trống = email liên hệ của đơn",
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Done,
                    clearable = true,
                    error = ui.sendError
                )
            } else {
                AppTextField(
                    "Email nhận (nhiều email cách nhau dấu phẩy) *",
                    ui.email,
                    vm::setEmail,
                    placeholder = "a@congty.vn, b@congty.vn",
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Done,
                    clearable = true,
                    error = ui.sendError
                )
            }
            Box(Modifier.height(AppSpace.Sm))
        }
    }
}

/** HTML vé của BE trong WebView: tắt JavaScript, chặn mọi điều hướng, phóng to được. */
@Composable
private fun TicketHtml(html: String) {
    // Cỡ chữ hệ thống (AC-2): WebView không tự theo `fontScale` — đặt `textZoom` theo nó; lề trái / phải 16dp quanh vé.
    val fontScale = LocalConfiguration.current.fontScale
    val loaded = remember(html) { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(AppColors.Surface)) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true

                        override fun onPageFinished(view: WebView, url: String?) {
                            loaded.value = true
                        }
                    }
                    loadDataWithBaseURL("https://b2b.example.com/", html, "text/html", "utf-8", null)
                }
            },
            update = { it.settings.textZoom = (fontScale * 100).toInt().coerceIn(80, 250) },
            modifier = Modifier.fillMaxSize().clipToBounds().padding(horizontal = AppSpace.Md),
        )
        // WebView đang dựng vé: khuôn skeleton + "Đang tải…" thay cho nền trắng (AC-5).
        if (!loaded.value) {
            Column(
                Modifier.fillMaxSize().background(AppColors.Bg).padding(AppSpace.Md),
                verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
            ) {
                Text("Đang tải…", fontSize = AppType.Sm, color = AppColors.TextMuted)
                SkeletonBox(Modifier.fillMaxWidth().height(320.dp))
            }
        }
    }
}

/** web: nút viền `py-3 rounded-xl border text-sm font-semibold` (kiểu nút phụ của trang xác nhận) — cao 46, bo 12, chữ 14 / 600. */
@Composable
private fun TicketButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp) // web: rounded-xl
    Box(
        modifier
            .height(46.dp)
            .background(androidx.compose.ui.graphics.Color.White, shape)
            .border(1.dp, androidx.compose.ui.graphics.Color(0xFFD1D5DB), shape) // web: border-gray-300
            .clip(shape)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = 14.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            color = androidx.compose.ui.graphics.Color(0xFF374151)
        )
    }
}
