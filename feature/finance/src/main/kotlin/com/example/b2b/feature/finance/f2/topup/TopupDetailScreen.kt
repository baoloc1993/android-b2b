package com.example.b2b.feature.finance.f2.topup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.example.b2b.core.designsystem.ActionBar
import com.example.b2b.core.designsystem.DangerButton
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.InfoCard
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.LabelValue
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.model.Money
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.finance.f2.data.F2Repository
import com.example.b2b.feature.finance.f2.data.TopupDto
import com.example.b2b.feature.finance.f2.domain.F2Rules
import com.example.b2b.feature.finance.f2.ui.BackTopBar
import com.example.b2b.feature.finance.f2.ui.LoadStatePanel
import com.example.b2b.feature.finance.f2.ui.StatusTag
import com.example.b2b.feature.finance.f2.ui.failMessage

data class TopupDetailUi(
    val detail: Loadable<TopupDto> = Loadable.Loading,
    /** Tải lại ngầm (sau duyệt / Tải lại) lỗi — giữ dữ liệu cũ, dải lỗi + Thử lại. */
    val refreshFailed: Boolean = false,
    val confirmApprove: Boolean = false,
    val approving: Boolean = false,
    val approveError: String? = null,
    /** Mất mạng / timeout khi duyệt — chưa rõ BE đã duyệt chưa; ẩn nút tới khi tải lại. */
    val approveUnknown: Boolean = false,
    val confirmDelete: Boolean = false,
    val deleting: Boolean = false,
    val deleteError: String? = null,
    val deleted: Boolean = false,
    val message: String? = null,
)

/** S41 Chi tiết phiếu nạp F2 (AC-10, AC-11): Duyệt / Xóa — chỉ phiếu "Chưa duyệt"; lệnh duyệt **không tự gửi lại**. */
@HiltViewModel
class TopupDetailViewModel @Inject constructor(
    private val repo: F2Repository,
    saved: SavedStateHandle,
) : ViewModel() {
    val id: Long = checkNotNull(saved.get<Long>("id"))
    private val _ui = MutableStateFlow(TopupDetailUi())
    val ui: StateFlow<TopupDetailUi> = _ui.asStateFlow()

    init {
        load()
    }

    /** [quiet] = giữ phiếu đang hiện trong lúc tải (sau duyệt, nút "Tải lại"). */
    fun load(quiet: Boolean = _ui.value.detail is Loadable.Ready) {
        if (!quiet) _ui.update { it.copy(detail = Loadable.Loading) }
        viewModelScope.launch {
            val r = repo.topup(id)
            _ui.update {
                if (r is Loadable.Ready || !quiet || it.detail !is Loadable.Ready) {
                    it.copy(detail = r, refreshFailed = false, approveUnknown = if (r is Loadable.Ready) false else it.approveUnknown)
                } else {
                    it.copy(refreshFailed = true)
                }
            }
        }
    }

    fun askApprove(open: Boolean) = _ui.update { it.copy(confirmApprove = open) }

    fun approve() {
        val s = _ui.value
        val d = (s.detail as? Loadable.Ready)?.value ?: return
        if (s.approving || !F2Rules.isPending(d.status)) return
        _ui.update { it.copy(confirmApprove = false, approving = true, approveError = null, approveUnknown = false) }
        viewModelScope.launch {
            val r = repo.approve(id)
            _ui.update {
                it.copy(
                    approving = false,
                    approveUnknown = r == WriteResult.Unknown,
                    approveError = if (r == WriteResult.Unknown) null else failMessage(r),
                    message = if (r is WriteResult.Ok) "Đã duyệt phiếu nạp tiền" else it.message,
                    detail = if (r is WriteResult.Ok) Loadable.Ready(r.value) else it.detail,
                )
            }
            // 200 / 400 / 5xx đều tải lại `agency/{id}`; chưa rõ → người dùng bấm "Tải lại" (`ARCHITECTURE.md §6`).
            if (r != WriteResult.Unknown && r != WriteResult.NotSent && r !is WriteResult.Forbidden) load(quiet = true)
        }
    }

    fun askDelete(open: Boolean) = _ui.update { it.copy(confirmDelete = open) }

    fun delete() {
        val s = _ui.value
        val d = (s.detail as? Loadable.Ready)?.value ?: return
        if (s.deleting || !F2Rules.isPending(d.status)) return
        _ui.update { it.copy(confirmDelete = false, deleting = true, deleteError = null) }
        viewModelScope.launch {
            // Phiếu đã duyệt không được xoá → đọc lại phiếu ngay trước khi xoá: vừa được duyệt nơi khác
            // thì chặn (dogfood breaker vòng 5).
            val fresh = repo.topup(id)
            if (fresh is Loadable.Ready && !F2Rules.isPending(fresh.value.status)) {
                _ui.update { it.copy(deleting = false, detail = fresh, deleteError = DELETE_APPROVED) }
                return@launch
            }
            val r = repo.deleteTopup(id)
            _ui.update { it.copy(deleting = false, deleted = r is WriteResult.Ok, deleteError = failMessage(r)) }
        }
    }

    fun consumeMessage() = _ui.update { it.copy(message = null) }

    companion object {
        const val DELETE_APPROVED = "Phiếu đã được duyệt nên không thể xoá."
        const val APPROVE_UNKNOWN = "Chưa rõ phiếu đã được duyệt hay chưa. Tải lại để kiểm tra."
    }
}

