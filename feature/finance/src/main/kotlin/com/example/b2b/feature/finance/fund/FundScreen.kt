package com.example.b2b.feature.finance.fund

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.b2b.core.designsystem.ActionBar
import com.example.b2b.core.designsystem.ChipRow
import com.example.b2b.core.designsystem.DangerButton
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.FormLabel
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.OutlineButton
import com.example.b2b.core.designsystem.PickerSheet
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.RowTitle
import com.example.b2b.core.designsystem.SearchBox
import com.example.b2b.core.designsystem.SelectField
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.scrollHeadWithList
import com.example.b2b.core.model.Money
import com.example.b2b.feature.finance.fund.data.FundAccountDto
import com.example.b2b.feature.finance.fund.domain.FundDraft
import com.example.b2b.feature.finance.fund.domain.FundField
import com.example.b2b.feature.finance.fund.domain.FundRules
import com.example.b2b.feature.finance.ncc.ui.MetaLine
import com.example.b2b.feature.finance.ncc.ui.StatusTag
import com.example.b2b.feature.finance.ncc.ui.loadItems

/** S44 Quỹ tiền (AC-13): danh sách lọc trên máy + "Thêm tài khoản" + tấm S45. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FundScreen(
    vm: FundViewModel,
    canAdd: Boolean,
    canEdit: Boolean,
    canDelete: Boolean,
    navGlyph: String?,
    onNav: () -> Unit,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(vm) { vm.messages.collect(onMessage) }

    // Đầu danh sách (ô tìm + chip): dọc → ghim trên; xoay ngang → cuộn theo danh sách (vòng 7 AC-2).
    val compact = scrollHeadWithList()
    val head: @Composable () -> Unit = {
        SearchBox(ui.keyword, vm::setKeyword, "Mã, tên tài khoản, ngân hàng, số TK")
        ChipRow {
            AppChip("Loại: ${ui.type ?: "Tất cả"}", ui.type != null, { vm.openPicker(FundPicker.Type) })
            AppChip("Trạng thái: ${ui.status ?: "Tất cả"}", ui.status != null, { vm.openPicker(FundPicker.Status) })
        }
    }
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar("Quỹ tiền", navGlyph, if (navGlyph == "☰") "Menu" else "Quay lại", onNav)
        if (!compact) head()
        PullToRefreshBox(ui.refreshing, { vm.reload(pull = true) }, Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize()) {
                if (compact) item("head") { head() }
                loadItems(ui.load, "Không tải được danh sách quỹ tiền", { vm.reload() }, onBack) {
                    when {
                        ui.all.isEmpty() -> item("empty") {
                            EmptyPanel(
                                "Chưa có tài khoản tiền nào.",
                                null,
                                actionLabel = if (canAdd) "Thêm tài khoản" else null,
                                onAction = vm::openNew,
                            )
                        }
                        ui.rows.isEmpty() -> item("empty") { EmptyPanel("Không có tài khoản nào khớp bộ lọc.", null) }
                        else -> {
                            item("count") {
                                MutedText(
                                    "${ui.rows.size} tài khoản" + if (ui.filtering) " / ${ui.all.size}" else "",
                                    Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm),
                                )
                            }
                            items(ui.rows, key = { it.id }) { a ->
                                FundRow(a, if (canEdit || canDelete) ({ vm.openEdit(a) }) else null)
                            }
                        }
                    }
                }
            }
        }
        // Rỗng: nút Thêm nằm trong khuôn rỗng (DESIGN-SYSTEM §5 "đúng một nút").
        if (canAdd && ui.load is com.example.b2b.core.network.Loadable.Ready && ui.all.isNotEmpty()) {
            ActionBar { PrimaryButton("Thêm tài khoản", vm::openNew, Modifier.weight(1f)) }
        }
    }

    when (ui.picker) {
        FundPicker.Type -> PickerSheet(
            "Loại tài khoản",
            FundRules.ACCOUNT_TYPES,
            { it },
            { it == ui.type },
            vm::setType,
            { vm.openPicker(FundPicker.None) },
            allLabel = "Tất cả",
        )
        FundPicker.Status -> PickerSheet(
            "Trạng thái",
            FundRules.STATUSES,
            { it },
            { it == ui.status },
            vm::setStatus,
            { vm.openPicker(FundPicker.None) },
            allLabel = "Tất cả",
        )
        else -> Unit
    }
    // Tấm S45 đóng (Back / vuốt / nút Hủy / ✕) khi đã nhập dở → hỏi "Bỏ thay đổi?" như S32 (vòng 7 AC-4).
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    val requestClose = {
        val d = ui.draft
        if (d != null && d != ui.pristine && !ui.saving && !ui.deleting) askDiscard = true else vm.closeSheet()
    }
    ui.draft?.let { d ->
        FundSheet(d, ui, readOnly = !d.isNew && !canEdit, canDelete = canDelete && !d.isNew, vm = vm, onRequestClose = requestClose)
    }
    if (askDiscard) {
        AppConfirmDialog(
            title = "Bỏ thay đổi?",
            message = "Những gì bạn vừa nhập sẽ không được lưu.",
            confirmLabel = "Bỏ thay đổi",
            dismissLabel = "Ở lại",
            onConfirm = {
                askDiscard = false
                vm.closeSheet()
            },
            onDismiss = { askDiscard = false },
        )
    }
    if (ui.confirmDelete) {
        AppConfirmDialog(
            title = "Xác nhận xóa",
            message = "Bạn có chắc chắn muốn xóa tài khoản này không?",
            confirmLabel = "Xóa",
            dismissLabel = "Hủy",
            destructive = true,
            onConfirm = vm::delete,
            onDismiss = { vm.askDelete(false) },
        )
    }
}

/** Dòng: **tên tài khoản** + huy hiệu trạng thái · mã · loại · ngân hàng – chi nhánh · số TK · loại tiền. */
@Composable
private fun FundRow(a: FundAccountDto, onClick: (() -> Unit)?) {
    ListRow(onClick) {
        RowTitle(a.accountName.orEmpty()) { StatusTag(a.status) }
        MetaLine(a.accountCode, a.accountType)
        val bank = listOfNotNull(a.bankName, a.bankBranch).filter { it.isNotBlank() }.joinToString(" – ")
        MetaLine(bank, a.accountNumber, Money.currencyLabel(a.currency))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FundSheet(d: FundDraft, ui: FundUi, readOnly: Boolean, canDelete: Boolean, vm: FundViewModel, onRequestClose: () -> Unit) {
    val busy = ui.saving || ui.deleting
    val enabled = !readOnly && !busy
    AppBottomSheet(
        title = if (d.isNew) "Thêm mới tài khoản tiền" else "Chỉnh sửa tài khoản tiền",
        onDismiss = onRequestClose,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                ui.formError?.let { InlineError(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                    OutlineButton("Hủy", onRequestClose, Modifier.weight(1f))
                    if (!readOnly) {
                        PrimaryButton(
                            if (d.isNew) "Khởi tạo" else "Cập nhật",
                            vm::save,
                            Modifier.weight(1f),
                            loading = ui.saving,
                            loadingText = "Đang lưu...",
                            enabled = !ui.deleting,
                        )
                    }
                }
                // "Xóa" một hàng riêng: ba nút một hàng vỡ ở chữ 1.3 (vòng 7 AC-2) — như S49.
                if (canDelete) {
                    DangerButton(if (ui.deleting) "Đang xóa..." else "Xóa", { vm.askDelete(true) }, Modifier.fillMaxWidth(), !busy)
                }
            }
        },
    ) {
        Label("Loại tài khoản *")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm), verticalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            FundRules.ACCOUNT_TYPES.forEach { t -> AppChip(t, d.accountType == t, { vm.setAccountType(t) }, enabled = enabled) }
        }
        ui.errors[FundField.TYPE]?.let { InlineError(it) }
        Label("Loại tiền")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            FundRules.CURRENCIES.forEach { c ->
                AppChip(
                    Money.currencyLabel(c),
                    d.currency == c,
                    { vm.edit(null) { it.copy(currency = c) } },
                    enabled = enabled
                )
            }
        }
        AppTextField(
            "Mã tài khoản *",
            d.accountCode,
            { v -> vm.edit(FundField.CODE) { it.copy(accountCode = v) } },
            error = ui.errors[FundField.CODE],
            enabled = enabled,
            placeholder = "VD: VCB-001",
        )
        AppTextField(
            "Tên tài khoản *",
            d.accountName,
            { v -> vm.edit(FundField.NAME) { it.copy(accountName = v) } },
            error = ui.errors[FundField.NAME],
            enabled = enabled,
            placeholder = "Nhập tên tài khoản",
        )
        SelectField(
            if (d.isCash) "Ngân hàng" else "Ngân hàng *",
            d.bankName.ifBlank { null },
            "Chọn ngân hàng",
            { vm.openPicker(FundPicker.Bank) },
            error = ui.errors[FundField.BANK],
            enabled = enabled && !d.isCash,
        )
        AppTextField(
            "Chi nhánh ngân hàng",
            d.bankBranch,
            { v -> vm.edit(null) { it.copy(bankBranch = v) } },
            enabled = enabled && !d.isCash,
            placeholder = "VD: Hoàn Kiếm — Hà Nội",
        )
        AppTextField(
            "Số tài khoản",
            d.accountNumber,
            { v -> vm.edit(null) { it.copy(accountNumber = v) } },
            enabled = enabled && !d.isCash,
            placeholder = "Nhập số tài khoản",
        )
        AppTextField(
            "Mô tả",
            d.note,
            { v -> vm.edit(null) { it.copy(note = v) } },
            enabled = enabled,
            placeholder = "Nhập mô tả tài khoản",
            imeAction = ImeAction.Done,
        )
        Label("Trạng thái hoạt động")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            FundRules.STATUSES.forEach { s -> AppChip(s, d.status == s, { vm.edit(null) { it.copy(status = s) } }, enabled = enabled) }
        }
        if (readOnly) MutedText("Bạn chỉ có quyền xem tài khoản này.")
    }
    if (ui.picker == FundPicker.Bank) {
        PickerSheet(
            "Ngân hàng",
            FundRules.BANKS,
            { it },
            { it == d.bankName },
            vm::setBank,
            { vm.openPicker(FundPicker.None) },
        )
    }
}

@Composable
private fun Label(text: String) {
    FormLabel(text)
}
