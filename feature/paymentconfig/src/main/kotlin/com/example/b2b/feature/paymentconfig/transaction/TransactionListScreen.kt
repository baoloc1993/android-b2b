package com.example.b2b.feature.paymentconfig.transaction

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.ChipRow
import com.example.b2b.core.designsystem.DateRangePickerSheet
import com.example.b2b.core.designsystem.DmyDate
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.LoadMoreEffect
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.PagingFooter
import com.example.b2b.core.designsystem.PickerSheet
import com.example.b2b.core.designsystem.RowTitle
import com.example.b2b.core.designsystem.SearchBox
import com.example.b2b.core.designsystem.SkeletonList
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.StatTile
import com.example.b2b.core.designsystem.StatTilesRow
import com.example.b2b.core.designsystem.scrollHeadWithList
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.loadable
import com.example.b2b.feature.paymentconfig.data.PaymentConfigRepository
import com.example.b2b.feature.paymentconfig.data.TransactionDto
import com.example.b2b.feature.paymentconfig.data.TransactionSummaryDto
import com.example.b2b.feature.paymentconfig.domain.PaymentCatalogs
import com.example.b2b.feature.paymentconfig.domain.TransactionRules
import com.example.b2b.feature.paymentconfig.gateway.mapNothing
import com.example.b2b.feature.paymentconfig.ui.RootTopBar
import com.example.b2b.feature.paymentconfig.ui.errorItem

data class TransactionListUi(
    val keyword: String = "",
    val status: String? = null,
    val method: String? = null,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val load: Loadable<Unit> = Loadable.Loading,
    val rows: List<TransactionDto> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val summary: TransactionSummaryDto? = null,
    val loadingMore: Boolean = false,
    val moreError: Boolean = false,
    val refreshing: Boolean = false,
    val dateSheet: Boolean = false,
    val methodSheet: Boolean = false,
) {
    val hasMore: Boolean get() = rows.size < total
    val filtered: Boolean get() = keyword.isNotBlank() || status != null || method != null || from != null || to != null
}

