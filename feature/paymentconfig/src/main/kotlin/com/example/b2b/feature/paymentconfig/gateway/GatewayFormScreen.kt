package com.example.b2b.feature.paymentconfig.gateway

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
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
import com.example.b2b.core.designsystem.DangerButton
import com.example.b2b.core.designsystem.ImagePickerBox
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.PickerSheet
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.SelectField
import com.example.b2b.core.designsystem.SentenceLabels
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppCheckRow
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.forbiddenMessage
import com.example.b2b.core.network.write
import com.example.b2b.feature.paymentconfig.data.GatewayDto
import com.example.b2b.feature.paymentconfig.data.ImageCompressor
import com.example.b2b.feature.paymentconfig.data.PaymentConfigRepository
import com.example.b2b.feature.paymentconfig.domain.GatewayDraft
import com.example.b2b.feature.paymentconfig.domain.GatewayField
import com.example.b2b.feature.paymentconfig.domain.GatewayKind
import com.example.b2b.feature.paymentconfig.domain.GatewayRules
import com.example.b2b.feature.paymentconfig.domain.ImageRules
import com.example.b2b.feature.paymentconfig.domain.PaymentCatalogs
import com.example.b2b.feature.paymentconfig.domain.PaymentTypeCatalog
import com.example.b2b.feature.paymentconfig.domain.REQUIRED_MESSAGE
import com.example.b2b.feature.paymentconfig.domain.UPLOAD_FAILED_MESSAGE
import com.example.b2b.feature.paymentconfig.ui.CollectMessages
import com.example.b2b.feature.paymentconfig.ui.writeError

/** Ảnh nào của form: QR ngân hàng (chuyển khoản) hay ảnh văn phòng (tiền mặt). */
enum class ImageSlot { QR, OFFICE }

sealed interface UploadState {
    data object Idle : UploadState

    data object Uploading : UploadState

    data class Failed(val message: String) : UploadState
}

data class GatewayFormUi(
    val draft: GatewayDraft,
    val editing: Boolean,
    val catalog: PaymentTypeCatalog? = null,
    val tried: Boolean = false,
    val qrUpload: UploadState = UploadState.Idle,
    val officeUpload: UploadState = UploadState.Idle,
    /** Xem trước ảnh vừa chọn — mất khi tiến trình chết; URL đã tải lên vẫn ở nháp ("Đã có ảnh — chạm để đổi"). */
    val qrPreview: ImageBitmap? = null,
    val officePreview: ImageBitmap? = null,
    val saving: Boolean = false,
    val deleting: Boolean = false,
    val submitError: String? = null,
    val confirmDelete: Boolean = false,
) {
    val missing: Set<GatewayField> get() = GatewayRules.missing(draft)
    val uploading: Boolean get() = qrUpload == UploadState.Uploading || officeUpload == UploadState.Uploading

    fun fieldError(f: GatewayField): String? = if (tried && f in missing) REQUIRED_MESSAGE else null
}

