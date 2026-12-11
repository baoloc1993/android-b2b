package com.example.b2b.feature.accountadmin.detail

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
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
import com.example.b2b.core.designsystem.AdminSectionTitle
import com.example.b2b.core.designsystem.DangerButton
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.OutlineButton
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppSwitch
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.StatusTag
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.accountadmin.data.AccountAdminRepository
import com.example.b2b.feature.accountadmin.data.AccountDetailDto
import com.example.b2b.feature.accountadmin.data.ImageCompressor
import com.example.b2b.feature.accountadmin.domain.AccountRules
import com.example.b2b.feature.accountadmin.domain.ImageRules
import com.example.b2b.feature.accountadmin.ui.Avatar
import com.example.b2b.feature.accountadmin.ui.DetailRow
import com.example.b2b.feature.accountadmin.ui.LoadableStates
import com.example.b2b.feature.accountadmin.ui.writeMessage

data class AccountDetailUi(
    val load: Loadable<AccountDetailDto> = Loadable.Loading,
    val avatar: ImageBitmap? = null,
    val avatarBusy: Boolean = false,
    val avatarError: String? = null,
    /** Hộp xác nhận khoá (true) / mở khoá (false) đang mở. */
    val askLock: Boolean? = null,
    /** Trạng thái công tắc hiện tại khi đang gửi (lạc quan). */
    val lockPending: Boolean? = null,
    val lockError: String? = null,
    val askDelete: Boolean = false,
    val deleting: Boolean = false,
    val deleteError: String? = null,
    val deleted: Boolean = false,
    val password: PasswordSheetUi? = null,
    val history: Loadable<List<Pair<String, String>>>? = null,
    /** Thông báo một lần (snackbar). */
    val message: String? = null,
)

data class PasswordSheetUi(
    val password: String = "",
    val confirm: String = "",
    val saving: Boolean = false,
    val error: String? = null,
    val forbidden: Boolean = false,
    val unknown: Boolean = false,
) {
    val check get() = AccountRules.checkPassword(password)
    val mismatch: Boolean get() = confirm.isNotEmpty() && confirm != password
    val canSave: Boolean get() = check.ok && confirm == password && !saving
}

