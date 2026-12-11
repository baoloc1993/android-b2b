package com.example.b2b.feature.settings.eticket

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
import kotlinx.coroutines.async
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
import com.example.b2b.core.designsystem.NoticeBanner
import com.example.b2b.core.designsystem.OutlineButton
import com.example.b2b.core.designsystem.PickerSheet
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.SelectField
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.settings.data.HistoryDto
import com.example.b2b.feature.settings.data.ImageCompressor
import com.example.b2b.feature.settings.data.SettingsRepository
import com.example.b2b.feature.settings.data.TicketTemplateDto
import com.example.b2b.feature.settings.data.UploadKind
import com.example.b2b.feature.settings.domain.ImageRules
import com.example.b2b.feature.settings.domain.TemplateRules
import com.example.b2b.feature.settings.domain.TicketDraft
import com.example.b2b.feature.settings.ui.BlockCard
import com.example.b2b.feature.settings.ui.BlockField
import com.example.b2b.feature.settings.ui.BlockSheet
import com.example.b2b.feature.settings.ui.ColorPicker
import com.example.b2b.feature.settings.ui.HistorySheet
import com.example.b2b.feature.settings.ui.ImageField
import com.example.b2b.feature.settings.ui.LoadableStates
import com.example.b2b.feature.settings.ui.SwitchRow
import com.example.b2b.feature.settings.ui.isCompactHeight
import com.example.b2b.feature.settings.ui.map
import com.example.b2b.feature.settings.ui.writeMessage

enum class TicketBlock { HEADER, REMARK, FOOTER }

data class TicketUi(
    val load: Loadable<Unit> = Loadable.Loading,
    val templates: List<TicketTemplateDto> = emptyList(),
    val draft: TicketDraft = TicketDraft(),
    val initial: TicketDraft = TicketDraft(),
    val urlError: String? = null,
    val templateSheet: Boolean = false,
    val block: TicketBlock? = null,
    val logo: ImageBitmap? = null,
    val uploading: Boolean = false,
    val uploadError: String? = null,
    val saving: Boolean = false,
    val saveError: String? = null,
    val saveUnknown: Boolean = false,
    val history: Loadable<List<HistoryDto>>? = null,
    val message: String? = null,
) {
    val dirty: Boolean get() = load is Loadable.Ready && draft != initial
    val template: TicketTemplateDto? get() = templates.firstOrNull { it.templateType == draft.templateType }
    val isCustom: Boolean get() = template?.isCustom ?: (draft.templateType == TemplateRules.CUSTOM)
}

