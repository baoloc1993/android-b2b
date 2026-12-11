package com.example.b2b.feature.customer.group

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.ColorDot
import com.example.b2b.core.designsystem.FormLabel
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.OutlineButton
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.customer.data.CustomerRepository
import com.example.b2b.feature.customer.domain.CustomerRules
import com.example.b2b.feature.customer.domain.GroupColors
import com.example.b2b.feature.customer.domain.GroupDraft
import com.example.b2b.feature.customer.domain.GroupErrors
import com.example.b2b.feature.customer.ui.groupColor
import com.example.b2b.feature.customer.ui.writeMessage

/** Trạng thái tấm S32: [draft] null = tấm đóng. */
data class GroupSheetUi(
    val draft: GroupDraft? = null,
    val errors: GroupErrors = GroupErrors(),
    val saving: Boolean = false,
    val error: String? = null,
    /** Nháp lúc mở tấm — khác [draft] là đã nhập dở. */
    val original: GroupDraft? = null,
    /** Tấm đã đóng khi đang nhập dở: nháp giữ ở đây chờ hộp "Bỏ thay đổi?" (Ở lại → mở lại tấm với nháp này). */
    val pendingDiscard: GroupDraft? = null,
)

/**
 * S32 tấm thêm / sửa nhóm — dùng chung cho S30 (thêm) và S31 (sửa). Nháp trong `SavedStateHandle` của ViewModel chủ.
 * Lưu xong → [onSaved] (câu thông báo) để chủ tải lại.
 */
class GroupEditor(
    private val repo: CustomerRepository,
    private val saved: SavedStateHandle,
    private val scope: CoroutineScope,
    private val onSaved: (message: String) -> Unit,
) {
    private val _ui = MutableStateFlow(
        GroupSheetUi(
            draft = saved.get<String>(K_DRAFT)?.let { runCatching { ApiJson.decodeFromString(GroupDraft.serializer(), it) }.getOrNull() }
        ),
    )
    val ui: StateFlow<GroupSheetUi> = _ui.asStateFlow()

    private fun persist() {
        saved[K_DRAFT] = _ui.value.draft?.let { ApiJson.encodeToString(GroupDraft.serializer(), it) }
    }

    fun open(draft: GroupDraft) {
        _ui.value = GroupSheetUi(draft = draft, original = draft)
        persist()
    }

    /**
     * Back / vuốt / "Hủy": nhập dở → hỏi "Bỏ thay đổi?" (dogfood rushed vòng 5: Back mất sạch chữ). Tấm M3 đã tự ẩn khi
     * gọi tới đây nên đóng tấm, giữ nháp trong [GroupSheetUi.pendingDiscard]; "Ở lại" mở lại tấm với nháp đó.
     */
    fun close() {
        val s = _ui.value
        if (s.saving) return
        val d = s.draft
        val dirty = d != null && s.original != null && d != s.original
        _ui.value = if (dirty) GroupSheetUi(original = s.original, pendingDiscard = d) else GroupSheetUi()
        persist()
    }

    fun keepEditing() {
        val s = _ui.value
        val d = s.pendingDiscard ?: return
        _ui.value = GroupSheetUi(draft = d, original = s.original)
        persist()
    }

    fun discard() {
        _ui.value = GroupSheetUi()
        persist()
    }

    fun edit(change: (GroupDraft) -> GroupDraft) {
        val s = _ui.value
        val prev = s.draft ?: return
        if (s.saving) return
        val next = change(prev)
        _ui.update {
            it.copy(
                draft = next,
                errors = GroupErrors(
                    name = s.errors.name.takeIf { next.name == prev.name },
                    criteria = s.errors.criteria.takeIf { next.criteria == prev.criteria },
                    discount = s.errors.discount.takeIf { next.discount == prev.discount },
                ),
                error = null,
            )
        }
        persist()
    }

    fun submit() {
        val s = _ui.value
        val d = s.draft ?: return
        if (s.saving) return
        val errors = CustomerRules.validateGroup(d)
        if (!errors.isEmpty) {
            _ui.update { it.copy(errors = errors, error = null) }
            return
        }
        _ui.update { it.copy(saving = true, error = null) }
        scope.launch {
            val r = repo.upsertGroup(d)
            if (r is WriteResult.Ok) {
                _ui.value = GroupSheetUi()
                persist()
                onSaved(if (d.id > 0) "Cập nhật nhóm khách hàng thành công" else "Tạo nhóm khách hàng thành công")
            } else {
                _ui.update { it.copy(saving = false, error = writeMessage(r)) }
            }
        }
    }

    private companion object {
        const val K_DRAFT = "group_sheet_draft"
    }
}

@Composable
fun GroupSheet(ui: GroupSheetUi, editor: GroupEditor) {
    if (ui.pendingDiscard != null) {
        AppConfirmDialog(
            title = "Bỏ thay đổi?",
            message = "Những gì bạn vừa nhập sẽ không được lưu.",
            confirmLabel = "Bỏ thay đổi",
            dismissLabel = "Ở lại",
            onConfirm = editor::discard,
            onDismiss = editor::keepEditing,
        )
    }
    val d = ui.draft ?: return
    val isEdit = d.id > 0
    AppBottomSheet(
        title = if (isEdit) "Chỉnh sửa nhóm khách hàng" else "Thêm nhóm khách hàng",
        onDismiss = editor::close,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                ui.error?.let { InlineError(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                    OutlineButton("Hủy", editor::close, Modifier.weight(1f))
                    PrimaryButton(
                        if (isEdit) "Lưu thay đổi" else "Tạo nhóm",
                        editor::submit,
                        Modifier.weight(1f),
                        loading = ui.saving,
                        loadingText = "Đang lưu...",
                    )
                }
            }
        },
    ) {
        AppTextField("Tên nhóm *", d.name, { v ->
            editor.edit {
                it.copy(name = v)
            }
        }, error = ui.errors.name, placeholder = "Khách VIP, Khách Gold...")
        AppTextField("Tiêu chí phân loại *", d.criteria, { v ->
            editor.edit {
                it.copy(criteria = v)
            }
        }, error = ui.errors.criteria, placeholder = "Ví dụ: Tổng DT ≥ 50.000.000đ")
        AppTextField(
            "Chiết khấu (%)",
            d.discount,
            { v -> editor.edit { it.copy(discount = v.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6)) } },
            error = ui.errors.discount,
            placeholder = "Nhập chiết khấu",
            keyboardType = KeyboardType.Decimal,
        )
        Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
            FormLabel("Màu nhóm")
            Row(Modifier.offset(x = (-8).dp), horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                GroupColors.ALL.forEach { c ->
                    val on = c == d.color
                    Box(
                        Modifier.size(44.dp)
                            .clickable(role = Role.RadioButton) { editor.edit { it.copy(color = c) } }
                            .semantics {
                                contentDescription = "Màu ${c.name}"
                                selected = on
                            },
                        contentAlignment = Alignment.Center,
                    ) { ColorDot(groupColor(c.hex), size = 28.dp, selected = on) }
                }
            }
            Text(d.color.name, fontSize = AppType.Sm, color = AppColors.TextMuted)
        }
        AppTextField("Mô tả", d.description, { v ->
            editor.edit {
                it.copy(description = v)
            }
        }, imeAction = ImeAction.Done, placeholder = "Mô tả chi tiết về nhóm khách hàng...")
    }
}
