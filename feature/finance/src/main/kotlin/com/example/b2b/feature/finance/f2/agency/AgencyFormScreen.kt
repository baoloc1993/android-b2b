package com.example.b2b.feature.finance.f2.agency

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.remember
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
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.PickerSheet
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.SelectField
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.TintCard
import com.example.b2b.core.network.BackendMessages
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.feature.finance.f2.data.F2Repository
import com.example.b2b.feature.finance.f2.data.SupplierDto
import com.example.b2b.feature.finance.f2.domain.F2Rules
import com.example.b2b.feature.finance.f2.domain.F2Rules.SupplierForm
import com.example.b2b.feature.finance.f2.ui.BackTopBar
import com.example.b2b.feature.finance.f2.ui.LoadStatePanel
import com.example.b2b.feature.finance.f2.ui.discardGuard
import com.example.b2b.feature.finance.f2.ui.failMessage

data class AgencyFormUi(
    /** Sửa: `detail` làm nền; tạo: luôn Ready(null). */
    val base: Loadable<SupplierDto?> = Loadable.Loading,
    val errors: Map<String, String> = emptyMap(),
    val sending: Boolean = false,
    val submitError: String? = null,
    val saved: Boolean = false,
)

/** S38 Thêm / sửa đại lý F2 (AC-9). Nháp form trong `SavedStateHandle` (trừ mật khẩu — chỉ bộ nhớ ViewModel, không ghi đĩa). */
@HiltViewModel
class AgencyFormViewModel @Inject constructor(
    private val repo: F2Repository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    val id: Long = saved.get<Long>("id") ?: 0L
    val creating: Boolean get() = id == 0L
    private val _ui = MutableStateFlow(AgencyFormUi(base = if (id == 0L) Loadable.Ready(null) else Loadable.Loading))
    val ui: StateFlow<AgencyFormUi> = _ui.asStateFlow()
    private val _form = MutableStateFlow(restore())
    val form: StateFlow<SupplierForm> = _form.asStateFlow()

    /** Form vừa nạp (tạo: trống, sửa: từ `detail`) — khác bản này là đã nhập dở. */
    var pristine: SupplierForm = _form.value
        private set

    init {
        if (!creating) loadBase()
    }

    private fun restore(): SupplierForm = SupplierForm(
        name = saved[K + "name"] ?: "",
        business = saved[K + "business"] ?: "",
        login = saved[K + "login"] ?: "",
        contact = saved[K + "contact"] ?: "",
        phone = saved[K + "phone"] ?: "",
        email = saved[K + "email"] ?: "",
        address = saved[K + "address"] ?: "",
        debtLimit = saved[K + "debt"] ?: 0.0,
    )

    private fun persist(f: SupplierForm) {
        saved[K + "name"] = f.name
        saved[K + "business"] = f.business
        saved[K + "login"] = f.login
        saved[K + "contact"] = f.contact
        saved[K + "phone"] = f.phone
        saved[K + "email"] = f.email
        saved[K + "address"] = f.address
        saved[K + "debt"] = f.debtLimit
    }

    /** Sửa: nạp `detail` làm nền — nháp đã gõ (xoay màn) thắng dữ liệu BE. */
    fun loadBase() {
        _ui.update { it.copy(base = Loadable.Loading) }
        viewModelScope.launch {
            val r = repo.supplier(id)
            if (r is Loadable.Ready && saved.get<Boolean>(K + "init") != true) {
                saved[K + "init"] = true
                val f = F2Rules.formFrom(r.value)
                _form.value = f
                pristine = f
                persist(f)
            }
            _ui.update {
                it.copy(
                    base = when (r) {
                        is Loadable.Ready -> Loadable.Ready(r.value)
                        is Loadable.Forbidden -> r
                        Loadable.NotFound -> Loadable.NotFound
                        is Loadable.Failed -> r
                        Loadable.Loading -> Loadable.Loading
                    },
                )
            }
        }
    }

    fun edit(change: (SupplierForm) -> SupplierForm, field: String) {
        val f = change(_form.value)
        _form.value = f
        persist(f)
        _ui.update { it.copy(errors = it.errors - field, submitError = null) }
    }

    fun submit() {
        val s = _ui.value
        if (s.sending || s.saved) return
        val base = (s.base as? Loadable.Ready)?.value
        if (!creating && base == null) return
        val f = _form.value
        val errors = F2Rules.validateSupplier(f, creating)
        if (errors.isNotEmpty()) {
            _ui.update { it.copy(errors = errors, submitError = null) }
            return
        }
        _ui.update { it.copy(sending = true, submitError = null, errors = emptyMap()) }
        viewModelScope.launch {
            val r = repo.upsert(F2Rules.upsertBody(base, f))
            _ui.update {
                it.copy(
                    // Lưu xong giữ khoá tới khi rời màn (dogfood rushed vòng 5).
                    sending = r is WriteResult.Ok,
                    saved = r is WriteResult.Ok,
                    // 500 khi tạo = BE nuốt "Tài khoản đăng nhập đã tồn tại." → thêm gợi ý (`ARCHITECTURE.md §6`).
                    submitError = failMessage(r, server = if (creating) DUPLICATE_HINT else SAVE_FAIL)
                        ?.let { m -> if (r is WriteResult.Rejected && m == BackendMessages.GENERIC) SAVE_FAIL else m },
                )
            }
        }
    }

    companion object {
        const val SAVE_FAIL = "Lưu đại lý thất bại, vui lòng thử lại."
        const val DUPLICATE_HINT = "Lưu đại lý thất bại, vui lòng thử lại. Tài khoản đăng nhập có thể đã tồn tại."
        private const val K = "f2f_"
    }
}

