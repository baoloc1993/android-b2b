package com.example.b2b.feature.customer.form

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
import com.example.b2b.core.designsystem.CapsLabels
import com.example.b2b.core.designsystem.FieldPair
import com.example.b2b.core.designsystem.FormIntro
import com.example.b2b.core.designsystem.FormLabel
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.PickerSheet
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.SelectField
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppDateField
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.customer.data.CustomerRepository
import com.example.b2b.feature.customer.data.GroupDto
import com.example.b2b.feature.customer.domain.CustomerDraft
import com.example.b2b.feature.customer.domain.CustomerErrors
import com.example.b2b.feature.customer.domain.CustomerRules
import com.example.b2b.feature.customer.domain.CustomerType
import com.example.b2b.feature.customer.ui.LoadableStates
import com.example.b2b.feature.customer.ui.map
import com.example.b2b.feature.customer.ui.writeMessage

data class CustomerFormUi(
    val isEdit: Boolean,
    val load: Loadable<Unit>,
    val draft: CustomerDraft,
    /** Bản gốc khi mở form — so với [draft] để biết đã sửa chưa (hộp "Bỏ thay đổi?"). */
    val initial: CustomerDraft,
    val errors: CustomerErrors = CustomerErrors(),
    val groups: Loadable<List<GroupDto>> = Loadable.Loading,
    val groupSheet: Boolean = false,
    val saving: Boolean = false,
    val submitError: String? = null,
    /** Lưu xong — UI báo + điều hướng một lần. */
    val savedOk: Boolean = false,
) {
    val isDirty: Boolean get() = load is Loadable.Ready && draft != initial
}

/**
 * S29 Thêm / sửa khách hàng (AC-3). Nháp + bản gốc trong `SavedStateHandle` (JSON) — xoay màn / kill app không mất.
 * Sửa: tải `detail` rồi điền form; body gửi đúng field BE nhận (`CustomerRules.upsertBody`).
 */
@HiltViewModel
class CustomerFormViewModel @Inject constructor(
    private val repo: CustomerRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val id: Int = saved.get<Int>("id") ?: 0
    private val _ui: MutableStateFlow<CustomerFormUi>
    val ui: StateFlow<CustomerFormUi>

    init {
        val draft = saved.get<String>(K_DRAFT)?.let(::decode)
        val initial = saved.get<String>(K_INITIAL)?.let(::decode)
        val ready = draft != null && initial != null
        _ui = MutableStateFlow(
            CustomerFormUi(
                isEdit = id > 0,
                load = if (id == 0 || ready) Loadable.Ready(Unit) else Loadable.Loading,
                draft = draft ?: CustomerDraft(),
                initial = initial ?: CustomerDraft(),
            ),
        )
        ui = _ui.asStateFlow()
        if (id > 0 && !ready) loadDetail()
        loadGroups()
    }

    private fun decode(s: String): CustomerDraft? = runCatching { ApiJson.decodeFromString(CustomerDraft.serializer(), s) }.getOrNull()

    private fun persist() {
        val s = _ui.value
        if (s.load !is Loadable.Ready) return
        saved[K_DRAFT] = ApiJson.encodeToString(CustomerDraft.serializer(), s.draft)
        saved[K_INITIAL] = ApiJson.encodeToString(CustomerDraft.serializer(), s.initial)
    }

    fun loadDetail() {
        _ui.update { it.copy(load = Loadable.Loading) }
        viewModelScope.launch {
            val r = repo.detail(id)
            _ui.update {
                if (r is Loadable.Ready) {
                    val d = CustomerRules.draftOf(r.value)
                    it.copy(load = Loadable.Ready(Unit), draft = d, initial = d)
                } else {
                    it.copy(load = r.map())
                }
            }
            persist()
        }
    }

    fun loadGroups() {
        _ui.update { it.copy(groups = Loadable.Loading) }
        viewModelScope.launch {
            val r = repo.groups("")
            _ui.update { it.copy(groups = if (r is Loadable.Ready) Loadable.Ready(r.value.groups) else r.map()) }
        }
    }

    /** Mọi thay đổi ô: xoá lỗi ô đó + lỗi gửi cũ. */
    fun edit(change: (CustomerDraft) -> CustomerDraft) {
        if (_ui.value.saving) return
        _ui.update { s ->
            val prev = s.draft
            val next = change(prev)
            val e = s.errors
            s.copy(
                draft = next,
                errors = CustomerErrors(
                    fullName = e.fullName.takeIf { next.fullName == prev.fullName && next.type == prev.type },
                    phone = e.phone.takeIf { next.phone == prev.phone },
                    email = e.email.takeIf { next.email == prev.email },
                    dob = e.dob.takeIf { next.dobDigits == prev.dobDigits && next.type == prev.type },
                ),
                submitError = null,
            )
        }
        persist()
    }

    fun openGroups(open: Boolean) = _ui.update { it.copy(groupSheet = open) }

    fun pickGroup(g: GroupDto?) {
        edit { it.copy(groupId = g?.id, groupName = g?.groupName) }
        openGroups(false)
    }

    /** Gửi một lần: đang gửi thì bỏ qua; lỗi giữ nguyên dữ liệu nhập; **không tự gửi lại**. */
    fun submit() {
        val s = _ui.value
        if (s.saving || s.savedOk || s.load !is Loadable.Ready) return
        val errors = CustomerRules.validate(s.draft)
        if (!errors.isEmpty) {
            _ui.update { it.copy(errors = errors, submitError = null) }
            return
        }
        _ui.update { it.copy(saving = true, submitError = null, errors = CustomerErrors()) }
        viewModelScope.launch {
            val r = repo.upsert(s.draft.copy(id = id))
            // Lưu xong giữ khoá tới khi rời màn — mở khoá trước khi chuyển màn là khe chạm dồn (dogfood rushed vòng 5).
            _ui.update { it.copy(saving = r is WriteResult.Ok, savedOk = r is WriteResult.Ok, submitError = writeMessage(r)) }
        }
    }

    private companion object {
        const val K_DRAFT = "cf_draft"
        const val K_INITIAL = "cf_initial"
    }
}