/** S53 Chi tiết tài khoản (AC-2) + tấm S55 đổi mật khẩu + tấm S56 lịch sử truy cập (AC-4). */
@HiltViewModel
class AccountDetailViewModel @Inject constructor(
    private val repo: AccountAdminRepository,
    private val compressor: ImageCompressor,
    saved: SavedStateHandle,
) : ViewModel() {
    val id: Int = saved.get<Int>("id") ?: 0
    private val guard = com.example.b2b.feature.accountadmin.ui.TapGuard()
    private val _ui = MutableStateFlow(AccountDetailUi())
    val ui: StateFlow<AccountDetailUi> = _ui.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        if (_ui.value.load !is Loadable.Ready) _ui.update { it.copy(load = Loadable.Loading) }
        viewModelScope.launch {
            val r = repo.detail(id)
            _ui.update { it.copy(load = r, lockPending = null) }
            val url = (r as? Loadable.Ready)?.value?.account?.avatarUrl
            val img = repo.image(url)
            _ui.update { it.copy(avatar = img) }
        }
    }

    fun consumeMessage() = _ui.update { it.copy(message = null) }

    // ── khoá / mở ──────────────────────────────────────────────────────────────

    fun askLock(lock: Boolean) {
        if (_ui.value.lockPending != null || guard.blocked()) return
        _ui.update { it.copy(askLock = lock, lockError = null) }
    }

    fun dismissLock() = _ui.update { it.copy(askLock = null) }

    fun confirmLock() {
        val lock = _ui.value.askLock ?: return
        if (_ui.value.lockPending != null) return
        _ui.update { it.copy(askLock = null, lockPending = lock, lockError = null) }
        viewModelScope.launch {
            val r = repo.setLocked(id, lock)
            if (r is WriteResult.Ok) {
                _ui.update { it.copy(message = if (lock) "Khóa tài khoản thành công!" else "Mở khóa tài khoản thành công!") }
                refresh()
            } else {
                // Lỗi → công tắc về trạng thái cũ + câu dưới khối.
                _ui.update { it.copy(lockPending = null, lockError = writeMessage(r)) }
            }
        }
    }

    // ── xoá ────────────────────────────────────────────────────────────────────

    fun askDelete(open: Boolean) = if (open && guard.blocked()) {
        Unit
    } else {
        _ui.update {
            it.copy(askDelete = open, deleteError = if (open) null else it.deleteError)
        }
    }

    fun confirmDelete() {
        if (_ui.value.deleting) return
        _ui.update { it.copy(askDelete = false, deleting = true, deleteError = null) }
        viewModelScope.launch {
            val r = repo.delete(id)
            _ui.update {
                when (r) {
                    is WriteResult.Ok -> it.copy(deleted = true)
                    // 500 khoá ngoại (BE xoá cứng) → khuyên khoá thay vì xoá; không tải lại.
                    is WriteResult.ServerError -> it.copy(
                        deleting = false,
                        deleteError = AccountRules.DELETE_FK,
                        message = AccountRules.DELETE_FK
                    )
                    else -> writeMessage(r).let { m -> it.copy(deleting = false, deleteError = m, message = m) }
                }
            }
        }
    }

    // ── ảnh đại diện ───────────────────────────────────────────────────────────

    /** Photo Picker → nén → upload → `PUT {id}` với đủ field hiện tại (thiếu field là BE ghi đè NULL). */
    fun onPicked(uri: Uri?) {
        uri ?: return
        val d = (_ui.value.load as? Loadable.Ready)?.value ?: return
        val account = d.account ?: return
        if (_ui.value.avatarBusy) return
        _ui.update { it.copy(avatarBusy = true, avatarError = null) }
        viewModelScope.launch {
            val img = compressor.compress(uri)
            if (img == null) {
                _ui.update { it.copy(avatarBusy = false, avatarError = "Chỉ chấp nhận ảnh JPG hoặc PNG.") }
                return@launch
            }
            val up = repo.uploadImage(img.bytes)
            if (up !is WriteResult.Ok) {
                val msg = if (up is WriteResult.Rejected) ImageRules.uploadError(up.message) else ImageRules.UPLOAD_FAILED
                _ui.update { it.copy(avatarBusy = false, avatarError = msg) }
                return@launch
            }
            val draft = AccountRules.draftOf(account, d.permissions).copy(avatarUrl = up.value)
            val r = repo.update(id, draft)
            if (r is WriteResult.Ok) {
                _ui.update {
                    it.copy(
                        avatarBusy = false,
                        avatar = img.preview.asImageBitmap(),
                        message = "Cập nhật ảnh đại diện thành công!"
                    )
                }
                refresh()
            } else {
                _ui.update { it.copy(avatarBusy = false, avatarError = writeMessage(r)) }
            }
        }
    }

    // ── S55 đổi mật khẩu ───────────────────────────────────────────────────────

    fun openPassword(open: Boolean) {
        if (!open) guard.mark()
        _ui.update { it.copy(password = if (open) PasswordSheetUi() else null) }
    }

    fun editPassword(change: (PasswordSheetUi) -> PasswordSheetUi) =
        _ui.update { s ->
            s.password?.let { p -> if (p.saving) s else s.copy(password = change(p).copy(error = null, unknown = false)) } ?: s
        }

    /** Gọi một lần khi bấm Lưu; mất mạng → "Chưa rõ…" + Thử lại (gửi lại = đổi lần nữa, chấp nhận — ARCHITECTURE §6). */
    fun savePassword() {
        val p = _ui.value.password ?: return
        if (!p.canSave) return
        _ui.update { it.copy(password = p.copy(saving = true, error = null, unknown = false, forbidden = false)) }
        viewModelScope.launch {
            val r = repo.changePassword(id, p.password)
            _ui.update {
                when (r) {
                    is WriteResult.Ok -> it.also { guard.mark() }.copy(password = null, message = "Đổi mật khẩu thành công!")
                    is WriteResult.Forbidden -> it.copy(password = p.copy(saving = false, forbidden = true))
                    WriteResult.Unknown -> it.copy(password = p.copy(saving = false, unknown = true))
                    else -> it.copy(password = p.copy(saving = false, error = writeMessage(r)))
                }
            }
        }
    }

    // ── S56 lịch sử truy cập ───────────────────────────────────────────────────

    fun openHistory(open: Boolean) {
        if (!open) {
            _ui.update { it.copy(history = null) }
            return
        }
        _ui.update { it.copy(history = Loadable.Loading) }
        viewModelScope.launch {
            val r = repo.history(id)
            val rows = (r as? Loadable.Ready)?.value.orEmpty()
                .map { AccountRules.dateTime(it.accessDate) to it.ipAddress.orEmpty().ifBlank { "—" } }
            // BE luôn rỗng; rỗng và lỗi cùng một câu (như web).
            _ui.update { if (it.history != null) it.copy(history = Loadable.Ready(rows)) else it }
        }
    }
}