/** S50 Lịch sử giao dịch thanh toán (AC-16). Bộ lọc + từ khoá giữ trong `SavedStateHandle`. */
@HiltViewModel
class TransactionListViewModel @Inject constructor(
    private val repo: PaymentConfigRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(
        TransactionListUi(
            keyword = saved.get<String>(K_KEYWORD).orEmpty(),
            status = saved.get<String>(K_STATUS),
            method = saved.get<String>(K_METHOD),
            from = saved.get<String>(K_FROM)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            to = saved.get<String>(K_TO)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        ),
    )
    val ui: StateFlow<TransactionListUi> = _ui.asStateFlow()
    private var listJob: Job? = null

    init {
        reload()
    }

    private fun persist() {
        val s = _ui.value
        saved[K_KEYWORD] = s.keyword
        saved[K_STATUS] = s.status
        saved[K_METHOD] = s.method
        saved[K_FROM] = s.from?.toString()
        saved[K_TO] = s.to?.toString()
    }

    /** Tải trang 1; [debounce] = đang gõ tìm (dừng 300 ms, huỷ lệnh cũ — kết quả muộn bị bỏ vì job đã huỷ). */
    fun reload(pull: Boolean = false, debounce: Boolean = false) {
        listJob?.cancel()
        _ui.update {
            if (pull && it.load is Loadable.Ready) {
                it.copy(refreshing = true, moreError = false)
            } else {
                it.copy(load = Loadable.Loading, rows = emptyList(), page = 0, total = 0, moreError = false)
            }
        }
        listJob = viewModelScope.launch {
            if (debounce) delay(SEARCH_DEBOUNCE_MS)
            val s = _ui.value
            when (val r = loadable { repo.transactions(s.from, s.to, s.status, s.method, s.keyword, 1) }) {
                is Loadable.Ready -> _ui.update {
                    it.copy(
                        load = Loadable.Ready(Unit),
                        rows = r.value.rows,
                        total = r.value.total,
                        page = 1,
                        summary = r.value.summary,
                        refreshing = false,
                    )
                }
                else -> _ui.update { if (it.refreshing) it.copy(refreshing = false) else it.copy(load = r.mapNothing()) }
            }
        }
    }

    fun loadMore() {
        val s = _ui.value
        if (s.load !is Loadable.Ready || s.loadingMore || !s.hasMore || s.moreError || s.refreshing) return
        _ui.update { it.copy(loadingMore = true) }
        listJob = viewModelScope.launch {
            when (val r = loadable { repo.transactions(s.from, s.to, s.status, s.method, s.keyword, s.page + 1) }) {
                is Loadable.Ready -> _ui.update {
                    val known = it.rows.map { t -> t.id }.toSet()
                    val fresh = r.value.rows.filter { t -> t.id !in known }
                    it.copy(rows = it.rows + fresh, total = r.value.total, page = s.page + 1, loadingMore = false)
                }
                else -> _ui.update { it.copy(loadingMore = false, moreError = true) }
            }
        }
    }

    fun retryMore() {
        _ui.update { it.copy(moreError = false) }
        loadMore()
    }

    fun setKeyword(text: String) {
        if (text == _ui.value.keyword) return
        _ui.update { it.copy(keyword = text) }
        persist()
        reload(debounce = true)
    }

    fun setStatus(s: String?) {
        _ui.update { it.copy(status = s) }
        persist()
        reload()
    }

    fun openMethods(open: Boolean) = _ui.update { it.copy(methodSheet = open) }

    fun setMethod(m: String?) {
        _ui.update { it.copy(method = m, methodSheet = false) }
        persist()
        reload()
    }

    fun openDates(open: Boolean) = _ui.update { it.copy(dateSheet = open) }

    fun setDates(from: LocalDate?, to: LocalDate?) {
        _ui.update { it.copy(from = from, to = to, dateSheet = false) }
        persist()
        reload()
    }

    private companion object {
        const val K_KEYWORD = "tx_keyword"
        const val K_STATUS = "tx_status"
        const val K_METHOD = "tx_method"
        const val K_FROM = "tx_from"
        const val K_TO = "tx_to"
        const val SEARCH_DEBOUNCE_MS = 300L
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionListScreen(vm: TransactionListViewModel, onOpenMenu: (() -> Unit)?, onBack: () -> Unit, onOpen: (id: Long) -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    LoadMoreEffect(listState, vm::loadMore)

    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        RootTopBar("Lịch sử giao dịch", onOpenMenu, onBack)
        if (ui.load is Loadable.Forbidden) {
            ForbiddenPanel(onBack = onBack, functionCode = (ui.load as Loadable.Forbidden).code ?: "FINANCE_PAYMENT")
            return@Column
        }
        // Đầu danh sách (số liệu + ô tìm + chip): dọc → ghim trên; xoay ngang → cuộn theo danh sách (vòng 7 AC-2).
        val compact = scrollHeadWithList()
        val head: @Composable () -> Unit = {
            val sum = ui.summary
            val loading = ui.load is Loadable.Loading
            StatTilesRow(
                listOf(
                    StatTile(
                        "Tổng đã thanh toán",
                        if (loading) null else sum?.let { TransactionRules.money(it.totalPaidAmount, "VND") } ?: "—",
                        AppColors.Success,
                    ),
                    StatTile("Giao dịch thành công", if (loading) null else sum?.successCount?.toString() ?: "—", AppColors.Primary),
                    StatTile("Chờ thanh toán", if (loading) null else sum?.pendingCount?.toString() ?: "—", AppColors.Warning),
                    StatTile("Lỗi kết nối", if (loading) null else sum?.errorCount?.toString() ?: "—", AppColors.Danger),
                ),
            )
            SearchBox(ui.keyword, vm::setKeyword, "Mã đơn hàng")
            ChipRow {
                AppChip("Trạng thái TT: Tất cả", ui.status == null, { vm.setStatus(null) })
                PaymentCatalogs.TX_STATUSES.forEach { (code, label) -> AppChip(label, ui.status == code, { vm.setStatus(code) }) }
            }
            ChipRow {
                AppChip(ui.method?.let { "Phương thức TT: $it" } ?: "Phương thức TT", ui.method != null, { vm.openMethods(true) })
                AppChip(DmyDate.rangeLabel("Ngày TT", ui.from, ui.to), ui.from != null || ui.to != null, { vm.openDates(true) })
            }
        }
        if (!compact) head()
        PullToRefreshBox(ui.refreshing, { vm.reload(pull = true) }, Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                if (compact) item("head") { head() }
                when (val l = ui.load) {
                    Loadable.Loading -> item("load") { SkeletonList() }
                    is Loadable.Failed, Loadable.NotFound ->
                        errorItem("Không tải được lịch sử giao dịch", (l as? Loadable.Failed)?.network == true, vm::reload)
                    is Loadable.Forbidden -> Unit
                    is Loadable.Ready -> if (ui.rows.isEmpty()) {
                        item("empty") {
                            EmptyPanel(
                                if (ui.filtered) "Không tìm thấy giao dịch khớp với bộ lọc." else "Chưa có giao dịch thanh toán nào.",
                                null,
                            )
                        }
                    } else {
                        items(ui.rows, key = { it.id }) { t -> TransactionRow(t) { onOpen(t.id) } }
                        item { PagingFooter(ui.loadingMore, ui.moreError, ui.hasMore, "Đã hiện hết giao dịch", vm::retryMore) }
                    }
                }
            }
        }
    }
    if (ui.methodSheet) {
        PickerSheet(
            title = "Phương thức",
            options = PaymentCatalogs.TX_METHODS,
            label = { it },
            selected = { it == ui.method },
            onPick = vm::setMethod,
            onDismiss = { vm.openMethods(false) },
            allLabel = "Tất cả",
        )
    }
    if (ui.dateSheet) DateRangePickerSheet("Ngày thanh toán", ui.from, ui.to, vm::setDates, { vm.openDates(false) })
}

/** Dòng S50: DH{mã} + trạng thái · đã TT + loại tiền · cổng · phương thức · ngày TT · liên hệ. */
@Composable
private fun TransactionRow(t: TransactionDto, onClick: () -> Unit) {
    ListRow(onClick = onClick) {
        RowTitle("DH${t.orderCode.orEmpty()}") {
            t.status?.takeIf { it.isNotBlank() }?.let { AppTag(it, kind = TransactionRules.kind(it)) }
        }
        Row {
            MutedText("Đã TT ", maxLines = 1)
            Text(
                TransactionRules.money(t.totalPaid, t.currency),
                fontSize = AppType.Base,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Text
            )
        }
        MutedText(listOfNotNull(t.gatewayName, t.paymentMethod).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "—" })
        Row {
            MutedText(t.contactName.orEmpty().ifBlank { "—" }, Modifier.weight(1f), maxLines = 1)
            MutedText(t.paymentDate.orEmpty())
        }
    }
}
