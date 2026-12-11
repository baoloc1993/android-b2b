package com.example.b2b.feature.settings.pricing

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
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
import com.example.b2b.core.designsystem.AdminSectionTitle
import com.example.b2b.core.designsystem.DangerButton
import com.example.b2b.core.designsystem.DashedAddButton
import com.example.b2b.core.designsystem.DmyDate
import com.example.b2b.core.designsystem.FormSection
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.NoticeBanner
import com.example.b2b.core.designsystem.OutlineButton
import com.example.b2b.core.designsystem.PickerSheet
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.SelectField
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppDateField
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.ThousandsTransformation
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.settings.data.SettingsRepository
import com.example.b2b.feature.settings.domain.FeeBlock
import com.example.b2b.feature.settings.domain.FeeErrors
import com.example.b2b.feature.settings.domain.Option
import com.example.b2b.feature.settings.domain.PolicyDraft
import com.example.b2b.feature.settings.domain.PolicyErrors
import com.example.b2b.feature.settings.domain.PricingRules
import com.example.b2b.feature.settings.domain.RuleDraft
import com.example.b2b.feature.settings.domain.RuleErrors
import com.example.b2b.feature.settings.ui.ChipChoice
import com.example.b2b.feature.settings.ui.FieldLabel
import com.example.b2b.feature.settings.ui.LoadableStates
import com.example.b2b.feature.settings.ui.SwitchRow
import com.example.b2b.feature.settings.ui.bringOnError
import com.example.b2b.feature.settings.ui.isCompactHeight
import com.example.b2b.feature.settings.ui.map
import com.example.b2b.feature.settings.ui.writeMessage

/** Tấm S62 đang mở: [index] = vị trí rule đang sửa (null = thêm). */
data class RuleSheetUi(val index: Int?, val draft: RuleDraft, val errors: RuleErrors = RuleErrors())

/** Tấm chọn đang mở ở S61 / S62. */
enum class Picker {
    SYSTEM,
    GROUP,
    PARTNER,
    DOM_TYPE,
    DOM_FORMULA,
    INTL_TYPE,
    INTL_FORMULA,
    R_AIRLINE,
    R_TICKET,
    R_BOOKING,
    R_PAX,
    R_FLIGHT,
    R_DEP_TYPE,
    R_DEP,
    R_ARR_TYPE,
    R_ARR
}

data class PolicyFormUi(
    val isEdit: Boolean,
    val load: Loadable<Unit>,
    val draft: PolicyDraft,
    val initial: PolicyDraft,
    val errors: PolicyErrors = PolicyErrors(),
    val rule: RuleSheetUi? = null,
    val picker: Picker? = null,
    val saving: Boolean = false,
    val submitError: String? = null,
    val askDelete: Boolean = false,
    val deleting: Boolean = false,
    /** Lưu / xoá timeout — mời kiểm danh sách (dogfood edge vòng 6). */
    val unknown: Boolean = false,
    /** Lưu / xoá xong → câu snackbar, điều hướng một lần. */
    val done: String? = null,
) {
    val isDirty: Boolean get() = load is Loadable.Ready && draft != initial && done == null
}

