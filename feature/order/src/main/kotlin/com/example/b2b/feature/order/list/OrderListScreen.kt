package com.example.b2b.feature.order.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.SearchBox
import com.example.b2b.core.designsystem.ServerErrorPanel
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.StatusTag
import com.example.b2b.core.designsystem.shortQuote
import com.example.b2b.core.model.Money
import com.example.b2b.core.network.ApiException
import com.example.b2b.feature.order.data.OrderRepository
import com.example.b2b.feature.order.data.OrderRowDto
import com.example.b2b.feature.order.data.StatusTabDto
import com.example.b2b.feature.order.domain.OrderRules
import com.example.b2b.feature.order.ui.DateRangeSheet
import com.example.b2b.feature.order.ui.ListFooter
import com.example.b2b.feature.order.ui.ListSkeleton
import com.example.b2b.feature.order.ui.Muted
import com.example.b2b.feature.order.ui.dateRangeLabel

sealed interface ListLoad {
    data object Loading : ListLoad

    data object Ready : ListLoad

    data class Forbidden(val code: String?) : ListLoad

    /** Lỗi máy chủ / nghiệp vụ — khuôn "Máy chủ đang gặp lỗi", không nói "kiểm tra mạng" (vòng 7, AC-6). */
    data object Failed : ListLoad

    /** Mất mạng thật — khuôn "Không có kết nối mạng". */
    data object NetworkFailed : ListLoad
}

data class OrderListUi(
    val statuses: Set<String> = emptySet(),
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val keyword: String = "",
    val tabs: List<StatusTabDto> = emptyList(),
    val load: ListLoad = ListLoad.Loading,
    val rows: List<OrderRowDto> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val loadingMore: Boolean = false,
    val moreError: Boolean = false,
    val refreshing: Boolean = false,
    val refreshError: Boolean = false,
    val dateSheet: Boolean = false,
    /** Chế độ tìm (từ khoá ≥ 2 ký tự): kết quả riêng, không phân trang. */
    val searchLoad: ListLoad? = null,
    val searchRows: List<OrderRowDto> = emptyList(),
) {
    val searching: Boolean get() = OrderRules.isSearch(keyword)
    val hasMore: Boolean get() = rows.size < total
}