@Composable
fun AccountDetailScreen(
    vm: AccountDetailViewModel,
    currentUserName: String,
    canEdit: Boolean,
    canDelete: Boolean,
    canChangePassword: Boolean,
    onBack: () -> Unit,
    onEdit: (id: Int) -> Unit,
    onDeleted: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(ui.deleted) { if (ui.deleted) onDeleted() }
    LaunchedEffect(ui.message) {
        ui.message?.let {
            onMessage(it)
            vm.consumeMessage()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.onPicked(it) }
    val detail = (ui.load as? Loadable.Ready)?.value
    val account = detail?.account

    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar(account?.fullName?.takeIf { it.isNotBlank() } ?: "Chi tiết tài khoản", "‹", "Quay lại", onBack)
        if (account != null) {
            MutedText(
                "@${account.userName.orEmpty()} · ${account.roleName?.takeIf { it.isNotBlank() } ?: account.roleCode.orEmpty()}",
                Modifier.fillMaxWidth().background(AppColors.Surface).padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs),
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LoadableStates(
                load = ui.load,
                failTitle = "Không tải được tài khoản",
                notFound = "Không tìm thấy tài khoản.",
                notFoundAction = "Quay lại danh sách tài khoản",
                onRetry = vm::refresh,
                onBack = onBack,
                forbiddenCode = "USER_ACCOUNT",
            ) { d ->
                val a = d.account ?: return@LoadableStates
                val self = AccountRules.isSelf(a, currentUserName)
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(AppSpace.Md),
                    verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
                ) {
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Avatar(
                                a.fullName ?: a.userName,
                                ui.avatar,
                                100.dp,
                                AppType.Xl,
                                Modifier.let {
                                    if (canEdit && !ui.avatarBusy) {
                                        it.clickable(role = Role.Button, onClickLabel = "Đổi ảnh đại diện") {
                                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        }
                                    } else {
                                        it
                                    }
                                },
                            )
                            if (ui.avatarBusy) CircularProgressIndicator(color = AppColors.Primary, strokeWidth = 2.dp)
                        }
                        if (canEdit) MutedText(if (ui.avatarBusy) "Đang tải ảnh..." else "Chạm ảnh để đổi")
                        ui.avatarError?.let { InlineError(it) }
                    }
                    StatusBlock(ui, a.isLocked, canEdit && !self, vm)
                    AppCard {
                        AdminSectionTitle("Thông tin tài khoản")
                        DetailRow("Họ và tên", a.fullName)
                        DetailRow("Tên đăng nhập", a.userName)
                        DetailRow("Nhóm tài khoản", a.roleName?.takeIf { it.isNotBlank() } ?: a.roleCode)
                        val context = LocalContext.current
                        DetailRow("Điện thoại", a.phone, onValueClick = {
                            try {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_DIAL,
                                        Uri.parse("tel:" + a.phone.orEmpty().filter { c -> c.isDigit() || c == '+' })
                                    )
                                )
                            } catch (e: ActivityNotFoundException) {
                                onMessage("Không tìm thấy ứng dụng gọi điện trên máy.")
                            }
                        })
                        DetailRow("Email", a.email)
                        DetailRow("Ghi chú", a.note)
                        DetailRow("Lần truy cập cuối", a.lastAccessDate?.let(AccountRules::dateTime))
                        DetailRow("IP truy cập", a.lastAccessIp)
                    }
                    AppCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AdminSectionTitle("Quyền hạn (chỉ đọc)")
                            InfoHint("Ghi đè quyền")
                        }
                        AccountRules.readOnlyRows(d.permissions).forEach { (label, ok) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = AppSpace.Xs), verticalAlignment = Alignment.CenterVertically) {
                                Text(label, Modifier.weight(1f), fontSize = AppType.Base)
                                AppTag(
                                    if (ok) "Được phép" else "Không",
                                    kind = if (ok) TagKind.Success else TagKind.Failed,
                                    icon = if (ok) Lucide.Check else Lucide.X,
                                )
                            }
                        }
                        // Vòng 7 AC-6: 9 ô quyền sửa ở "Sửa thông tin" (S54), không phải màn Phân quyền (ma trận theo nhóm).
                        MutedText(
                            if (canEdit) {
                                "Quyền hạn chỉ đọc. Để thay đổi, chọn \"Sửa thông tin\"."
                            } else {
                                "Quyền hạn chỉ đọc."
                            }
                        )
                    }
                    if (canEdit) PrimaryButton("Sửa thông tin", { onEdit(a.id) })
                    if (canChangePassword) OutlineButton("Đổi mật khẩu", { vm.openPassword(true) }, Modifier.fillMaxWidth())
                    OutlineButton("Lịch sử truy cập", { vm.openHistory(true) }, Modifier.fillMaxWidth())
                    if (canDelete && !self) {
                        DangerButton(
                            if (ui.deleting) "Đang xóa..." else "Xóa",
                            { vm.askDelete(true) },
                            Modifier.fillMaxWidth(),
                            enabled = !ui.deleting,
                        )
                        ui.deleteError?.let { InlineError(it) }
                    }
                }
            }
        }
    }

    ui.askLock?.let { lock ->
        val name = account?.userName.orEmpty()
        AppConfirmDialog(
            title = if (lock) "Khóa tài khoản" else "Mở khóa tài khoản",
            message = "Bạn có chắc muốn ${if (lock) "khóa" else "mở khóa"} tài khoản $name?",
            confirmLabel = if (lock) "Khóa tài khoản" else "Mở khóa",
            dismissLabel = "Hủy",
            onConfirm = vm::confirmLock,
            onDismiss = vm::dismissLock,
            destructive = lock,
        )
    }
    if (ui.askDelete) {
        AppConfirmDialog(
            title = "Xác nhận xóa",
            message = "Bạn có chắc chắn muốn xóa tài khoản \"${account?.userName.orEmpty()}\" không?",
            confirmLabel = "Xóa",
            dismissLabel = "Hủy",
            onConfirm = vm::confirmDelete,
            onDismiss = { vm.askDelete(false) },
            destructive = true,
        )
    }
    ui.password?.let { PasswordSheet(account?.userName.orEmpty(), it, vm) }
    ui.history?.let { HistorySheet(account?.userName.orEmpty(), account?.fullName.orEmpty(), it) { vm.openHistory(false) } }
}

