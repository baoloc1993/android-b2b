package com.example.b2b.feature.paymentconfig.gateway

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.ActionBar
import com.example.b2b.core.designsystem.ChipRow
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.LoadMoreEffect
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.PagingFooter
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.RowTitle
import com.example.b2b.core.designsystem.SkeletonList
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSwitch
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.StatTile
import com.example.b2b.core.designsystem.StatTilesRow
import com.example.b2b.core.designsystem.scrollHeadWithList
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.loadable
import com.example.b2b.core.network.write
import com.example.b2b.feature.paymentconfig.data.GatewayDto
import com.example.b2b.feature.paymentconfig.data.GatewaySummaryDto
import com.example.b2b.feature.paymentconfig.data.PaymentConfigRepository
import com.example.b2b.feature.paymentconfig.domain.GatewayRules
import com.example.b2b.feature.paymentconfig.domain.PaymentCatalogs
import com.example.b2b.feature.paymentconfig.domain.PaymentTypeCatalog
import com.example.b2b.feature.paymentconfig.ui.CollectMessages
import com.example.b2b.feature.paymentconfig.ui.HeadChips
import com.example.b2b.feature.paymentconfig.ui.RootTopBar
import com.example.b2b.feature.paymentconfig.ui.errorItem
import com.example.b2b.feature.paymentconfig.ui.writeError

data class GatewayListUi(
    val typeId: Int? = null,
    val status: String? = null,
    val catalog: PaymentTypeCatalog? = null,
    val load: Loadable<Unit> = Loadable.Loading,
    val rows: List<GatewayDto> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val summary: GatewaySummaryDto? = null,
    val loadingMore: Boolean = false,
    val moreError: Boolean = false,
    val refreshing: Boolean = false,
    /** Dòng đang gửi `toggle-active` (công tắc mờ, không bấm). */
    val busy: Set<Long> = emptySet(),
    /** Câu lỗi công tắc dưới từng dòng. */
    val rowErrors: Map<Long, String> = emptyMap(),
) {
    val hasMore: Boolean get() = rows.size < total
    val filtered: Boolean get() = typeId != null || status != null
}

