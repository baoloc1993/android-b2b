package com.example.b2b.feature.payment

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.feature.payment.domain.PaymentRules

/** Kết quả S17 gửi về S16 / S18. */
enum class OnePayOutcome { SUCCESS, FAILED, LEFT }

data class OnePayUi(val loading: Boolean = true, val error: Boolean = false)

/**
 * S17 — giữ **một** WebView qua xoay màn hình (bọc [MutableContextWrapper], đổi context sang Activity mới)
 * để không tải lại trang OnePay. Không JS bridge, không chép cookie phiên app (DECISIONS 2026-09-30).
 */
@HiltViewModel
class OnePayViewModel @Inject constructor(saved: SavedStateHandle) : ViewModel() {
    val url: String = checkNotNull(saved.get<String>("url"))

    private val _ui = MutableStateFlow(OnePayUi())
    val ui: StateFlow<OnePayUi> = _ui.asStateFlow()

    private val _outcome = Channel<OnePayOutcome>(Channel.CONFLATED)
    val outcome = _outcome.receiveAsFlow()

    private var wrapper: MutableContextWrapper? = null
    private var webView: WebView? = null
    private var finished = false

    /** Bản debug (dogfood với server giả) cho thêm host cục bộ; bản release chỉ https tới host tin cậy. */
    private var allowLocal = false

    @SuppressLint("SetJavaScriptEnabled")
    fun webView(context: Context): WebView {
        val existing = webView
        if (existing != null) {
            wrapper?.baseContext = context
            (existing.parent as? ViewGroup)?.removeView(existing)
            return existing
        }
        val w = MutableContextWrapper(context)
        wrapper = w
        allowLocal = (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        return WebView(w).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            settings.javaScriptEnabled = true // trang OnePay cần JS
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = check(request.url.toString())

                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    if (check(url.orEmpty())) {
                        view.stopLoading()
                        return
                    }
                    _ui.value = OnePayUi(loading = true)
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    if (!_ui.value.error) _ui.value = OnePayUi(loading = false)
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame && !finished) _ui.value = OnePayUi(loading = false, error = true)
                }
            }
            // Không tải URL ngoài allowlist (BE trả link lạ → khuôn lỗi, không mở).
            if (PaymentRules.isTrustedUrl(this@OnePayViewModel.url, allowLocal)) {
                loadUrl(this@OnePayViewModel.url)
            } else {
                _ui.value = OnePayUi(loading = false, error = true)
            }
            webView = this
        }
    }

    /** Path chứa `/flights/confirmation/` → thành công, `/flights/payment/` → thất bại; không tin query `vpc_*`. */
    private fun check(url: String): Boolean {
        if (finished) return true
        val out = when {
            PaymentRules.isConfirmationUrl(url, allowLocal) -> OnePayOutcome.SUCCESS
            PaymentRules.isPaymentUrl(url, allowLocal) -> OnePayOutcome.FAILED
            // Điều hướng sang host ngoài allowlist: chặn, báo lỗi (không theo link lạ).
            url.isNotBlank() && !url.startsWith("about:") && !PaymentRules.isTrustedUrl(url, allowLocal) -> {
                _ui.value = OnePayUi(loading = false, error = true)
                return true
            }
            else -> return false
        }
        finish(out)
        return true
    }

    fun finish(out: OnePayOutcome) {
        if (finished) return
        finished = true
        _outcome.trySend(out)
    }

    fun retry() {
        _ui.value = OnePayUi(loading = true)
        webView?.let { if (it.url.isNullOrBlank()) it.loadUrl(this.url) else it.reload() }
    }

    override fun onCleared() {
        webView?.apply {
            stopLoading()
            (parent as? ViewGroup)?.removeView(this)
            destroy()
        }
        webView = null
        wrapper = null
    }
}

/** S17 Thanh toán OnePay (AC-6). */
@Composable
fun OnePayScreen(vm: OnePayViewModel, onOutcome: (OnePayOutcome) -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var askLeave by rememberSaveable { mutableStateOf(false) }
    // Đã có ít nhất một trang tải xong → các lần điều hướng sau trong OnePay chỉ hiện thanh tiến trình, không phủ skeleton.
    var everLoaded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ui.loading, ui.error) { if (!ui.loading || ui.error) everLoaded = true }
    LaunchedEffect(vm) { vm.outcome.collect(onOutcome) }
    BackHandler { askLeave = true }

    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar("Thanh toán OnePay", "‹", "Rời trang thanh toán", { askLeave = true })
        if (ui.loading && !ui.error) {
            LinearProgressIndicator(
                Modifier.fillMaxWidth(),
                color = AppColors.Primary,
                trackColor = AppColors.Divider
            )
        }
        // clipToBounds: WebView tăng tốc phần cứng từng vẽ tràn lên thanh tiêu đề (dogfood vòng 3, emulator).
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            val ctx = LocalContext.current
            AndroidView(factory = { vm.webView(ctx) }, modifier = Modifier.fillMaxSize().clipToBounds())
            // Trang OnePay đầu tiên chưa vẽ: khuôn skeleton + "Đang tải…" thay cho khoảng trắng 3–4 giây (AC-5).
            if (ui.loading && !ui.error && !everLoaded) {
                Column(
                    Modifier.fillMaxSize().background(AppColors.Bg).padding(AppSpace.Md),
                    verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
                ) {
                    Text("Đang tải trang thanh toán…", fontSize = AppType.Sm, color = AppColors.TextMuted)
                    SkeletonBox(Modifier.fillMaxWidth().height(96.dp))
                    SkeletonBox(Modifier.fillMaxWidth().height(200.dp))
                    SkeletonBox(Modifier.fillMaxWidth().height(56.dp))
                }
            }
            if (ui.error) {
                Box(Modifier.fillMaxSize().background(AppColors.Bg)) {
                    NetworkErrorPanel(onRetry = vm::retry, title = "Không tải được trang thanh toán")
                }
            }
        }
    }

    if (askLeave) {
        AppConfirmDialog(
            title = "Rời trang thanh toán?",
            message = "Nếu bạn đã thanh toán xong, hệ thống sẽ kiểm tra lại trạng thái đơn khi quay về.",
            confirmLabel = "Rời",
            dismissLabel = "Ở lại",
            onConfirm = {
                askLeave = false
                vm.finish(OnePayOutcome.LEFT)
            },
            onDismiss = { askLeave = false },
        )
    }
}