/** Khối "Trạng thái": huy hiệu + công tắc C24 (ẩn khi là chính mình / thiếu `canEdit`). */
@Composable
private fun StatusBlock(ui: AccountDetailUi, locked: Boolean, canToggle: Boolean, vm: AccountDetailViewModel) {
    val shownLocked = ui.lockPending ?: locked
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                Text("Trạng thái", fontSize = AppType.Base, color = AppColors.Text, fontWeight = FontWeight.SemiBold)
                StatusTag(if (shownLocked) "Khóa" else "Kích hoạt")
            }
            if (canToggle) {
                AppSwitch(
                    checked = !shownLocked,
                    onToggle = { vm.askLock(lock = !shownLocked) },
                    label = "Kích hoạt",
                    busy = ui.lockPending != null,
                )
            }
        }
        ui.lockError?.let { InlineError(it) }
    }
}

/** Tấm S55 "Đổi mật khẩu — {userName}". */
@Composable
private fun PasswordSheet(userName: String, p: PasswordSheetUi, vm: AccountDetailViewModel) {
    com.example.b2b.core.designsystem.AppBottomSheet(
        title = "Đổi mật khẩu — $userName",
        onDismiss = { if (!p.saving) vm.openPassword(false) },
        footer = if (p.forbidden) {
            null
        } else {
            {
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                    OutlineButton("Hủy", { vm.openPassword(false) }, Modifier.weight(1f))
                    PrimaryButton(
                        if (p.unknown) "Thử lại" else "Lưu mật khẩu",
                        vm::savePassword,
                        Modifier.weight(1f),
                        loading = p.saving,
                        loadingText = "Đang lưu...",
                        enabled = p.canSave,
                    )
                }
            }
        },
    ) {
        if (p.forbidden) {
            com.example.b2b.core.designsystem.ForbiddenPanel(
                onBack = { vm.openPassword(false) },
                functionCode = AccountRules.CHANGE_PASSWORD_CODE,
            )
            return@AppBottomSheet
        }
        com.example.b2b.core.designsystem.AppTextField(
            "Mật khẩu mới *",
            p.password,
            { v -> vm.editPassword { it.copy(password = v) } },
            password = true,
            enabled = !p.saving,
            placeholder = "Nhập mật khẩu mới",
        )
        val c = p.check
        Condition("Độ dài 8–20 ký tự", c.length)
        Condition("Có ít nhất 1 chữ hoa, 1 chữ thường và 1 chữ số", c.mix)
        Condition("Có ít nhất 1 ký tự đặc biệt", c.special)
        com.example.b2b.core.designsystem.AppTextField(
            "Nhập lại mật khẩu *",
            p.confirm,
            { v -> vm.editPassword { it.copy(confirm = v) } },
            password = true,
            enabled = !p.saving,
            placeholder = "Nhập lại mật khẩu",
            error = "Mật khẩu không khớp.".takeIf { p.mismatch },
            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
        )
        p.error?.let { InlineError(it) }
        if (p.unknown) InlineError(AccountRules.PASSWORD_UNKNOWN)
        Box(Modifier.padding(bottom = AppSpace.Sm))
    }
}

