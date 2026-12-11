package com.example.b2b.feature.accountadmin.form

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
import com.example.b2b.core.designsystem.AdminSectionTitle
import com.example.b2b.core.designsystem.ImagePickerBox
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.NoticeBanner
import com.example.b2b.core.designsystem.OutlineButton
import com.example.b2b.core.designsystem.PickerSheet
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.SelectField
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppCheckRow
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppSwitch
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.accountadmin.data.AccountAdminRepository
import com.example.b2b.feature.accountadmin.data.CreatedAccount
import com.example.b2b.feature.accountadmin.data.ImageCompressor
import com.example.b2b.feature.accountadmin.data.RoleDto
import com.example.b2b.feature.accountadmin.domain.AccountDraft
import com.example.b2b.feature.accountadmin.domain.AccountErrors
import com.example.b2b.feature.accountadmin.domain.AccountRules
import com.example.b2b.feature.accountadmin.domain.ImageRules
import com.example.b2b.feature.accountadmin.ui.LoadableStates
import com.example.b2b.feature.accountadmin.ui.isCompactHeight
import com.example.b2b.feature.accountadmin.ui.map
import com.example.b2b.feature.accountadmin.ui.writeMessage

data class AccountFormUi(
    val isEdit: Boolean,
    val load: Loadable<Unit>,
    val draft: AccountDraft,
    val initial: AccountDraft,
    val errors: AccountErrors = AccountErrors(),
    val roles: Loadable<List<RoleDto>> = Loadable.Loading,
    val roleSheet: Boolean = false,
    val saving: Boolean = false,
    val submitError: String? = null,
    /** Tạo timeout / mất mạng — không tự gửi lại; mời kiểm danh sách. */
    val createUnknown: Boolean = false,
    val savedOk: Boolean = false,
    /** Kết quả tạo: mật khẩu BE sinh — chỉ trong bộ nhớ tới khi rời màn (không `SavedStateHandle`, không log). */
    val created: CreatedAccount? = null,
    val avatarPreview: ImageBitmap? = null,
    val uploading: Boolean = false,
    val uploadError: String? = null,
) {
    val isDirty: Boolean get() = load is Loadable.Ready && created == null && draft != initial
}

