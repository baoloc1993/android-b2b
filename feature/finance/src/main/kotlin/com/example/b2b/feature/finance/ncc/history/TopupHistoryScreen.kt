package com.example.b2b.feature.finance.ncc.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.ChipRow
import com.example.b2b.core.designsystem.DangerButton
import com.example.b2b.core.designsystem.DateRangePickerSheet
import com.example.b2b.core.designsystem.DmyDate
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.LabelValue
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.LoadMoreEffect
import com.example.b2b.core.designsystem.PagingFooter
import com.example.b2b.core.designsystem.PickerSheet
import com.example.b2b.core.designsystem.RowTitle
import com.example.b2b.core.designsystem.SearchBox
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.StatTile
import com.example.b2b.core.designsystem.StatTilesRow
import com.example.b2b.core.designsystem.scrollHeadWithList
import com.example.b2b.core.model.Money
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.NOT_SENT_WRITE_MESSAGE
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.forbiddenMessage
import com.example.b2b.feature.finance.ncc.data.NccRepository
import com.example.b2b.feature.finance.ncc.data.TopupHistoryFilter
import com.example.b2b.feature.finance.ncc.data.TopupHistoryRowDto
import com.example.b2b.feature.finance.ncc.data.TopupSummary
import com.example.b2b.feature.finance.ncc.domain.Page
import com.example.b2b.feature.finance.ncc.domain.PagedList
import com.example.b2b.feature.finance.ncc.domain.TopupRules
import com.example.b2b.feature.finance.ncc.domain.map
import com.example.b2b.feature.finance.ncc.ui.MetaLine
import com.example.b2b.feature.finance.ncc.ui.StatusTag
import com.example.b2b.feature.finance.ncc.ui.displayDateTime
import com.example.b2b.feature.finance.ncc.ui.loadItems

private val TYPES = listOf("Nạp tiền", "Rút tiền")
private val STATUSES = listOf("Thành công", "Chờ xử lý")

enum class HistorySheet { None, Type, Status, Dates }

data class TopupHistoryUi(
    val filter: TopupHistoryFilter = TopupHistoryFilter(),
    val summary: TopupSummary? = null,
    val sheet: HistorySheet = HistorySheet.None,
    val selected: TopupHistoryRowDto? = null,
    val confirmDelete: Boolean = false,
    val deleting: Boolean = false,
    val deleteError: String? = null,
)