/** S61 Thêm / sửa chính sách + tấm S62 rule (AC-8). Nháp trong `SavedStateHandle`; rules chỉ gửi khi lưu cả form. */
@HiltViewModel
class PolicyFormViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val id: Int = saved.get<Int>("id") ?: 0
    private val kind: String = saved.get<String>("kind") ?: PricingRules.SERVICE
    private val guard = com.example.b2b.feature.settings.ui.TapGuard()
    private val _ui: MutableStateFlow<PolicyFormUi>
    val ui: StateFlow<PolicyFormUi>

    init {
        val draft = saved.get<String>(K_DRAFT)?.let(::decode)
        val initial = saved.get<String>(K_INITIAL)?.let(::decode)
        val ready = draft != null && initial != null
        val fresh = PricingRules.newDraft(kind)
        _ui = MutableStateFlow(
            PolicyFormUi(
                isEdit = id > 0,
                load = if (id == 0 || ready) Loadable.Ready(Unit) else Loadable.Loading,
                draft = draft ?: fresh,
                initial = initial ?: fresh,
            ),
        )
        ui = _ui.asStateFlow()
        if (id > 0 && !ready) load()
    }

    private fun decode(s: String) = runCatching { ApiJson.decodeFromString(PolicyDraft.serializer(), s) }.getOrNull()

    private fun persist() {
        val s = _ui.value
        if (s.load !is Loadable.Ready) return
        saved[K_DRAFT] = ApiJson.encodeToString(PolicyDraft.serializer(), s.draft)
        saved[K_INITIAL] = ApiJson.encodeToString(PolicyDraft.serializer(), s.initial)
    }

    fun load() {
        _ui.update { it.copy(load = Loadable.Loading) }
        viewModelScope.launch {
            val r = repo.policy(id)
            _ui.update {
                if (r is Loadable.Ready) {
                    val d = PricingRules.draftOf(r.value)
                    it.copy(load = Loadable.Ready(Unit), draft = d, initial = d)
                } else {
                    it.copy(load = r.map())
                }
            }
            persist()
        }
    }

    fun edit(change: (PolicyDraft) -> PolicyDraft) {
        if (_ui.value.saving || _ui.value.deleting) return
        _ui.update { it.copy(draft = change(it.draft), errors = PolicyErrors(), submitError = null) }
        persist()
    }

    fun openPicker(p: Picker?) = _ui.update { it.copy(picker = p) }

    fun pick(p: Picker, value: String) {
        when (p) {
            Picker.SYSTEM -> edit { it.copy(systemCode = value) }
            Picker.GROUP -> edit { it.copy(partnerGroup = value) }
            Picker.PARTNER -> edit { it.copy(partnerCode = value) }
            Picker.DOM_TYPE -> edit { it.copy(dom = PricingRules.setFormulaType(it.dom, value)) }
            Picker.DOM_FORMULA -> edit { it.copy(dom = PricingRules.setFormula(it.dom, value)) }
            Picker.INTL_TYPE -> edit { it.copy(intl = PricingRules.setFormulaType(it.intl, value)) }
            Picker.INTL_FORMULA -> edit { it.copy(intl = PricingRules.setFormula(it.intl, value)) }
            else -> editRule { r ->
                when (p) {
                    Picker.R_AIRLINE -> r.copy(airline = value)
                    Picker.R_TICKET -> r.copy(ticketClass = value)
                    Picker.R_BOOKING -> r.copy(bookingClass = value)
                    Picker.R_PAX -> r.copy(paxType = value)
                    Picker.R_FLIGHT -> r.copy(flightType = value)
                    Picker.R_DEP_TYPE -> r.copy(departType = value, depart = PricingRules.setGeoType(value, r.depart))
                    Picker.R_DEP -> r.copy(depart = value)
                    Picker.R_ARR_TYPE -> r.copy(arrivalType = value, arrival = PricingRules.setGeoType(value, r.arrival))
                    else -> r.copy(arrival = value)
                }
            }
        }
        openPicker(null)
    }

    // ── rules ──────────────────────────────────────────────────────────────────

    fun openRule(index: Int?) {
        val d = _ui.value.draft
        if (index == null && !PricingRules.canAddRule(d)) return
        _ui.update { it.copy(rule = RuleSheetUi(index, index?.let { i -> d.rules.getOrNull(i) } ?: RuleDraft())) }
    }

    fun closeRule() {
        guard.mark()
        _ui.update { it.copy(rule = null, picker = null) }
    }

    fun editRule(change: (RuleDraft) -> RuleDraft) =
        _ui.update { s -> s.rule?.let { r -> s.copy(rule = r.copy(draft = change(r.draft), errors = RuleErrors())) } ?: s }

    fun confirmRule() {
        val r = _ui.value.rule ?: return
        val e = PricingRules.validateRule(r.draft, PricingRules.block(_ui.value.draft, r.draft.tripKind))
        if (!e.isEmpty) {
            _ui.update { it.copy(rule = r.copy(errors = e)) }
            return
        }
        edit { d ->
            d.copy(
                rules = if (r.index == null) d.rules + r.draft else d.rules.mapIndexed { i, x -> if (i == r.index) r.draft else x }
            )
        }
        closeRule()
    }

    /** Xoá rule không hỏi (như web) — chỉ trong nháp. */
    fun removeRule(index: Int) = edit { d -> d.copy(rules = d.rules.filterIndexed { i, _ -> i != index }) }

    // ── lưu / xoá ──────────────────────────────────────────────────────────────

    fun submit() {
        val s = _ui.value
        if (s.saving || s.deleting || s.done != null || s.load !is Loadable.Ready || guard.blocked()) return
        val e = PricingRules.validate(s.draft)
        if (!e.isEmpty) {
            _ui.update { it.copy(errors = e, submitError = PricingRules.FILL_REQUIRED) }
            return
        }
        _ui.update { it.copy(saving = true, submitError = null, unknown = false) }
        viewModelScope.launch {
            val r = repo.savePolicy(s.draft)
            _ui.update {
                if (r is WriteResult.Ok) {
                    it.copy(done = if (s.isEdit) "Cập nhật chính sách thành công!" else "Thêm chính sách thành công!")
                } else if (r is WriteResult.Rejected && r.message.contains(PricingRules.DUPLICATE_NAME, ignoreCase = true)) {
                    // Tên trùng: câu nằm TẠI ô "Tên chính sách" (vòng 7 AC-6), không ở dải đáy.
                    it.copy(saving = false, errors = PolicyErrors(name = PricingRules.DUPLICATE_NAME), submitError = null)
                } else {
                    it.copy(
                        saving = false,
                        unknown = r == WriteResult.Unknown,
                        submitError = writeMessage(r, unknown = UNKNOWN_SAVE, forbiddenCode = "PRICE_POLICY.Edit")
                    )
                }
            }
        }
    }

    fun askDelete(open: Boolean) {
        if (open && guard.blocked()) return
        _ui.update { it.copy(askDelete = open) }
    }

    fun delete() {
        val s = _ui.value
        if (s.deleting || s.saving) return
        _ui.update { it.copy(askDelete = false, deleting = true, submitError = null) }
        viewModelScope.launch {
            val r = repo.deletePolicy(id)
            _ui.update {
                if (r is WriteResult.Ok) {
                    it.copy(done = "Xóa chính sách thành công!")
                } else {
                    it.copy(deleting = false, unknown = r == WriteResult.Unknown, submitError = writeMessage(r, unknown = UNKNOWN_SAVE))
                }
            }
        }
    }

    private companion object {
        const val K_DRAFT = "pf_draft"
        const val K_INITIAL = "pf_initial"
        const val UNKNOWN_SAVE = "Chưa rõ thao tác đã được ghi nhận hay chưa. Kiểm tra danh sách chính sách trước khi thử lại."
    }
}