/** S54 Thêm / sửa tài khoản (AC-3). Nháp + bản gốc trong `SavedStateHandle` (JSON). */
@HiltViewModel
class AccountFormViewModel @Inject constructor(
    private val repo: AccountAdminRepository,
    private val compressor: ImageCompressor,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val id: Int = saved.get<Int>("id") ?: 0
    private val guard = com.example.b2b.feature.accountadmin.ui.TapGuard().apply { mark() }
    private val _ui: MutableStateFlow<AccountFormUi>
    val ui: StateFlow<AccountFormUi>

    init {
        val draft = saved.get<String>(K_DRAFT)?.let(::decode)
        val initial = saved.get<String>(K_INITIAL)?.let(::decode)
        val ready = draft != null && initial != null
        _ui = MutableStateFlow(
            AccountFormUi(
                isEdit = id > 0,
                load = if (id == 0 || ready) Loadable.Ready(Unit) else Loadable.Loading,
                draft = draft ?: AccountDraft(),
                initial = initial ?: AccountDraft(),
            ),
        )
        ui = _ui.asStateFlow()
        if (id > 0 && !ready) loadDetail()
        if (ready) loadPreview(draft?.avatarUrl)
        loadRoles()
    }

    private fun decode(s: String): AccountDraft? = runCatching { ApiJson.decodeFromString(AccountDraft.serializer(), s) }.getOrNull()

    private fun persist() {
        val s = _ui.value
        if (s.load !is Loadable.Ready) return
        saved[K_DRAFT] = ApiJson.encodeToString(AccountDraft.serializer(), s.draft)
        saved[K_INITIAL] = ApiJson.encodeToString(AccountDraft.serializer(), s.initial)
    }

    fun loadDetail() {
        _ui.update { it.copy(load = Loadable.Loading) }
        viewModelScope.launch {
            val r = repo.detail(id)
            val a = (r as? Loadable.Ready)?.value
            _ui.update {
                if (a?.account != null) {
                    val d = AccountRules.draftOf(a.account, a.permissions)
                    it.copy(load = Loadable.Ready(Unit), draft = d, initial = d)
                } else {
                    it.copy(load = r.map())
                }
            }
            persist()
            loadPreview(a?.account?.avatarUrl)
        }
    }

    private fun loadPreview(url: String?) {
        if (url.isNullOrBlank()) return
        viewModelScope.launch {
            val img = repo.image(url)
            _ui.update { if (it.draft.avatarUrl == url) it.copy(avatarPreview = img) else it }
        }
    }

    fun loadRoles() {
        _ui.update { it.copy(roles = Loadable.Loading) }
        viewModelScope.launch {
            val r = repo.roles()
            _ui.update { it.copy(roles = r) }
        }
    }

    fun edit(change: (AccountDraft) -> AccountDraft) {
        if (_ui.value.saving || _ui.value.created != null) return
        _ui.update { s ->
            val prev = s.draft
            val next = change(prev)
            val e = s.errors
            s.copy(
                draft = next,
                errors = AccountErrors(
                    fullName = e.fullName.takeIf { next.fullName == prev.fullName },
                    userName = e.userName.takeIf { next.userName == prev.userName },
                    roleCode = e.roleCode.takeIf { next.roleCode == prev.roleCode },
                    phone = e.phone.takeIf { next.phone == prev.phone },
                    email = e.email.takeIf { next.email == prev.email },
                ),
                submitError = null,
                createUnknown = false,
            )
        }
        persist()
    }

    fun toggleOverride(code: String) = edit { it.copy(overrides = AccountRules.toggle(it.overrides, code)) }

    fun openRoles(open: Boolean) = _ui.update { it.copy(roleSheet = open) }

    fun pickRole(r: RoleDto?) {
        if (r != null) edit { it.copy(roleCode = r.code, roleName = r.name) }
        openRoles(false)
    }

    /** Photo Picker → nén ≤ 2 MB → `upload-logo-image`; đang tải thì nút lưu khoá "Đang tải ảnh...". */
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
            val r = repo.uploadImage(img.bytes)
            if (r is WriteResult.Ok) {
                _ui.update { it.copy(uploading = false, avatarPreview = img.preview.asImageBitmap()) }
                edit { it.copy(avatarUrl = r.value) }
            } else {
                val msg = if (r is WriteResult.Rejected) ImageRules.uploadError(r.message) else ImageRules.UPLOAD_FAILED
                _ui.update { it.copy(uploading = false, uploadError = msg) }
            }
        }
    }

    fun clearAvatar() {
        _ui.update { it.copy(avatarPreview = null, uploadError = null) }
        edit { it.copy(avatarUrl = null) }
    }

    /** Gửi một lần; trùng tên đăng nhập → lỗi tại ô; timeout tạo → "Chưa rõ…" (không tự gửi lại). */
    fun submit() {
        val s = _ui.value
        if (s.saving || s.savedOk || s.uploading || s.created != null || s.load !is Loadable.Ready || guard.blocked()) return
        val errors = AccountRules.validate(s.draft, s.isEdit)
        if (!errors.isEmpty) {
            _ui.update { it.copy(errors = errors, submitError = null) }
            return
        }
        _ui.update { it.copy(saving = true, submitError = null, createUnknown = false, errors = AccountErrors()) }
        viewModelScope.launch {
            if (s.isEdit) {
                val r = repo.update(id, s.draft)
                _ui.update { it.copy(saving = r is WriteResult.Ok, savedOk = r is WriteResult.Ok, submitError = writeMessage(r)) }
                return@launch
            }
            when (val r = repo.create(s.draft)) {
                is WriteResult.Ok -> {
                    _ui.update { it.copy(saving = false, created = r.value) }
                    // Tạo xong: nháp không còn ý nghĩa — xoá khỏi SavedStateHandle.
                    saved.remove<String>(K_DRAFT)
                    saved.remove<String>(K_INITIAL)
                }
                is WriteResult.Rejected -> _ui.update {
                    val msg = AccountRules.message(r.message)
                    if (msg == AccountRules.DUPLICATE_USERNAME) {
                        it.copy(saving = false, errors = AccountErrors(userName = msg))
                    } else {
                        it.copy(saving = false, submitError = msg)
                    }
                }
                WriteResult.Unknown -> _ui.update {
                    it.copy(
                        saving = false,
                        createUnknown = true,
                        submitError = AccountRules.CREATE_UNKNOWN
                    )
                }
                else -> _ui.update { it.copy(saving = false, submitError = writeMessage(r)) }
            }
        }
    }

    private companion object {
        const val K_DRAFT = "af_draft"
        const val K_INITIAL = "af_initial"
    }
}

