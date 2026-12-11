package com.example.b2b.feature.finance.f2.agency

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.example.b2b.core.designsystem.DangerButton
import com.example.b2b.core.designsystem.DateRangePickerSheet
import com.example.b2b.core.designsystem.DmyDate
import com.example.b2b.core.designsystem.InfoCard
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.LabelValue
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.OutlineButton
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.RowTitle
import com.example.b2b.core.designsystem.SearchBox
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTabs
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.StatTile
import com.example.b2b.core.designsystem.StatTilesRow
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.model.Money
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.NOT_SENT_WRITE_MESSAGE
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.finance.f2.data.F2Repository
import com.example.b2b.feature.finance.f2.data.SupplierDto
import com.example.b2b.feature.finance.f2.data.SupplierHistoryItemDto
import com.example.b2b.feature.finance.f2.domain.F2Rules
import com.example.b2b.feature.finance.f2.ui.BackTopBar
import com.example.b2b.feature.finance.f2.ui.LoadStatePanel
import com.example.b2b.feature.finance.f2.ui.PagedBody
import com.example.b2b.feature.finance.f2.ui.Pager
import com.example.b2b.feature.finance.f2.ui.StatusTag
import com.example.b2b.feature.finance.f2.ui.failMessage

/** Kết quả đặt lại mật khẩu — **chỉ trong bộ nhớ** của tấm, không `SavedStateHandle`, không log (`ARCHITECTURE.md §6`). */
data class ResetSheetUi(
    val password: String = "",
    val confirm: String = "",
    val sending: Boolean = false,
    val error: String? = null,
    val forbidden: Boolean = false,
    val resultAccount: String? = null,
    val resultPassword: String? = null,
)

data class AgencyDetailUi(
    val detail: Loadable<SupplierDto> = Loadable.Loading,
    val confirmDelete: Boolean = false,
    val deleting: Boolean = false,
    val deleteError: String? = null,
    val deleted: Boolean = false,
    val reset: ResetSheetUi? = null,
    val dateSheet: Boolean = false,
)

/** S37 Chi tiết đại lý F2 (AC-8, AC-9): tab Thông tin / Lịch sử nạp rút; Đặt lại mật khẩu (S39), Xóa. */
@HiltViewModel
class AgencyDetailViewModel @Inject constructor(
    private val repo: F2Repository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    val id: Long = checkNotNull(saved.get<Long>("id"))
    private val _ui = MutableStateFlow(AgencyDetailUi())
    val ui: StateFlow<AgencyDetailUi> = _ui.asStateFlow()
    val tab: StateFlow<Int> = saved.getStateFlow(K_TAB, 0)
    val keyword: StateFlow<String> = saved.getStateFlow(K_KEYWORD, "")
    val from: StateFlow<String?> = saved.getStateFlow(K_FROM, null)
    val to: StateFlow<String?> = saved.getStateFlow(K_TO, null)
    val history = Pager<SupplierHistoryItemDto, Unit>(viewModelScope, { "${it.recordType}-${it.id}" }) { page ->
        repo.history(id, date(from.value), date(to.value), keyword.value, page)
    }
    private var historyStarted = false

    init {
        load()
        if (tab.value == 1) startHistory()
    }

    fun load() {
        _ui.update { it.copy(detail = Loadable.Loading) }
        viewModelScope.launch {
            val r = repo.supplier(id)
            _ui.update { it.copy(detail = r) }
        }
    }

    /** Sau khi S38 lưu (`v5_refresh`): tải lại chi tiết + lịch sử nếu đã mở. */
    fun refresh() {
        load()
        if (historyStarted) history.reload()
    }

    fun selectTab(i: Int) {
        saved[K_TAB] = i
        if (i == 1) startHistory()
    }

    private fun startHistory() {
        if (historyStarted) return
        historyStarted = true
        history.reload()
    }

    fun setKeyword(text: String) {
        saved[K_KEYWORD] = text
        history.reload(debounceMs = 300)
    }

    fun openDates(open: Boolean) = _ui.update { it.copy(dateSheet = open) }

    /** "Xóa bộ lọc" ở trạng thái rỗng khi đang lọc (vòng 11 AC-8). */
    fun clearFilters() {
        saved[K_KEYWORD] = ""
        saved[K_FROM] = null
        saved[K_TO] = null
        history.reload()
    }

    fun setDates(f: LocalDate?, t: LocalDate?) {
        saved[K_FROM] = f?.toString()
        saved[K_TO] = t?.toString()
        _ui.update { it.copy(dateSheet = false) }
        history.reload()
    }

    // ── Xóa ─────────────────────────────────────────────────────────────────────

    fun askDelete(open: Boolean) = _ui.update { it.copy(confirmDelete = open, deleteError = if (open) null else it.deleteError) }

    fun delete() {
        if (_ui.value.deleting) return
        _ui.update { it.copy(confirmDelete = false, deleting = true, deleteError = null) }
        viewModelScope.launch {
            val r = repo.deleteSupplier(id)
            _ui.update { it.copy(deleting = false, deleted = r is WriteResult.Ok, deleteError = failMessage(r)) }
        }
    }

    // ── S39 Đặt lại mật khẩu ────────────────────────────────────────────────────

    fun openReset(open: Boolean) = _ui.update { it.copy(reset = if (open) ResetSheetUi() else null) }

    fun setPassword(p: String) = _ui.update { s -> s.copy(reset = s.reset?.copy(password = p, error = null)) }

    fun setConfirm(p: String) = _ui.update { s -> s.copy(reset = s.reset?.copy(confirm = p, error = null)) }

    /** Gọi **một lần** khi bấm Lưu; mất mạng → câu "chưa rõ" + người dùng tự bấm lại (`ARCHITECTURE.md §6`). */
    fun savePassword() {
        val r = _ui.value.reset ?: return
        if (r.sending || !F2Rules.canSavePassword(r.password, r.confirm)) return
        _ui.update { it.copy(reset = r.copy(sending = true, error = null, forbidden = false)) }
        viewModelScope.launch {
            val res = repo.resetPassword(id, r.password)
            _ui.update { s ->
                val cur = s.reset ?: return@update s
                s.copy(
                    reset = when (res) {
                        is WriteResult.Ok -> cur.copy(
                            sending = false,
                            password = "",
                            confirm = "",
                            resultAccount = res.value.loginAccount.orEmpty(),
                            resultPassword = res.value.newPassword.orEmpty(),
                        )
                        is WriteResult.Forbidden -> cur.copy(sending = false, forbidden = true)
                        is WriteResult.Rejected -> cur.copy(sending = false, error = RESET_REJECTED)
                        WriteResult.Unknown -> cur.copy(sending = false, error = "Chưa rõ mật khẩu đã được đặt lại hay chưa.")
                        WriteResult.NotSent -> cur.copy(sending = false, error = NOT_SENT_WRITE_MESSAGE)
                        is WriteResult.ServerError -> cur.copy(sending = false, error = failMessage(res))
                    },
                )
            }
        }
    }

    private fun date(s: String?): LocalDate? = s?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    companion object {
        const val RESET_REJECTED = "Đại lý không thuộc quyền quản lý của bạn, hoặc tài khoản đăng nhập không tồn tại."
        private const val K_TAB = "f2d_tab"
        private const val K_KEYWORD = "f2d_keyword"
        private const val K_FROM = "f2d_from"
        private const val K_TO = "f2d_to"
    }
}

