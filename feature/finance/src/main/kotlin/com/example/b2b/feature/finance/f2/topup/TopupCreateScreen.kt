package com.example.b2b.feature.finance.f2.topup

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
import com.example.b2b.core.designsystem.CapsLabels
import com.example.b2b.core.designsystem.FormIntro
import com.example.b2b.core.designsystem.FormLabel
import com.example.b2b.core.designsystem.FormSection
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.PickerSheet
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.SelectField
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppCheckRow
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppDateField
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.model.Money
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.finance.f2.data.F2Repository
import com.example.b2b.feature.finance.f2.data.FundOptionDto
import com.example.b2b.feature.finance.f2.data.SupplierOptionDto
import com.example.b2b.feature.finance.f2.domain.F2Rules
import com.example.b2b.feature.finance.f2.domain.F2Rules.TopupForm
import com.example.b2b.feature.finance.f2.ui.BackTopBar
import com.example.b2b.feature.finance.f2.ui.discardGuard
import com.example.b2b.feature.finance.f2.ui.failMessage

data class TopupCreateUi(
    val agents: AgentPickerUi = AgentPickerUi(),
    val fundsOpen: Boolean = false,
    val funds: Loadable<List<FundOptionDto>>? = null,
    val errors: Map<String, String> = emptyMap(),
    val confirm: Boolean = false,
    val sending: Boolean = false,
    val submitError: String? = null,
    /** Tạo xong → Id phiếu mới (S41). */
    val createdId: Long? = null,
    /** Timeout / mất mạng khi tạo — về S40 tải lại, **không gửi lại**. */
    val unknown: Boolean = false,
)

fun fundLabel(f: FundOptionDto): String = listOfNotNull(f.accountName, f.accountCode?.takeIf { it.isNotBlank() }?.let { "($it)" })
    .filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Tài khoản #${f.id}" }

/** S42 Thêm mới nạp tiền F2 (AC-10). Nháp trong `SavedStateHandle` (xoay màn không mất). */
@HiltViewModel
class TopupCreateViewModel @Inject constructor(
    private val repo: F2Repository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _form = MutableStateFlow(restore())
    val form: StateFlow<TopupForm> = _form.asStateFlow()

    /** Form lúc mở màn — khác bản này là đã nhập dở (hộp "Bỏ thay đổi?"). */
    val pristine: TopupForm = _form.value
    private val _ui = MutableStateFlow(TopupCreateUi())
    val ui: StateFlow<TopupCreateUi> = _ui.asStateFlow()

    init {
        loadAgents()
        loadFunds()
    }

    private fun restore(): TopupForm {
        val d = TopupForm()
        return TopupForm(
            transactionType = saved[K + "type"] ?: d.transactionType,
            agentId = saved[K + "agent"],
            agentLabel = saved[K + "agentLabel"],
            collector = saved[K + "collector"] ?: "",
            amountDigits = saved[K + "amount"] ?: "",
            currency = saved[K + "currency"] ?: d.currency,
            fundId = saved[K + "fund"],
            fundLabel = saved[K + "fundLabel"],
            description = saved[K + "desc"] ?: "",
            note = saved[K + "note"] ?: "",
            paymentMethod = saved[K + "method"] ?: d.paymentMethod,
            // Ngày thanh toán mặc định hôm nay — xoá được.
            dateDigits = saved[K + "date"] ?: F2Rules.dmyDigits(LocalDate.now()),
            refNo = saved[K + "ref"] ?: "",
            debitAccount = saved[K + "debit"] ?: "",
            creditAccount = saved[K + "credit"] ?: "",
            autoApprove = saved[K + "auto"] ?: false,
        )
    }

    private fun persist(f: TopupForm) {
        saved[K + "type"] = f.transactionType
        saved[K + "agent"] = f.agentId
        saved[K + "agentLabel"] = f.agentLabel
        saved[K + "collector"] = f.collector
        saved[K + "amount"] = f.amountDigits
        saved[K + "currency"] = f.currency
        saved[K + "fund"] = f.fundId
        saved[K + "fundLabel"] = f.fundLabel
        saved[K + "desc"] = f.description
        saved[K + "note"] = f.note
        saved[K + "method"] = f.paymentMethod
        saved[K + "date"] = f.dateDigits
        saved[K + "ref"] = f.refNo
        saved[K + "debit"] = f.debitAccount
        saved[K + "credit"] = f.creditAccount
        saved[K + "auto"] = f.autoApprove
    }

    fun edit(field: String, change: (TopupForm) -> TopupForm) {
        val f = change(_form.value)
        _form.value = f
        persist(f)
        _ui.update { it.copy(errors = it.errors - field, submitError = null) }
    }

    fun loadAgents() {
        _ui.update { it.copy(agents = it.agents.copy(options = null)) }
        viewModelScope.launch {
            val r = repo.dropdown()
            _ui.update { it.copy(agents = it.agents.copy(options = r)) }
        }
    }

    fun loadFunds() {
        _ui.update { it.copy(funds = null) }
        viewModelScope.launch {
            val r = repo.funds()
            _ui.update { it.copy(funds = r) }
        }
    }

    fun openAgents(open: Boolean) = _ui.update { it.copy(agents = it.agents.copy(open = open)) }

    fun pickAgent(o: SupplierOptionDto?) {
        openAgents(false)
        if (o != null) edit("agent") { it.copy(agentId = o.id, agentLabel = agentLabel(o)) }
    }

    fun openFunds(open: Boolean) = _ui.update { it.copy(fundsOpen = open) }

    fun pickFund(o: FundOptionDto?) {
        openFunds(false)
        edit("fund") { it.copy(fundId = o?.id, fundLabel = o?.let(::fundLabel)) }
    }

    /** "Khởi tạo": kiểm ô → có tick "Duyệt chứng từ ngay" thì hỏi lại trước → gửi. */
    fun submit() {
        if (_ui.value.sending) return
        val errors = F2Rules.validateTopup(_form.value)
        if (errors.isNotEmpty()) {
            _ui.update { it.copy(errors = errors, submitError = null) }
            return
        }
        if (_form.value.autoApprove) _ui.update { it.copy(confirm = true) } else send()
    }

    fun dismissConfirm() = _ui.update { it.copy(confirm = false) }

    fun send() {
        if (_ui.value.sending || _ui.value.createdId != null || _ui.value.unknown) return
        _ui.update { it.copy(confirm = false, sending = true, submitError = null) }
        viewModelScope.launch {
            val r = repo.createTopup(F2Rules.topupBody(_form.value))
            _ui.update {
                it.copy(
                    // Tạo xong / chưa rõ → màn sắp rời: giữ khoá. Mở khoá trước khi chuyển màn từng cho chạm dồn tạo
                    // 2 phiếu (dogfood rushed vòng 5).
                    sending = r is WriteResult.Ok || r == WriteResult.Unknown,
                    createdId = (r as? WriteResult.Ok)?.value?.id,
                    unknown = r == WriteResult.Unknown,
                    submitError = if (r == WriteResult.Unknown) null else failMessage(r),
                )
            }
        }
    }

    companion object {
        const val CREATE_UNKNOWN = "Chưa rõ phiếu đã được tạo hay chưa. Kiểm tra danh sách trước khi tạo lại."
        private const val K = "f2c_"
    }
}