@Composable
fun PolicyFormScreen(
    vm: PolicyFormViewModel,
    canEdit: Boolean,
    canDelete: Boolean,
    onBack: () -> Unit,
    onDone: (String) -> Unit,
    onToList: () -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ui.done) { ui.done?.let(onDone) }
    // Thêm: theo canAdd (route chỉ mở khi có); sửa: thiếu canEdit → chỉ xem.
    val editable = !ui.isEdit || canEdit
    val leave = { if (ui.isDirty && editable) askDiscard = true else onBack() }
    BackHandler(enabled = ui.isDirty && editable) { askDiscard = true }
    val d = ui.draft

    // Vòng 7 AC-1: màn thấp (ngang) + bàn phím → thanh nút đáy nằm trong vùng cuộn, form không co về 0.
    val compact = isCompactHeight()
    val footer: @Composable () -> Unit = {
        val showDelete = ui.isEdit && canDelete && !ui.initial.status
        Column(Modifier.fillMaxWidth().background(AppColors.Surface)) {
            ui.submitError?.let { InlineError(it, Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs)) }
            if (ui.unknown) LinkButton("Về danh sách chính sách", onToList, Modifier.padding(horizontal = AppSpace.Sm))
            if (ui.isEdit && canDelete && ui.initial.status) {
                MutedText("Chỉ được xóa chính sách ở trạng thái Không áp dụng.", Modifier.padding(horizontal = AppSpace.Md))
            }
            if (editable || showDelete) {
                ActionBar {
                    if (showDelete) {
                        DangerButton(
                            if (ui.deleting) "Đang xóa..." else "Xóa",
                            { vm.askDelete(true) },
                            enabled = !ui.deleting && !ui.saving
                        )
                    }
                    if (editable) {
                        PrimaryButton(
                            if (ui.isEdit) "Lưu thay đổi" else "Lưu chính sách",
                            vm::submit,
                            Modifier.weight(1f),
                            loading = ui.saving,
                            loadingText = "Đang lưu...",
                            enabled = !ui.deleting,
                        )
                    }
                }
            }
        }
    }
    Column(Modifier.fillMaxSize().background(AppColors.Bg).imePadding()) {
        AppTopBar(if (editable) PricingRules.title(d.kind, ui.isEdit) else PricingRules.viewTitle(d.kind), "‹", "Quay lại", leave)
        Column(Modifier.weight(1f).fillMaxWidth()) {
            LoadableStates(
                load = ui.load,
                failTitle = "Không tải được chính sách",
                notFound = "Không tìm thấy chính sách.",
                onRetry = vm::load,
                onBack = onBack,
                forbiddenCode = "PRICE_POLICY",
            ) { FormBody(ui, vm, editable, footer = if (compact) footer else null) }
        }
        if (!compact && ui.load is Loadable.Ready) footer()
    }

    ui.rule?.let { RuleSheet(it, d, vm) }
    ui.picker?.let { PickerFor(it, ui, vm) }
    if (ui.askDelete) {
        AppConfirmDialog(
            title = "Xác nhận xóa",
            message = "Bạn có chắc chắn muốn xóa chính sách \"${ui.initial.name}\" không?",
            confirmLabel = "Xóa",
            dismissLabel = "Hủy",
            onConfirm = vm::delete,
            onDismiss = { vm.askDelete(false) },
            destructive = true,
        )
    }
    if (askDiscard) {
        AppConfirmDialog(
            title = "Bỏ thay đổi?",
            message = "Những gì bạn vừa nhập sẽ không được lưu.",
            confirmLabel = "Bỏ thay đổi",
            dismissLabel = "Ở lại",
            onConfirm = {
                askDiscard = false
                onBack()
            },
            onDismiss = { askDiscard = false },
        )
    }
}