/** S21 Quản lý đơn hàng (AC-1). Bộ lọc giữ trong `SavedStateHandle` (`ARCHITECTURE.md §6` `OrderFilter`). */
@HiltViewModel
class OrderListViewModel @Inject constructor(
    private val repo: OrderRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(
        OrderListUi(
            statuses = saved.get<String>(K_STATUS).orEmpty().split(',').filter { it.isNotBlank() }.toSet(),
            from = saved.get<String>(K_FROM)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            to = saved.get<String>(K_TO)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            keyword = saved.get<String>(K_KEYWORD).orEmpty(),
        )
    )
    val ui: StateFlow<OrderListUi> = _ui.asStateFlow()
    private var listJob: Job? = null
    private var searchJob: Job? = null

    init {
        reload()
        if (_ui.value.searching) runSearch(_ui.value.keyword, debounce = false)
    }

    private fun persist() {
        val s = _ui.value
        saved[K_STATUS] = s.statuses.joinToString(",")
        saved[K_FROM] = s.from?.toString()
        saved[K_TO] = s.to?.toString()
        saved[K_KEYWORD] = s.keyword
    }

    /** Tải lại trang 1 với bộ lọc hiện tại; [pull] = kéo xuống (giữ danh sách cũ trong lúc tải). */
    fun reload(pull: Boolean = false) {
        listJob?.cancel()
        _ui.update {
            if (pull && it.load == ListLoad.Ready) {
                it.copy(refreshing = true, moreError = false, refreshError = false)
            } else {
                it.copy(load = ListLoad.Loading, rows = emptyList(), page = 0, total = 0, moreError = false, refreshError = false)
            }
        }
        listJob = viewModelScope.launch {
            val s = _ui.value
            try {
                val p = repo.list(s.statuses, s.from, s.to, 1)
                _ui.update {
                    it.copy(
                        load = ListLoad.Ready,
                        rows = p.rows,
                        total = p.total,
                        page = 1,
                        tabs = p.statuses.ifEmpty { it.tabs },
                        refreshing = false,
                        refreshError = false
                    )
                }
            } catch (e: ApiException.Forbidden) {
                _ui.update { it.copy(load = ListLoad.Forbidden(e.functionCode), refreshing = false) }
            } catch (e: ApiException.Network) {
                _ui.update {
                    if (it.refreshing) it.copy(refreshing = false, refreshError = true) else it.copy(load = ListLoad.NetworkFailed)
                }
            } catch (e: ApiException) {
                _ui.update {
                    if (it.refreshing) it.copy(refreshing = false, refreshError = true) else it.copy(load = ListLoad.Failed)
                }
            }
        }
    }

    fun loadMore() {
        val s = _ui.value
        if (s.searching || s.load != ListLoad.Ready || s.loadingMore || !s.hasMore || s.moreError) return
        _ui.update { it.copy(loadingMore = true) }
        listJob = viewModelScope.launch {
            try {
                val p = repo.list(s.statuses, s.from, s.to, s.page + 1)
                _ui.update {
                    val known = it.rows.map { r -> r.orderCode }.toSet()
                    val fresh = p.rows.filter { r -> r.orderCode !in known }
                    it.copy(rows = it.rows + fresh, total = p.total, page = s.page + 1, loadingMore = false)
                }
            } catch (e: ApiException) {
                _ui.update { it.copy(loadingMore = false, moreError = true) }
            }
        }
    }

    fun retryMore() {
        _ui.update { it.copy(moreError = false) }
        loadMore()
    }

    fun toggleStatus(code: String) {
        _ui.update { it.copy(statuses = if (code in it.statuses) it.statuses - code else it.statuses + code) }
        persist()
        reload()
    }

    fun openDates(open: Boolean) = _ui.update { it.copy(dateSheet = open) }

    fun setDates(from: LocalDate?, to: LocalDate?) {
        _ui.update { it.copy(from = from, to = to, dateSheet = false) }
        persist()
        reload()
    }

    fun setKeyword(text: String) {
        val wasSearching = _ui.value.searching
        _ui.update { it.copy(keyword = text) }
        persist()
        searchJob?.cancel()
        if (OrderRules.isSearch(text)) {
            runSearch(text, debounce = true)
        } else {
            _ui.update { it.copy(searchLoad = null, searchRows = emptyList()) }
            // Về danh sách: còn dữ liệu thì không gọi lại (`ARCHITECTURE.md §6` "Đơn hàng: tìm đơn").
            if (wasSearching && (_ui.value.load !is ListLoad.Ready || _ui.value.rows.isEmpty())) reload()
        }
    }

    fun retrySearch() = runSearch(_ui.value.keyword, debounce = false)

    private fun runSearch(text: String, debounce: Boolean) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (debounce) delay(SEARCH_DEBOUNCE_MS)
            _ui.update { it.copy(searchLoad = ListLoad.Loading) }
            try {
                val rows = repo.search(text)
                // Kết quả muộn của từ khoá cũ bị bỏ: job đã bị huỷ thì không tới đây; kiểm thêm cho chắc.
                if (_ui.value.keyword == text) _ui.update { it.copy(searchLoad = ListLoad.Ready, searchRows = rows.take(20)) }
            } catch (e: ApiException.Forbidden) {
                _ui.update { it.copy(searchLoad = ListLoad.Forbidden(e.functionCode)) }
            } catch (e: ApiException.Network) {
                _ui.update { it.copy(searchLoad = ListLoad.NetworkFailed) }
            } catch (e: ApiException) {
                _ui.update { it.copy(searchLoad = ListLoad.Failed) }
            }
        }
    }

    private companion object {
        const val K_STATUS = "ol_status"
        const val K_FROM = "ol_from"
        const val K_TO = "ol_to"
        const val K_KEYWORD = "ol_keyword"
        const val SEARCH_DEBOUNCE_MS = 400L
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderListScreen(
    vm: OrderListViewModel,
    onOpenMenu: (() -> Unit)?,
    onBack: () -> Unit,
    onOpen: (orderId: Long, statusName: String?) -> Unit,
    /** Có → khuôn rỗng mời "Đặt vé" (sang S3). App truyền khi vai có quyền tìm vé; null = vai không có quyền (vòng 7, AC-6). */
    onBookTicket: (() -> Unit)? = null,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    InfiniteScroll(listState, vm::loadMore)

    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        if (onOpenMenu != null) AppTopBar("Quản lý đơn hàng", "☰", "Menu", onOpenMenu) else AppTopBar("Quản lý đơn hàng", null, "", {})
        PullToRefreshBox(
            ui.refreshing,
            { if (ui.searching) vm.retrySearch() else vm.reload(pull = true) },
            Modifier.weight(1f).fillMaxWidth(),
        ) {
            // Một LazyColumn duy nhất: ô tìm + hàng chip là mục đầu, cuộn cùng danh sách (xoay ngang không còn ~134dp — vòng 7, AC-2).
            // Ô tìm nằm ở mục có khoá cố định nên không mất focus khi chuyển giữa danh sách / kết quả tìm.
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                item(key = "head") { ListHead(ui, vm) }
                if (ui.refreshError) {
                    item(key = "refresh-error") {
                        ErrorStrip("Chưa cập nhật được — đang hiện dữ liệu cũ.", "Thử lại", { vm.reload(pull = true) })
                    }
                }
                if (ui.searching) searchItems(ui, vm, onOpen, onBack) else listItems(ui, vm, onOpen, onBack, onBookTicket)
            }
        }
    }
    if (ui.dateSheet) DateRangeSheet(ui.from, ui.to, vm::setDates, { vm.openDates(false) })
}