@Composable
private fun Condition(text: String, ok: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
        Icon(
            if (ok) Lucide.Check else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = if (ok) "Đạt" else "Chưa đạt",
            tint = if (ok) AppColors.Success else AppColors.TextMuted,
            modifier = Modifier.size(18.dp),
        )
        Text(text, fontSize = AppType.Sm, color = if (ok) AppColors.Text else AppColors.TextMuted)
    }
}

/** Tấm S56 "Lịch sử truy cập" — rỗng / lỗi cùng câu. */
@Composable
private fun HistorySheet(userName: String, fullName: String, load: Loadable<List<Pair<String, String>>>, onDismiss: () -> Unit) {
    com.example.b2b.core.designsystem.AppBottomSheet(title = "Lịch sử truy cập", onDismiss = onDismiss) {
        MutedText(listOf(userName, fullName).filter { it.isNotBlank() }.joinToString(" · "))
        when (load) {
            Loadable.Loading -> repeat(3) {
                com.example.b2b.core.designsystem.SkeletonBox(Modifier.fillMaxWidth().height(20.dp))
            }
            is Loadable.Ready -> if (load.value.isEmpty()) {
                com.example.b2b.core.designsystem.EmptyPanel("Chưa có lịch sử truy cập.", null)
            } else {
                // Web `HistoryLogsModal`: "Truy cập" đậm (trái) + thời gian (phải), dòng dưới "IP: …".
                load.value.forEach { (at, ip) ->
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Truy cập", fontSize = AppType.Base, fontWeight = FontWeight.SemiBold)
                            MutedText(at)
                        }
                        MutedText("IP: $ip")
                    }
                }
            }
            else -> com.example.b2b.core.designsystem.EmptyPanel("Chưa có lịch sử truy cập.", null)
        }
        LinkButton("Đóng", onDismiss)
    }
}