@Composable
private fun FormBody(ui: PolicyFormUi, vm: PolicyFormViewModel, editable: Boolean, footer: (@Composable () -> Unit)?) {
    val d = ui.draft
    val e = ui.errors
    val ncc = d.kind == PricingRules.NCC
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(AppSpace.Md),
        verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
    ) {
        if (!editable) MutedText("Bạn chỉ có quyền xem chính sách này.")
        AppCard {
            AdminSectionTitle("Thông tin cơ bản")
            SwitchRow(
                "Trạng thái hoạt động",
                d.status,
                { vm.edit { it.copy(status = !it.status) } },
                enabled = editable,
                // Web `ServiceFeeFormPage`: "Đang áp dụng" / "Không áp dụng" (huy hiệu danh sách S60 vẫn "Áp dụng").
                sub = if (d.status) "Đang áp dụng" else "Không áp dụng",
            )
            AppTextField(
                "Tên chính sách *",
                d.name,
                { v -> vm.edit { it.copy(name = v) } },
                modifier = Modifier.bringOnError(e.name),
                error = e.name,
                enabled = editable,
                placeholder = "Nhập tên chính sách",
            )
            SelectField(
                "Hệ thống *",
                d.systemCode.takeIf { it.isNotBlank() }?.let { PricingRules.label(PricingRules.SYSTEMS, it) },
                "— Chọn hệ thống —",
                { vm.openPicker(Picker.SYSTEM) },
                error = e.system,
                enabled = editable,
            )
            DateField("Ngày hiệu lực *", d.effectiveDigits, e.effective, editable) { v -> vm.edit { it.copy(effectiveDigits = v) } }
            DateField(
                "Ngày hết hạn",
                d.expiryDigits,
                e.expiry,
                editable,
                min = DmyDate.parseDigits(d.effectiveDigits)?.plusDays(1),
            ) { v -> vm.edit { it.copy(expiryDigits = v) } }
        }
        if (ncc) {
            AppCard {
                AdminSectionTitle("Đối tác")
                ChipChoice(
                    "Đối tác áp dụng *",
                    PricingRules.SCOPES,
                    d.partnerScope,
                    { v -> vm.edit { it.copy(partnerScope = v) } },
                    enabled = editable
                )
                when (d.partnerScope) {
                    "GROUP" -> SelectField(
                        "Chọn nhóm đối tác *",
                        d.partnerGroup?.let { PricingRules.label(PricingRules.GROUPS, it) },
                        "— Chọn nhóm đối tác —",
                        { vm.openPicker(Picker.GROUP) },
                        error = e.partner,
                        enabled = editable,
                    )
                    "PARTNER" -> SelectField(
                        "Chọn đối tác *",
                        d.partnerCode?.let { PricingRules.label(PricingRules.AIRLINES, it) },
                        "— Chọn đối tác —",
                        { vm.openPicker(Picker.PARTNER) },
                        error = e.partner,
                        enabled = editable,
                    )
                }
            }
        }
        AppCard {
            AdminSectionTitle(if (ncc) "Phí nhà cung cấp" else "Phí dịch vụ")
            FeeSection(
                "Cấu hình Quốc nội",
                d.dom,
                e.dom,
                ncc,
                editable,
                Picker.DOM_TYPE,
                Picker.DOM_FORMULA,
                vm
            ) { b -> vm.edit { it.copy(dom = b) } }
            FeeSection("Cấu hình Quốc tế", d.intl, e.intl, ncc, editable, Picker.INTL_TYPE, Picker.INTL_FORMULA, vm, last = true) { b ->
                vm.edit {
                    it.copy(intl = b)
                }
            }
        }
        AppCard {
            AdminSectionTitle("Danh sách Rules — Chi phí áp dụng")
            if (d.rules.isEmpty()) MutedText("Chưa có rule nào. Nhấn \"Thêm rule\" để tạo rule đầu tiên.")
            d.rules.forEachIndexed { i, r ->
                Column(Modifier.fillMaxWidth()) {
                    Text(PricingRules.ruleLine(i, r, d), fontSize = AppType.Base)
                    if (editable) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                            LinkButton("Sửa", { vm.openRule(i) })
                            // Xóa rule đỏ như web (`TableActionButton` Xóa đỏ): icon Delete màu danger, vùng chạm 48dp (AC-4).
                            Box(
                                Modifier.size(48.dp).clickable(role = Role.Button, onClickLabel = "Xóa rule ${i + 1}") { vm.removeRule(i) }
                                    .semantics { contentDescription = "Xóa rule ${i + 1}" },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Lucide.Trash2, contentDescription = null, tint = AppColors.Danger) }
                        }
                    }
                }
            }
            if (editable) {
                val can = PricingRules.canAddRule(d)
                DashedAddButton("+ Thêm rule", { vm.openRule(null) }, enabled = can)
                if (!can) MutedText(PricingRules.CONFIGURE_FIRST)
            }
        }
        footer?.let { f -> Box(Modifier.padding(top = AppSpace.Sm)) { f() } }
    }
}