@Composable
fun TopupDetailScreen(
    vm: TopupDetailViewModel,
    canEdit: Boolean,
    canDelete: Boolean,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
    onChanged: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    // Trạng thái phiếu đổi (đã duyệt) → S40 cần tải lại khi quay về.
    val status = (ui.detail as? Loadable.Ready)?.value?.status
    val firstStatus = remember { mutableStateOf<String?>(null) }
    LaunchedEffect(status) {
        if (status == null) return@LaunchedEffect
        if (firstStatus.value == null) firstStatus.value = status else if (status != firstStatus.value) onChanged()
    }
    LaunchedEffect(ui.message) {
        ui.message?.let {
            onMessage(it)
            vm.consumeMessage()
        }
    }
    LaunchedEffect(ui.deleted) {
        if (ui.deleted) {
            onMessage("Xóa bút toán thành công!")
            onDeleted()
        }
    }
    val d = (ui.detail as? Loadable.Ready)?.value
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        BackTopBar(d?.topupCode?.takeIf { it.isNotBlank() } ?: "Phiếu nạp tiền", onBack, hint = "Topup")
        if (d == null) {
            LoadStatePanel(ui.detail, {
                vm.load(quiet = false)
            }, onBack, "Không tải được phiếu nạp tiền", notFoundTitle = "Không tìm thấy phiếu nạp tiền")
            return@Column
        }
        Column(Modifier.fillMaxWidth().background(AppColors.Surface).padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm)) {
            MutedText(d.agencyName.orEmpty().ifBlank { "—" })
        }
        androidx.compose.material3.HorizontalDivider(color = AppColors.Divider)
        if (ui.refreshFailed) {
            ErrorStrip("Không tải lại được phiếu.", "Thử lại", { vm.load(quiet = true) }, Modifier.padding(AppSpace.Md))
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(AppSpace.Md),
            verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
        ) {
            AppCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { StatusTag(d.status) }
                    Text(
                        F2Rules.signedAmount(d.amount, d.currency, d.transactionType),
                        fontSize = AppType.Xl,
                        fontWeight = FontWeight.Bold,
                        color = if (F2Rules.isRefund(d.transactionType)) AppColors.Danger else AppColors.Primary,
                    )
                }
            }
            InfoCard("Thông tin phiếu nạp", icon = Lucide.FileText) {
                Column {
                    LabelValue("Số chứng từ", d.docNo)
                    LabelValue("Loại khách hàng", d.customerType)
                    LabelValue("Mã khách hàng", d.customerCode)
                    LabelValue("Mã đại lý nạp", d.agentCode)
                    LabelValue("Loại tiền", Money.currencyLabel(d.currency).ifBlank { d.currency.orEmpty() })
                    LabelValue("Ngày thanh toán", F2Rules.date(d.paymentDate))
                    LabelValue("Loại giao dịch", d.transactionType)
                    LabelValue("Tài khoản tiền", d.bankAccount)
                    LabelValue("Phương thức TT", d.paymentMethod)
                    LabelValue("Người thu tiền", d.collector)
                    LabelValue("Người tạo", d.creator)
                    LabelValue("Ngày tạo", F2Rules.dateTime(d.createdDate))
                    LabelValue("Người duyệt", d.approver)
                    LabelValue("Ngày duyệt", F2Rules.dateTime(d.approvedDate))
                    LabelValue("Số tham chiếu", d.refNo)
                    LabelValue("Diễn giải", d.description)
                    LabelValue("Ghi chú", d.note)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("TK Nợ / Có", fontSize = AppType.Base, color = AppColors.TextMuted)
                        InfoHint("TK Nợ")
                        Text(
                            listOf(d.debitAccount, d.creditAccount).joinToString(" / ") { it?.takeIf { s -> s.isNotBlank() } ?: "—" },
                            Modifier.weight(1f),
                            fontSize = AppType.Base,
                            color = AppColors.Text,
                            textAlign = TextAlign.Start,
                        )
                    }
                }
            }
        }
        ActionArea(d, ui, canEdit, canDelete, vm)
    }
    if (ui.confirmApprove && d != null) {
        AppConfirmDialog(
            title = "Duyệt phiếu ${d.topupCode.orEmpty()}?",
            message = F2Rules.approveMessage(d.agencyName, d.amount, d.currency, d.transactionType),
            confirmLabel = "Duyệt",
            dismissLabel = "Hủy",
            onConfirm = vm::approve,
            onDismiss = { vm.askApprove(false) },
        )
    }
    if (ui.confirmDelete) {
        AppConfirmDialog(
            title = "Xác nhận xóa",
            message = "Bạn có chắc chắn muốn xóa bút toán nạp tiền này không?",
            destructive = true,
            confirmLabel = "Xóa",
            dismissLabel = "Hủy",
            onConfirm = vm::delete,
            onDismiss = { vm.askDelete(false) },
        )
    }
}

