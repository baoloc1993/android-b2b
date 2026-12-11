package com.example.b2b.feature.settings.pricing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.ActionBar
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.LoadMoreEffect
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.PagingFooter
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.PullableBox
import com.example.b2b.core.designsystem.RowTitle
import com.example.b2b.core.designsystem.SearchBox
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTabs
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.StatusTag
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.network.Loadable
import com.example.b2b.feature.settings.data.PolicyDto
import com.example.b2b.feature.settings.data.SettingsRepository
import com.example.b2b.feature.settings.domain.PricingRules
import com.example.b2b.feature.settings.ui.CollapsibleHeader
import com.example.b2b.feature.settings.ui.LoadableStates
import com.example.b2b.feature.settings.ui.map

data class PolicyListUi(
    val kind: String = PricingRules.SERVICE,
    val keyword: String = "",
    val load: Loadable<Unit> = Loadable.Loading,
    val rows: List<PolicyDto> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val loadingMore: Boolean = false,
    val moreError: Boolean = false,
    val refreshing: Boolean = false,
    /** Kéo tải lại lỗi: giữ danh sách cũ + dải báo (dogfood edge vòng 6 — trước đây nuốt lỗi im lặng). */
    val refreshError: Boolean = false,
) {
    val hasMore: Boolean get() = rows.size < total
}

/** S60 Chính sách giá (AC-7): tab Phí dịch vụ / Phí NCC; tab + từ khoá trong `SavedStateHandle`. */
@HiltViewModel
class PolicyListViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(
        PolicyListUi(kind = saved.get<String>(K_KIND) ?: PricingRules.SERVICE, keyword = saved.get<String>(K_KEYWORD).orEmpty()),
    )
    val ui: StateFlow<PolicyListUi> = _ui.asStateFlow()
    private var job: Job? = null

    init {
        reload()
    }

    fun reload(pull: Boolean = false, debounce: Boolean = false) {
        job?.cancel()
        _ui.update {
            if (pull && it.load is Loadable.Ready) {
                it.copy(refreshing = true, moreError = false)
            } else {
                it.copy(load = Loadable.Loading, rows = emptyList(), page = 0, total = 0, moreError = false, loadingMore = false)
            }
        }
        job = viewModelScope.launch {
            if (debounce) delay(PricingRules.SEARCH_DEBOUNCE_MS)
            val (kind, kw) = _ui.value.let { it.kind to it.keyword }
            val r = repo.policies(kind, kw, 1)
            if (_ui.value.kind != kind || _ui.value.keyword != kw) return@launch
            _ui.update {
                when (r) {
                    is Loadable.Ready -> it.copy(
                        load = Loadable.Ready(Unit),
                        rows = r.value.rows, total = r.value.total, page = 1, refreshing = false, refreshError = false
                    )
                    else -> if (it.refreshing && r is Loadable.Failed) {
                        it.copy(refreshing = false, refreshError = true)
                    } else {
                        it.copy(load = r.map(), refreshing = false)
                    }
                }
            }
        }
    }

    fun loadMore() {
        val s = _ui.value
        if (s.load !is Loadable.Ready || s.loadingMore || !s.hasMore || s.moreError || s.refreshing) return
        _ui.update { it.copy(loadingMore = true) }
        job = viewModelScope.launch {
            val r = repo.policies(s.kind, s.keyword, s.page + 1)
            if (_ui.value.kind != s.kind || _ui.value.keyword != s.keyword) return@launch
            _ui.update {
                if (r is Loadable.Ready) {
                    val known = it.rows.map { p -> p.id }.toSet()
                    it.copy(
                        rows = it.rows + r.value.rows.filter { p -> p.id !in known },
                        total = r.value.total, page = s.page + 1, loadingMore = false
                    )
                } else {
                    it.copy(loadingMore = false, moreError = true)
                }
            }
        }
    }

    fun retryMore() {
        _ui.update { it.copy(moreError = false) }
        loadMore()
    }

    fun setKind(kind: String) {
        if (kind == _ui.value.kind) return
        _ui.update { it.copy(kind = kind) }
        saved[K_KIND] = kind
        reload()
    }

    fun setKeyword(text: String) {
        _ui.update { it.copy(keyword = text) }
        saved[K_KEYWORD] = text
        reload(debounce = true)
    }

    private companion object {
        const val K_KIND = "pl_kind"
        const val K_KEYWORD = "pl_keyword"
    }
}