@Composable
fun CustomerFormScreen(vm: CustomerFormViewModel, onBack: () -> Unit, onSaved: (isEdit: Boolean) -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ui.savedOk) { if (ui.savedOk) onSaved(ui.isEdit) }
    val leave = { if (ui.isDirty && !ui.savedOk) askDiscard = true else onBack() }
    BackHandler(enabled = ui.isDirty && !ui.savedOk) { askDiscard = true }

    Column(Modifier.fillMaxSize().background(AppColors.Bg).imePadding()) {
        AppTopBar(if (ui.isEdit) "Chỉnh sửa khách hàng" else "Thêm khách hàng mới", "‹", "Quay lại", leave)
        Column(Modifier.weight(1f).fillMaxWidth()) {
            LoadableStates(
                load = ui.load,
                failTitle = "Không tải được thông tin khách hàng",
                notFound = "Không tìm thấy khách hàng.",
                onRetry = vm::loadDetail,
                onBack = onBack,
                forbiddenCode = "CUSTOMER_LIST",
            ) { FormBody(ui, vm) }
        }
        if (ui.load is Loadable.Ready) {
            Column(Modifier.fillMaxWidth().background(AppColors.Surface)) {
                ui.submitError?.let { InlineError(it, Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs)) }
                ActionBar(onCancel = leave) {
                    PrimaryButton(
                        if (ui.isEdit) "Lưu thay đổi" else "Thêm khách hàng",
                        vm::submit,
                        Modifier.weight(1f),
                        loading = ui.saving,
                        loadingText = "Đang lưu...",
                    )
                }
            }
        }
    }

    if (ui.groupSheet) {
        PickerSheet(
            title = "Nhóm khách hàng",
            options = (ui.groups as? Loadable.Ready)?.value,
            label = { it.groupName.orEmpty().ifBlank { it.groupCode.orEmpty() } },
            selected = { it.id == ui.draft.groupId },
            onPick = vm::pickGroup,
            onDismiss = { vm.openGroups(false) },
            allLabel = "— Không chọn nhóm —",
            failed = ui.groups !is Loadable.Ready && ui.groups != Loadable.Loading,
            onRetry = vm::loadGroups,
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
private fun FormBody(ui: CustomerFormUi, vm: CustomerFormViewModel) {
    val d = ui.draft
    val e = ui.errors
    val business = d.type == CustomerType.BUSINESS
    CapsLabels {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(AppSpace.Md),
            verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
        ) {
            FormIntro(if (ui.isEdit) "Cập nhật thông tin hồ sơ khách hàng" else "Điền đầy đủ thông tin để tạo hồ sơ khách hàng")
            Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                FormLabel("Loại tài khoản *")
                val cfg = androidx.compose.ui.platform.LocalConfiguration.current
                val stack = cfg.fontScale > 1.15f || cfg.screenWidthDp < 340
                val typeChips: @Composable (Modifier) -> Unit = { mod ->
                    CustomerType.entries.forEach { t ->
                        AppChip(
                            t.label,
                            d.type == t,
                            { vm.edit { it.copy(type = t) } },
                            mod,
                            icon = if (t == CustomerType.BUSINESS) Lucide.Building2 else Lucide.User,
                        )
                    }
                }
                // Chữ 1.3 / màn 360dp: hai chip một hàng cắt "Doanh nghiệp" → xếp dọc, mỗi chip cả hàng.
                if (stack) {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Sm)) { typeChips(Modifier.fillMaxWidth()) }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) { typeChips(Modifier.weight(1f)) }
                }
            }
            AppTextField(
                if (business) "Tên công ty *" else "Họ và tên *",
                d.fullName,
                // Giới hạn 100 ký tự tại ô (vòng 7, AC-6).
                { v -> vm.edit { it.copy(fullName = v.take(CustomerRules.MAX_NAME)) } },
                error = e.fullName,
                placeholder = if (business) "Công ty ABC Travel..." else "Nguyễn Văn An...",
            )
            FieldPair(
                {
                    AppTextField(
                        "Số điện thoại *",
                        d.phone,
                        { v -> vm.edit { it.copy(phone = CustomerRules.phoneInput(v)) } },
                        error = e.phone,
                        placeholder = "0901234567",
                        keyboardType = KeyboardType.Phone,
                    )
                },
                {
                    AppTextField(
                        "Email",
                        d.email,
                        { v -> vm.edit { it.copy(email = v.trim()) } },
                        error = e.email,
                        keyboardType = KeyboardType.Email,
                        placeholder = "email@example.com",
                    )
                },
            )
            val groupField: @Composable () -> Unit = {
                SelectField(
                    "Nhóm khách hàng",
                    d.groupName ?: d.groupId?.let { gid ->
                        (ui.groups as? Loadable.Ready)?.value?.firstOrNull { it.id == gid }?.groupName ?: "Nhóm #$gid"
                    },
                    "— Chọn nhóm —",
                    { vm.openGroups(true) },
                )
            }
            if (business) {
                FieldPair(
                    { AppTextField("Mã số thuế", d.taxCode, { v -> vm.edit { it.copy(taxCode = v) } }, placeholder = "0312456789") },
                    {
                        AppTextField(
                            "Người liên hệ",
                            d.contactPerson,
                            { v -> vm.edit { it.copy(contactPerson = v) } },
                            placeholder = "Nguyễn Thị A",
                        )
                    },
                )
                groupField()
            } else {
                FieldPair(
                    {
                        AppDateField(
                            "Ngày sinh",
                            d.dobDigits,
                            { v -> vm.edit { it.copy(dobDigits = v) } },
                            error = e.dob,
                            maxDate = java.time.LocalDate.now(),
                        )
                    },
                    groupField,
                )
            }
            AppTextField(
                "Địa chỉ",
                d.address,
                { v -> vm.edit { it.copy(address = v) } },
                placeholder = "Số nhà, đường, quận/huyện, tỉnh/thành phố"
            )
            AppTextField("Ghi chú", d.note, { v ->
                vm.edit {
                    it.copy(note = v)
                }
            }, imeAction = ImeAction.Done, placeholder = "Ghi chú thêm về khách hàng...")
        }
    }
}
