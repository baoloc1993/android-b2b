package com.example.b2b.feature.finance.f2.payhist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.ChipRow
import com.example.b2b.core.designsystem.LabelValue
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.RowTitle
import com.example.b2b.core.designsystem.SearchBox
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.model.Money
import com.example.b2b.core.network.Loadable
import com.example.b2b.feature.finance.f2.data.F2Repository
import com.example.b2b.feature.finance.f2.data.PaymentHistoryItemDto
import com.example.b2b.feature.finance.f2.data.SupplierOptionDto
import com.example.b2b.feature.finance.f2.domain.F2Rules
import com.example.b2b.feature.finance.f2.topup.AgentPicker
import com.example.b2b.feature.finance.f2.topup.AgentPickerUi
import com.example.b2b.feature.finance.f2.topup.agentLabel
import com.example.b2b.feature.finance.f2.ui.PagedBody
import com.example.b2b.feature.finance.f2.ui.Pager
import com.example.b2b.feature.finance.f2.ui.RootTopBar

/** S43 Lịch sử thanh toán F2 — tối giản, chỉ đọc (AC-12; BE chưa có nguồn ghi, thường rỗng; 500 → khuôn lỗi riêng). */
@HiltViewModel
class F2PaymentHistoryViewModel @Inject constructor(
    private val repo: F2Repository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    val keyword: StateFlow<String> = saved.getStateFlow(K_KEYWORD, "")
    val agentId: StateFlow<Long?> = saved.getStateFlow(K_AGENT, null)
    val agentName: StateFlow<String?> = saved.getStateFlow(K_AGENT_NAME, null)
    private val _picker = MutableStateFlow(AgentPickerUi())
    val picker: StateFlow<AgentPickerUi> = _picker.asStateFlow()
    private val _selected = MutableStateFlow<PaymentHistoryItemDto?>(null)
    val selected: StateFlow<PaymentHistoryItemDto?> = _selected.asStateFlow()
    val pager =
        Pager<PaymentHistoryItemDto, Unit>(viewModelScope, { it.id }) { page -> repo.paymentHistory(agentId.value, keyword.value, page) }

    init {
        pager.reload()
    }

    fun setKeyword(text: String) {
        saved[K_KEYWORD] = text
        pager.reload(debounceMs = 300)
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

    fun select(row: PaymentHistoryItemDto?) {
        _selected.value = row
    }

    private companion object {
        const val K_KEYWORD = "f2p_keyword"
        const val K_AGENT = "f2p_agent"
        const val K_AGENT_NAME = "f2p_agent_name"
    }
}

@Composable
fun F2PaymentHistoryScreen(vm: F2PaymentHistoryViewModel, onOpenMenu: (() -> Unit)?, onBack: () -> Unit) {
    val keyword by vm.keyword.collectAsStateWithLifecycle()
    val agentId by vm.agentId.collectAsStateWithLifecycle()
    val agentName by vm.agentName.collectAsStateWithLifecycle()
    val state by vm.pager.state.collectAsStateWithLifecycle()
    val picker by vm.picker.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val filtered = keyword.isNotBlank() || agentId != null
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        RootTopBar("Lịch sử thanh toán F2", onOpenMenu, onBack, hint = "F2")
        PagedBody(
            state = state,
            pager = vm.pager,
            onBack = onBack,
            errorTitle = "Không tải được lịch sử thanh toán",
            serverMessage = "Vui lòng thử lại.",
            emptyTitle = if (filtered) "Không có giao dịch khớp bộ lọc." else "Chưa có giao dịch thanh toán của đại lý F2 nào.",
            endText = "Đã hiện hết giao dịch",
            key = { it.id },
            modifier = Modifier.weight(1f),
            head = {
                SearchBox(keyword, vm::setKeyword, "Mã giao dịch, khách hàng, mã ĐH")
                ChipRow { AppChip(agentName?.let { "Đại lý: $it" } ?: "Đại lý: Tất cả", agentId != null, { vm.openPicker(true) }) }
            },
        ) { p -> PaymentRow(p) { vm.select(p) } }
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
    selected?.let { p -> PaymentSheet(p) { vm.select(null) } }
}

private fun orderRef(p: PaymentHistoryItemDto): String? =
    listOfNotNull(p.orderCode, p.bookingCode).filter { it.isNotBlank() }.joinToString(" / ").ifBlank { null }

/** Dòng S43: **mã GD** · số tiền · ngày thanh toán · khách hàng · đại lý F2 · mã ĐH / PNR. */
@Composable
private fun PaymentRow(p: PaymentHistoryItemDto, onClick: () -> Unit) {
    ListRow(onClick) {
        RowTitle(p.transactionCode.orEmpty())
        Row(Modifier.fillMaxWidth()) {
            Text(p.customerName.orEmpty().ifBlank { "—" }, Modifier.weight(1f), fontSize = AppType.Base, color = AppColors.Text)
            Text(Money.format(p.amount, Money.currencyLabel(p.currency)), fontSize = AppType.Base, fontWeight = FontWeight.SemiBold)
        }
        MutedText(
            listOfNotNull(F2Rules.dateTime(p.paymentDate), p.childAgencyName).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "—" }
        )
        orderRef(p)?.let { MutedText("Mã ĐH / PNR: $it") }
    }
}

/** Tấm chi tiết từ dữ liệu dòng (không gọi API, như S35). */
@Composable
private fun PaymentSheet(p: PaymentHistoryItemDto, onDismiss: () -> Unit) {
    AppBottomSheet(title = p.transactionCode.orEmpty().ifBlank { "Giao dịch" }, onDismiss = onDismiss) {
        LabelValue("Số tiền", Money.format(p.amount, Money.currencyLabel(p.currency)))
        LabelValue("Ngày thanh toán", F2Rules.dateTime(p.paymentDate))
        LabelValue("Khách hàng", p.customerName)
        LabelValue("Đại lý F2", p.childAgencyName)
        LabelValue("Loại dịch vụ", p.serviceType)
        LabelValue("Mã ĐH", p.orderCode)
        LabelValue("Mã đặt chỗ", p.bookingCode)
        LabelValue("Số vé", p.ticketNumber)
        LabelValue("Hãng HK", p.airline)
        LabelValue("Hành trình", listOfNotNull(p.departure, p.destination).filter { it.isNotBlank() }.joinToString(" → "))
        LabelValue("Ngày đi", F2Rules.date(p.departureDate))
        LabelValue("Nội dung", p.description)
        LabelValue("Diễn giải", p.note)
        Box(Modifier.height(AppSpace.Sm))
    }
}