/** S47 Thêm / sửa phương thức (AC-14). Dữ liệu sửa = dòng `list` truyền qua route (BE không có `detail`). */
@HiltViewModel
class GatewayFormViewModel @Inject constructor(
    private val repo: PaymentConfigRepository,
    private val compressor: ImageCompressor,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val row: GatewayDto? = saved.get<String>("rowJson")?.takeIf { it.isNotBlank() }?.let {
        runCatching { ApiJson.decodeFromString<GatewayDto>(it) }.getOrNull()
    }
    private val nextOrder: Int = saved.get<Int>("nextOrder") ?: 1

    private val _ui = MutableStateFlow(
        GatewayFormUi(
            draft = saved.get<String>(K_DRAFT)?.let { runCatching { ApiJson.decodeFromString<GatewayDraft>(it) }.getOrNull() }
                ?: row?.let { GatewayRules.fromRow(it, repo.cachedTypes()) }
                ?: GatewayRules.newDraft(nextOrder),
            editing = row != null,
            catalog = repo.cachedTypes(),
            tried = saved.get<Boolean>(K_TRIED) ?: false,
        ),
    )
    val ui: StateFlow<GatewayFormUi> = _ui.asStateFlow()

    /** Nháp lúc mở màn — khác bản này là đã nhập dở (hộp "Bỏ thay đổi?", dogfood newbie vòng 5). */
    val pristine: GatewayDraft = _ui.value.draft
    private val _done = Channel<String>(Channel.BUFFERED)

    /** Lưu / xoá xong → câu thành công; màn gọi về S46 và đặt cờ tải lại. */
    val done: Flow<String> = _done.receiveAsFlow()

    init {
        viewModelScope.launch {
            val cat = repo.paymentTypes()
            _ui.update { it.copy(catalog = cat) }
        }
    }

    fun edit(change: (GatewayDraft) -> GatewayDraft) {
        _ui.update { it.copy(draft = change(it.draft), submitError = null) }
        saved[K_DRAFT] = ApiJson.encodeToString(_ui.value.draft)
    }

    fun setOfficeTitle(text: String) = edit { d -> d.copy(titles = d.titles + (d.lang to text)) }

    fun setOfficeAddress(text: String) = edit { d -> d.copy(addresses = d.addresses + (d.lang to text)) }

    fun setSortOrder(text: String) = edit { it.copy(sortOrder = text.filter(Char::isDigit).take(4)) }

    /** Photo Picker trả [uri] → nén (IO) → `upload-image` → URL vào nháp; lỗi giữ ảnh cũ + câu lỗi. */
    fun onPicked(slot: ImageSlot, uri: Uri?) {
        if (uri == null || _ui.value.uploading || _ui.value.saving) return
        setUpload(slot, UploadState.Uploading)
        viewModelScope.launch {
            val img = compressor.compress(uri)
            if (img == null) {
                setUpload(slot, UploadState.Failed(UPLOAD_FAILED_MESSAGE))
                return@launch
            }
            when (val r = write { repo.uploadImage(img.bytes) }) {
                is WriteResult.Ok -> {
                    val preview = img.preview.asImageBitmap()
                    edit { d -> if (slot == ImageSlot.QR) d.copy(qrImage = r.value) else d.copy(officeImage = r.value) }
                    _ui.update {
                        if (slot == ImageSlot.QR) {
                            it.copy(qrPreview = preview, qrUpload = UploadState.Idle)
                        } else {
                            it.copy(officePreview = preview, officeUpload = UploadState.Idle)
                        }
                    }
                }
                is WriteResult.Rejected -> setUpload(slot, UploadState.Failed(ImageRules.uploadError(r.message)))
                is WriteResult.Forbidden -> setUpload(slot, UploadState.Failed(forbiddenMessage(r.code)))
                else -> setUpload(slot, UploadState.Failed(UPLOAD_FAILED_MESSAGE))
            }
        }
    }

    fun clearImage(slot: ImageSlot) {
        edit { d -> if (slot == ImageSlot.QR) d.copy(qrImage = "") else d.copy(officeImage = "") }
        _ui.update {
            if (slot == ImageSlot.QR) {
                it.copy(qrPreview = null, qrUpload = UploadState.Idle)
            } else {
                it.copy(officePreview = null, officeUpload = UploadState.Idle)
            }
        }
    }

    private fun setUpload(slot: ImageSlot, s: UploadState) = _ui.update {
        if (slot == ImageSlot.QR) it.copy(qrUpload = s) else it.copy(officeUpload = s)
    }

    fun save() {
        val s = _ui.value
        if (s.saving || s.deleting || s.uploading) return
        _ui.update { it.copy(tried = true, submitError = null) }
        saved[K_TRIED] = true
        if (s.missing.isNotEmpty()) return
        _ui.update { it.copy(saving = true) }
        viewModelScope.launch {
            val cat = _ui.value.catalog ?: repo.paymentTypes()
            val typeId = cat?.idOf(s.draft.kind) ?: s.draft.kind.fallbackId
            val r = write { repo.saveGateway(s.draft, typeId, nextOrder) }
            if (r is WriteResult.Ok) {
                _done.send(if (s.editing) "Cập nhật phương thức thanh toán thành công!" else "Thêm mới phương thức thanh toán thành công!")
            } else {
                _ui.update { it.copy(saving = false, submitError = writeError(r)) }
            }
        }
    }

    fun askDelete(open: Boolean) = _ui.update { it.copy(confirmDelete = open) }

    fun delete() {
        val s = _ui.value
        if (!s.editing || s.saving || s.deleting) return
        _ui.update { it.copy(confirmDelete = false, deleting = true, submitError = null) }
        viewModelScope.launch {
            val r = write { repo.deleteGateway(s.draft.id) }
            if (r is WriteResult.Ok) {
                _done.send("Xóa phương thức thanh toán thành công!")
            } else {
                _ui.update { it.copy(deleting = false, submitError = writeError(r)) }
            }
        }
    }

    private companion object {
        const val K_DRAFT = "pgf_draft"
        const val K_TRIED = "pgf_tried"
    }
}