@Composable
fun AccountFormScreen(
    vm: AccountFormViewModel,
    currentUserName: String,
    canGrantSuperAdmin: Boolean,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onOpenCreated: (id: Int) -> Unit,
    onToList: () -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ui.savedOk) { if (ui.savedOk) onSaved() }
    val leave = {
        when {
            ui.created != null -> onToList()
            ui.isDirty && !ui.savedOk -> askDiscard = true
            else -> onBack()
        }
    }
    BackHandler(enabled = ui.created != null || (ui.isDirty && !ui.savedOk)) { leave() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.onPicked(it) }

    // Vòng 7 AC-1: màn thấp (ngang) + bàn phím → thanh nút đáy nằm trong vùng cuộn, form không co về 0.
    val compact = isCompactHeight()
    val footer: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().background(AppColors.Surface)) {
            ui.submitError?.let { InlineError(it, Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs)) }
            if (ui.createUnknown) LinkButton("Kiểm tra danh sách tài khoản", onToList, Modifier.padding(horizontal = AppSpace.Sm))
            ActionBar {
                PrimaryButton(
                    if (ui.isEdit) "Lưu thay đổi" else "Tạo tài khoản",
                    vm::submit,
                    Modifier.weight(1f),
                    loading = ui.saving || ui.uploading,
                    loadingText = if (ui.uploading) "Đang tải ảnh..." else "Đang lưu...",
                )
            }
        }
    }
    Column(Modifier.fillMaxSize().background(AppColors.Bg).imePadding()) {
        AppTopBar(if (ui.isEdit) "Tài khoản — Chỉnh sửa" else "Tài khoản — Thêm mới", "‹", "Quay lại", leave)
        Column(Modifier.weight(1f).fillMaxWidth()) {
            val created = ui.created
            if (created != null) {
                CreatedBlock(created, onOpenCreated, onToList)
            } else {
                LoadableStates(
                    load = ui.load,
                    failTitle = "Không tải được tài khoản",
                    notFound = "Không tìm thấy tài khoản.",
                    onRetry = vm::loadDetail,
                    onBack = onBack,
                    forbiddenCode = "USER_ACCOUNT",
                ) {
                    FormBody(
                        ui,
                        vm,
                        AccountRules.isSelfName(ui.draft.userName, currentUserName),
                        footer = if (compact) footer else null,
                    ) {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                }
            }
        }
        if (!compact && ui.load is Loadable.Ready && ui.created == null) footer()
    }

    if (ui.roleSheet) {
        PickerSheet(
            title = "Nhóm tài khoản",
            options = (ui.roles as? Loadable.Ready)?.value?.let { AccountRules.grantableRoles(it, canGrantSuperAdmin, ui.draft.roleCode) },
            label = { "${it.code} — ${it.name.orEmpty()}" },
            selected = { it.code == ui.draft.roleCode },
            onPick = vm::pickRole,
            onDismiss = { vm.openRoles(false) },
            failed = ui.roles !is Loadable.Ready && ui.roles != Loadable.Loading,
            onRetry = vm::loadRoles,
            emptyText = "Chưa có nhóm tài khoản nào đang hoạt động.",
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
private fun FormBody(ui: AccountFormUi, vm: AccountFormViewModel, self: Boolean, footer: (@Composable () -> Unit)?, onPick: () -> Unit) {
    val d = ui.draft
    val e = ui.errors
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(AppSpace.Md),
        verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
    ) {
        ImagePickerBox(
            label = "Ảnh đại diện",
            preview = ui.avatarPreview,
            hasImage = d.avatarUrl != null,
            uploading = ui.uploading,
            error = ui.uploadError,
            onPick = onPick,
            onClear = vm::clearAvatar,
        )
        MutedText("128×128px · .jpg / .png")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Kích hoạt", fontSize = AppType.Base, fontWeight = FontWeight.SemiBold)
                // Chữ dưới công tắc theo web `AddUserModal` (mobile): "Đang hoạt động" / "Chưa kích hoạt".
                MutedText(if (d.isActive) "Đang hoạt động" else "Chưa kích hoạt")
            }
            // Chính mình: không tự khoá (như S53 ẩn công tắc — dogfood breaker vòng 6 tự khoá được qua form sửa).
            if (!self) AppSwitch(d.isActive, { vm.edit { it.copy(isActive = !it.isActive) } }, "Kích hoạt", enabled = !ui.saving)
        }
        AppTextField(
            "Họ và tên *",
            d.fullName,
            { v -> vm.edit { it.copy(fullName = v.take(AccountRules.FULL_NAME_MAX)) } },
            error = e.fullName,
            placeholder = "Nhập họ và tên"
        )
        AppTextField(
            "Tên đăng nhập *",
            d.userName,
            { v -> vm.edit { it.copy(userName = v.trim()) } },
            error = e.userName,
            enabled = !ui.isEdit,
            placeholder = "Nhập tên đăng nhập",
        )
        Box {
            SelectField(
                "Nhóm tài khoản *",
                d.roleCode.takeIf { it.isNotBlank() }?.let { code ->
                    val name = d.roleName ?: (ui.roles as? Loadable.Ready)?.value?.firstOrNull { it.code == code }?.name
                    "$code — ${name.orEmpty()}".trimEnd(' ', '—')
                },
                "— Chọn —",
                { vm.openRoles(true) },
                error = e.roleCode,
            )
            // Mã nhóm (SL, MG…) giải nghĩa cạnh nhãn (AC-6).
            InfoHint("SL", Modifier.align(Alignment.TopEnd).offset(y = (-AppSpace.Md)))
        }
        AppTextField(
            "Điện thoại *",
            d.phone,
            { v -> vm.edit { it.copy(phone = AccountRules.phoneInput(v)) } },
            error = e.phone,
            keyboardType = KeyboardType.Phone,
            placeholder = "Nhập điện thoại",
        )
        AppTextField(
            "Email *",
            d.email,
            { v -> vm.edit { it.copy(email = v.trim()) } },
            error = e.email,
            keyboardType = KeyboardType.Email,
            placeholder = "Nhập email",
        )
        AppTextField(
            "Ghi chú",
            d.note,
            { v -> vm.edit { it.copy(note = v) } },
            placeholder = "Nội dung ghi chú",
            imeAction = ImeAction.Done
        )
        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AdminSectionTitle("Tính năng đặt vé")
                InfoHint("Ghi đè quyền")
            }
            AccountRules.OVERRIDES.take(4).forEach { o ->
                AppCheckRow(
                    o.label,
                    d.overrides[o.code] == true,
                    { vm.toggleOverride(o.code) },
                    enabled = !ui.saving && AccountRules.chainEnabled(d.overrides, o.code),
                )
            }
            MutedText("Ràng buộc: tìm kiếm → đặt chỗ → xuất vé → void vé")
        }
        AppCard {
            AdminSectionTitle("Quyền hạn khác")
            AccountRules.OVERRIDES.drop(4).forEach { o ->
                AppCheckRow(o.label, d.overrides[o.code] == true, { vm.toggleOverride(o.code) }, enabled = !ui.saving)
            }
        }
        footer?.let { f -> Box(Modifier.padding(top = AppSpace.Sm)) { f() } }
    }
}

