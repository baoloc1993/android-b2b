package com.example.b2b.feature.customer.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
import com.example.b2b.core.designsystem.AddFab
import com.example.b2b.core.designsystem.ChipRow
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.LoadMoreEffect
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.PagingFooter
import com.example.b2b.core.designsystem.PickerSheet
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.RowTitle
import com.example.b2b.core.designsystem.SearchBox
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.StatTile
import com.example.b2b.core.designsystem.StatTilesRow
import com.example.b2b.core.designsystem.StatusTag
import com.example.b2b.core.designsystem.isCompactHeight
import com.example.b2b.core.network.Loadable
import com.example.b2b.feature.customer.data.CustomerDto
import com.example.b2b.feature.customer.data.CustomerRepository
import com.example.b2b.feature.customer.data.CustomerSummaryDto
import com.example.b2b.feature.customer.data.GroupDto
import com.example.b2b.feature.customer.domain.CustomerFilter
import com.example.b2b.feature.customer.domain.CustomerRules
import com.example.b2b.feature.customer.domain.CustomerType
import com.example.b2b.feature.customer.ui.loadableItems
import com.example.b2b.feature.customer.ui.map

/** Tấm chọn đang mở ở S27. */
enum class FilterSheet { TYPE, STATUS, GROUP }

data class CustomerListUi(
    val filter: CustomerFilter = CustomerFilter(),
    val load: Loadable<Unit> = Loadable.Loading,
    val rows: List<CustomerDto> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val summary: CustomerSummaryDto? = null,
    val loadingMore: Boolean = false,
    val moreError: Boolean = false,
    val refreshing: Boolean = false,
    /** Kéo tải lại hỏng: giữ dữ liệu cũ và báo (vòng 12 AC-3). */
    val refreshError: Boolean = false,
    val sheet: FilterSheet? = null,
    /** null = chưa tải / đang tải; Forbidden → ẩn chip Nhóm. */
    val groups: Loadable<List<GroupDto>> = Loadable.Loading,
) {
    val hasMore: Boolean get() = rows.size < total
}