/** Màn web viết nhãn thường (vòng 10): nhãn ô nhập giữ sentence case. */
@Composable
fun GatewayFormScreen(vm: GatewayFormViewModel, canDelete: Boolean, onBack: () -> Unit, onDone: (String) -> Unit) = SentenceLabels {
    GatewayFormScreenBody(vm, canDelete, onBack, onDone)
}

@Composable
private fun GatewayFormScreenBody(vm: GatewayFormViewModel, canDelete: Boolean, onBack: () -> Unit, onDone: (String) -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    CollectMessages(vm.done, onDone)
    val d = ui.draft
    var bankSheet by rememberSaveable { mutableStateOf(false) }
    val qrLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.onPicked(ImageSlot.QR, it) }
    val officeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.onPicked(ImageSlot.OFFICE, it) }
    val imageOnly = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

    var askDiscard by rememberSaveable { mutableStateOf(false) }
    val dirty = d != vm.pristine && !ui.saving && !ui.deleting
    androidx.activity.compose.BackHandler(enabled = dirty) { askDiscard = true }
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

    Column(Modifier.fillMaxSize().background(AppColors.Bg).imePadding()) {
        AppTopBar(
            if (ui.editing) "Chỉnh sửa phương thức" else "Thêm mới phương thức thanh toán",
            "‹",
            "Quay lại",
            { if (dirty) askDiscard = true else onBack() },
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(AppSpace.Md),
            verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
        ) {
            AppCard {
                ChipGroup(
                    "Loại phương thức thanh toán *",
                    GatewayKind.entries.map { it.name to (ui.catalog?.kindLabel(it) ?: it.label) },
                    d.kind.name,
                ) { k -> vm.edit { it.copy(kind = GatewayKind.valueOf(k)) } }
                when (d.kind) {
                    GatewayKind.BANK -> {
                        ImagePickerBox(
                            label = "Ảnh QR ngân hàng",
                            preview = ui.qrPreview,
                            hasImage = d.qrImage.isNotBlank(),
                            uploading = ui.qrUpload == UploadState.Uploading,
                            error = (ui.qrUpload as? UploadState.Failed)?.message,
                            onPick = { qrLauncher.launch(imageOnly) },
                            onClear = { vm.clearImage(ImageSlot.QR) },
                        )
                        BankFields(ui, vm) { bankSheet = true }
                    }
                    GatewayKind.OFFICE -> {
                        ChipGroup("Ngôn ngữ", PaymentCatalogs.LANGUAGES.map { it.first.toString() to it.second }, d.lang.toString()) { l ->
                            vm.edit { it.copy(lang = l.toInt()) }
                        }
                        ImagePickerBox(
                            label = "Ảnh văn phòng",
                            preview = ui.officePreview,
                            hasImage = d.officeImage.isNotBlank(),
                            uploading = ui.officeUpload == UploadState.Uploading,
                            error = (ui.officeUpload as? UploadState.Failed)?.message,
                            onPick = { officeLauncher.launch(imageOnly) },
                            onClear = { vm.clearImage(ImageSlot.OFFICE) },
                        )
                        AppTextField("Tiêu đề *", d.officeTitle, vm::setOfficeTitle, error = ui.fieldError(GatewayField.TITLE))
                        AppTextField("Ngân hàng (tham chiếu)", d.bankRef, { t -> vm.edit { it.copy(bankRef = t) } })
                        AppTextField("Địa chỉ *", d.officeAddress, vm::setOfficeAddress, error = ui.fieldError(GatewayField.ADDRESS))
                        AppTextField(
                            "Liên kết bản đồ (Google Maps)",
                            d.mapsUrl,
                            { t -> vm.edit { it.copy(mapsUrl = t) } },
                            placeholder = "https://maps.google.com/...",
                            keyboardType = KeyboardType.Uri,
                        )
                        AppTextField("Mã nhúng bản đồ (Embed code)", d.embed, { t -> vm.edit { it.copy(embed = t) } })
                    }
                    GatewayKind.CARD -> {
                        ChipGroup(
                            "Chọn cổng thanh toán",
                            PaymentCatalogs.GATEWAYS.map { it to it },
                            d.gatewayName
                        ) { g -> vm.edit { it.copy(gatewayName = g) } }
                        ChipGroup("Phương thức", PaymentCatalogs.GATEWAY_METHODS, d.method) { m -> vm.edit { it.copy(method = m) } }
                        ChipGroup(
                            "Ngân hàng / Loại thẻ",
                            PaymentCatalogs.CARD_TYPES.map { it to it },
                            d.cardType
                        ) { c -> vm.edit { it.copy(cardType = c) } }
                        AppTextField(
                            "Tiêu đề cổng *",
                            d.gatewayTitle,
                            { t -> vm.edit { it.copy(gatewayTitle = t) } },
                            error = ui.fieldError(GatewayField.TITLE),
                            placeholder = "OnePay — Thẻ quốc tế",
                        )
                    }
                    GatewayKind.QR -> {
                        BankFields(ui, vm) { bankSheet = true }
                        AppTextField(
                            "Tham số QR *",
                            d.qrParameter,
                            { t -> vm.edit { it.copy(qrParameter = t) } },
                            error = ui.fieldError(GatewayField.QR_PARAM),
                        )
                    }
                }
                AppTextField(
                    "Thứ tự hiển thị",
                    d.sortOrder,
                    vm::setSortOrder,
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                )
                AppCheckRow("Kích hoạt phương thức này ngay sau khi lưu", d.active, { vm.edit { it.copy(active = !it.active) } })
                if (ui.editing && canDelete) {
                    DangerButton("Xóa", { vm.askDelete(true) }, Modifier.fillMaxWidth(), enabled = !ui.saving && !ui.deleting)
                }
            }
        }
        ui.submitError?.let { InlineError(it, Modifier.fillMaxWidth().background(AppColors.Surface).padding(horizontal = AppSpace.Md)) }
        if (ui.tried && ui.missing.isNotEmpty()) {
            InlineError(REQUIRED_MESSAGE, Modifier.fillMaxWidth().background(AppColors.Surface).padding(horizontal = AppSpace.Md))
        }
        ActionBar {
            PrimaryButton(
                text = if (ui.editing) "Lưu thay đổi" else "Khởi tạo",
                onClick = vm::save,
                modifier = Modifier.weight(1f),
                loading = ui.uploading || ui.saving || ui.deleting,
                loadingText = when {
                    ui.uploading -> "Đang tải ảnh..."
                    ui.deleting -> "Đang xóa..."
                    else -> "Đang lưu..."
                },
            )
        }
    }
    if (bankSheet) {
        PickerSheet(
            title = "Ngân hàng",
            options = PaymentCatalogs.BANKS,
            label = { it },
            selected = { it == d.bank },
            onPick = { b ->
                if (b != null) vm.edit { it.copy(bank = b) }
                bankSheet = false
            },
            onDismiss = { bankSheet = false },
        )
    }
    if (ui.confirmDelete) {
        AppConfirmDialog(
            title = "Xác nhận xóa",
            message = "Bạn có chắc chắn muốn xóa phương thức thanh toán này không?",
            destructive = true,
            confirmLabel = "Xóa",
            dismissLabel = "Hủy",
            onConfirm = vm::delete,
            onDismiss = { vm.askDelete(false) },
        )
    }
}

