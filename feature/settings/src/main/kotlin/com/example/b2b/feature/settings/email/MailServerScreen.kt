package com.example.b2b.feature.settings.email

import androidx.activity.compose.BackHandler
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
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.LinkButton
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
import com.example.b2b.feature.settings.data.SettingsRepository
import com.example.b2b.feature.settings.domain.MailDraft
import com.example.b2b.feature.settings.domain.Option
import com.example.b2b.feature.settings.domain.PricingRules
import com.example.b2b.feature.settings.domain.TemplateRules
import com.example.b2b.feature.settings.ui.ChipChoice
import com.example.b2b.feature.settings.ui.HistorySheet
import com.example.b2b.feature.settings.ui.LoadableStates
import com.example.b2b.feature.settings.ui.isCompactHeight
import com.example.b2b.feature.settings.ui.map
import com.example.b2b.feature.settings.ui.writeMessage

data class MailUi(
    val load: Loadable<Unit> = Loadable.Loading,
    val draft: MailDraft = MailDraft(),
    val initial: MailDraft = MailDraft(),
    val providerSheet: Boolean = false,
    val saving: Boolean = false,
    val saveError: String? = null,
    val saveUnknown: Boolean = false,
    val history: Loadable<List<HistoryDto>>? = null,
    val message: String? = null,
) {
    val dirty: Boolean get() = load is Loadable.Ready && draft != initial
}