@Composable
private fun ListHead(ui: OrderListUi, vm: OrderListViewModel) {
    Column(Modifier.fillMaxWidth().background(AppColors.Surface)) {
        SearchBox(ui.keyword, vm::setKeyword, "Mã đơn, PNR, SĐT, tên khách…")
        // Một ký tự thì chưa tìm — nói ra thay vì im lặng (dogfood breaker vòng 4).
        if (ui.keyword.trim().length == 1) {
            Muted("Nhập ít nhất 2 ký tự để tìm", Modifier.padding(start = AppSpace.Md, end = AppSpace.Md, bottom = AppSpace.Sm))
        }
        if (!ui.searching) {
            ChipRow {
                ui.tabs.forEach { t ->
                    val code = t.code ?: return@forEach
                    // Không chip nào bật = BE lấy 1,2 (mặc định) → hai chip đó hiện đã chọn để khớp dòng "Đang hiện" (dogfood picky vòng 7).
                    val isDefaultView = ui.statuses.isEmpty() || ui.statuses == setOf("1", "2")
                    // Chip "Mặc định" của BE sáng khi đang đúng bộ lọc mặc định (vòng 8 AC-4).
                    val on = code in ui.statuses || (isDefaultView && (code == "1" || code == "2" || t.name.equals("Mặc định", true)))
                    AppChip(t.name.orEmpty().ifBlank { "Mã $code" }, on, { vm.toggleStatus(code) })
                }
                AppChip(dateRangeLabel(ui.from, ui.to), ui.from != null || ui.to != null, { vm.openDates(true) })
            }
        }
    }
}

private fun LazyListScope.listItems(
    ui: OrderListUi,
    vm: OrderListViewModel,
    onOpen: (Long, String?) -> Unit,
    onBack: () -> Unit,
    onBookTicket: (() -> Unit)?,
) {
    when (val l = ui.load) {
        ListLoad.Loading -> item { ListSkeleton(4, 96.dp) }
        is ListLoad.Forbidden -> item { ForbiddenPanel(onBack = onBack, functionCode = l.code) }
        ListLoad.NetworkFailed -> item { NetworkErrorPanel(vm::reload, title = "Không tải được danh sách đơn hàng") }
        ListLoad.Failed -> item {
            ServerErrorPanel(
                vm::reload,
                title = "Không tải được danh sách đơn hàng",
                message = "Máy chủ đang gặp lỗi. Vui lòng thử lại sau."
            )
        }
        ListLoad.Ready -> if (ui.rows.isEmpty()) {
            item {
                // Lối đi tiếp chỉ khi chưa lọc: lọc ra rỗng thì "Đặt vé" không trả lời câu hỏi của người dùng.
                val unfiltered = ui.statuses.isEmpty() && ui.from == null && ui.to == null
                // Không chip nào bật = BE lấy Mới tạo / Đang xử lý — màn rỗng phải nói rõ, nếu không người dùng tưởng
                // không có đơn nào (báo cáo test 2026-10-01 C-01: web "Trống" cũng mơ hồ, app không chép).
                val hint = if (ui.statuses.isEmpty()) defaultHint(ui.tabs).trim().removeSuffix(".").ifBlank { null } else null
                EmptyPanel(
                    "Không có đơn hàng nào.",
                    hint,
                    actionLabel = if (unfiltered && onBookTicket != null) "Đặt vé" else null,
                    onAction = { onBookTicket?.invoke() },
                )
            }
        } else {
            item {
                Muted(
                    (if (ui.statuses.isEmpty()) defaultHint(ui.tabs) else "") + "${ui.total} đơn" +
                        (if (ui.from != null || ui.to != null) " · " + dateRangeLabel(ui.from, ui.to) else ""),
                    Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm),
                )
            }
            items(ui.rows, key = { it.orderCode ?: it.hashCode().toString() }) { r -> OrderRow(r) { open(r, onOpen) } }
            item {
                when {
                    ui.loadingMore -> SkeletonBox(Modifier.padding(AppSpace.Md).fillMaxWidth().height(56.dp))
                    ui.moreError -> Column(
                        Modifier.fillMaxWidth().padding(AppSpace.Md),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Muted("Không tải được thêm")
                        LinkButton("Thử lại", vm::retryMore)
                    }
                    !ui.hasMore -> ListFooter("Đã hiện hết đơn")
                }
            }
        }
    }
}

