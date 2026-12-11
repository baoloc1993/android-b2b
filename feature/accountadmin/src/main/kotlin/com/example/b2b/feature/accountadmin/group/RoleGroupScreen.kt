package com.example.b2b.feature.accountadmin.group

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.FormLabel
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.OutlineButton
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.RowTitle
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.StatusTag
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.accountadmin.data.AccountAdminRepository
import com.example.b2b.feature.accountadmin.data.RoleGroupDto
import com.example.b2b.feature.accountadmin.domain.AccountRules
import com.example.b2b.feature.accountadmin.domain.GroupDraft
import com.example.b2b.feature.accountadmin.domain.GroupErrors
import com.example.b2b.feature.accountadmin.domain.GroupRules
import com.example.b2b.feature.accountadmin.ui.LoadableStates
import com.example.b2b.feature.accountadmin.ui.writeMessage

/** Tấm S58 đang mở: [isEdit] = sửa nhóm tùy chỉnh (mã khoá). */
data class GroupSheetUi(
    val isEdit: Boolean,
    val draft: GroupDraft,
    val initial: GroupDraft,
    val errors: GroupErrors = GroupErrors(),
    val saving: Boolean = false,
    val error: String? = null,
    /** Vuốt / chạm nền / Hủy khi đã gõ → hộp "Bỏ thay đổi?" (dogfood rushed vòng 6). */
    val askDiscard: Boolean = false,
    /** Đổi để dựng lại tấm sau khi người dùng chọn "Ở lại" (tấm đã trượt ẩn). */
    val generation: Int = 0,
)

data class RoleGroupUi(
    val load: Loadable<List<RoleGroupDto>> = Loadable.Loading,
    val refreshing: Boolean = false,
    val refreshError: Boolean = false,
    val sheet: GroupSheetUi? = null,
    val message: String? = null,
)