@Composable
private fun DateField(
    label: String,
    digits: String,
    error: String?,
    enabled: Boolean,
    min: java.time.LocalDate? = null,
    onChange: (String) -> Unit,
) {
    AppDateField(
        label,
        digits,
        onChange,
        modifier = Modifier.bringOnError(error),
        error = error,
        enabled = enabled,
        // Lịch chặn ngày trước ngày bắt đầu (dogfood picky vòng 10 #26) — như các tấm khoảng ngày.
        minDate = min ?: java.time.LocalDate.of(2000, 1, 1),
        maxDate = java.time.LocalDate.now().plusYears(10),
    )
}

/** Khối Quốc nội / Quốc tế: Phí dịch vụ công thức khoá; NCC chọn loại + công thức; 3 ô phí (tiền hoặc %). */
@Composable
private fun FeeSection(
    title: String,
    b: FeeBlock,
    e: FeeErrors,
    ncc: Boolean,
    editable: Boolean,
    typePicker: Picker,
    formulaPicker: Picker,
    vm: PolicyFormViewModel,
    last: Boolean = false,
    onChange: (FeeBlock) -> Unit,
) {
    val pct = PricingRules.isPercent(b.formula)
    Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = AppType.Base, fontWeight = FontWeight.SemiBold)
            InfoHint("ADT")
        }
        if (!ncc) {
            FieldLabel("Công thức áp dụng")
            Text(PricingRules.label(PricingRules.FORMULAS, b.formula), fontSize = AppType.Base)
        } else {
            SelectField(
                "Loại công thức *",
                b.formulaType.takeIf { it.isNotBlank() }?.let { PricingRules.label(PricingRules.FORMULA_TYPES, it) },
                "Chọn loại công thức",
                { vm.openPicker(typePicker) },
                error = e.formulaType,
                enabled = editable,
            )
            SelectField(
                "Công thức áp dụng *",
                b.formula.takeIf { it.isNotBlank() }?.let { PricingRules.label(PricingRules.FORMULAS, it) },
                "— Chọn công thức —",
                { vm.openPicker(formulaPicker) },
                error = e.formula,
                enabled = editable && b.formulaType.isNotBlank(),
            )
        }
        val unit = if (pct) " (%)" else " (VND)"
        FeeField("Chi phí — Người lớn (ADT)$unit", b.adt, e.adt, pct, editable) { onChange(b.copy(adt = it)) }
        FeeField("Chi phí — Trẻ em (CHD)$unit", b.chd, e.chd, pct, editable) { onChange(b.copy(chd = it)) }
        FeeField("Chi phí — Trẻ sơ sinh (INF)$unit", b.inf, e.inf, pct, editable, last = last) { onChange(b.copy(inf = it)) }
    }
}

