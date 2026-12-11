package com.example.b2b.feature.paymentconfig.fee

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
import kotlinx.serialization.encodeToString
import com.example.b2b.core.designsystem.ActionBar
import com.example.b2b.core.designsystem.ChipRow
import com.example.b2b.core.designsystem.DangerButton
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.FormLabel
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.LoadMoreEffect
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.OutlineButton
import com.example.b2b.core.designsystem.PagingFooter
import com.example.b2b.core.designsystem.PickerSheet
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.RowTitle
import com.example.b2b.core.designsystem.SelectField
import com.example.b2b.core.designsystem.SkeletonList
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppSwitch
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.designsystem.scrollHeadWithList
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.loadable
import com.example.b2b.core.network.write
import com.example.b2b.feature.paymentconfig.data.FeeDto
import com.example.b2b.feature.paymentconfig.data.PaymentConfigRepository
import com.example.b2b.feature.paymentconfig.domain.FeeDraft
import com.example.b2b.feature.paymentconfig.domain.FeeRules
import com.example.b2b.feature.paymentconfig.domain.FeeUnit
import com.example.b2b.feature.paymentconfig.domain.PaymentCatalogs
import com.example.b2b.feature.paymentconfig.domain.PaymentTypeCatalog
import com.example.b2b.feature.paymentconfig.gateway.mapNothing
import com.example.b2b.feature.paymentconfig.ui.CollectMessages
import com.example.b2b.feature.paymentconfig.ui.HeadChips
import com.example.b2b.feature.paymentconfig.ui.RootTopBar
import com.example.b2b.feature.paymentconfig.ui.errorItem
import com.example.b2b.feature.paymentconfig.ui.writeError

data class FeeListUi(
    val typeId: Int? = null,
    val channel: String? = null,
    val status: String? = null,
    val catalog: PaymentTypeCatalog? = null,
    val load: Loadable<Unit> = Loadable.Loading,
    val rows: List<FeeDto> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val loadingMore: Boolean = false,
    val moreError: Boolean = false,
    val refreshing: Boolean = false,
    /** Tấm S49 đang mở với nháp này; null = đóng. */
    val sheet: FeeDraft? = null,
    /** Nháp lúc mở tấm — khác bản này là đã nhập dở (hộp "Bỏ thay đổi?", vòng 7 AC-4). */
    val pristine: FeeDraft? = null,
    val saving: Boolean = false,
    val deleting: Boolean = false,
    val sheetError: String? = null,
    val confirmDelete: Boolean = false,
    val typePicker: Boolean = false,
) {
    val hasMore: Boolean get() = rows.size < total
    val filtered: Boolean get() = typeId != null || channel != null || status != null

    fun typeLabel(f: FeeDto): String = f.paymentTypeDisplayName?.takeIf { it.isNotBlank() }
        ?: catalog?.label(f.paymentTypeId, f.paymentTypeName)
        ?: f.paymentTypeName?.takeIf { it.isNotBlank() } ?: "Mã ${f.paymentTypeId}"

    /** Lựa chọn "Phương thức thanh toán *": danh mục `payment-types`; lỗi (thiếu quyền PAYMENT_GATEWAY) → kiểu có trong danh sách phí. */
    val typeOptions: List<Pair<Int, String>>
        get() = catalog?.items?.map { it.id to catalog.label(it.id, it.name) }
            ?: rows.distinctBy { it.paymentTypeId }.map { it.paymentTypeId to typeLabel(it) }
}