/** S46 Cấu hình cổng thanh toán (AC-14). Bộ lọc giữ trong `SavedStateHandle`. */
@HiltViewModel
class GatewayListViewModel @Inject constructor(
    private val repo: PaymentConfigRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(GatewayListUi(typeId = saved.get<Int>(K_TYPE), status = saved.get<String>(K_STATUS)))
    val ui: StateFlow<GatewayListUi> = _ui.asStateFlow()
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()
    private var listJob: Job? = null

    init {
        viewModelScope.launch { _ui.update { it.copy(catalog = repo.paymentTypes()) } }
        reload()
    }

    fun reload(pull: Boolean = false) {
        listJob?.cancel()
        _ui.update {
            if (pull && it.load is Loadable.Ready) {
                it.copy(refreshing = true, moreError = false)
            } else {
                it.copy(load = Loadable.Loading, rows = emptyList(), page = 0, total = 0, moreError = false, rowErrors = emptyMap())
            }
        }
        listJob = viewModelScope.launch {
            val s = _ui.value
            when (val r = loadable { repo.gateways(s.typeId, s.status, 1) }) {
                is Loadable.Ready -> _ui.update {
                    it.copy(
                        load = Loadable.Ready(Unit),
                        rows = r.value.rows,
                        total = r.value.total,
                        page = 1,
                        summary = r.value.summary,
                        refreshing = false,
                        rowErrors = emptyMap(),
                    )
                }
                else -> _ui.update {
                    if (it.refreshing) it.copy(refreshing = false) else it.copy(load = r.mapNothing())
                }
            }
            if (_ui.value.catalog == null) _ui.update { it.copy(catalog = repo.paymentTypes()) }
        }
    }

    fun loadMore() {
        val s = _ui.value
        if (s.load !is Loadable.Ready || s.loadingMore || !s.hasMore || s.moreError || s.refreshing) return
        _ui.update { it.copy(loadingMore = true) }
        listJob = viewModelScope.launch {
            when (val r = loadable { repo.gateways(s.typeId, s.status, s.page + 1) }) {
                is Loadable.Ready -> _ui.update {
                    val known = it.rows.map { g -> g.id }.toSet()
                    val fresh = r.value.rows.filter { g -> g.id !in known }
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

    fun setType(id: Int?) {
        _ui.update { it.copy(typeId = id) }
        saved[K_TYPE] = id
        reload()
    }

    fun setStatus(status: String?) {
        _ui.update { it.copy(status = status) }
        saved[K_STATUS] = status
        reload()
    }

    /** Công tắc C24: đổi lạc quan → `toggle-active` → lỗi trả về cũ + câu dưới dòng; đang gửi bỏ qua chạm dồn. */
    fun toggle(id: Long) {
        val row = _ui.value.rows.firstOrNull { it.id == id } ?: return
        if (id in _ui.value.busy) return
        val before = row.isActive
        _ui.update { s ->
            s.copy(
                busy = s.busy + id,
                rowErrors = s.rowErrors - id,
                rows = s.rows.map { if (it.id == id) it.copy(isActive = !before) else it },
            )
        }
        viewModelScope.launch {
            val r = write { repo.toggle(id) }
            _ui.update { s ->
                when (r) {
                    is WriteResult.Ok -> s.copy(
                        busy = s.busy - id,
                        rows = s.rows.map {
                            if (it.id == id) {
                                it.copy(
                                    isActive = r.value.isActive,
                                    status = r.value.status ?: it.status
                                )
                            } else {
                                it
                            }
                        },
                        summary = s.summary?.let { sum -> adjust(sum, before, r.value.isActive) },
                    )
                    else -> s.copy(
                        busy = s.busy - id,
                        rows = s.rows.map { if (it.id == id) it.copy(isActive = before) else it },
                        rowErrors = s.rowErrors + (id to toggleError(r)),
                    )
                }
            }
            if (r is WriteResult.Ok) _messages.send("Cập nhật trạng thái kích hoạt thành công!")
            // Timeout: BE có thể đã đảo trạng thái (dogfood picky vòng 5) → đọc lại danh sách thay vì tin bản trả về.
            if (r is WriteResult.Unknown) reload(pull = true)
        }
    }

    private fun toggleError(r: WriteResult<*>): String =
        if (r is WriteResult.Rejected && r.status == 404) {
            "Phương thức này không còn tồn tại. Kéo xuống để tải lại."
        } else {
            writeError(
                r
            ).orEmpty()
        }

    private fun adjust(s: GatewaySummaryDto, before: Boolean, after: Boolean): GatewaySummaryDto = when {
        before == after -> s
        after -> s.copy(activeMethods = s.activeMethods + 1, pausedMethods = (s.pausedMethods - 1).coerceAtLeast(0))
        else -> s.copy(activeMethods = (s.activeMethods - 1).coerceAtLeast(0), pausedMethods = s.pausedMethods + 1)
    }

    private companion object {
        const val K_TYPE = "pg_type"
        const val K_STATUS = "pg_status"
    }
}

/** Loadable lỗi (không phải Ready / Loading) → cùng loại cho `Loadable<Unit>`. */
internal fun Loadable<*>.mapNothing(): Loadable<Unit> = when (this) {
    is Loadable.Ready -> Loadable.Ready(Unit)
    Loadable.Loading -> Loadable.Loading
    is Loadable.Forbidden -> this
    Loadable.NotFound -> Loadable.NotFound
    is Loadable.Failed -> this
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GatewayListScreen(
    vm: GatewayListViewModel,
    canAdd: Boolean,
    canEdit: Boolean,
    onOpenMenu: (() -> Unit)?,
    onBack: () -> Unit,
    onOpenForm: (row: GatewayDto?, nextOrder: Int) -> Unit,
    onMessage: (String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    CollectMessages(vm.messages, onMessage)
    val listState = rememberLazyListState()
    LoadMoreEffect(listState, vm::loadMore)
    val nextOrder = (ui.summary?.totalMethods ?: ui.total) + 1

    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        RootTopBar("Cấu hình cổng thanh toán", onOpenMenu, onBack)
        if (ui.load is Loadable.Forbidden) {
            ForbiddenPanel(onBack = onBack, functionCode = (ui.load as Loadable.Forbidden).code ?: "PAYMENT_GATEWAY")
            return@Column
        }
        // Đầu danh sách (số liệu + chip): dọc → ghim trên; xoay ngang → cuộn theo danh sách (vòng 7 AC-2).
        val compact = scrollHeadWithList()
        val head: @Composable () -> Unit = {
            val sum = ui.summary
            val loading = ui.load is Loadable.Loading
            StatTilesRow(
                listOf(
                    StatTile("Tổng phương thức", if (loading) null else sum?.totalMethods?.toString() ?: "—", AppColors.Primary),
                    StatTile("Đang hoạt động", if (loading) null else sum?.activeMethods?.toString() ?: "—", AppColors.Success),
                    StatTile("Tạm dừng", if (loading) null else sum?.pausedMethods?.toString() ?: "—", AppColors.Warning),
                ),
            )
            HeadChips {
                // payment-types lỗi → ẩn chip kiểu (`ARCHITECTURE.md §6`).
                ui.catalog?.takeIf { it.items.isNotEmpty() }?.let { cat ->
                    ChipRow {
                        AppChip("Kiểu: Tất cả", ui.typeId == null, { vm.setType(null) })
                        cat.items.forEach { t -> AppChip(cat.label(t.id, t.name), ui.typeId == t.id, { vm.setType(t.id) }) }
                    }
                }
                ChipRow {
                    AppChip("Trạng thái: Tất cả", ui.status == null, { vm.setStatus(null) })
                    AppChip("Hoạt động", ui.status == PaymentCatalogs.STATUS_ACTIVE, { vm.setStatus(PaymentCatalogs.STATUS_ACTIVE) })
                    AppChip("Tạm dừng", ui.status == PaymentCatalogs.STATUS_PAUSED, { vm.setStatus(PaymentCatalogs.STATUS_PAUSED) })
                }
            }
        }
        if (!compact) head()
        PullToRefreshBox(ui.refreshing, { vm.reload(pull = true) }, Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                if (compact) item("head") { head() }
                when (val l = ui.load) {
                    Loadable.Loading -> item("load") { SkeletonList() }
                    is Loadable.Failed, Loadable.NotFound ->
                        errorItem("Không tải được cấu hình thanh toán", (l as? Loadable.Failed)?.network == true, vm::reload)
                    is Loadable.Forbidden -> Unit
                    is Loadable.Ready -> if (ui.rows.isEmpty()) {
                        item("empty") {
                            if (ui.filtered) {
                                EmptyPanel("Không có phương thức khớp với bộ lọc.", null)
                            } else {
                                EmptyPanel(
                                    "Chưa có phương thức thanh toán nào.",
                                    null,
                                    actionLabel = if (canAdd) "Thêm phương thức" else null,
                                    onAction = { onOpenForm(null, nextOrder) },
                                )
                            }
                        }
                    } else {
                        items(ui.rows, key = { it.id }) { g ->
                            GatewayRow(
                                g = g,
                                kindLabel = g.paymentTypeDisplayName?.takeIf { it.isNotBlank() }
                                    ?: ui.catalog?.label(g.paymentTypeId, g.paymentTypeName)
                                    ?: g.paymentTypeName?.takeIf { it.isNotBlank() } ?: "Mã ${g.paymentTypeId}",
                                canEdit = canEdit,
                                busy = g.id in ui.busy,
                                error = ui.rowErrors[g.id],
                                onOpen = { onOpenForm(g, nextOrder) },
                                onToggle = { vm.toggle(g.id) },
                            )
                        }
                        item {
                            PagingFooter(ui.loadingMore, ui.moreError, ui.hasMore, "Đã hiện hết phương thức", vm::retryMore)
                        }
                    }
                }
            }
        }
        if (canAdd && ui.load is Loadable.Ready && ui.rows.isNotEmpty()) {
            ActionBar { PrimaryButton("Thêm phương thức", { onOpenForm(null, nextOrder) }, Modifier.weight(1f)) }
        }
    }
}

/** Dòng S46: tiêu đề + huy hiệu kiểu · ngân hàng / cổng · số TK · "#thứ tự" · công tắc "Kích hoạt". */
@Composable
private fun GatewayRow(
    g: GatewayDto,
    kindLabel: String,
    canEdit: Boolean,
    busy: Boolean,
    error: String?,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
) {
    ListRow(onClick = if (canEdit) onOpen else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                RowTitle(GatewayRules.title(g)) { AppTag(kindLabel, kind = GatewayRules.tagKind(g)) }
                GatewayRules.subtitle(g).takeIf { it.isNotBlank() }?.let { MutedText(it, maxLines = 2) }
                MutedText(listOfNotNull(g.accountNumber?.takeIf { it.isNotBlank() }, "#${g.sortOrder}").joinToString(" · "))
            }
            AppSwitch(checked = g.isActive, onToggle = onToggle, label = "Kích hoạt", enabled = canEdit, busy = busy)
        }
        error?.let { InlineError(it) }
    }
}