@Composable
private fun FeeField(
    label: String,
    value: String,
    error: String?,
    pct: Boolean,
    enabled: Boolean,
    last: Boolean = false,
    onChange: (String) -> Unit,
) {
    AppTextField(
        label,
        value,
        { onChange(PricingRules.feeInput(it, pct)) },
        modifier = Modifier.bringOnError(error),
        error = error,
        enabled = enabled,
        keyboardType = if (pct) KeyboardType.Decimal else KeyboardType.Number,
        imeAction = if (last) ImeAction.Done else ImeAction.Next,
        // Ô tiền hiện dấu chấm nghìn khi gõ (lưu chữ số thô như cũ); ô phần trăm giữ thập phân (vòng 12 AC-6).
        visualTransformation = if (pct) VisualTransformation.None else ThousandsTransformation,
    )
}

/** Tấm S62 "Thêm rule / Sửa rule — Chi phí áp dụng". */
@Composable
private fun RuleSheet(s: RuleSheetUi, policy: PolicyDraft, vm: PolicyFormViewModel) {
    val r = s.draft
    val e = s.errors
    val block = PricingRules.block(policy, r.tripKind)
    val pct = PricingRules.isPercent(block.formula)
    AppBottomSheet(
        title = if (s.index == null) "Thêm rule — Chi phí áp dụng" else "Sửa rule — Chi phí áp dụng",
        onDismiss = vm::closeRule,
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                OutlineButton("Hủy", vm::closeRule, Modifier.weight(1f))
                PrimaryButton("Xác nhận", vm::confirmRule, Modifier.weight(1f))
            }
        },
    ) {
        NoticeBanner("Lưu ý: Công thức áp dụng trên chính sách và rule phải giống nhau.")
        FormSection("Điều kiện áp dụng", number = 1)
        SelectField("Hãng bay", PricingRules.label(PricingRules.AIRLINES, r.airline), "Tất cả", { vm.openPicker(Picker.R_AIRLINE) })
        SelectField("Hạng vé", PricingRules.label(PricingRules.CLASSES, r.ticketClass), "Tất cả", { vm.openPicker(Picker.R_TICKET) })
        SelectField("Hạng đặt chỗ", PricingRules.label(PricingRules.CLASSES, r.bookingClass), "Tất cả", { vm.openPicker(Picker.R_BOOKING) })
        ChipChoice("Loại hành trình", PricingRules.TRIP_KINDS, r.tripKind, { k -> vm.editRule { PricingRules.setTripKind(it, k) } })
        SelectField("Loại hành khách", PricingRules.label(PricingRules.PAX_TYPES, r.paxType), "Tất cả", { vm.openPicker(Picker.R_PAX) })
        SelectField(
            "Loại chuyến bay",
            PricingRules.label(PricingRules.FLIGHT_TYPES, r.flightType),
            "Tất cả",
            { vm.openPicker(Picker.R_FLIGHT) }
        )
        SelectField(
            "Loại điểm đi",
            PricingRules.label(PricingRules.GEO_TYPES, r.departType),
            "Tất cả",
            { vm.openPicker(Picker.R_DEP_TYPE) }
        )
        SelectField(
            "Điểm đi",
            PricingRules.label(PricingRules.AIRPORTS, r.depart),
            "Tất cả",
            { vm.openPicker(Picker.R_DEP) },
            enabled = r.departType == "AIRPORT",
        )
        SelectField(
            "Loại điểm đến",
            PricingRules.label(PricingRules.GEO_TYPES, r.arrivalType),
            "Tất cả",
            { vm.openPicker(Picker.R_ARR_TYPE) }
        )
        SelectField(
            "Điểm đến",
            PricingRules.label(PricingRules.AIRPORTS, r.arrival),
            "Tất cả",
            { vm.openPicker(Picker.R_ARR) },
            enabled = r.arrivalType == "AIRPORT",
        )
        DateField("Ngày khởi hành từ", r.fromDigits, e.from, true) { v -> vm.editRule { it.copy(fromDigits = v) } }
        DateField("Ngày khởi hành đến", r.toDigits, e.to, true, min = DmyDate.parseDigits(r.fromDigits)) { v ->
            vm.editRule { it.copy(toDigits = v) }
        }
        FormSection("Công thức áp dụng", number = 2)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${PricingRules.label(
                    PricingRules.FORMULA_TYPES,
                    block.formulaType
                )} · ${PricingRules.label(PricingRules.FORMULAS, block.formula)}",
                fontSize = AppType.Base,
            )
        }
        MutedText("Công thức được thiết lập sẵn từ chính sách và không thể thay đổi.")
        FormSection("Chi phí áp dụng", number = 3) { InfoHint("ADT") }
        val unit = if (pct) " (%)" else " (VND)"
        FeeField("Người lớn (ADT) *$unit", r.adt, e.adt, pct, true) { v -> vm.editRule { it.copy(adt = v) } }
        FeeField("Trẻ em (CHD) *$unit", r.chd, e.chd, pct, true) { v -> vm.editRule { it.copy(chd = v) } }
        FeeField("Trẻ sơ sinh (INF) *$unit", r.inf, e.inf, pct, true) { v -> vm.editRule { it.copy(inf = v) } }
        // Lỗi "Mức ưu tiên" nằm tại ô và tự cuộn vào tầm nhìn (trước đây khuất dưới thanh nút của tấm — AC-6).
        AppTextField(
            "Mức ưu tiên",
            r.priority,
            { v -> vm.editRule { it.copy(priority = v.filter(Char::isDigit).take(4)) } },
            modifier = Modifier.bringOnError(e.priority),
            error = e.priority,
            placeholder = "1",
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
        )
    }
}

