package com.example.b2b.feature.settings.email

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import com.example.b2b.core.designsystem.InfoCard
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.OutlineButton
import com.example.b2b.core.designsystem.PickerSheet
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.SelectField
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.settings.data.ImageCompressor
import com.example.b2b.feature.settings.data.SettingsRepository
import com.example.b2b.feature.settings.data.UploadKind
import com.example.b2b.feature.settings.domain.EmailDraft
import com.example.b2b.feature.settings.domain.ImageRules
import com.example.b2b.feature.settings.domain.PricingRules
import com.example.b2b.feature.settings.domain.TemplateRules
import com.example.b2b.feature.settings.ui.BlockCard
import com.example.b2b.feature.settings.ui.BlockField
import com.example.b2b.feature.settings.ui.BlockSheet
import com.example.b2b.feature.settings.ui.ChipChoice
import com.example.b2b.feature.settings.ui.ColorPicker
import com.example.b2b.feature.settings.ui.ImageField
import com.example.b2b.feature.settings.ui.LoadableStates
import com.example.b2b.feature.settings.ui.SwitchRow
import com.example.b2b.feature.settings.ui.isCompactHeight
import com.example.b2b.feature.settings.ui.map
import com.example.b2b.feature.settings.ui.writeMessage

enum class EmailBlock { HEADER, REMARK, FOOTER }

data class EmailUi(
    val load: Loadable<Unit> = Loadable.Loading,
    val draft: EmailDraft = EmailDraft(),
    val initial: EmailDraft = EmailDraft(),
    val templateSheet: Boolean = false,
    val block: EmailBlock? = null,
    val logo: ImageBitmap? = null,
    val header: ImageBitmap? = null,
    /** Chỗ đang tải ảnh lên (null = không). */
    val uploading: UploadKind? = null,
    val logoError: String? = null,
    val headerError: String? = null,
    val saving: Boolean = false,
    val saveError: String? = null,
    val saveUnknown: Boolean = false,
    val message: String? = null,
) {
    val dirty: Boolean get() = load is Loadable.Ready && draft != initial
}

/** S66 Email mẫu (AC-10): 404 = chưa cấu hình → mặc định; lưu một lệnh `save`; nháp trong `SavedStateHandle`. */
@HiltViewModel
class EmailTemplateViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val compressor: ImageCompressor,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(EmailUi())
    private val guard = com.example.b2b.feature.settings.ui.TapGuard()
    val ui: StateFlow<EmailUi> = _ui.asStateFlow()

    init {
        load()
    }

    private fun persist() {
        val s = _ui.value
        if (s.load !is Loadable.Ready) return
        saved[K_DRAFT] = ApiJson.encodeToString(EmailDraft.serializer(), s.draft)
    }

    fun load() {
        _ui.update { it.copy(load = Loadable.Loading) }
        viewModelScope.launch {
            val r = repo.emailConfig()
            if (r !is Loadable.Ready) {
                _ui.update { it.copy(load = r.map()) }
                return@launch
            }
            val fromBe = r.value?.let(TemplateRules::emailDraft) ?: EmailDraft()
            val keep = !_ui.value.saveUnknown
            val draft = (if (keep) saved.get<String>(K_DRAFT) else null)
                ?.let { runCatching { ApiJson.decodeFromString(EmailDraft.serializer(), it) }.getOrNull() } ?: fromBe
            _ui.update { it.copy(load = Loadable.Ready(Unit), draft = draft, initial = fromBe, saveUnknown = false, saveError = null) }
            persist()
            val logo = repo.image(draft.logoUrl)
            val header = repo.image(draft.headerImageUrl)
            _ui.update { it.copy(logo = logo, header = header) }
        }
    }

    fun consumeMessage() = _ui.update { it.copy(message = null) }

    fun edit(change: (EmailDraft) -> EmailDraft) {
        if (_ui.value.saving) return
        _ui.update { it.copy(draft = change(it.draft), saveError = null, saveUnknown = false) }
        persist()
    }

    fun openTemplates(open: Boolean) = _ui.update { it.copy(templateSheet = open) }

    fun openBlock(b: EmailBlock?) = _ui.update { it.copy(block = b, headerError = null) }

    fun saveBlock(b: EmailBlock, v: List<String>) {
        edit {
            when (b) {
                EmailBlock.HEADER -> it.copy(headerOn = true, customHeader = v[0])
                EmailBlock.REMARK -> it.copy(remarkOn = true, customRemark = v[0])
                EmailBlock.FOOTER -> it.copy(footerOn = true, customFooter = v[0])
            }
        }
        openBlock(null)
    }

    fun removeBlock(b: EmailBlock) = edit {
        when (b) {
            EmailBlock.HEADER -> it.copy(headerOn = false)
            EmailBlock.REMARK -> it.copy(remarkOn = false)
            EmailBlock.FOOTER -> it.copy(footerOn = false)
        }
    }

    fun onPicked(kind: UploadKind, uri: Uri?) {
        uri ?: return
        if (_ui.value.uploading != null || _ui.value.saving) return
        _ui.update { it.copy(uploading = kind, logoError = null, headerError = null) }
        viewModelScope.launch {
            val img = compressor.compress(uri)
            val err: String?
            if (img == null) {
                err = "Chỉ chấp nhận ảnh JPG hoặc PNG."
            } else {
                val r = repo.upload(kind, img.bytes)
                if (r is WriteResult.Ok) {
                    val bmp = img.preview.asImageBitmap()
                    _ui.update { if (kind == UploadKind.HEADER) it.copy(header = bmp) else it.copy(logo = bmp) }
                    edit { if (kind == UploadKind.HEADER) it.copy(headerImageUrl = r.value) else it.copy(logoUrl = r.value) }
                    err = null
                } else {
                    err = if (r is WriteResult.Rejected) ImageRules.uploadError(r.message) else ImageRules.UPLOAD_FAILED
                }
            }
            _ui.update {
                if (kind == UploadKind.HEADER) {
                    it.copy(
                        uploading = null,
                        headerError = err
                    )
                } else {
                    it.copy(uploading = null, logoError = err)
                }
            }
        }
    }

    fun clearImage(kind: UploadKind) {
        _ui.update { if (kind == UploadKind.HEADER) it.copy(header = null) else it.copy(logo = null) }
        edit { if (kind == UploadKind.HEADER) it.copy(headerImageUrl = "") else it.copy(logoUrl = "") }
    }

    fun save() {
        val s = _ui.value
        if (s.saving || s.uploading != null || s.load !is Loadable.Ready || guard.blocked()) return
        _ui.update { it.copy(saving = true, saveError = null) }
        viewModelScope.launch {
            val r = repo.saveEmail(s.draft)
            _ui.update {
                when (r) {
                    is WriteResult.Ok -> it.also { guard.mark() }.copy(
                        saving = false,
                        initial = s.draft,
                        message = "Cập nhật cấu hình hiển thị email mẫu thành công!"
                    )
                    WriteResult.Unknown -> it.copy(
                        saving = false,
                        saveUnknown = true,
                        saveError = "Chưa rõ cấu hình đã được lưu hay chưa. Tải lại để kiểm tra."
                    )
                    else -> it.copy(saving = false, saveError = writeMessage(r, forbiddenCode = "EMAIL_CONFIG.Edit"))
                }
            }
        }
    }

    private companion object {
        const val K_DRAFT = "et_draft"
    }
}