/** Ngân hàng * (tấm 24 ngân hàng) + Tên chủ tài khoản * + Số tài khoản * — chuyển khoản và QR tự động. */
@Composable
private fun BankFields(ui: GatewayFormUi, vm: GatewayFormViewModel, onPickBank: () -> Unit) {
    val d = ui.draft
    SelectField("Ngân hàng *", d.bank.ifBlank { null }, "— Chọn ngân hàng —", onPickBank, error = ui.fieldError(GatewayField.BANK))
    AppTextField(
        "Tên chủ tài khoản *",
        d.accountName,
        { t -> vm.edit { it.copy(accountName = t) } },
        error = ui.fieldError(GatewayField.ACCOUNT_NAME),
        placeholder = "CONG TY TNHH ABC...",
    )
    AppTextField(
        "Số tài khoản *",
        d.accountNumber,
        { t -> vm.edit { it.copy(accountNumber = t.trim()) } },
        error = ui.fieldError(GatewayField.ACCOUNT_NUMBER),
        keyboardType = KeyboardType.Number,
        placeholder = "0011234567890",
    )
}

/** Nhãn + hàng chip chọn một (C10), cuộn ngang. [options] = (giá trị, nhãn). */
@Composable
private fun ChipGroup(label: String, options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
        Text(label, fontSize = AppType.Base, color = AppColors.Text, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            options.forEach { (value, text) -> AppChip(text, value == selected, { onSelect(value) }) }
        }
    }
}