/** S63 Mẫu vé điện tử (AC-9): một lệnh `save` khi bấm "Cập nhật"; nháp trong `SavedStateHandle`. */
@HiltViewModel
class TicketTemplateViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val compressor: ImageCompressor,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(TicketUi())
    private val guard = com.example.b2b.feature.settings.ui.TapGuard()
    val ui: StateFlow<TicketUi> = _ui.asStateFlow()

    init {
        load()
    }

    private fun decode(k: String) = saved.get<String>(k)?.let {
        runCatching { ApiJson.decodeFromString(TicketDraft.serializer(), it) }.getOrNull()
    }

    private fun persist() {
        val s = _ui.value
        if (s.load !is Loadable.Ready) return
        saved[K_DRAFT] = ApiJson.encodeToString(TicketDraft.serializer(), s.draft)
        saved[K_INITIAL] = ApiJson.encodeToString(TicketDraft.serializer(), s.initial)
    }

    fun load() {
        _ui.update { it.copy(load = Loadable.Loading, saveUnknown = false) }
        viewModelScope.launch {
            val t = async { repo.ticketTemplates() }
            val c = repo.ticketConfig()
            val templates = t.await()
            if (c !is Loadable.Ready) {
                _ui.update { it.copy(load = c.map()) }
                return@launch
            }
            val fromBe = TemplateRules.ticketDraft(c.value)
            // Xoay / kill app → giữ nháp; "Tải lại" sau lưu không rõ → lấy bản BE.
            val keep = !_ui.value.saveUnknown
            val draft = (if (keep) decode(K_DRAFT) else null) ?: fromBe
            _ui.update {
                it.copy(
                    load = Loadable.Ready(Unit),
                    templates = (templates as? Loadable.Ready)?.value.orEmpty(),
                    draft = draft,
                    initial = fromBe,
                    saveError = null,
                )
            }
            persist()
            val img = repo.image(draft.logoUrl)
            _ui.update { it.copy(logo = img) }
        }
    }

    fun consumeMessage() = _ui.update { it.copy(message = null) }

    fun edit(change: (TicketDraft) -> TicketDraft) {
        if (_ui.value.saving) return
        _ui.update { it.copy(draft = change(it.draft), urlError = null, saveError = null, saveUnknown = false) }
        persist()
    }

    fun openTemplates(open: Boolean) = _ui.update { it.copy(templateSheet = open) }

    fun pickTemplate(t: TicketTemplateDto?) {
        if (t != null) edit { it.copy(templateType = t.templateType) }
        openTemplates(false)
    }

    fun openBlock(b: TicketBlock?) = _ui.update { it.copy(block = b) }

    fun saveBlock(b: TicketBlock, v: List<String>) {
        edit {
            when (b) {
                TicketBlock.HEADER -> it.copy(hasHeader = true, agencyName = v[0], agencyWebsite = v[1], agencyHotline = v[2])
                TicketBlock.REMARK -> it.copy(hasRemark = true, remarkText = v[0])
                TicketBlock.FOOTER -> it.copy(
                    hasFooter = true,
                    footerAddress = v[0],
                    footerHotline = v[1],
                    footerEmail = v[2],
                    footerWebsite = v[3]
                )
            }
        }
        openBlock(null)
    }

    fun removeBlock(b: TicketBlock) = edit {
        when (b) {
            TicketBlock.HEADER -> it.copy(hasHeader = false)
            TicketBlock.REMARK -> it.copy(hasRemark = false)
            TicketBlock.FOOTER -> it.copy(hasFooter = false)
        }
    }

    fun onPicked(uri: Uri?) {
        uri ?: return
        if (_ui.value.uploading || _ui.value.saving) return
        _ui.update { it.copy(uploading = true, uploadError = null) }
        viewModelScope.launch {
            val img = compressor.compress(uri)
            if (img == null) {
                _ui.update { it.copy(uploading = false, uploadError = "Chỉ chấp nhận ảnh JPG hoặc PNG.") }
                return@launch
            }
            val r = repo.upload(UploadKind.LOGO, img.bytes)
            if (r is WriteResult.Ok) {
                _ui.update { it.copy(uploading = false, logo = img.preview.asImageBitmap()) }
                edit { it.copy(logoUrl = r.value) }
            } else {
                _ui.update {
                    it.copy(
                        uploading = false,
                        uploadError = if (r is WriteResult.Rejected) ImageRules.uploadError(r.message) else ImageRules.UPLOAD_FAILED
                    )
                }
            }
        }
    }

    fun clearLogo() {
        _ui.update { it.copy(logo = null, uploadError = null) }
        edit { it.copy(logoUrl = "") }
    }

    fun save() {
        val s = _ui.value
        if (s.saving || s.uploading || s.load !is Loadable.Ready || guard.blocked()) return
        TemplateRules.ticketError(s.draft, s.isCustom)?.let { e ->
            _ui.update { it.copy(urlError = e) }
            return
        }
        _ui.update { it.copy(saving = true, saveError = null, saveUnknown = false) }
        viewModelScope.launch {
            val r = repo.saveTicket(s.draft)
            _ui.update {
                when (r) {
                    is WriteResult.Ok -> it.also { guard.mark() }.copy(
                        saving = false,
                        initial = s.draft,
                        message = "Cập nhật mẫu vé thành công"
                    )
                    WriteResult.Unknown -> it.copy(saving = false, saveUnknown = true, saveError = UNKNOWN)
                    else -> it.copy(saving = false, saveError = writeMessage(r, forbiddenCode = "ETICKET_CONFIG.Edit"))
                }
            }
            persist()
        }
    }

    fun openHistory(open: Boolean) {
        if (!open) {
            _ui.update { it.copy(history = null) }
            return
        }
        _ui.update { it.copy(history = Loadable.Loading) }
        viewModelScope.launch {
            val r = repo.ticketHistory()
            _ui.update { if (it.history != null) it.copy(history = r) else it }
        }
    }

    private companion object {
        const val K_DRAFT = "tt_draft"
        const val K_INITIAL = "tt_initial"
        const val UNKNOWN = "Chưa rõ cấu hình đã được lưu hay chưa. Tải lại để kiểm tra."
    }
}