/** S57 Nhóm quyền (AC-5) + tấm S58. Không có xoá (BE không có API). Nháp tấm trong `SavedStateHandle`. */
@HiltViewModel
class RoleGroupViewModel @Inject constructor(
    private val repo: AccountAdminRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(RoleGroupUi(sheet = restoreSheet()))
    val ui: StateFlow<RoleGroupUi> = _ui.asStateFlow()

    init {
        reload()
    }

    private fun restoreSheet(): GroupSheetUi? {
        val d = saved.get<String>(K_DRAFT)?.let { runCatching { ApiJson.decodeFromString(GroupDraft.serializer(), it) }.getOrNull() }
            ?: return null
        val i = saved.get<String>(K_INITIAL)?.let { runCatching { ApiJson.decodeFromString(GroupDraft.serializer(), it) }.getOrNull() } ?: d
        return GroupSheetUi(saved.get<Boolean>(K_EDIT) == true, d, i)
    }

    private fun persist() {
        val s = _ui.value.sheet
        if (s == null) {
            saved.remove<String>(K_DRAFT)
            saved.remove<String>(K_INITIAL)
            saved.remove<Boolean>(K_EDIT)
        } else {
            saved[K_DRAFT] = ApiJson.encodeToString(GroupDraft.serializer(), s.draft)
            saved[K_INITIAL] = ApiJson.encodeToString(GroupDraft.serializer(), s.initial)
            saved[K_EDIT] = s.isEdit
        }
    }

    fun reload(pull: Boolean = false) {
        _ui.update { if (pull && it.load is Loadable.Ready) it.copy(refreshing = true) else it.copy(load = Loadable.Loading) }
        viewModelScope.launch {
            val r = repo.roleGroups()
            _ui.update {
                if (it.refreshing && r is Loadable.Failed) {
                    it.copy(
                        refreshing = false,
                        refreshError = true
                    )
                } else {
                    it.copy(load = r, refreshing = false, refreshError = false)
                }
            }
        }
    }

    fun consumeMessage() = _ui.update { it.copy(message = null) }

    fun openNew() {
        val d = GroupDraft()
        _ui.update { it.copy(sheet = GroupSheetUi(false, d, d)) }
        persist()
    }

    fun openEdit(g: RoleGroupDto) {
        if (g.isSystem) return
        val d = GroupRules.draftOf(g)
        _ui.update { it.copy(sheet = GroupSheetUi(true, d, d)) }
        persist()
    }

    /** Đóng tấm: đã gõ khác bản gốc → hỏi trước. */
    fun requestClose() {
        val sh = _ui.value.sheet ?: return
        if (sh.saving) return
        if (sh.draft != sh.initial) _ui.update { it.copy(sheet = sh.copy(askDiscard = true)) } else close()
    }

    fun keepEditing() = _ui.update { s ->
        s.sheet?.let { s.copy(sheet = it.copy(askDiscard = false, generation = it.generation + 1)) } ?: s
    }

    fun close() {
        if (_ui.value.sheet?.saving == true) return
        _ui.update { it.copy(sheet = null) }
        persist()
    }

    fun edit(change: (GroupDraft) -> GroupDraft) {
        _ui.update { s ->
            val sh = s.sheet ?: return@update s
            if (sh.saving) return@update s
            val next = change(sh.draft)
            s.copy(
                sheet = sh.copy(
                    draft = next,
                    errors = GroupErrors(
                        code = sh.errors.code.takeIf { next.code == sh.draft.code },
                        name = sh.errors.name.takeIf { next.name == sh.draft.name },
                    ),
                    error = null,
                ),
            )
        }
        persist()
    }

    fun save() {
        val sh = _ui.value.sheet ?: return
        if (sh.saving) return
        val errors = GroupRules.validate(sh.draft)
        if (!errors.isEmpty) {
            _ui.update { it.copy(sheet = sh.copy(errors = errors)) }
            return
        }
        _ui.update { it.copy(sheet = sh.copy(saving = true, error = null)) }
        viewModelScope.launch {
            val r = repo.saveGroup(sh.draft, sh.isEdit)
            when {
                r is WriteResult.Ok -> {
                    _ui.update {
                        it.copy(
                            sheet = null,
                            message = if (sh.isEdit) "Cập nhật nhóm quyền thành công!" else "Tạo nhóm quyền thành công!"
                        )
                    }
                    persist()
                    reload()
                }
                r is WriteResult.Rejected && AccountRules.message(r.message) == GroupRules.DUPLICATE_CODE ->
                    _ui.update { it.copy(sheet = sh.copy(saving = false, errors = GroupErrors(code = GroupRules.DUPLICATE_CODE))) }
                // 404 rỗng khi PUT nhóm hệ thống / nhóm không thuộc đại lý.
                r is WriteResult.Rejected && r.status == 404 -> _ui.update {
                    it.copy(
                        sheet = sh.copy(saving = false, error = GroupRules.SYSTEM_LOCKED)
                    )
                }
                else -> _ui.update { it.copy(sheet = sh.copy(saving = false, error = writeMessage(r))) }
            }
        }
    }

    private companion object {
        const val K_DRAFT = "rg_draft"
        const val K_INITIAL = "rg_initial"
        const val K_EDIT = "rg_edit"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoleGroupScreen(
    vm: RoleGroupViewModel,
    canAdd: Boolean,
    canEdit: Boolean,
    onOpenMenu: (() -> Unit)?,
    onBack: (() -> Unit)?,
    onMessage: (String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(ui.message) {
        ui.message?.let {
            onMessage(it)
            vm.consumeMessage()
        }
    }
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        when {
            onOpenMenu != null -> AppTopBar("Nhóm quyền", "☰", "Menu", onOpenMenu)
            onBack != null -> AppTopBar("Nhóm quyền", "‹", "Quay lại", onBack)
            else -> AppTopBar("Nhóm quyền", null, "", {})
        }
        if (ui.refreshError) {
            ErrorStrip(
                "Không làm mới được danh sách — đang hiện dữ liệu cũ.",
                "Thử lại",
                { vm.reload(pull = true) },
                Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs),
            )
        }
        PullToRefreshBox(ui.refreshing, { vm.reload(pull = true) }, Modifier.weight(1f).fillMaxWidth()) {
            LoadableStates(
                load = ui.load,
                failTitle = "Không tải được nhóm quyền",
                notFound = "Không tìm thấy nhóm quyền.",
                onRetry = { vm.reload() },
                onBack = { onBack?.invoke() ?: onOpenMenu?.invoke() },
                forbiddenCode = "ROLE_GROUP",
            ) { groups ->
                val system = groups.filter { it.isSystem }
                val custom = groups.filterNot { it.isSystem }
                LazyColumn(Modifier.fillMaxSize()) {
                    item { Section("Nhóm hệ thống (cài đặt sẵn) — Không thể chỉnh sửa", hint = true) }
                    items(system, key = { "s_" + it.code }) { GroupRow(it, null) }
                    item { Section("Nhóm tùy chỉnh (${custom.size} nhóm)") }
                    if (custom.isEmpty()) {
                        item {
                            if (canAdd) {
                                EmptyPanel("Chưa có nhóm tùy chỉnh nào.", null, actionLabel = "Tạo nhóm", onAction = vm::openNew)
                            } else {
                                EmptyPanel("Chưa có nhóm tùy chỉnh nào.", null)
                            }
                        }
                    }
                    items(custom, key = { "c_" + it.code }) { g -> GroupRow(g, if (canEdit) ({ vm.openEdit(g) }) else null) }
                }
            }
        }
        val customCount = (ui.load as? Loadable.Ready)?.value?.count { !it.isSystem } ?: 0
        if (canAdd && ui.load is Loadable.Ready && customCount > 0) {
            ActionBar { PrimaryButton("Thêm mới nhóm quyền", vm::openNew, Modifier.weight(1f)) }
        }
    }
    ui.sheet?.let { GroupSheet(it, vm) }
}

@Composable
private fun Section(text: String, hint: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(start = AppSpace.Md, end = AppSpace.Xs, top = AppSpace.Sm, bottom = AppSpace.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            Modifier.weight(1f),
            fontSize = AppType.Sm,
            color = AppColors.TextMuted,
            fontWeight = FontWeight.SemiBold,
        )
        // Mã nhóm quyền (SL, MG…) giải nghĩa một lần ở đầu danh sách (AC-6).
        if (hint) InfoHint("SL")
    }
}