@Composable
fun AgencyFormScreen(vm: AgencyFormViewModel, onBack: () -> Unit, onSaved: () -> Unit, onMessage: (String) -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val f by vm.form.collectAsStateWithLifecycle()
    var debtSheet by remember { mutableStateOf(false) }
    LaunchedEffect(ui.saved) {
        if (ui.saved) {
            onMessage(if (vm.creating) "Khởi tạo đại lý F2 mới thành công!" else "Cập nhật thông tin đại lý thành công!")
            onSaved()
        }
    }
    val base = (ui.base as? Loadable.Ready)?.value
    val title = if (vm.creating) "Thêm đại lý F2 mới" else "Chỉnh sửa đại lý — ${base?.supplierCode.orEmpty()}".trimEnd(' ', '—')
    Column(Modifier.fillMaxSize().background(AppColors.Bg).imePadding()) {
        val leave = discardGuard(dirty = ui.base is Loadable.Ready && f != vm.pristine && !ui.saved && !ui.sending, onBack = onBack)
        BackTopBar(title, leave, hint = if (vm.creating) "F2" else null)
        if (ui.base !is Loadable.Ready) {
            LoadStatePanel(ui.base, vm::loadBase, onBack, "Không tải được thông tin đại lý", notFoundTitle = "Không tìm thấy đại lý")
            return@Column
        }
        val err = ui.errors
        val enabled = !ui.sending
        val scroll = androidx.compose.foundation.rememberScrollState()
        LaunchedEffect(err) { if (err.isNotEmpty()) scroll.animateScrollTo(0) }
        CapsLabels {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(AppSpace.Md),
                verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
            ) {
                FormIntro(if (vm.creating) "Điền và tạo tài khoản đăng nhập đại lý" else "Cập nhật thông tin đại lý")
                FieldPair(
                    {
                        AppTextField(
                            "Tên đại lý *",
                            f.name,
                            { v -> vm.edit({ it.copy(name = v) }, "name") },
                            error = err["name"],
                            enabled = enabled,
                            placeholder = "Nhập tên đại lý",
                        )
                    },
                    {
                        AppTextField(
                            "Tên doanh nghiệp *",
                            f.business,
                            { v -> vm.edit({ it.copy(business = v) }, "business") },
                            error = err["business"],
                            enabled = enabled,
                            placeholder = "Nhập tên doanh nghiệp",
                        )
                    },
                )
                if (vm.creating) {
                    TintCard("Tài khoản đăng nhập (khởi tạo lần đầu)", icon = Lucide.KeyRound) {
                        AppTextField(
                            "Tài khoản đăng nhập *",
                            f.login,
                            { v -> vm.edit({ it.copy(login = v.trim()) }, "login") },
                            error = err["login"],
                            enabled = enabled,
                            placeholder = "VD: agency_admin",
                        )
                        AppTextField(
                            "Mật khẩu",
                            f.password,
                            { v -> vm.edit({ it.copy(password = v) }, "password") },
                            password = true,
                            enabled = enabled,
                            placeholder = "Để trống để hệ thống tự sinh",
                        )
                        MutedText("Sau khi khởi tạo, hệ thống sẽ tự động gửi email cho đại lý gồm: Mã đại lý / Tên tài khoản / Mật khẩu")
                    }
                }
                FieldPair(
                    {
                        AppTextField(
                            "Người đại diện",
                            f.contact,
                            { v -> vm.edit({ it.copy(contact = v) }, "contact") },
                            enabled = enabled,
                            placeholder = "Nhập tên người đại diện",
                        )
                    },
                    {
                        AppTextField(
                            "Số điện thoại *",
                            f.phone,
                            { v -> vm.edit({ it.copy(phone = v.filter(Char::isDigit).take(15)) }, "phone") },
                            error = err["phone"],
                            enabled = enabled,
                            keyboardType = KeyboardType.Phone,
                            placeholder = "Nhập số điện thoại",
                        )
                    },
                )
                FieldPair(
                    {
                        AppTextField(
                            "Email *",
                            f.email,
                            { v -> vm.edit({ it.copy(email = v.trim()) }, "email") },
                            error = err["email"],
                            enabled = enabled,
                            keyboardType = KeyboardType.Email,
                            placeholder = "Nhập email",
                        )
                    },
                    {
                        AppTextField(
                            "Địa chỉ",
                            f.address,
                            { v -> vm.edit({ it.copy(address = v) }, "address") },
                            enabled = enabled,
                            placeholder = "Nhập địa chỉ",
                            imeAction = ImeAction.Done,
                        )
                    },
                )
                SelectField("Hạn mức nợ", F2Rules.debtLimitLabel(f.debtLimit), "Chọn hạn mức", { debtSheet = true }, enabled = enabled)
            }
        }
        ActionBar(onCancel = leave) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                ui.submitError?.let { InlineError(it) }
                PrimaryButton(
                    if (vm.creating) "Khởi tạo" else "Lưu thay đổi",
                    vm::submit,
                    loading = ui.sending,
                    loadingText = if (vm.creating) "Đang khởi tạo..." else "Đang lưu...",
                )
            }
        }
    }
    if (debtSheet) {
        PickerSheet(
            title = "Hạn mức nợ",
            options = F2Rules.DEBT_LIMITS,
            label = { F2Rules.debtLimitLabel(it) },
            selected = { it == f.debtLimit },
            onPick = { v ->
                if (v != null) vm.edit({ it.copy(debtLimit = v) }, "debt")
                debtSheet = false
            },
            onDismiss = { debtSheet = false },
        )
    }
}