/** S67 Thông số mail server (AC-11). Không có "Gửi thử" (ngoài phạm vi). Mật khẩu không log, không vào `SavedStateHandle`. */
@HiltViewModel
class MailServerViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(MailUi())
    private val guard = com.example.b2b.feature.settings.ui.TapGuard()
    val ui: StateFlow<MailUi> = _ui.asStateFlow()

    init {
        load()
    }

    /** Nháp lưu **không kèm mật khẩu** đã gõ (mật khẩu thật không ra khỏi bộ nhớ tiến trình). */
    private fun persist() {
        val s = _ui.value
        if (s.load !is Loadable.Ready) return
        val safe = s.draft.copy(password = if (s.draft.password == s.initial.password) s.draft.password else "")
        saved[K_DRAFT] = ApiJson.encodeToString(MailDraft.serializer(), safe)
    }

    fun load() {
        _ui.update { it.copy(load = Loadable.Loading) }
        viewModelScope.launch {
            val r = repo.mailServer()
            if (r !is Loadable.Ready) {
                _ui.update { it.copy(load = r.map()) }
                return@launch
            }
            val fromBe = r.value?.let(TemplateRules::mailDraft) ?: MailDraft()
            val keep = !_ui.value.saveUnknown
            val draft = (if (keep) saved.get<String>(K_DRAFT) else null)
                ?.let { runCatching { ApiJson.decodeFromString(MailDraft.serializer(), it) }.getOrNull() } ?: fromBe
            _ui.update { it.copy(load = Loadable.Ready(Unit), draft = draft, initial = fromBe, saveUnknown = false, saveError = null) }
            persist()
        }
    }

    fun consumeMessage() = _ui.update { it.copy(message = null) }

    fun edit(change: (MailDraft) -> MailDraft) {
        if (_ui.value.saving) return
        _ui.update { it.copy(draft = change(it.draft), saveError = null, saveUnknown = false) }
        persist()
    }

    fun openProviders(open: Boolean) = _ui.update { it.copy(providerSheet = open) }

    fun save() {
        val s = _ui.value
        if (s.saving || s.load !is Loadable.Ready || guard.blocked()) return
        TemplateRules.mailError(s.draft)?.let { e ->
            _ui.update { it.copy(saveError = e) }
            return
        }
        _ui.update { it.copy(saving = true, saveError = null) }
        viewModelScope.launch {
            val r = repo.saveMail(s.draft)
            _ui.update {
                when (r) {
                    is WriteResult.Ok -> {
                        guard.mark()
                        // Mật khẩu vừa đặt → BE giữ; hiện lại dạng che như lần GET sau.
                        val after = s.draft.copy(
                            password = if (s.draft.provider == "None" || s.draft.password.isBlank()) {
                                s.draft.password
                            } else {
                                TemplateRules.MASK
                            }
                        )
                        it.copy(
                            saving = false,
                            draft = after,
                            initial = after,
                            message = "Cập nhật thông số máy chủ gửi email (SMTP) thành công!"
                        )
                    }
                    WriteResult.Unknown -> it.copy(
                        saving = false,
                        saveUnknown = true,
                        saveError = "Chưa rõ cấu hình đã được lưu hay chưa. Tải lại để kiểm tra."
                    )
                    else -> it.copy(saving = false, saveError = writeMessage(r, forbiddenCode = "EMAIL_CONFIG.Edit"))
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
            val r = repo.mailHistory()
            _ui.update { if (it.history != null) it.copy(history = r) else it }
        }
    }

    private companion object {
        const val K_DRAFT = "ms_draft"
    }
}

private val SSL = listOf(Option("true", "Có"), Option("false", "Không"))

@Composable
fun MailServerScreen(vm: MailServerViewModel, canEdit: Boolean, onBack: () -> Unit, onMessage: (String) -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ui.message) {
        ui.message?.let {
            onMessage(it)
            vm.consumeMessage()
        }
    }
    BackHandler(enabled = ui.dirty && canEdit) { askDiscard = true }
    val d = ui.draft
    // Vòng 7 AC-1: màn thấp (ngang) → thanh nút đáy nằm trong vùng cuộn.
    val compact = isCompactHeight()
    val footer: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().background(AppColors.Surface)) {
            ui.saveError?.let { InlineError(it, Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs)) }
            if (ui.saveUnknown) LinkButton("Tải lại", vm::load, Modifier.padding(horizontal = AppSpace.Sm))
            ActionBar {
                PrimaryButton(
                    "Lưu email server",
                    vm::save,
                    Modifier.weight(1f),
                    loading = ui.saving,
                    loadingText = "Đang lưu..."
                )
            }
        }
    }
    Column(Modifier.fillMaxSize().background(AppColors.Bg).imePadding()) {
        AppTopBar("Thông số mail server", "‹", "Quay lại", { if (ui.dirty && canEdit) askDiscard = true else onBack() })
        Column(Modifier.weight(1f).fillMaxWidth()) {
            LoadableStates(
                load = ui.load,
                failTitle = "Không tải được cấu hình SMTP",
                notFound = "Không tìm thấy cấu hình SMTP.",
                onRetry = vm::load,
                onBack = onBack,
                forbiddenCode = "EMAIL_CONFIG",
            ) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(AppSpace.Md),
                    verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
                ) {
                    AppCard {
                        SelectField("Mail server", PricingRules.label(TemplateRules.PROVIDERS, d.provider), "— Chọn —", {
                            vm.openProviders(true)
                        }, enabled = canEdit)
                        if (d.provider != "None") {
                            AppTextField(
                                "Host",
                                d.host,
                                { v -> vm.edit { it.copy(host = v.trim()) } },
                                placeholder = "smtp.gmail.com",
                                enabled = canEdit
                            )
                            AppTextField(
                                "Email",
                                d.email,
                                { v -> vm.edit { it.copy(email = v.trim()) } },
                                placeholder = "Địa chỉ email gửi đi",
                                keyboardType = KeyboardType.Email,
                                enabled = canEdit,
                            )
                            AppTextField(
                                "Username",
                                d.username,
                                { v -> vm.edit { it.copy(username = v.trim()) } },
                                placeholder = "Tên đăng nhập",
                                enabled = canEdit
                            )
                            AppTextField(
                                "Mật khẩu",
                                d.password,
                                { v -> vm.edit { it.copy(password = v) } },
                                placeholder = "Mật khẩu mail server",
                                password = true,
                                enabled = canEdit,
                            )
                            AppTextField(
                                "Cổng",
                                d.port,
                                { v -> vm.edit { it.copy(port = TemplateRules.portInput(v)) } },
                                placeholder = "587",
                                keyboardType = KeyboardType.Number,
                                enabled = canEdit,
                            )
                            ChipChoice(
                                "SSL",
                                SSL,
                                d.useSsl.toString(),
                                { v -> vm.edit { it.copy(useSsl = v == "true") } },
                                enabled = canEdit
                            )
                            AppTextField(
                                "Tên người gửi",
                                d.senderName,
                                { v -> vm.edit { it.copy(senderName = v) } },
                                placeholder = "Tên hiển thị",
                                enabled = canEdit
                            )
                            AppTextField(
                                "CC Email",
                                d.ccEmail,
                                { v -> vm.edit { it.copy(ccEmail = v.trim()) } },
                                placeholder = "Email nhận bản sao",
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Done,
                                enabled = canEdit,
                            )
                        }
                    }
                    LinkButton("Lịch sử", { vm.openHistory(true) })
                    if (compact && canEdit) Box(Modifier.padding(top = AppSpace.Sm)) { footer() }
                }
            }
        }
        if (!compact && ui.load is Loadable.Ready && canEdit) footer()
    }
    if (ui.providerSheet) {
        PickerSheet(
            title = "Mail server",
            options = TemplateRules.PROVIDERS,
            label = { it.label },
            selected = { it.value == d.provider },
            onPick = { o ->
                if (o != null) vm.edit { it.copy(provider = o.value) }
                vm.openProviders(false)
            },
            onDismiss = { vm.openProviders(false) },
        )
    }
    ui.history?.let { HistorySheet("Lịch sử thay đổi cấu hình", it, { vm.openHistory(true) }) { vm.openHistory(false) } }
    if (askDiscard) {
        AppConfirmDialog(
            title = "Bỏ thay đổi?",
            message = "Thông số mail server vừa sửa sẽ không được lưu.",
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