/** Dòng nhóm: **tên** + mã · Hệ thống / Tùy chỉnh · Hoạt động / Dừng hoạt động · mô tả. */
@Composable
private fun GroupRow(g: RoleGroupDto, onClick: (() -> Unit)?) {
    ListRow(onClick) {
        RowTitle(GroupRules.label(g))
        MutedText(g.code)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
            AppTag(if (g.isSystem) "Hệ thống" else "Tùy chỉnh", kind = TagKind.Info)
            // Nhóm: "Hoạt động" xanh lá · "Dừng hoạt động" đỏ (cùng bảng chữ web, AC-3).
            StatusTag(if (g.isActive) "Hoạt động" else "Dừng hoạt động")
        }
        MutedText(g.description?.takeIf { it.isNotBlank() } ?: "—")
    }
}

/** Tấm S58 "Tạo nhóm quyền mới" / "Chỉnh sửa nhóm quyền". */
@Composable
private fun GroupSheet(s: GroupSheetUi, vm: RoleGroupViewModel) {
    if (s.askDiscard) {
        com.example.b2b.core.designsystem.AppConfirmDialog(
            title = "Bỏ thay đổi?",
            message = "Những gì bạn vừa nhập cho nhóm quyền sẽ không được lưu.",
            confirmLabel = "Bỏ thay đổi",
            dismissLabel = "Ở lại",
            onConfirm = vm::close,
            onDismiss = vm::keepEditing,
        )
        return
    }
    androidx.compose.runtime.key(s.generation) { GroupSheetBody(s, vm) }
}

@Composable
private fun GroupSheetBody(s: GroupSheetUi, vm: RoleGroupViewModel) {
    val d = s.draft
    AppBottomSheet(
        title = if (s.isEdit) "Chỉnh sửa nhóm quyền" else "Tạo nhóm quyền mới",
        onDismiss = vm::requestClose,
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                OutlineButton("Hủy", vm::requestClose, Modifier.weight(1f))
                PrimaryButton(
                    if (s.isEdit) "Cập nhật" else "Tạo nhóm quyền",
                    vm::save,
                    Modifier.weight(1f),
                    loading = s.saving,
                    loadingText = "Đang lưu...",
                )
            }
        },
    ) {
        if (s.isEdit) MutedText("Đang sửa: ${s.initial.code} — ${s.initial.name}")
        Box {
            AppTextField(
                "Mã nhóm *",
                d.code,
                { v -> vm.edit { it.copy(code = GroupRules.codeInput(v)) } },
                error = s.errors.code,
                enabled = !s.isEdit && !s.saving,
                placeholder = "VD: MG",
            )
            InfoHint("SL", Modifier.align(Alignment.TopEnd).offset(y = (-AppSpace.Md)))
        }
        MutedText("Tối đa 6 ký tự, viết hoa")
        AppTextField("Tên nhóm *", d.name, { v -> vm.edit { it.copy(name = v) } }, error = s.errors.name, placeholder = "VD: Marketing")
        AppTextField(
            "Mô tả",
            d.description,
            { v -> vm.edit { it.copy(description = v) } },
            placeholder = "Mô tả chức năng và phạm vi của nhóm quyền này",
            imeAction = ImeAction.Done,
        )
        FormLabel("Trạng thái")
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            AppChip("Hoạt động", d.isActive, { vm.edit { it.copy(isActive = true) } })
            AppChip("Dừng hoạt động", !d.isActive, { vm.edit { it.copy(isActive = false) } })
        }
        MutedText("Dừng hoạt động chỉ ẩn nhóm khi gán tài khoản mới, không thu hồi quyền của người đang giữ.")
        s.error?.let { InlineError(it) }
        Column(Modifier.padding(bottom = AppSpace.Sm)) {}
    }
}