/** S34 Lịch sử nạp tiền NCC (AC-6). Bộ lọc + từ khoá trong `SavedStateHandle`. */
@HiltViewModel
class TopupHistoryViewModel @Inject constructor(
    private val repo: NccRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(
        TopupHistoryUi(
            filter = TopupHistoryFilter(
                keyword = saved.get<String>(K_KEYWORD).orEmpty(),
                type = saved.get<String>(K_TYPE),
                status = saved.get<String>(K_STATUS),
                from = saved.get<String>(K_FROM)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                to = saved.get<String>(K_TO)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            ),
        ),
    )
    val ui: StateFlow<TopupHistoryUi> = _ui.asStateFlow()
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    val list = PagedList<TopupHistoryRowDto>(viewModelScope, { it.id ?: it.hashCode() }) { page ->
        repo.history(_ui.value.filter, page).map { r ->
            if (page == 1) _ui.update { it.copy(summary = r.summary) }
            Page(r.rows, r.total)
        }
    }

    init {
        list.reload()
    }

    private fun setFilter(f: TopupHistoryFilter, debounce: Boolean = false) {
        _ui.update { it.copy(filter = f, sheet = HistorySheet.None) }
        saved[K_KEYWORD] = f.keyword
        saved[K_TYPE] = f.type
        saved[K_STATUS] = f.status
        saved[K_FROM] = f.from?.toString()
        saved[K_TO] = f.to?.toString()
        list.reload(debounceMs = if (debounce) SEARCH_DEBOUNCE_MS else 0)
    }

    fun setKeyword(text: String) = setFilter(_ui.value.filter.copy(keyword = text), debounce = true)

    fun setType(type: String?) = setFilter(_ui.value.filter.copy(type = type))

    fun setStatus(status: String?) = setFilter(_ui.value.filter.copy(status = status))

    fun setDates(from: LocalDate?, to: LocalDate?) = setFilter(_ui.value.filter.copy(from = from, to = to))

    /** "Xóa bộ lọc" ở trạng thái rỗng khi đang lọc (vòng 11 AC-8). */
    fun clearFilters() = setFilter(TopupHistoryFilter())

    fun openSheet(s: HistorySheet) = _ui.update { it.copy(sheet = s) }

    fun select(row: TopupHistoryRowDto?) = _ui.update { it.copy(selected = row, confirmDelete = false, deleteError = null) }

    fun askDelete(open: Boolean) = _ui.update { it.copy(confirmDelete = open) }

    fun delete() {
        val s = _ui.value
        val id = s.selected?.id ?: return
        if (s.deleting) return
        _ui.update { it.copy(deleting = true, confirmDelete = false, deleteError = null) }
        viewModelScope.launch {
            val error = when (val r = repo.deleteTopup(id)) {
                is WriteResult.Ok -> null
                is WriteResult.Forbidden -> forbiddenMessage(r.code)
                is WriteResult.Rejected -> r.message
                WriteResult.Unknown -> "Chưa rõ giao dịch đã được xóa hay chưa. Tải lại để kiểm tra."
                WriteResult.NotSent -> NOT_SENT_WRITE_MESSAGE
                is WriteResult.ServerError -> NccRepository.DELETE_FAILED
            }
            if (error == null) {
                _ui.update { it.copy(deleting = false, selected = null) }
                _messages.send("Xóa giao dịch thành công!")
                list.reload()
            } else {
                _ui.update { it.copy(deleting = false, deleteError = error) }
            }
        }
    }

    private companion object {
        const val K_KEYWORD = "th_keyword"
        const val K_TYPE = "th_type"
        const val K_STATUS = "th_status"
        const val K_FROM = "th_from"
        const val K_TO = "th_to"
        const val SEARCH_DEBOUNCE_MS = 300L
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopupHistoryScreen(
    vm: TopupHistoryViewModel,
    canDelete: Boolean,
    navGlyph: String?,
    onNav: () -> Unit,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    onTopup: (() -> Unit)? = null,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val page by vm.list.state.collectAsStateWithLifecycle()
    LaunchedEffect(vm) { vm.messages.collect(onMessage) }
    val listState = rememberLazyListState()
    LoadMoreEffect(listState, vm.list::loadMore)
    val f = ui.filter

    // Đầu danh sách (số liệu + ô tìm + chip): dọc → ghim trên; xoay ngang → cuộn theo danh sách (vòng 7 AC-2).
    val compact = scrollHeadWithList()
    val head: @Composable () -> Unit = {
        val sum = ui.summary
        val loaded = page.load !is Loadable.Loading
        StatTilesRow(
            listOf(
                // Web `formatMoney`: `33.000đ` — app thêm "đ" theo `Money.vnd` (báo cáo test 2026-10-01 A-07: thiếu "đ").
                StatTile("Tổng nạp", if (loaded) money(sum?.totalDeposit) else null, AppColors.Success),
                StatTile("Tổng rút", if (loaded) money(sum?.totalWithdraw) else null, AppColors.Danger),
                StatTile("Số giao dịch", if (loaded) "${sum?.totalTransactions ?: page.total} lần" else null, AppColors.Primary),
            ),
        )
        SearchBox(f.keyword, vm::setKeyword, "Mã nạp tiền, mã giao dịch, nhà cung cấp")
        ChipRow {
            AppChip("Loại GD: ${f.type ?: "Tất cả"}", f.type != null, { vm.openSheet(HistorySheet.Type) })
            AppChip("Trạng thái: ${f.status ?: "Tất cả"}", f.status != null, { vm.openSheet(HistorySheet.Status) })
            AppChip(DmyDate.rangeLabel("Ngày", f.from, f.to), f.from != null || f.to != null, { vm.openSheet(HistorySheet.Dates) })
        }
    }
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar("Lịch sử nạp tiền", navGlyph, if (navGlyph == "☰") "Menu" else "Quay lại", onNav, actions = { InfoHint("NCC") })
        if (!compact && page.load !is Loadable.Forbidden) head()
        PullToRefreshBox(page.refreshing, { vm.list.reload(pull = true) }, Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                if (compact && page.load !is Loadable.Forbidden) item("head") { head() }
                if (page.refreshError) {
                    item("refresh-error") {
                        ErrorStrip("Chưa cập nhật được — đang hiện dữ liệu cũ.", "Thử lại", { vm.list.reload(pull = true) })
                    }
                }
                loadItems(page.load, "Không tải được lịch sử nạp tiền", { vm.list.reload() }, onBack) {
                    if (page.rows.isEmpty()) {
                        item("empty") {
                            val filtered = f.keyword.isNotBlank() || f.type != null || f.status != null || f.from != null || f.to != null
                            if (filtered) {
                                EmptyPanel("Không có giao dịch khớp bộ lọc.", null, actionLabel = "Xóa bộ lọc", onAction = vm::clearFilters)
                            } else {
                                EmptyPanel(
                                    "Chưa có giao dịch nạp tiền nào.",
                                    null,
                                    actionLabel = if (onTopup != null) "Topup quỹ" else null,
                                    onAction = { onTopup?.invoke() },
                                )
                            }
                        }
                    } else {
                        items(page.rows, key = { it.id ?: it.hashCode() }) { r -> HistoryRow(r) { vm.select(r) } }
                        item {
                            PagingFooter(page.loadingMore, page.moreError, page.hasMore, "Đã hiện hết giao dịch", vm.list::retryMore)
                        }
                    }
                }
            }
        }
    }

    when (ui.sheet) {
        HistorySheet.Type -> PickerSheet(
            "Loại giao dịch",
            TYPES,
            { it },
            { it == f.type },
            vm::setType,
            { vm.openSheet(HistorySheet.None) },
            allLabel = "Tất cả",
        )
        HistorySheet.Status -> PickerSheet(
            "Trạng thái",
            STATUSES,
            { it },
            { it == f.status },
            vm::setStatus,
            { vm.openSheet(HistorySheet.None) },
            allLabel = "Tất cả",
        )
        HistorySheet.Dates -> DateRangePickerSheet("Ngày giao dịch", f.from, f.to, vm::setDates) { vm.openSheet(HistorySheet.None) }
        HistorySheet.None -> Unit
    }
    ui.selected?.let { row -> DetailSheet(row, ui, canDelete, vm) }
    if (ui.confirmDelete) {
        AppConfirmDialog(
            title = "Xác nhận xóa",
            message = "Bạn có chắc chắn muốn xóa giao dịch nạp tiền này không?",
            confirmLabel = "Xóa",
            dismissLabel = "Hủy",
            destructive = true,
            onConfirm = vm::delete,
            onDismiss = { vm.askDelete(false) },
        )
    }
}