@Composable
fun AgencyDetailScreen(
    vm: AgencyDetailViewModel,
    canEdit: Boolean,
    canDelete: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDeleted: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val tab by vm.tab.collectAsStateWithLifecycle()
    LaunchedEffect(ui.deleted) {
        if (ui.deleted) {
            onMessage("Xóa đại lý thành công!")
            onDeleted()
        }
    }
    val d = (ui.detail as? Loadable.Ready)?.value
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        BackTopBar(d?.supplierName?.takeIf { it.isNotBlank() } ?: "Chi tiết đại lý", onBack)
        if (d == null) {
            LoadStatePanel(ui.detail, vm::load, onBack, "Không tải được thông tin đại lý", notFoundTitle = "Không tìm thấy đại lý")
            return@Column
        }
        Column(Modifier.fillMaxWidth().background(AppColors.Surface).padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm)) {
            MutedText(listOfNotNull(d.supplierCode, d.businessName).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "—" })
        }
        androidx.compose.material3.HorizontalDivider(color = AppColors.Divider)
        StatTilesRow(
            listOf(
                StatTile("Số dư còn lại", Money.vnd(d.balance), AppColors.Success),
                StatTile("Hạn mức nợ", Money.vnd(d.debtLimit), AppColors.Warning),
                StatTile("Được phép xuất", Money.vnd(d.allowedIssueAmount), AppColors.Primary),
            ),
        )
        AppTabs(listOf("Thông tin", "Lịch sử nạp rút"), tab, vm::selectTab)
        if (tab == 0) {
            InfoTab(d, canEdit, { vm.openReset(true) }, Modifier.weight(1f))
        } else {
            HistoryTab(vm, onBack, Modifier.weight(1f))
        }
        if (canEdit || canDelete) {
            ActionBar {
                // "Chỉnh sửa" nút đầy như S28 / S31 (một kiểu — vòng 7 AC-4); hai nút một hàng ở chữ 1.3 (AC-2).
                if (canEdit) PrimaryButton("Chỉnh sửa", onEdit, Modifier.weight(1f), enabled = !ui.deleting)
                if (canDelete) {
                    DangerButton(
                        if (ui.deleting) "Đang xóa..." else "Xóa",
                        { vm.askDelete(true) },
                        Modifier.weight(1f),
                        !ui.deleting
                    )
                }
            }
            ui.deleteError?.let {
                InlineError(
                    it,
                    Modifier.fillMaxWidth().background(AppColors.Surface).padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs)
                )
            }
        }
    }
    if (ui.confirmDelete && d != null) {
        AppConfirmDialog(
            title = "Xác nhận xóa",
            message = "Bạn có chắc chắn muốn xóa đại lý ${d.supplierName.orEmpty()} không?",
            confirmLabel = "Xóa",
            dismissLabel = "Hủy",
            destructive = true,
            onConfirm = vm::delete,
            onDismiss = { vm.askDelete(false) },
        )
    }
    val reset = ui.reset
    if (reset != null && d != null) ResetPasswordSheet(d, reset, vm, onMessage)
    if (ui.dateSheet) {
        val from by vm.from.collectAsStateWithLifecycle()
        val to by vm.to.collectAsStateWithLifecycle()
        DateRangePickerSheet(
            "Ngày giao dịch",
            from?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            to?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            vm::setDates,
            { vm.openDates(false) },
        )
    }
}