/** S48 Phí thanh toán + tấm S49 (AC-15). Bộ lọc + nháp tấm giữ trong `SavedStateHandle`. */
@HiltViewModel
class FeeListViewModel @Inject constructor(
    private val repo: PaymentConfigRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(
        FeeListUi(
            typeId = saved.get<Int>(K_TYPE),
            channel = saved.get<String>(K_CHANNEL),
            status = saved.get<String>(K_STATUS),
            sheet = saved.get<String>(K_SHEET)?.let { runCatching { ApiJson.decodeFromString<FeeDraft>(it) }.getOrNull() },
            pristine = saved.get<String>(K_PRISTINE)?.let { runCatching { ApiJson.decodeFromString<FeeDraft>(it) }.getOrNull() },
        ),
    )
    val ui: StateFlow<FeeListUi> = _ui.asStateFlow()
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
                it.copy(load = Loadable.Loading, rows = emptyList(), page = 0, total = 0, moreError = false)
            }
        }
        listJob = viewModelScope.launch {
            val s = _ui.value
            when (val r = loadable { repo.fees(s.typeId, s.channel, s.status, 1) }) {
                is Loadable.Ready -> _ui.update {
                    it.copy(load = Loadable.Ready(Unit), rows = r.value.rows, total = r.value.total, page = 1, refreshing = false)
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
            when (val r = loadable { repo.fees(s.typeId, s.channel, s.status, s.page + 1) }) {
                is Loadable.Ready -> _ui.update {
                    val known = it.rows.map { f -> f.id }.toSet()
                    val fresh = r.value.rows.filter { f -> f.id !in known }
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

    fun setChannel(c: String?) {
        _ui.update { it.copy(channel = c) }
        saved[K_CHANNEL] = c
        reload()
    }

    fun setStatus(s: String?) {
        _ui.update { it.copy(status = s) }
        saved[K_STATUS] = s
        reload()
    }

    fun open(row: FeeDto?) {
        val draft = row?.let { FeeRules.fromRow(it, _ui.value.typeLabel(it)) } ?: FeeDraft()
        _ui.update { it.copy(sheet = draft, pristine = draft, sheetError = null, saving = false, deleting = false) }
        saved[K_PRISTINE] = ApiJson.encodeToString(draft)
        persistSheet()
    }

    fun close() {
        if (_ui.value.saving || _ui.value.deleting) return
        _ui.update { it.copy(sheet = null, sheetError = null, confirmDelete = false, typePicker = false) }
        persistSheet()
    }

    fun edit(change: (FeeDraft) -> FeeDraft) {
        val d = _ui.value.sheet ?: return
        _ui.update { it.copy(sheet = change(d), sheetError = null) }
        persistSheet()
    }

    fun openTypePicker(open: Boolean) = _ui.update { it.copy(typePicker = open) }

    fun pickType(id: Int, label: String) {
        edit { it.copy(paymentTypeId = id, paymentTypeLabel = label) }
        _ui.update { it.copy(typePicker = false) }
    }

    private fun persistSheet() {
        saved[K_SHEET] = _ui.value.sheet?.let { ApiJson.encodeToString(it) }
    }

    fun save() {
        val s = _ui.value
        val d = s.sheet ?: return
        if (s.saving || s.deleting) return
        FeeRules.validate(d)?.let { msg ->
            _ui.update { it.copy(sheetError = msg) }
            return
        }
        _ui.update { it.copy(saving = true, sheetError = null) }
        viewModelScope.launch {
            val r = write { repo.saveFee(d) }
            if (r is WriteResult.Ok) {
                _ui.update { it.copy(saving = false, sheet = null) }
                persistSheet()
                _messages.send(if (d.id != 0L) "Cập nhật cấu hình phí thành công!" else "Thêm mới cấu hình phí thành công!")
                reload()
            } else {
                _ui.update { it.copy(saving = false, sheetError = writeError(r)) }
            }
        }
    }

    fun askDelete(open: Boolean) = _ui.update { it.copy(confirmDelete = open) }

    fun delete() {
        val s = _ui.value
        val d = s.sheet ?: return
        if (d.id == 0L || s.saving || s.deleting) return
        _ui.update { it.copy(confirmDelete = false, deleting = true, sheetError = null) }
        viewModelScope.launch {
            val r = write { repo.deleteFee(d.id) }
            if (r is WriteResult.Ok) {
                _ui.update { it.copy(deleting = false, sheet = null) }
                persistSheet()
                _messages.send("Xóa cấu hình phí thành công!")
                reload()
            } else {
                _ui.update { it.copy(deleting = false, sheetError = writeError(r)) }
            }
        }
    }

    private companion object {
        const val K_TYPE = "fe_type"
        const val K_CHANNEL = "fe_channel"
        const val K_STATUS = "fe_status"
        const val K_SHEET = "fe_sheet"
        const val K_PRISTINE = "fe_pristine"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeeListScreen(
    vm: FeeListViewModel,
    canAdd: Boolean,
    canEdit: Boolean,
    canDelete: Boolean,
    onOpenMenu: (() -> Unit)?,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    CollectMessages(vm.messages, onMessage)
    val listState = rememberLazyListState()
    LoadMoreEffect(listState, vm::loadMore)

    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        RootTopBar("Cấu hình phí thanh toán", onOpenMenu, onBack, hint = "NCC")
        if (ui.load is Loadable.Forbidden) {
            ForbiddenPanel(onBack = onBack, functionCode = (ui.load as Loadable.Forbidden).code ?: "PAYMENT_FEE")
            return@Column
        }
        // Đầu danh sách (3 hàng chip): dọc → ghim trên; xoay ngang → cuộn theo danh sách (vòng 7 AC-2).
        val compact = scrollHeadWithList()
        val head: @Composable () -> Unit = {
            HeadChips {
                ui.catalog?.takeIf { it.items.isNotEmpty() }?.let { cat ->
                    ChipRow {
                        AppChip("Phương thức: Tất cả", ui.typeId == null, { vm.setType(null) })
                        cat.items.forEach { t -> AppChip(cat.label(t.id, t.name), ui.typeId == t.id, { vm.setType(t.id) }) }
                    }
                }
                ChipRow {
                    AppChip("Kênh: Tất cả", ui.channel == null, { vm.setChannel(null) })
                    PaymentCatalogs.CHANNELS.forEach { (code, label) -> AppChip(label, ui.channel == code, { vm.setChannel(code) }) }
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
                        errorItem("Không tải được cấu hình phí", (l as? Loadable.Failed)?.network == true, vm::reload)
                    is Loadable.Forbidden -> Unit
                    is Loadable.Ready -> if (ui.rows.isEmpty()) {
                        item("empty") {
                            if (ui.filtered) {
                                EmptyPanel("Không có cấu hình phí khớp với bộ lọc.", null)
                            } else {
                                EmptyPanel(
                                    "Chưa có cấu hình phí nào.",
                                    null,
                                    actionLabel = if (canAdd) "Thêm phí" else null,
                                    onAction = { vm.open(null) }
                                )
                            }
                        }
                    } else {
                        items(ui.rows, key = { it.id }) { f -> FeeRow(f, ui.typeLabel(f), if (canEdit) ({ vm.open(f) }) else null) }
                        item { PagingFooter(ui.loadingMore, ui.moreError, ui.hasMore, "Đã hiện hết cấu hình phí", vm::retryMore) }
                    }
                }
            }
        }
        if (canAdd && ui.load is Loadable.Ready && ui.rows.isNotEmpty()) {
            ActionBar { PrimaryButton("Thêm phí", { vm.open(null) }, Modifier.weight(1f)) }
        }
    }
    // Tấm S49 đóng (Back / vuốt / Hủy / ✕) khi đã nhập dở → hỏi "Bỏ thay đổi?" như S32 (vòng 7 AC-4).
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    val requestClose = {
        val s = ui.sheet
        if (s != null && s != ui.pristine && !ui.saving && !ui.deleting) askDiscard = true else vm.close()
    }
    ui.sheet?.let { d -> FeeSheet(d, ui, vm, canDelete, requestClose) }
    if (askDiscard) {
        AppConfirmDialog(
            title = "Bỏ thay đổi?",
            message = "Những gì bạn vừa nhập sẽ không được lưu.",
            confirmLabel = "Bỏ thay đổi",
            dismissLabel = "Ở lại",
            onConfirm = {
                askDiscard = false
                vm.close()
            },
            onDismiss = { askDiscard = false },
        )
    }
}

/** Dòng S48: tên phương thức + huy hiệu kênh + trạng thái · "Phí TT: …" · "Phí GD: …". */
@Composable
private fun FeeRow(f: FeeDto, name: String, onClick: (() -> Unit)?) {
    ListRow(onClick = onClick) {
        RowTitle(name) {
            f.salesChannel?.takeIf { it.isNotBlank() }?.let { AppTag(PaymentCatalogs.channelLabel(it)) }
            AppTag(
                f.status?.takeIf { it.isNotBlank() } ?: if (f.isActive) PaymentCatalogs.STATUS_ACTIVE else PaymentCatalogs.STATUS_PAUSED,
                kind = if (f.isActive) TagKind.Success else TagKind.Failed,
            )
        }
        MutedText(
            "Phí TT: thu KH ${FeeRules.display(f.paymentFeeCollectCustomer, f.paymentFeeUnit)} · " +
                "trả NCC ${FeeRules.display(f.paymentFeePayProvider, f.paymentFeeUnit)}",
        )
        MutedText(
            "Phí GD: thu KH ${FeeRules.display(f.transactionFeeCollectCustomer, f.transactionFeeUnit)} · " +
                "trả NCC ${FeeRules.display(f.transactionFeePayProvider, f.transactionFeeUnit)}",
        )
    }
}

/** Tấm S49 thêm / sửa phí. Lỗi gửi hiện trong tấm, nháp giữ nguyên. */
@Composable
private fun FeeSheet(d: FeeDraft, ui: FeeListUi, vm: FeeListViewModel, canDelete: Boolean, onRequestClose: () -> Unit) {
    val editing = d.id != 0L
    AppBottomSheet(
        title = if (editing) "Chỉnh sửa phí thanh toán" else "Thêm mới phí thanh toán",
        onDismiss = onRequestClose,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                ui.sheetError?.let { InlineError(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                    OutlineButton("Hủy", onRequestClose, Modifier.weight(1f))
                    PrimaryButton(
                        if (editing) "Lưu thay đổi" else "Khởi tạo",
                        vm::save,
                        Modifier.weight(1f),
                        loading = ui.saving || ui.deleting,
                        loadingText = if (ui.deleting) "Đang xóa..." else "Đang lưu...",
                    )
                }
                if (editing && canDelete) {
                    DangerButton("Xóa", { vm.askDelete(true) }, Modifier.fillMaxWidth(), enabled = !ui.saving && !ui.deleting)
                }
            }
        },
    ) {
        SelectField("Phương thức thanh toán *", d.paymentTypeLabel.ifBlank { null }, "Chọn phương thức", { vm.openTypePicker(true) })
        FormLabel("Kênh bán")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            PaymentCatalogs.CHANNELS.forEach { (code, label) ->
                AppChip(
                    label,
                    d.channel == code,
                    { vm.edit { it.copy(channel = code) } }
                )
            }
        }
        FeeBlock(
            "Phí thanh toán",
            d.payUnit,
            d.payCustomer,
            d.payProvider,
            onSwitch = { vm.edit(FeeRules::switchPayUnit) },
            onCustomer = { t -> vm.edit { it.copy(payCustomer = FeeRules.sanitize(t, it.payUnit)) } },
            onProvider = { t -> vm.edit { it.copy(payProvider = FeeRules.sanitize(t, it.payUnit)) } },
        )
        FeeBlock(
            "Phí giao dịch",
            d.txUnit,
            d.txCustomer,
            d.txProvider,
            onSwitch = { vm.edit(FeeRules::switchTxUnit) },
            onCustomer = { t -> vm.edit { it.copy(txCustomer = FeeRules.sanitize(t, it.txUnit)) } },
            onProvider = { t -> vm.edit { it.copy(txProvider = FeeRules.sanitize(t, it.txUnit)) } },
            last = true,
        )
        FormLabel("Trạng thái")
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            AppChip(PaymentCatalogs.STATUS_ACTIVE, d.active, { vm.edit { it.copy(active = true) } })
            AppChip(PaymentCatalogs.STATUS_PAUSED, !d.active, { vm.edit { it.copy(active = false) } })
        }
    }
    if (ui.typePicker) {
        PickerSheet(
            title = "Phương thức thanh toán",
            options = ui.typeOptions,
            label = { it.second },
            selected = { it.first == d.paymentTypeId },
            onPick = { o -> if (o != null) vm.pickType(o.first, o.second) else vm.openTypePicker(false) },
            onDismiss = { vm.openTypePicker(false) },
            emptyText = "Không tải được danh sách phương thức thanh toán.",
        )
    }
    if (ui.confirmDelete) {
        AppConfirmDialog(
            title = "Xác nhận xóa",
            message = "Bạn có chắc chắn muốn xóa cấu hình phí thanh toán này không?",
            confirmLabel = "Xóa",
            dismissLabel = "Hủy",
            destructive = true,
            onConfirm = vm::delete,
            onDismiss = { vm.askDelete(false) },
        )
    }
}

/** Một khối phí: công tắc % / đ (đổi đơn vị xoá trắng 2 ô) + "Thu khách hàng" + "Trả nhà cung cấp". */
@Composable
private fun FeeBlock(
    title: String,
    unit: FeeUnit,
    customer: String,
    provider: String,
    onSwitch: () -> Unit,
    onCustomer: (String) -> Unit,
    onProvider: (String) -> Unit,
    last: Boolean = false,
) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = AppType.Base, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
            InfoHint("NCC")
            Spacer(Modifier.weight(1f))
            MutedText("đ")
            AppSwitch(unit == FeeUnit.PERCENT, onSwitch, label = "$title tính theo phần trăm")
            MutedText("%")
        }
        val kb = if (unit == FeeUnit.PERCENT) KeyboardType.Decimal else KeyboardType.Number
        val suffix = if (unit == FeeUnit.PERCENT) " (%)" else " (đ)"
        // Ô đ giữ chữ số thuần khi gõ + dòng gợi ý "1.234.000 đ" bên dưới (như S42): chèn dấu chấm ngay trong ô làm con trỏ
        // lệch một vị trí → chữ số bị đảo (dogfood mobile vòng 10 #2).
        val shown: (String) -> String = { raw -> if (unit == FeeUnit.VND) raw else FeeRules.fieldText(raw, unit) }
        val hint: @Composable (String) -> Unit = { raw ->
            if (unit == FeeUnit.VND && raw.isNotEmpty()) MutedText(FeeRules.fieldText(raw, unit) + " đ")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                AppTextField(
                    "Thu khách hàng$suffix",
                    shown(customer),
                    onCustomer,
                    placeholder = "0",
                    keyboardType = kb,
                )
                hint(customer)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                AppTextField(
                    "Trả nhà cung cấp$suffix",
                    shown(provider),
                    onProvider,
                    placeholder = "0",
                    keyboardType = kb,
                    imeAction = if (last) ImeAction.Done else ImeAction.Next,
                )
                hint(provider)
            }
        }
    }
}