/** Dòng: **mã nạp tiền** + huy hiệu · số tiền + loại tiền · loại GD · phương thức · nhà cung cấp · ngày (chuỗi BE). */
@Composable
private fun HistoryRow(r: TopupHistoryRowDto, onClick: () -> Unit) {
    ListRow(onClick) {
        RowTitle(r.topupCode.orEmpty()) { StatusTag(r.status) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                TopupRules.amountText(r.amount, r.currency),
                Modifier.weight(1f),
                fontSize = AppType.Base,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Text,
            )
            MetaLine(displayDateTime(r.transactionDate))
        }
        MetaLine(r.transactionType, r.paymentMethod, r.provider)
    }
}

@Composable
private fun DetailSheet(r: TopupHistoryRowDto, ui: TopupHistoryUi, canDelete: Boolean, vm: TopupHistoryViewModel) {
    AppBottomSheet(
        title = "Chi tiết giao dịch nạp tiền",
        onDismiss = { vm.select(null) },
        footer = if (TopupRules.canDeleteTopup(canDelete, r.status) && r.id != null) {
            {
                Column {
                    ui.deleteError?.let { InlineError(it, Modifier.padding(bottom = com.example.b2b.core.designsystem.AppSpace.Sm)) }
                    DangerButton(if (ui.deleting) "Đang xóa..." else "Xóa", { vm.askDelete(true) }, Modifier.fillMaxWidth(), !ui.deleting)
                }
            }
        } else {
            null
        },
    ) {
        LabelValue("Mã nạp tiền", r.topupCode)
        LabelValue("Trạng thái", r.status)
        LabelValue("Số tiền", TopupRules.amountText(r.amount, r.currency))
        LabelValue("Loại tiền", Money.currencyLabel(r.currency).ifEmpty { r.currency })
        LabelValue("Loại GD", r.transactionType)
        LabelValue("Mã giao dịch", r.transactionId)
        LabelValue("Phương thức TT", r.paymentMethod)
        LabelValue("Nhà cung cấp", r.provider)
        LabelValue("Ngày", displayDateTime(r.transactionDate))
    }
}

/** Chuỗi số BE (`"33.000"` / `"33000"` / `"33,000.00"`) → `33.000 đ` (`Money.vndFromText`); không phải số → giữ nguyên; rỗng → "—". */
private fun money(text: String?): String = Money.vndFromText(text)