@Composable
fun EmailTemplateScreen(
    vm: EmailTemplateViewModel,
    canEdit: Boolean,
    onOpenMenu: (() -> Unit)?,
    onBack: (() -> Unit)?,
    onPreview: (template: String, format: String) -> Unit,
    onMailServer: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ui.message) {
        ui.message?.let {
            onMessage(it)
            vm.consumeMessage()
        }
    }
    BackHandler(enabled = ui.dirty && canEdit && onBack != null) { askDiscard = true }
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.onPicked(UploadKind.LOGO, it) }
    val headerPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.onPicked(UploadKind.HEADER, it) }
    val imageOnly = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

    // Vòng 7 AC-1: màn thấp (ngang) → thanh nút đáy nằm trong vùng cuộn.
    val compact = isCompactHeight()
    val footer: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().background(AppColors.Surface)) {
            ui.saveError?.let { InlineError(it, Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs)) }
            if (ui.saveUnknown) LinkButton("Tải lại", vm::load, Modifier.padding(horizontal = AppSpace.Sm))
            ActionBar {
                PrimaryButton(
                    "Lưu cấu hình email",
                    vm::save,
                    Modifier.weight(1f),
                    loading = ui.saving || ui.uploading != null,
                    loadingText = if (ui.uploading != null) "Đang tải ảnh..." else "Đang lưu…",
                )
            }
        }
    }
    Column(Modifier.fillMaxSize().background(AppColors.Bg).imePadding()) {
        when {
            onOpenMenu != null -> AppTopBar("Email mẫu", "☰", "Menu", onOpenMenu)
            onBack != null -> AppTopBar("Email mẫu", "‹", "Quay lại", { if (ui.dirty && canEdit) askDiscard = true else onBack() })
            else -> AppTopBar("Email mẫu", null, "", {})
        }
        Column(Modifier.weight(1f).fillMaxWidth()) {
            LoadableStates(
                load = ui.load,
                failTitle = "Không tải được cấu hình email",
                notFound = "Không tìm thấy cấu hình email.",
                onRetry = vm::load,
                onBack = { onBack?.invoke() ?: onOpenMenu?.invoke() },
                forbiddenCode = "EMAIL_CONFIG",
            ) {
                val d = ui.draft
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(AppSpace.Md),
                    verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
                ) {
                    InfoCard("Cấu hình mẫu email", icon = Lucide.Settings) {
                        SelectField("Mẫu Email", PricingRules.label(TemplateRules.EMAIL_TEMPLATES, d.template), "— Chọn —", {
                            vm.openTemplates(true)
                        }, enabled = canEdit)
                        ColorPicker(
                            TemplateRules.EMAIL_COLORS,
                            d.primaryColor,
                            { hex -> vm.edit { it.copy(primaryColor = hex) } },
                            enabled = canEdit
                        )
                        ChipChoice(
                            "Định dạng vé",
                            TemplateRules.TICKET_FORMATS,
                            d.ticketFormat,
                            { v -> vm.edit { it.copy(ticketFormat = v) } },
                            enabled = canEdit
                        )
                        ChipChoice("Đính kèm vé điện tử", TemplateRules.ATTACHMENTS, d.attachmentMode, { v ->
                            vm.edit {
                                it.copy(attachmentMode = v)
                            }
                        }, enabled = canEdit)
                    }
                    InfoCard("Tuỳ chọn hiển thị", icon = Lucide.SlidersHorizontal) {
                        TemplateRules.EMAIL_TOGGLES.forEach { t ->
                            SwitchRow(
                                t.label,
                                t.get(d),
                                { vm.edit { x -> t.set(x, !t.get(x)) } },
                                enabled = canEdit
                            )
                        }
                    }
                    AppCard {
                        ImageField(
                            "Logo",
                            ui.logo,
                            d.logoUrl,
                            ui.uploading == UploadKind.LOGO,
                            ui.logoError,
                            "JPG / PNG ≤ 2 MB",
                            { if (canEdit) logoPicker.launch(imageOnly) },
                            { vm.clearImage(UploadKind.LOGO) },
                        )
                    }
                    BlockCard(
                        "Header",
                        d.headerOn,
                        d.customHeader.ifBlank { "(trống)" },
                        "Thêm header",
                        canEdit,
                        { vm.openBlock(EmailBlock.HEADER) }
                    ) {
                        vm.removeBlock(EmailBlock.HEADER)
                    }
                    BlockCard(
                        "Remark",
                        d.remarkOn,
                        d.customRemark.ifBlank { "(trống)" },
                        "Thêm remark",
                        canEdit,
                        { vm.openBlock(EmailBlock.REMARK) }
                    ) {
                        vm.removeBlock(EmailBlock.REMARK)
                    }
                    BlockCard(
                        "Footer",
                        d.footerOn,
                        d.customFooter.ifBlank { "(trống)" },
                        "Thêm footer",
                        canEdit,
                        { vm.openBlock(EmailBlock.FOOTER) }
                    ) {
                        vm.removeBlock(EmailBlock.FOOTER)
                    }
                    OutlineButton("Xem trước", { onPreview(d.template, d.ticketFormat) }, Modifier.fillMaxWidth())
                    InfoCard("Mail server", icon = Lucide.Mail) {
                        LinkButton("Thông số mail server ›", onMailServer)
                    }
                    if (compact && canEdit) Box(Modifier.padding(top = AppSpace.Sm)) { footer() }
                }
            }
        }
        if (!compact && ui.load is Loadable.Ready && canEdit) footer()
    }

    if (ui.templateSheet) {
        PickerSheet(
            title = "Mẫu Email",
            options = TemplateRules.EMAIL_TEMPLATES,
            label = { it.label },
            selected = { it.value == ui.draft.template },
            onPick = { o ->
                if (o != null) vm.edit { it.copy(template = o.value) }
                vm.openTemplates(false)
            },
            onDismiss = { vm.openTemplates(false) },
        )
    }
    ui.block?.let { b ->
        val d = ui.draft
        when (b) {
            EmailBlock.HEADER -> BlockSheet(
                "Header",
                listOf(BlockField("Nội dung", d.customHeader, multiline = true, placeholder = "Nhập nội dung header email...")),
                { vm.saveBlock(b, it) },
                { vm.openBlock(null) },
                image = {
                    ImageField(
                        "Ảnh header",
                        ui.header,
                        d.headerImageUrl,
                        ui.uploading == UploadKind.HEADER,
                        ui.headerError,
                        "JPG, PNG · Khuyến nghị 600×120px",
                        { headerPicker.launch(imageOnly) },
                        { vm.clearImage(UploadKind.HEADER) },
                    )
                },
                imageBusy = ui.uploading == UploadKind.HEADER,
            )
            EmailBlock.REMARK -> BlockSheet(
                "Remark",
                listOf(
                    BlockField("Nội dung", d.customRemark, multiline = true, placeholder = "Nhập nội dung remark / ghi chú...")
                ),
                {
                    vm.saveBlock(b, it)
                },
                { vm.openBlock(null) }
            )
            EmailBlock.FOOTER -> BlockSheet(
                "Footer",
                listOf(
                    BlockField("Nội dung", d.customFooter, multiline = true, placeholder = "Nhập nội dung footer email...")
                ),
                {
                    vm.saveBlock(b, it)
                },
                { vm.openBlock(null) }
            )
        }
    }
    if (askDiscard) {
        AppConfirmDialog(
            title = "Bỏ thay đổi?",
            message = "Cấu hình email vừa sửa sẽ không được lưu.",
            confirmLabel = "Bỏ thay đổi",
            dismissLabel = "Ở lại",
            onConfirm = {
                askDiscard = false
                onBack?.invoke()
            },
            onDismiss = { askDiscard = false },
        )
    }
}