/** Khối C22 "Đã tạo tài khoản" — mật khẩu BE sinh hiện **một lần** (Authority chốt `tu-chat-2026-10-01.md` mục 3). */
@Composable
private fun CreatedBlock(c: CreatedAccount, onOpen: (Int) -> Unit, onToList: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var copied by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(AppSpace.Md),
        verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
    ) {
        NoticeBanner(title = "Đã tạo tài khoản", glyph = "✓") {
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                    Text("Tên đăng nhập: ${c.userName}", fontSize = AppType.Base)
                    if (c.generatedPassword != null) {
                        Text(
                            "Mật khẩu: ${c.generatedPassword}",
                            fontSize = AppType.Lg,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = AppType.Mono
                        )
                    }
                }
            }
            if (c.generatedPassword != null) {
                val context = LocalContext.current
                val credentials = "Tên đăng nhập: ${c.userName}\nMật khẩu: ${c.generatedPassword}"
                Row {
                    LinkButton(if (copied) "Đã sao chép" else "Sao chép", {
                        clipboard.setText(AnnotatedString(credentials))
                        copied = true
                    })
                    // Chia sẻ qua ứng dụng người dùng chọn (Zalo, email…); mật khẩu vẫn không lưu / không log (AC-4 vòng 7).
                    LinkButton("Chia sẻ", {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, credentials)
                        }
                        try {
                            context.startActivity(Intent.createChooser(send, "Chia sẻ tài khoản"))
                        } catch (e: ActivityNotFoundException) {
                            // Không có ứng dụng nhận — "Sao chép" vẫn dùng được.
                        }
                    })
                }
                Text(
                    "Vui lòng lưu lại và gửi mật khẩu này cho nhân viên. Mật khẩu chỉ hiện một lần.",
                    fontSize = AppType.Sm,
                    color = AppColors.Text,
                )
            }
        }
        PrimaryButton("Xem tài khoản", { onOpen(c.id) })
        OutlineButton("Về danh sách", onToList, Modifier.fillMaxWidth())
    }
}