@Composable
fun TopupCreateScreen(
    vm: TopupCreateViewModel,
    onBack: () -> Unit,
    onCreated: (Long) -> Unit,
    onUnknown: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val f by vm.form.collectAsStateWithLifecycle()
    LaunchedEffect(ui.createdId) {
        ui.createdId?.let {
            onMessage("Thêm mới nạp tiền F2 thành công!")
            onCreated(it)
        }
    }
    LaunchedEffect(ui.unknown) {
        if (ui.unknown) {
            onMessage(TopupCreateViewModel.CREATE_UNKNOWN)
            onUnknown()
        }
    }
    val err = ui.errors
    val enabled = !ui.sending
    val leave = discardGuard(dirty = f != vm.pristine && ui.createdId == null && !ui.sending, onBack = onBack)
    val scroll = androidx.compose.foundation.rememberScrollState()
    // Gửi mà còn lỗi: cuộn về đầu form (ô lỗi đầu tiên nằm ở trên) — dogfood picky vòng 10: bấm ở cuối form không thấy lỗi.
    LaunchedEffect(err) { if (err.isNotEmpty()) scroll.animateScrollTo(0) }
    CapsLabels {
        Column(Modifier.fillMaxSize().background(AppColors.Bg).imePadding()) {
            BackTopBar("Thêm mới nạp tiền F2", leave, hint = "F2")
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(AppSpace.Md),
                verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
            ) {
                AppCard {
                    FormIntro("Điền đầy đủ thông tin giao dịch và kế toán")
                    FormSection("Thông tin giao dịch", number = 1)
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                        FormLabel("Loại giao dịch *")
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                            listOf(F2Rules.TYPE_COLLECT, F2Rules.TYPE_REFUND).forEach { t ->
                                AppChip(
                                    t,
                                    f.transactionType == t,
                                    { vm.edit("type") { it.copy(transactionType = t) } },
                                    enabled = enabled
                                )
                            }
                        }
                    }
                    SelectField(
                        "Đại lý F2 *",
                        f.agentLabel,
                        "Chọn đại lý",
                        { vm.openAgents(true) },
                        error = err["agent"],
                        enabled = enabled,
                    )
                    AppTextField(
                        "Người thực hiện *",
                        f.collector,
                        { v -> vm.edit("collector") { it.copy(collector = v) } },
                        error = err["collector"],
                        enabled = enabled,
                        placeholder = "Nhập người thực hiện",
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                        AppTextField(
                            "Số tiền *",
                            f.amountDigits,
                            { v -> vm.edit("amount") { it.copy(amountDigits = v.filter(Char::isDigit).trimStart('0').take(13)) } },
                            error = err["amount"],
                            enabled = enabled,
                            keyboardType = KeyboardType.Number,
                            placeholder = "Nhập số tiền",
                        )
                        if (f.amount > 0) MutedText(Money.format(f.amount, f.currency))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                        FormLabel("Loại tiền")
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                            F2Rules.CURRENCIES.forEach { c ->
                                AppChip(c, f.currency == c, { vm.edit("currency") { it.copy(currency = c) } }, enabled = enabled)
                            }
                        }
                    }
                    SelectField("Tài khoản tiền", f.fundLabel, "Chọn tài khoản", { vm.openFunds(true) }, enabled = enabled)
                    AppTextField(
                        "Diễn giải",
                        f.description,
                        { v -> vm.edit("desc") { it.copy(description = v) } },
                        enabled = enabled,
                        placeholder = "Nhập nội dung giao dịch",
                    )
                    AppTextField(
                        "Ghi chú",
                        f.note,
                        { v -> vm.edit("note") { it.copy(note = v) } },
                        enabled = enabled,
                        placeholder = "Nhập tin nhắn biến động số dư hoặc thông tin khác",
                    )
                }
                AppCard {
                    FormSection("Thông tin kế toán", number = 2) { InfoHint("TK Nợ") }
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                        FormLabel("Phương thức thanh toán")
                        // Cuộn ngang: máy hẹp / chữ to không cắt chip thứ ba.
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)
                        ) {
                            F2Rules.PAYMENT_METHODS.forEach { m ->
                                AppChip(m, f.paymentMethod == m, { vm.edit("method") { it.copy(paymentMethod = m) } }, enabled = enabled)
                            }
                        }
                    }
                    AppDateField(
                        "Ngày thanh toán",
                        f.dateDigits,
                        { v -> vm.edit("date") { it.copy(dateDigits = v) } },
                        error = err["date"],
                        enabled = enabled,
                        minDate = java.time.LocalDate.of(2000, 1, 1),
                        maxDate = java.time.LocalDate.now().plusYears(1),
                    )
                    AppTextField(
                        "Mã tham chiếu",
                        f.refNo,
                        { v -> vm.edit("ref") { it.copy(refNo = v) } },
                        enabled = enabled,
                        placeholder = "Nhập mã tham chiếu",
                    )
                    AppTextField(
                        "Tài khoản NỢ",
                        f.debitAccount,
                        { v -> vm.edit("debit") { it.copy(debitAccount = v) } },
                        enabled = enabled,
                        placeholder = "Nhập tài khoản Nợ",
                    )
                    AppTextField(
                        "Tài khoản CÓ",
                        f.creditAccount,
                        { v -> vm.edit("credit") { it.copy(creditAccount = v) } },
                        enabled = enabled,
                        placeholder = "Nhập tài khoản Có",
                        imeAction = ImeAction.Done,
                    )
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppCheckRow(
                                "Duyệt chứng từ ngay",
                                f.autoApprove,
                                { vm.edit("auto") { it.copy(autoApprove = !it.autoApprove) } },
                                Modifier.weight(1f),
                                enabled = enabled,
                            )
                            InfoHint("Duyệt CT")
                        }
                        MutedText("Số dư của đại lý sẽ thay đổi ngay khi tạo")
                    }
                }
            }
            ActionBar(onCancel = leave) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                    ui.submitError?.let { InlineError(it) }
                    PrimaryButton("Khởi tạo", vm::submit, loading = ui.sending, loadingText = "Đang tạo...")
                }
            }
        }
    }
    if (ui.agents.open) {
        AgentPicker(
            ui.agents,
            f.agentId,
            allLabel = null,
            onPick = vm::pickAgent,
            onRetry = vm::loadAgents,
            onDismiss = { vm.openAgents(false) }
        )
    }
    if (ui.fundsOpen) {
        val funds = ui.funds
        PickerSheet(
            title = "Tài khoản tiền",
            options = (funds as? Loadable.Ready)?.value,
            label = ::fundLabel,
            selected = { it.id == f.fundId },
            onPick = vm::pickFund,
            onDismiss = { vm.openFunds(false) },
            allLabel = "Không chọn",
            failed = funds != null && funds !is Loadable.Ready && funds !is Loadable.Loading,
            onRetry = vm::loadFunds,
        )
    }
    if (ui.confirm) {
        val type = f.transactionType.lowercase()
        AppConfirmDialog(
            title = "Tạo và duyệt phiếu?",
            message = "Tạo phiếu $type ${Money.format(f.amount, f.currency)} cho đại lý ${f.agentLabel.orEmpty()}.\n" +
                "Số dư của đại lý sẽ thay đổi ngay khi tạo",
            confirmLabel = "Khởi tạo",
            dismissLabel = "Hủy",
            onConfirm = vm::send,
            onDismiss = vm::dismissConfirm,
        )
    }
}