/** Không chip nào bật = BE lấy `1,2` — nói rõ đang hiện gì (dogfood newbie vòng 4: "mặc định của hệ thống" không nói lên điều gì). */
private fun defaultHint(tabs: List<StatusTabDto>): String {
    val names = tabs.filter { it.code == "1" || it.code == "2" }.mapNotNull { it.name?.takeIf { n -> n.isNotBlank() } }
    return if (names.isEmpty()) "" else "Đang hiện: ${names.joinToString(", ")} — chạm trạng thái để xem đơn khác. "
}

private fun open(r: OrderRowDto, onOpen: (Long, String?) -> Unit) {
    r.orderCode?.trim()?.toLongOrNull()?.let { onOpen(it, r.statusName) }
}

private fun LazyListScope.searchItems(
    ui: OrderListUi,
    vm: OrderListViewModel,
    onOpen: (Long, String?) -> Unit,
    onBack: () -> Unit,
) {
    when (val l = ui.searchLoad ?: ListLoad.Loading) {
        ListLoad.Loading -> item { ListSkeleton(4, 96.dp) }
        is ListLoad.Forbidden -> item { ForbiddenPanel(onBack = onBack, functionCode = l.code) }
        ListLoad.NetworkFailed -> item { NetworkErrorPanel(vm::retrySearch, title = "Không tìm được đơn hàng") }
        ListLoad.Failed -> item {
            ServerErrorPanel(vm::retrySearch, title = "Không tìm được đơn hàng", message = "Máy chủ đang gặp lỗi. Vui lòng thử lại sau.")
        }
        ListLoad.Ready -> if (ui.searchRows.isEmpty()) {
            item { EmptyPanel("Không tìm thấy đơn hàng khớp với “${ui.keyword.shortQuote()}”.", null) }
        } else {
            item { Muted("Hiện tối đa 20 kết quả", Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm)) }
            items(ui.searchRows, key = { "s" + (it.orderCode ?: it.hashCode().toString()) }) { r -> OrderRow(r) { open(r, onOpen) } }
        }
    }
}

/** Dòng đơn (C3 + C16): DH{mã} + trạng thái · chặng + hãng · khách · ngày đặt · tổng · còn phải trả · người xử lý. */
@Composable
private fun OrderRow(r: OrderRowDto, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(AppColors.Surface).clickable(onClick = onClick)
            .padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm),
        verticalArrangement = Arrangement.spacedBy(AppSpace.Xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "DH${r.orderCode.orEmpty()}",
                Modifier.weight(1f),
                fontSize = AppType.Lg,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Text
            )
            // Màu theo chữ trạng thái như `StatusCell` của web (vòng 7, AC-3 / AC-7): đơn huỷ đỏ, hoàn thành xanh lá, đơn mới xanh dương.
            r.statusName?.takeIf { it.isNotBlank() }?.let { StatusTag(it, Modifier.padding(start = AppSpace.Sm)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            Muted(listOfNotNull(r.route, r.airlines).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "—" }, Modifier.weight(1f))
            Muted(OrderRules.date(r.orderDate))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            Text(r.customerName.orEmpty().ifBlank { "—" }, Modifier.weight(1f), fontSize = AppType.Base, color = AppColors.Text)
            Text(
                Money.format(r.totalPrice, r.currency),
                fontSize = AppType.Base,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Text
            )
        }
        // Màn thấp (ngang): bỏ dòng thứ tư khi không còn gì phải trả để ≥ 3 dòng nằm vừa màn (vòng 8 AC-3).
        val compact = com.example.b2b.core.designsystem.isCompactHeight()
        if (!compact || r.remain > 0.0) {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                val who = r.processName?.takeIf { it.isNotBlank() }
                Text(
                    who?.let { "Xử lý: $it" } ?: "Chưa giao",
                    Modifier.weight(1f),
                    fontSize = AppType.Sm,
                    color = AppColors.TextMuted,
                    fontStyle = if (who == null) FontStyle.Italic else FontStyle.Normal,
                )
                if (r.remain > 0.0) {
                    // "Chưa thanh toán" của web là màu cam (`#E3B057`) — token cảnh báo, không phải đỏ lỗi (WEB-PARITY §4).
                    Text(
                        "Còn phải trả ${Money.format(r.remain, r.currency)}",
                        fontSize = AppType.Sm,
                        color = AppColors.Warning
                    )
                }
            }
        }
    }
    HorizontalDivider(color = AppColors.Divider)
}

/** Cuộn tới 3 dòng cuối → [onEnd] (`ARCHITECTURE.md §6` "tải thêm trang"). */
@Composable
fun InfiniteScroll(state: LazyListState, onEnd: () -> Unit) {
    val nearEnd by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(state) { snapshotFlow { nearEnd }.collect { if (it) onEnd() } }
}
