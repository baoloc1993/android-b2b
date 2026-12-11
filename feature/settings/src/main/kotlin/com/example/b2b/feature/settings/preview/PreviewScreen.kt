package com.example.b2b.feature.settings.preview

import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.ChipRow
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.NoticeBanner
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.network.Loadable
import com.example.b2b.feature.settings.data.SettingsRepository
import com.example.b2b.feature.settings.domain.TemplateRules
import com.example.b2b.feature.settings.ui.LoadableStates
import com.example.b2b.feature.settings.ui.map

/** Nội dung xem trước: HTML, hoặc mẫu vé tuỳ chỉnh (không xem được trên app). */
sealed interface PreviewContent {
    data class Html(val html: String) : PreviewContent

    data object CustomTicket : PreviewContent
}

data class PreviewUi(val load: Loadable<PreviewContent> = Loadable.Loading, val emailType: String = TemplateRules.EMAIL_TYPES.first().value)

/** S64 Xem trước (AC-9 / AC-10). `kind` = "ticket" (TemplateHtml tĩnh) | "email" (`preview?emailType&format`). Không cache. */
@HiltViewModel
class PreviewViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    val kind: String = saved.get<String>("kind") ?: "ticket"
    val template: String = saved.get<String>("template").orEmpty()
    val name: String = saved.get<String>("name").orEmpty()
    private val format: String = saved.get<String>("format") ?: "PDF"
    private val _ui = MutableStateFlow(PreviewUi(emailType = saved.get<String>(K_TYPE) ?: TemplateRules.EMAIL_TYPES.first().value))
    val ui: StateFlow<PreviewUi> = _ui.asStateFlow()
    private var job: Job? = null

    init {
        load()
    }

    fun load() {
        job?.cancel()
        _ui.update { it.copy(load = Loadable.Loading) }
        job = viewModelScope.launch {
            val r: Loadable<PreviewContent> = if (kind == "email") {
                when (val h = repo.emailPreview(_ui.value.emailType, format)) {
                    is Loadable.Ready -> Loadable.Ready(PreviewContent.Html(h.value))
                    else -> h.map()
                }
            } else {
                when (val t = repo.ticketTemplates()) {
                    is Loadable.Ready -> {
                        val tpl = t.value.firstOrNull { it.templateType == template }
                        when {
                            tpl == null -> Loadable.NotFound
                            tpl.isCustom || tpl.templateHtml.isNullOrBlank() -> Loadable.Ready(PreviewContent.CustomTicket)
                            else -> Loadable.Ready(PreviewContent.Html(tpl.templateHtml))
                        }
                    }
                    else -> t.map()
                }
            }
            _ui.update { it.copy(load = r) }
        }
    }

    fun setEmailType(type: String) {
        if (type == _ui.value.emailType) return
        _ui.update { it.copy(emailType = type) }
        saved[K_TYPE] = type
        load()
    }

    private companion object {
        const val K_TYPE = "pv_type"
    }
}

@Composable
fun PreviewScreen(vm: PreviewViewModel, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar("Xem trước", "‹", "Quay lại", onBack)
        if (vm.name.isNotBlank()) {
            MutedText(
                vm.name,
                Modifier.fillMaxWidth().background(AppColors.Surface).padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs)
            )
        }
        if (vm.kind == "email") {
            ChipRow(Modifier.padding(top = AppSpace.Sm)) {
                TemplateRules.EMAIL_TYPES.forEach { t -> AppChip(t.label, t.value == ui.emailType, { vm.setEmailType(t.value) }) }
            }
        } else {
            NoticeBanner("Bản xem trước mẫu, chưa áp cấu hình của đại lý.", Modifier.padding(AppSpace.Sm))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LoadableStates(
                load = ui.load,
                failTitle = "Không tải được bản xem trước",
                // Máy chủ không có HTML xem trước cho mẫu này (web dựng bản xem trước ngay trên trình duyệt, không dùng HTML đó — vòng 8 AC-5).
                notFound = if (vm.kind == "email") "Không tìm thấy mẫu." else "Mẫu này chưa có bản xem trước từ máy chủ.",
                onRetry = vm::load,
                onBack = onBack,
                forbiddenCode = if (vm.kind == "email") "EMAIL_CONFIG" else "ETICKET_CONFIG",
            ) { c ->
                when (c) {
                    PreviewContent.CustomTicket -> NoticeBanner(
                        "Mẫu tùy chỉnh chưa xem trước được trên app.",
                        Modifier.padding(AppSpace.Md),
                        warning = true
                    )
                    is PreviewContent.Html -> HtmlView(c.html)
                }
            }
        }
    }
}

/**
 * WebView tắt JavaScript, chặn mọi điều hướng (link ngoài), phóng to được (`ARCHITECTURE.md §6` "Xem trước (S64)") — như S20.
 * `clipToBounds`: thiếu nó WebView vẽ tràn đè thanh tiêu đề + dải ghi chú (dogfood meta vòng 6). [key] đổi → WebView mới.
 */
@Composable
private fun HtmlView(html: String) {
    androidx.compose.runtime.key(html) {
        // Vòng 7 AC-5: WebView dựng HTML mất vài giây (trắng) → phủ skeleton + "Đang tải…" tới khi trang tải xong.
        var loading by remember { mutableStateOf(true) }
        Box(Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize().clipToBounds().background(AppColors.Surface),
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
                                loading = false
                            }
                        }
                        loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                    }
                },
            )
            if (loading) {
                Column(
                    Modifier.fillMaxSize().background(AppColors.Surface).padding(AppSpace.Md),
                    verticalArrangement = Arrangement.spacedBy(AppSpace.Sm),
                ) {
                    MutedText("Đang tải bản xem trước…")
                    SkeletonBox(Modifier.fillMaxWidth().height(96.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.7f).height(AppSpace.Md))
                    repeat(4) { SkeletonBox(Modifier.fillMaxWidth().height(AppSpace.Lg)) }
                }
            }
        }
    }
}