/** S27 Danh sách khách hàng (AC-1). Bộ lọc + từ khoá trong `SavedStateHandle` (`CustomerFilter`). */
@HiltViewModel
class CustomerListViewModel @Inject constructor(
    private val repo: CustomerRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(
        CustomerListUi(
            filter = CustomerFilter(
                keyword = saved.get<String>(K_KEYWORD).orEmpty(),
                type = saved.get<String>(K_TYPE)?.let { runCatching { CustomerType.valueOf(it) }.getOrNull() },
                status = saved.get<String>(K_STATUS),
                groupId = saved.get<Int>(K_GROUP),
                groupName = saved.get<String>(K_GROUP_NAME),
            ),
        ),
    )
    val ui: StateFlow<CustomerListUi> = _ui.asStateFlow()
    private var listJob: Job? = null

    init {
        reload()
        loadGroups()
    }

    private fun persist() {
        val f = _ui.value.filter
        saved[K_KEYWORD] = f.keyword
        saved[K_TYPE] = f.type?.name
        saved[K_STATUS] = f.status
        saved[K_GROUP] = f.groupId
        saved[K_GROUP_NAME] = f.groupName
    }

    /** Tải lại trang 1; [pull] = kéo xuống (giữ danh sách cũ trong lúc tải); [debounce] = đang gõ tìm. */
    fun reload(pull: Boolean = false, debounce: Boolean = false) {
        listJob?.cancel()
        _ui.update {
            if (pull && it.load is Loadable.Ready) {
                it.copy(refreshing = true, moreError = false, refreshError = false)
            } else {
                it.copy(load = Loadable.Loading, rows = emptyList(), page = 0, total = 0, moreError = false, loadingMore = false)
            }
        }
        listJob = viewModelScope.launch {
            if (debounce) delay(CustomerRules.SEARCH_DEBOUNCE_MS)
            val filter = _ui.value.filter
            val r = repo.list(filter, 1)
            // Kết quả muộn của bộ lọc cũ bị bỏ (job cũ đã huỷ; kiểm thêm cho chắc).
            if (_ui.value.filter != filter) return@launch
            _ui.update {
                when (r) {
                    is Loadable.Ready -> it.copy(
                        load = Loadable.Ready(Unit),
                        rows = r.value.rows,
                        total = r.value.total,
                        page = 1,
                        summary = r.value.summary ?: it.summary,
                        refreshing = false,
                        refreshError = false,
                    )
                    // Kéo tải lại lỗi: giữ danh sách đang có.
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
        listJob = viewModelScope.launch {
            val r = repo.list(s.filter, s.page + 1)
            if (_ui.value.filter != s.filter) return@launch
            _ui.update {
                if (r is Loadable.Ready) {
                    val known = it.rows.map { c -> c.id }.toSet()
                    it.copy(
                        rows = it.rows + r.value.rows.filter { c -> c.id !in known },
                        total = r.value.total,
                        page = s.page + 1,
                        loadingMore = false,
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

    fun loadGroups() {
        _ui.update { it.copy(groups = Loadable.Loading) }
        viewModelScope.launch {
            val r = repo.groups("")
            _ui.update {
                it.copy(
                    groups = when (r) {
                        is Loadable.Ready -> Loadable.Ready(r.value.groups)
                        else -> r.map()
                    },
                )
            }
        }
    }

    fun setKeyword(text: String) {
        _ui.update { it.copy(filter = it.filter.copy(keyword = text)) }
        persist()
        reload(debounce = true)
    }

    /** "Xóa bộ lọc" ở trạng thái rỗng khi đang lọc (vòng 12 AC-2). */
    fun clearFilters() {
        _ui.update { it.copy(filter = CustomerFilter(), sheet = null) }
        persist()
        reload()
    }

    fun openSheet(sheet: FilterSheet?) = _ui.update { it.copy(sheet = sheet) }

    fun setType(type: CustomerType?) = applyFilter { it.copy(type = type) }

    fun setStatus(status: String?) = applyFilter { it.copy(status = status) }

    fun setGroup(group: GroupDto?) = applyFilter { it.copy(groupId = group?.id, groupName = group?.groupName) }

    private fun applyFilter(change: (CustomerFilter) -> CustomerFilter) {
        val next = change(_ui.value.filter)
        val changed = next != _ui.value.filter
        _ui.update { it.copy(filter = next, sheet = null) }
        persist()
        if (changed) reload()
    }

    private companion object {
        const val K_KEYWORD = "cl_keyword"
        const val K_TYPE = "cl_type"
        const val K_STATUS = "cl_status"
        const val K_GROUP = "cl_group"
        const val K_GROUP_NAME = "cl_group_name"
    }
}

private val STATUS_OPTIONS = listOf("1" to "Hoạt động", "0" to "Không hoạt động")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerListScreen(
    vm: CustomerListViewModel,
    canAdd: Boolean,
    onOpenMenu: (() -> Unit)?,
    onBack: (() -> Unit)?,
    onOpen: (id: Int) -> Unit,
    onAdd: () -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    LoadMoreEffect(listState, vm::loadMore)
    val f = ui.filter

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
            when {
                onOpenMenu != null -> AppTopBar("Danh sách khách hàng", "☰", "Menu", onOpenMenu)
                onBack != null -> AppTopBar("Danh sách khách hàng", "‹", "Quay lại", onBack)
                else -> AppTopBar("Danh sách khách hàng", null, "", {})
            }
            PullToRefreshBox(ui.refreshing, { vm.reload(pull = true) }, Modifier.weight(1f).fillMaxWidth()) {
                // Một LazyColumn duy nhất: thống kê + ô tìm + hàng chip là mục đầu, cuộn cùng danh sách (vòng 7, AC-2) —
                // ô tìm ở mục có khoá cố định nên không mất focus khi trạng thái tải đổi.
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    // Màn thấp: nút nổi "Thêm" không che số điện thoại dòng cuối (vòng 12 AC-5).
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = if (isCompactHeight()) 88.dp else 0.dp),
                ) {
                    item(key = "head") { ListHead(ui, vm) }
                    if (ui.refreshError) {
                        item(key = "refresh-error") {
                            ErrorStrip("Chưa cập nhật được — đang hiện dữ liệu cũ.", "Thử lại", { vm.reload(pull = true) })
                        }
                    }
                    loadableItems(
                        load = ui.load,
                        failTitle = "Không tải được danh sách khách hàng",
                        notFound = "Không tìm thấy khách hàng.",
                        onRetry = { vm.reload() },
                        onBack = { onBack?.invoke() ?: onOpenMenu?.invoke() },
                        forbiddenCode = "CUSTOMER_LIST",
                    ) {
                        if (ui.rows.isEmpty()) {
                            item {
                                if (f.isFiltered) {
                                    EmptyPanel(
                                        "Không tìm thấy khách hàng khớp với bộ lọc.",
                                        null,
                                        actionLabel = "Xóa bộ lọc",
                                        onAction = vm::clearFilters
                                    )
                                } else if (canAdd) {
                                    EmptyPanel("Chưa có khách hàng nào.", null, actionLabel = "Thêm khách hàng", onAction = onAdd)
                                } else {
                                    EmptyPanel("Chưa có khách hàng nào.", null)
                                }
                            }
                        } else {
                            item {
                                MutedText("${ui.total} khách hàng", Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm))
                            }
                            items(ui.rows, key = { it.id }) { c -> CustomerRow(c) { onOpen(c.id) } }
                            item {
                                PagingFooter(ui.loadingMore, ui.moreError, ui.hasMore, "Đã hiện hết khách hàng", vm::retryMore)
                            }
                        }
                    }
                }
            }
            // Rỗng chưa lọc: nút Thêm nằm trong khuôn rỗng — không hiện nút đáy thứ hai (DESIGN-SYSTEM §5 "đúng một nút").
            if (canAdd && ui.load is Loadable.Ready && !(ui.rows.isEmpty() && !f.isFiltered) && !isCompactHeight()) {
                ActionBar { PrimaryButton("Thêm khách hàng", onAdd, Modifier.weight(1f)) }
            }
        }
        // Ngang: nút nổi thay thanh đáy — danh sách giữ trọn chiều cao (vòng 8 AC-3).
        if (canAdd && ui.load is Loadable.Ready && !(ui.rows.isEmpty() && !f.isFiltered) && isCompactHeight()) {
            AddFab(
                "Thêm khách hàng",
                onAdd,
                Modifier.align(androidx.compose.ui.Alignment.BottomEnd)
            )
        }
    }

    when (ui.sheet) {
        FilterSheet.TYPE -> PickerSheet(
            title = "Loại khách hàng",
            options = CustomerType.entries,
            label = { it.label },
            selected = { it == f.type },
            onPick = vm::setType,
            onDismiss = { vm.openSheet(null) },
            allLabel = "Tất cả",
        )
        FilterSheet.STATUS -> PickerSheet(
            title = "Trạng thái",
            options = STATUS_OPTIONS,
            label = { it.second },
            selected = { it.first == f.status },
            onPick = { vm.setStatus(it?.first) },
            onDismiss = { vm.openSheet(null) },
            allLabel = "Tất cả",
        )
        FilterSheet.GROUP -> PickerSheet(
            title = "Nhóm khách hàng",
            options = (ui.groups as? Loadable.Ready)?.value,
            label = { it.groupName.orEmpty().ifBlank { it.groupCode.orEmpty() } },
            selected = { it.id == f.groupId },
            onPick = vm::setGroup,
            onDismiss = { vm.openSheet(null) },
            allLabel = "Tất cả",
            failed = ui.groups is Loadable.Failed || ui.groups is Loadable.NotFound,
            onRetry = vm::loadGroups,
        )
        null -> Unit
    }
}

/** Đầu danh sách S27: bốn ô thống kê → ô tìm (có ×) → hàng chip lọc. */
@Composable
private fun ListHead(ui: CustomerListUi, vm: CustomerListViewModel) {
    val f = ui.filter
    Column(Modifier.fillMaxWidth()) {
        val s = ui.summary
        val loadingStats = s == null && ui.load == Loadable.Loading
        if (s != null || loadingStats) {
            StatTilesRow(
                listOf(
                    StatTile("Tổng khách hàng", s?.totalCustomers?.toString(), AppColors.Primary),
                    StatTile("Hoạt động", s?.activeCustomers?.toString(), AppColors.Success),
                    StatTile("Doanh nghiệp", s?.businessCustomers?.toString()),
                    // Điểm BE trả "54,500" (N0 en-US): một định dạng "54.500" như dòng khách (AC-4).
                    StatTile("Tổng điểm thưởng", s?.let { CustomerRules.pointsText(it.totalRewardPoints) }, AppColors.Warning),
                ),
            )
        }
        SearchBox(f.keyword, vm::setKeyword, "Mã KH, tên, điện thoại, email")
        ChipRow {
            AppChip("Loại: ${f.type?.label ?: "Tất cả"}", f.type != null, { vm.openSheet(FilterSheet.TYPE) })
            AppChip(
                "Trạng thái: ${STATUS_OPTIONS.firstOrNull { it.first == f.status }?.second ?: "Tất cả"}",
                f.status != null,
                { vm.openSheet(FilterSheet.STATUS) },
            )
            // Thiếu quyền CUSTOMER_GROUP → ẩn chip Nhóm (không có danh sách để chọn).
            if (ui.groups !is Loadable.Forbidden) {
                AppChip("Nhóm: ${f.groupName ?: if (f.groupId != null) "#${f.groupId}" else "Tất cả"}", f.groupId != null, {
                    vm.openSheet(FilterSheet.GROUP)
                })
            }
        }
    }
}

/** Dòng khách (C3): **tên** + huy hiệu loại / "Không hoạt động" · mã KH · điện thoại · "{n} đơn · {doanh thu}" · nhóm. */
@Composable
private fun CustomerRow(c: CustomerDto, onClick: () -> Unit) {
    ListRow(onClick) {
        RowTitle(c.fullName.orEmpty()) {
            c.customerType?.takeIf { it.isNotBlank() }?.let { AppTag(it) }
            if (!CustomerRules.isActive(c.status)) StatusTag("Không hoạt động")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            MutedText(CustomerRules.codeLabel(c.customerCode), Modifier.weight(1f))
            MutedText(c.phone.orEmpty().ifBlank { "—" })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            // Số tiền một dòng: "đ" dính số bằng NBSP (`Money.vnd`) và cả dòng không gãy giữa "n đơn · số".
            MutedText(CustomerRules.ordersLine(c.totalOrders, c.totalRevenue), Modifier.weight(1f, fill = false))
            c.customerGroupName?.takeIf { it.isNotBlank() }?.let { MutedText(it, maxLines = 1) }
        }
    }
}