@Composable
private fun InfoTab(d: SupplierDto, canEdit: Boolean, onReset: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(AppSpace.Md),
        verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
    ) {
        InfoCard("Thông tin đại lý", icon = Lucide.Info) {
            Column {
                LabelValue("Mã đại lý", d.supplierCode)
                LabelValue("Tên doanh nghiệp", d.businessName)
                LabelValue("Người đại diện", d.contactName)
                LabelValue("Số điện thoại", d.phone, onValueClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + d.phone.orEmpty().trim()))) }
                })
                LabelValue("Email", d.email)
                LabelValue("Địa chỉ", d.address)
                LabelValue("Lần nạp cuối", F2Rules.dateTime(d.lastTopupDate))
                LabelValue("Số tiền nạp lần cuối", d.lastTopupAmount?.takeIf { d.lastTopupDate != null }?.let { Money.vnd(it) })
                LabelValue("Tiền bảo lãnh", Money.vnd(d.guaranteeAmount))
                Row(Modifier.fillMaxWidth().padding(vertical = AppSpace.Xs), verticalAlignment = Alignment.CenterVertically) {
                    Text("Trạng thái", Modifier.weight(0.8f), fontSize = AppType.Base, color = AppColors.TextMuted)
                    Box(Modifier.weight(1.2f)) { StatusTag(d.status) }
                }
            }
        }
        InfoCard("Tài khoản đăng nhập", icon = Lucide.KeyRound) {
            LabelValue("Tài khoản đăng nhập", d.loginAccount)
            if (canEdit) OutlineButton("Đặt lại mật khẩu", onReset, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun HistoryTab(vm: AgencyDetailViewModel, onBack: () -> Unit, modifier: Modifier) {
    val keyword by vm.keyword.collectAsStateWithLifecycle()
    val from by vm.from.collectAsStateWithLifecycle()
    val to by vm.to.collectAsStateWithLifecycle()
    val state by vm.history.state.collectAsStateWithLifecycle()
    val filtered = keyword.isNotBlank() || from != null || to != null
    PagedBody(
        state = state,
        pager = vm.history,
        onBack = onBack,
        errorTitle = "Không tải được lịch sử nạp rút",
        emptyTitle = if (filtered) "Không có giao dịch khớp bộ lọc." else "Chưa có giao dịch nạp rút nào",
        emptyAction = if (filtered) "Xóa bộ lọc" else null,
        onEmptyAction = vm::clearFilters,
        endText = "Đã hiện hết giao dịch",
        key = { "${it.recordType}-${it.id}" },
        modifier = modifier,
        head = {
            SearchBox(keyword, vm::setKeyword, "Mã giao dịch, nội dung")
            ChipRow {
                val f = from?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                val t = to?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                AppChip(DmyDate.rangeLabel("Ngày", f, t), f != null || t != null, { vm.openDates(true) })
            }
        },
    ) { HistoryRow(it) }
}

/** Dòng lịch sử: mã GD + loại (Thu tiền / Hoàn tiền / Thanh toán) · số tiền · ngày TT · nội dung · mã ĐH / PNR. */
@Composable
private fun HistoryRow(h: SupplierHistoryItemDto) {
    ListRow(null) {
        RowTitle(h.code.orEmpty()) {
            // Loại giao dịch, không phải trạng thái: Hoàn tiền xám (`WEB-PARITY.md §4` "hoàn = xám"), còn lại thông tin.
            h.transactionType?.takeIf { it.isNotBlank() }?.let {
                AppTag(it, kind = if (F2Rules.isRefund(it)) TagKind.Neutral else TagKind.Info)
            }
        }
        val refund = F2Rules.isRefund(h.transactionType)
        val topup = h.recordType != "Payment"
        Text(
            F2Rules.signedAmount(h.amount, h.currency, h.transactionType, signed = topup),
            fontSize = AppType.Base,
            fontWeight = FontWeight.SemiBold,
            color = when {
                refund -> AppColors.Danger
                topup -> AppColors.Primary
                else -> AppColors.Text
            },
        )
        MutedText(F2Rules.dateTime(h.transactionDate) ?: "—")
        listOfNotNull(h.description, h.note).firstOrNull { it.isNotBlank() }?.let { MutedText(it, maxLines = 2) }
        val refs =
            listOfNotNull(
                h.orderId?.takeIf { it.isNotBlank() }?.let { "Mã ĐH: $it" },
                h.pnr?.takeIf { it.isNotBlank() }?.let { "PNR: $it" }
            )
        if (refs.isNotEmpty()) MutedText(refs.joinToString(" · "))
    }
}