@Composable
fun TicketTemplateScreen(
    vm: TicketTemplateViewModel,
    canEdit: Boolean,
    onOpenMenu: (() -> Unit)?,
    onBack: (() -> Unit)?,
    onPreview: (templateType: String, name: String) -> Unit,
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
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.onPicked(it) }

    // Vòng 7 AC-1: màn thấp (ngang) → thanh nút đáy nằm trong vùng cuộn.
    val compact = isCompactHeight()
    val footer: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().background(AppColors.Surface)) {
            ui.saveError?.let { InlineError(it, Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs)) }
            if (ui.saveUnknown) LinkButton("Tải lại", vm::load, Modifier.padding(horizontal = AppSpace.Sm))
            ActionBar {
                PrimaryButton(
                    "Cập nhật",
                    vm::save,
                    Modifier.weight(1f),
                    loading = ui.saving || ui.uploading,
                    loadingText = if (ui.uploading) "Đang tải ảnh..." else "Đang lưu…",
                )
            }
        }
    }
    Column(Modifier.fillMaxSize().background(AppColors.Bg).imePadding()) {
        when {
            onOpenMenu != null -> AppTopBar("Mẫu vé điện tử", "☰", "Menu", onOpenMenu)
            onBack != null -> AppTopBar("Mẫu vé điện tử", "‹", "Quay lại", { if (ui.dirty && canEdit) askDiscard = true else onBack() })
            else -> AppTopBar("Mẫu vé điện tử", null, "", {})
        }
        Column(Modifier.weight(1f).fillMaxWidth()) {
            LoadableStates(
                load = ui.load,
                failTitle = "Không tải được cấu hình mẫu vé",
                notFound = "Không tìm thấy cấu hình mẫu vé.",
                onRetry = vm::load,
                onBack = { onBack?.invoke() ?: onOpenMenu?.invoke() },
                forbiddenCode = "ETICKET_CONFIG",
            ) {
                Body(
                    ui,
                    vm,
                    canEdit,
                    onPreview,
                    footer = if (compact && canEdit) footer else null,
                ) { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            }
        }
        if (!compact && ui.load is Loadable.Ready && canEdit) footer()
    }

    if (ui.templateSheet) {
        PickerSheet(
            title = "Mẫu vé điện tử",
            options = ui.templates,
            label = { it.displayName?.takeIf { n -> n.isNotBlank() } ?: it.templateType },
            selected = { it.templateType == ui.draft.templateType },
            onPick = vm::pickTemplate,
            onDismiss = { vm.openTemplates(false) },
            emptyText = "Không tải được danh sách mẫu.",
        )
    }
    ui.block?.let { b ->
        val d = ui.draft
        when (b) {
            TicketBlock.HEADER -> BlockSheet(
                "Chỉnh sửa header",
                listOf(
                    BlockField("Tên đại lý", d.agencyName, placeholder = "VD: DEMOTRAVEL AGENCY JSC"),
                    BlockField("Website", d.agencyWebsite, placeholder = "VD: www.example.com"),
                    BlockField("Hotline", d.agencyHotline, placeholder = "VD: 1900 1234")
                ),
                { vm.saveBlock(b, it) },
                { vm.openBlock(null) },
            )
            TicketBlock.REMARK -> BlockSheet(
                "Chỉnh sửa ghi chú / điều khoản",
                listOf(BlockField("Nội dung", d.remarkText, multiline = true, placeholder = "Nhập ghi chú / điều khoản hiển thị trên vé…")),
                { vm.saveBlock(b, it) },
                { vm.openBlock(null) },
            )
            TicketBlock.FOOTER -> BlockSheet(
                "Chỉnh sửa footer",
                listOf(
                    BlockField("Địa chỉ", d.footerAddress, placeholder = "VD: Tầng 12, 123 Nguyễn Huệ, TP.HCM"),
                    BlockField("Hotline", d.footerHotline, placeholder = "VD: 1900 1234"),
                    BlockField("Email", d.footerEmail, placeholder = "VD: ticket@example.com"),
                    BlockField("Website", d.footerWebsite, placeholder = "VD: www.example.com"),
                ),
                { vm.saveBlock(b, it) },
                { vm.openBlock(null) },
            )
        }
    }
    ui.history?.let { h ->
        val names = ui.templates.associate { it.templateType to it.displayName.orEmpty() }
        val shown = if (h is Loadable.Ready) {
            Loadable.Ready(h.value.map { it.copy(description = TemplateRules.withTemplateNames(it.description, names)) })
        } else {
            h
        }
        HistorySheet("Lịch sử thay đổi mẫu vé", shown, { vm.openHistory(true) }) { vm.openHistory(false) }
    }
    if (askDiscard) {
        AppConfirmDialog(
            title = "Bỏ thay đổi?",
            message = "Cấu hình mẫu vé vừa sửa sẽ không được lưu.",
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

@Composable
private fun Body(
    ui: TicketUi,
    vm: TicketTemplateViewModel,
    canEdit: Boolean,
    onPreview: (String, String) -> Unit,
    footer: (@Composable () -> Unit)?,
    onPick: () -> Unit,
) {
    val d = ui.draft
    val name = ui.template?.displayName ?: d.templateType
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(AppSpace.Md),
        verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
    ) {
        InfoCard("Cấu hình mẫu vé", icon = Lucide.Settings) {
            SelectField("Mẫu vé điện tử", name, "— Chọn —", { vm.openTemplates(true) }, enabled = canEdit)
            if (d.templateType == "ClassicBlue") {
                ColorPicker(
                    TemplateRules.TICKET_COLORS,
                    d.primaryColor,
                    { hex -> vm.edit { it.copy(primaryColor = hex) } },
                    enabled = canEdit
                )
            }
            if (ui.isCustom) {
                AppTextField(
                    "Template URL *",
                    d.customTemplateUrl,
                    { v -> vm.edit { it.copy(customTemplateUrl = v.trim()) } },
                    error = ui.urlError,
                    enabled = canEdit,
                )
                com.example.b2b.core.designsystem.MutedText("Đường dẫn URL trỏ tới file HTML template")
            }
        }
        InfoCard("Tuỳ chọn hiển thị", icon = Lucide.SlidersHorizontal) {
            if (ui.isCustom) NoticeBanner("Toggle không tác dụng với Mẫu tùy chỉnh", warning = true)
            TemplateRules.TICKET_TOGGLES.forEach { t ->
                SwitchRow(t.label, t.get(d), { vm.edit { x -> t.set(x, !t.get(x)) } }, enabled = canEdit)
            }
        }
        AppCard {
            ImageField(
                "Logo đại lý",
                ui.logo,
                d.logoUrl,
                ui.uploading,
                ui.uploadError,
                "JPG / PNG ≤ 2 MB",
                if (canEdit) {
                    onPick
                } else {
                    (
                        {
                        }
                        )
                },
                vm::clearLogo
            )
        }
        BlockCard("Header", d.hasHeader, TemplateRules.headerSummary(d), "Thêm header", canEdit, { vm.openBlock(TicketBlock.HEADER) }) {
            vm.removeBlock(TicketBlock.HEADER)
        }
        BlockCard(
            "Ghi chú / Điều khoản",
            d.hasRemark,
            d.remarkText.ifBlank { "(trống)" },
            "Thêm remark",
            canEdit,
            { vm.openBlock(TicketBlock.REMARK) },
        ) { vm.removeBlock(TicketBlock.REMARK) }
        BlockCard("Footer", d.hasFooter, TemplateRules.footerSummary(d), "Thêm footer", canEdit, { vm.openBlock(TicketBlock.FOOTER) }) {
            vm.removeBlock(TicketBlock.FOOTER)
        }
        OutlineButton("Xem trước", { onPreview(d.templateType, name) }, Modifier.fillMaxWidth())
        LinkButton("Lịch sử thay đổi", { vm.openHistory(true) })
        footer?.let { f -> Box(Modifier.padding(top = AppSpace.Sm)) { f() } }
    }
}
