package com.example.b2b.feature.finance.f2.topup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.ActionBar
import com.example.b2b.core.designsystem.ChipRow
import com.example.b2b.core.designsystem.DateRangePickerSheet
import com.example.b2b.core.designsystem.DmyDate
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.PickerSheet
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.RowTitle
import com.example.b2b.core.designsystem.SearchBox
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.StatTile
import com.example.b2b.core.designsystem.StatTilesRow
import com.example.b2b.core.model.Money
import com.example.b2b.core.network.Loadable
import com.example.b2b.feature.finance.f2.data.F2Repository
import com.example.b2b.feature.finance.f2.data.SupplierOptionDto
import com.example.b2b.feature.finance.f2.data.TopupDto
import com.example.b2b.feature.finance.f2.data.TopupSummary
import com.example.b2b.feature.finance.f2.domain.F2Rules
import com.example.b2b.feature.finance.f2.ui.PagedBody
import com.example.b2b.feature.finance.f2.ui.Pager
import com.example.b2b.feature.finance.f2.ui.RootTopBar
import com.example.b2b.feature.finance.f2.ui.StatusTag

/** Tấm chọn đại lý F2 (`supplier/dropdown`) dùng chung S40 / S42 / S43. */
data class AgentPickerUi(val open: Boolean = false, val options: Loadable<List<SupplierOptionDto>>? = null)

fun agentLabel(o: SupplierOptionDto): String = listOfNotNull(o.supplierCode, o.supplierName).filter { it.isNotBlank() }.joinToString(" — ")

/** S40 Nạp tiền F2 (AC-10): tìm 300 ms · chip Đại lý · nút Ngày tạo; bộ lọc trong `SavedStateHandle`. */
@HiltViewModel
class TopupListViewModel @Inject constructor(
    private val repo: F2Repository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    val keyword: StateFlow<String> = saved.getStateFlow(K_KEYWORD, "")
    val agentId: StateFlow<Long?> = saved.getStateFlow(K_AGENT, null)
    val agentName: StateFlow<String?> = saved.getStateFlow(K_AGENT_NAME, null)
    val from: StateFlow<String?> = saved.getStateFlow(K_FROM, null)
    val to: StateFlow<String?> = saved.getStateFlow(K_TO, null)
    private val _picker = MutableStateFlow(AgentPickerUi())
    val picker: StateFlow<AgentPickerUi> = _picker.asStateFlow()
    private val _dateSheet = MutableStateFlow(false)
    val dateSheet: StateFlow<Boolean> = _dateSheet.asStateFlow()

    val pager = Pager<TopupDto, TopupSummary>(viewModelScope, { it.id }) { page ->
        repo.topups(agentId.value, day(from.value), day(to.value), keyword.value, page)
    }

    init {
        pager.reload()
    }

    fun reload() = pager.reload()

    fun setKeyword(text: String) {
        saved[K_KEYWORD] = text
        pager.reload(debounceMs = 300)
    }

    /** "Xóa bộ lọc" ở trạng thái rỗng khi đang lọc (vòng 11 AC-8). */
    fun clearFilters() {
        saved[K_KEYWORD] = ""
        saved[K_AGENT] = null
        saved[K_AGENT_NAME] = null
        saved[K_FROM] = null
        saved[K_TO] = null
        pager.reload()
    }

    fun openPicker(open: Boolean) {
        _picker.update { it.copy(open = open) }
        if (open && _picker.value.options !is Loadable.Ready) loadAgents()
    }

    fun loadAgents() {
        _picker.update { it.copy(options = null) }
        viewModelScope.launch {
            val r = repo.dropdown()
            _picker.update { it.copy(options = r) }
        }
    }

    fun pickAgent(o: SupplierOptionDto?) {
        saved[K_AGENT] = o?.id
        saved[K_AGENT_NAME] = o?.let(::agentLabel)
        _picker.update { it.copy(open = false) }
        pager.reload()
    }

    fun openDates(open: Boolean) {
        _dateSheet.value = open
    }

    fun setDates(f: LocalDate?, t: LocalDate?) {
        saved[K_FROM] = f?.toString()
        saved[K_TO] = t?.toString()
        _dateSheet.value = false
        pager.reload()
    }

    private companion object {
        const val K_KEYWORD = "f2t_keyword"
        const val K_AGENT = "f2t_agent"
        const val K_AGENT_NAME = "f2t_agent_name"
        const val K_FROM = "f2t_from"
        const val K_TO = "f2t_to"
    }
}

internal fun day(s: String?): LocalDate? = s?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