@Composable
private fun PickerFor(p: Picker, ui: PolicyFormUi, vm: PolicyFormViewModel) {
    val all = Option(PricingRules.ALL, "Tất cả")
    val d = ui.draft
    val r = ui.rule?.draft
    val (title, options, current) = when (p) {
        Picker.SYSTEM -> Triple("Hệ thống", PricingRules.SYSTEMS, d.systemCode)
        Picker.GROUP -> Triple("Nhóm đối tác", PricingRules.GROUPS, d.partnerGroup)
        Picker.PARTNER -> Triple("Đối tác", PricingRules.AIRLINES, d.partnerCode)
        Picker.DOM_TYPE -> Triple("Loại công thức — Quốc nội", PricingRules.FORMULA_TYPES, d.dom.formulaType)
        Picker.DOM_FORMULA -> Triple("Công thức — Quốc nội", PricingRules.formulasFor(d.dom.formulaType), d.dom.formula)
        Picker.INTL_TYPE -> Triple("Loại công thức — Quốc tế", PricingRules.FORMULA_TYPES, d.intl.formulaType)
        Picker.INTL_FORMULA -> Triple("Công thức — Quốc tế", PricingRules.formulasFor(d.intl.formulaType), d.intl.formula)
        Picker.R_AIRLINE -> Triple("Hãng bay", listOf(all) + PricingRules.AIRLINES, r?.airline)
        Picker.R_TICKET -> Triple("Hạng vé", listOf(all) + PricingRules.CLASSES, r?.ticketClass)
        Picker.R_BOOKING -> Triple("Hạng đặt chỗ", listOf(all) + PricingRules.CLASSES, r?.bookingClass)
        Picker.R_PAX -> Triple("Loại hành khách", listOf(all) + PricingRules.PAX_TYPES, r?.paxType)
        Picker.R_FLIGHT -> Triple("Loại chuyến bay", listOf(all) + PricingRules.FLIGHT_TYPES, r?.flightType)
        Picker.R_DEP_TYPE -> Triple("Loại điểm đi", listOf(all) + PricingRules.GEO_TYPES, r?.departType)
        Picker.R_DEP -> Triple("Điểm đi", listOf(all) + PricingRules.AIRPORTS, r?.depart)
        Picker.R_ARR_TYPE -> Triple("Loại điểm đến", listOf(all) + PricingRules.GEO_TYPES, r?.arrivalType)
        Picker.R_ARR -> Triple("Điểm đến", listOf(all) + PricingRules.AIRPORTS, r?.arrival)
    }
    PickerSheet(
        title = title,
        options = options,
        label = { it.label },
        selected = { it.value == current },
        onPick = { o -> if (o != null) vm.pick(p, o.value) else vm.openPicker(null) },
        onDismiss = { vm.openPicker(null) },
    )
}