private val TABS = listOf(PricingRules.SERVICE to "Phí dịch vụ", PricingRules.NCC to "Phí NCC")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PolicyListScreen(
    vm: PolicyListViewModel,
    canAdd: Boolean,
    onOpenMenu: (() -> Unit)?,
    onBack: (() -> Unit)?,
    onOpen: (id: Int, kind: String) -> Unit,
    onAdd: (kind: String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    LoadMoreEffect(listState, vm::loadMore)
    // Đổi tab / từ khoá → về đầu danh sách.
    LaunchedEffect(ui.kind, ui.keyword) { listState.scrollToItem(0) }
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        when {
            onOpenMenu != null -> AppTopBar("Chính sách giá", "☰", "Menu", onOpenMenu)
            onBack != null -> AppTopBar("Chính sách giá", "‹", "Quay lại", onBack)
            else -> AppTopBar("Chính sách giá", null, "", {})
        }
        AppTabs(TABS.map { it.second }, TABS.indexOfFirst { it.first == ui.kind }.coerceAtLeast(0), { vm.setKind(TABS[it].first) })
        // Vòng 7 AC-2: ngang (màn thấp) thì ô tìm thu lại khi danh sách đã cuộn khỏi đầu.
        CollapsibleHeader(collapsed = listState.canScrollBackward) { SearchBox(ui.keyword, vm::setKeyword, "Tên chính sách") }
        if (ui.refreshError) {
            ErrorStrip(
                "Không làm mới được danh sách — đang hiện dữ liệu cũ.",
                "Thử lại",
                { vm.reload(pull = true) },
                Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs),
            )
        }
        PullToRefreshBox(ui.refreshing, { vm.reload(pull = true) }, Modifier.weight(1f).fillMaxWidth()) {
            LoadableStates(
                load = ui.load,
                failTitle = "Không tải được chính sách giá",
                notFound = "Không tìm thấy chính sách.",
                onRetry = { vm.reload() },
                onBack = { onBack?.invoke() ?: onOpenMenu?.invoke() },
                forbiddenCode = "PRICE_POLICY",
            ) {
                if (ui.rows.isEmpty()) {
                    PullableBox {
                        when {
                            ui.keyword.isNotBlank() -> EmptyPanel("Không tìm thấy chính sách khớp với từ khoá.", null)
                            canAdd -> EmptyPanel(
                                PricingRules.emptyText(ui.kind),
                                null,
                                actionLabel = "Thêm chính sách",
                                onAction = { onAdd(ui.kind) }
                            )
                            else -> EmptyPanel(PricingRules.emptyText(ui.kind), null)
                        }
                    }
                } else {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        item { MutedText("${ui.total} chính sách", Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm)) }
                        items(ui.rows, key = { it.id }) { p -> PolicyRow(p, ui.kind == PricingRules.NCC) { onOpen(p.id, ui.kind) } }
                        item { PagingFooter(ui.loadingMore, ui.moreError, ui.hasMore, "Đã hiện hết chính sách", vm::retryMore) }
                    }
                }
            }
        }
        if (canAdd && ui.load is Loadable.Ready && !(ui.rows.isEmpty() && ui.keyword.isBlank())) {
            ActionBar { PrimaryButton("Thêm mới", { onAdd(ui.kind) }, Modifier.weight(1f)) }
        }
    }
}

/** Dòng chính sách: **tên** + Áp dụng / Không áp dụng · hệ thống · hiệu lực · (NCC) đối tác + huy hiệu · người tạo. */
@Composable
private fun PolicyRow(p: PolicyDto, ncc: Boolean, onClick: () -> Unit) {
    ListRow(onClick) {
        RowTitle(p.name.orEmpty()) {
            // "Áp dụng" xanh lá · "Không áp dụng" xám (web StatusCell — DECISIONS pha I vòng 7).
            StatusTag(if (p.status) "Áp dụng" else "Không áp dụng")
        }
        MutedText(PricingRules.systemLine(p.systemCode))
        MutedText(PricingRules.validityLine(p))
        if (ncc) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs),
                verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)
            ) {
                MutedText(PricingRules.partnerLine(p), Modifier.padding(end = AppSpace.Xs))
                AppTag(PricingRules.scopeBadge(p.partnerScope), kind = TagKind.Info)
            }
        }
        MutedText(PricingRules.createdLine(p))
        PricingRules.updatedLine(p)?.let { MutedText(it) }
    }
}