@Composable
fun TopupListScreen(
    vm: TopupListViewModel,
    canAdd: Boolean,
    onOpenMenu: (() -> Unit)?,
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    val keyword by vm.keyword.collectAsStateWithLifecycle()
    val agentId by vm.agentId.collectAsStateWithLifecycle()
    val agentName by vm.agentName.collectAsStateWithLifecycle()
    val from by vm.from.collectAsStateWithLifecycle()
    val to by vm.to.collectAsStateWithLifecycle()
    val state by vm.pager.state.collectAsStateWithLifecycle()
    val picker by vm.picker.collectAsStateWithLifecycle()
    val dateSheet by vm.dateSheet.collectAsStateWithLifecycle()
    val filtered = keyword.isNotBlank() || agentId != null || from != null || to != null
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        RootTopBar("Nạp tiền F2", onOpenMenu, onBack, hint = "F2")
        PagedBody(
            state = state,
            pager = vm.pager,
            onBack = onBack,
            errorTitle = "Không tải được danh sách nạp tiền",
            emptyTitle = if (filtered) "Không có phiếu nạp tiền khớp bộ lọc." else "Chưa có phiếu nạp tiền F2 nào.",
            endText = "Đã hiện hết phiếu nạp tiền",
            key = { it.id },
            modifier = Modifier.weight(1f),
            emptyAction = if (filtered) "Xóa bộ lọc" else if (canAdd) "Thêm mới nạp tiền" else null,
            onEmptyAction = if (filtered) vm::clearFilters else onAdd,
            head = {
                StatTilesRow(
                    listOf(
                        StatTile(
                            "Tổng thu đã duyệt",
                            state.summary?.let { s -> s.totalRevenue?.let { Money.vnd(it) } ?: "—" } ?: dashUnlessLoading(state.load),
                        ),
                        StatTile(
                            "Số giao dịch",
                            state.summary?.let { s -> s.totalTransactions?.toString() ?: state.total.toString() }
                                ?: dashUnlessLoading(state.load),
                        ),
                    ),
                )
                SearchBox(keyword, vm::setKeyword, "Mã nạp tiền, số chứng từ, mã KH, mã đại lý")
                ChipRow {
                    AppChip(agentName?.let { "Đại lý: $it" } ?: "Đại lý: Tất cả", agentId != null, { vm.openPicker(true) })
                    AppChip(DmyDate.rangeLabel("Ngày tạo", day(from), day(to)), from != null || to != null, { vm.openDates(true) })
                }
            },
        ) { t -> TopupRow(t) { onOpen(t.id) } }
        if (canAdd && state.load is Loadable.Ready && (state.rows.isNotEmpty() || filtered)) {
            ActionBar { PrimaryButton("Thêm mới nạp tiền", onAdd) }
        }
    }
    if (picker.open) {
        AgentPicker(
            picker,
            agentId,
            allLabel = "Tất cả",
            onPick = vm::pickAgent,
            onRetry = vm::loadAgents,
            onDismiss = { vm.openPicker(false) }
        )
    }
    if (dateSheet) DateRangePickerSheet("Ngày tạo", day(from), day(to), vm::setDates, { vm.openDates(false) })
}

/** Tấm chọn đại lý F2: tải / lỗi + Thử lại trong tấm (`ARCHITECTURE.md §6`). */
@Composable
fun AgentPicker(
    picker: AgentPickerUi,
    selectedId: Long?,
    allLabel: String?,
    onPick: (SupplierOptionDto?) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val opts = picker.options
    PickerSheet(
        title = "Đại lý F2",
        options = (opts as? Loadable.Ready)?.value,
        label = ::agentLabel,
        selected = { it.id == selectedId },
        onPick = onPick,
        onDismiss = onDismiss,
        allLabel = allLabel,
        failed = opts != null && opts !is Loadable.Ready && opts !is Loadable.Loading,
        onRetry = onRetry,
        emptyText = "Chưa có đại lý F2 nào đang hoạt động.",
    )
}

/** Dòng S40: **mã** + trạng thái · tên đại lý · số tiền (Hoàn tiền đỏ, −) · phương thức · ngày tạo · người tạo. */
@Composable
private fun TopupRow(t: TopupDto, onClick: () -> Unit) {
    ListRow(onClick) {
        RowTitle(t.topupCode.orEmpty()) { StatusTag(t.status) }
        Row(Modifier.fillMaxWidth()) {
            Text(t.agencyName.orEmpty().ifBlank { "—" }, Modifier.weight(1f), fontSize = AppType.Base, color = AppColors.Text)
            Text(
                F2Rules.signedAmount(t.amount, t.currency, t.transactionType, signed = false),
                fontSize = AppType.Base,
                fontWeight = FontWeight.SemiBold,
                color = if (F2Rules.isRefund(t.transactionType)) AppColors.Danger else AppColors.Primary,
            )
        }
        MutedText(listOfNotNull(t.transactionType, t.paymentMethod).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "—" })
        MutedText(
            listOfNotNull(F2Rules.dateTime(t.createdDate), t.creator?.takeIf { it.isNotBlank() }?.let { "Người tạo: $it" })
                .joinToString(" · ").ifBlank { "—" },
        )
    }
}

/** Ô thống kê khi chưa có số: đang tải → skeleton (null), lỗi → "—" (dogfood edge vòng 5). */
private fun dashUnlessLoading(load: Loadable<*>): String? = if (load is Loadable.Loading) null else "—"