/** Thanh đáy: *Chưa duyệt* → "Duyệt" (C1) + "Xóa" (C8) theo quyền; *Đã duyệt* → một dòng, không nút. */
@Composable
private fun ActionArea(d: TopupDto, ui: TopupDetailUi, canEdit: Boolean, canDelete: Boolean, vm: TopupDetailViewModel) {
    if (!F2Rules.isPending(d.status)) {
        ActionBar {
            Column(Modifier.weight(1f).padding(vertical = AppSpace.Sm), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                MutedText("Phiếu đã duyệt không thể sửa hoặc xoá")
                // 400 "Chỉ có thể duyệt…" rồi tải lại thấy đã duyệt — câu BE vẫn hiện để người duyệt biết vì sao.
                ui.approveError?.let { InlineError(it) }
            }
        }
        return
    }
    val showApprove = F2Rules.canApprove(d.status, canEdit)
    val showDelete = F2Rules.canDelete(d.status, canDelete)
    if (!showApprove && !showDelete) return
    ActionBar {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
            if (ui.approveUnknown) {
                InlineError(TopupDetailViewModel.APPROVE_UNKNOWN)
                LinkButton("Tải lại", { vm.load(quiet = true) })
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                    if (showApprove) {
                        PrimaryButton(
                            "Duyệt",
                            { vm.askApprove(true) },
                            Modifier.weight(1f),
                            loading = ui.approving,
                            loadingText = "Đang duyệt...",
                            enabled = !ui.deleting,
                        )
                    }
                    if (showDelete) {
                        DangerButton(
                            if (ui.deleting) "Đang xóa..." else "Xóa",
                            { vm.askDelete(true) },
                            Modifier.weight(1f),
                            enabled = !ui.deleting && !ui.approving,
                        )
                    }
                }
            }
            ui.approveError?.let { InlineError(it) }
            ui.deleteError?.let { InlineError(it) }
        }
    }
}
