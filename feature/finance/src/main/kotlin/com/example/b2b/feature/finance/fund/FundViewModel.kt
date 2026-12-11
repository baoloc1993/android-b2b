package com.example.b2b.feature.finance.fund

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.NOT_SENT_WRITE_MESSAGE
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.forbiddenMessage
import com.example.b2b.feature.finance.fund.data.FundAccountDto
import com.example.b2b.feature.finance.fund.data.FundRepository
import com.example.b2b.feature.finance.fund.domain.FundDraft
import com.example.b2b.feature.finance.fund.domain.FundField
import com.example.b2b.feature.finance.fund.domain.FundRules

enum class FundPicker { None, Type, Status, Bank }

data class FundUi(
    val load: Loadable<List<FundAccountDto>> = Loadable.Loading,
    val refreshing: Boolean = false,
    val keyword: String = "",
    val type: String? = null,
    val status: String? = null,
    val picker: FundPicker = FundPicker.None,
    /** Tấm S45 đang mở (null = đóng). */
    val draft: FundDraft? = null,
    /** Nháp lúc mở tấm — khác bản này là đã nhập dở (hộp "Bỏ thay đổi?", vòng 7 AC-4). */
    val pristine: FundDraft? = null,
    val errors: Map<FundField, String> = emptyMap(),
    val saving: Boolean = false,
    val formError: String? = null,
    val confirmDelete: Boolean = false,
    val deleting: Boolean = false,
) {
    val all: List<FundAccountDto> get() = (load as? Loadable.Ready)?.value.orEmpty()
    val rows: List<FundAccountDto> get() = FundRules.filter(all, keyword, type, status)
    val filtering: Boolean get() = keyword.isNotBlank() || type != null || status != null
}

/** S44 Quỹ tiền + tấm S45 (AC-13). Lọc trên máy; bộ lọc + nháp tấm trong `SavedStateHandle`. */
@HiltViewModel
class FundViewModel @Inject constructor(
    private val repo: FundRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(
        FundUi(
            keyword = saved.get<String>(K_KEYWORD).orEmpty(),
            type = saved.get<String>(K_TYPE),
            status = saved.get<String>(K_STATUS),
            draft = saved.get<String>(K_DRAFT)?.let { runCatching { ApiJson.decodeFromString(FundDraft.serializer(), it) }.getOrNull() },
            pristine = saved.get<String>(
                K_PRISTINE
            )?.let { runCatching { ApiJson.decodeFromString(FundDraft.serializer(), it) }.getOrNull() },
        ),
    )
    val ui: StateFlow<FundUi> = _ui.asStateFlow()
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()
    private var loadJob: Job? = null

    init {
        reload()
    }

    fun reload(pull: Boolean = false) {
        loadJob?.cancel()
        _ui.update { if (pull && it.load is Loadable.Ready) it.copy(refreshing = true) else it.copy(load = Loadable.Loading) }
        loadJob = viewModelScope.launch {
            val r = repo.list()
            _ui.update {
                if (it.refreshing && r is Loadable.Failed) it.copy(refreshing = false) else it.copy(load = r, refreshing = false)
            }
        }
    }

    fun setKeyword(text: String) {
        _ui.update { it.copy(keyword = text) }
        saved[K_KEYWORD] = text
    }

    fun setType(type: String?) {
        _ui.update { it.copy(type = type, picker = FundPicker.None) }
        saved[K_TYPE] = type
    }

    fun setStatus(status: String?) {
        _ui.update { it.copy(status = status, picker = FundPicker.None) }
        saved[K_STATUS] = status
    }

    fun openPicker(p: FundPicker) = _ui.update { it.copy(picker = p) }

    // ── Tấm S45 ─────────────────────────────────────────────────────────────────

    fun openNew() = openDraft(FundDraft())

    fun openEdit(a: FundAccountDto) = openDraft(FundRules.draftOf(a))

    private fun openDraft(d: FundDraft) {
        _ui.update { it.copy(draft = d, pristine = d, errors = emptyMap(), formError = null, confirmDelete = false) }
        saved[K_PRISTINE] = ApiJson.encodeToString(FundDraft.serializer(), d)
        persistDraft()
    }

    fun closeSheet() {
        if (_ui.value.saving || _ui.value.deleting) return
        _ui.update { it.copy(draft = null, errors = emptyMap(), formError = null, confirmDelete = false, picker = FundPicker.None) }
        saved.remove<String>(K_DRAFT)
        saved.remove<String>(K_PRISTINE)
    }

    /** Sửa nháp + xoá lỗi của ô vừa sửa. */
    fun edit(field: FundField?, change: (FundDraft) -> FundDraft) {
        val d = _ui.value.draft ?: return
        if (_ui.value.saving) return
        _ui.update { it.copy(draft = change(d), errors = if (field == null) it.errors else it.errors - field, formError = null) }
        persistDraft()
    }

    fun setAccountType(type: String) = edit(FundField.TYPE) { d -> FundRules.withType(d, type) }.also {
        if (type == FundRules.TYPE_CASH) _ui.update { it.copy(errors = it.errors - FundField.BANK) }
    }

    fun setBank(name: String?) {
        edit(FundField.BANK) { it.copy(bankName = name.orEmpty()) }
        _ui.update { it.copy(picker = FundPicker.None) }
    }

    private fun persistDraft() {
        saved[K_DRAFT] = _ui.value.draft?.let { ApiJson.encodeToString(FundDraft.serializer(), it) }
    }

    fun save() {
        val s = _ui.value
        val d = s.draft ?: return
        if (s.saving || s.deleting) return
        val errors = FundRules.validate(d)
        if (errors.isNotEmpty()) {
            _ui.update { it.copy(errors = errors) }
            return
        }
        _ui.update { it.copy(saving = true, formError = null) }
        viewModelScope.launch {
            val error = writeError(repo.upsert(FundRules.body(d)), "Chưa rõ tài khoản đã được lưu hay chưa. Tải lại để kiểm tra.")
            _ui.update { it.copy(saving = false, formError = error) }
            if (error == null) {
                closeSheet()
                _messages.send(if (d.isNew) "Thêm tài khoản thành công!" else "Cập nhật tài khoản thành công!")
                reload()
            }
        }
    }

    fun askDelete(open: Boolean) = _ui.update { it.copy(confirmDelete = open) }

    fun delete() {
        val s = _ui.value
        val d = s.draft ?: return
        if (d.isNew || s.saving || s.deleting) return
        _ui.update { it.copy(deleting = true, confirmDelete = false, formError = null) }
        viewModelScope.launch {
            val error = writeError(repo.delete(d.id), "Chưa rõ tài khoản đã được xóa hay chưa. Tải lại để kiểm tra.")
            _ui.update { it.copy(deleting = false, formError = error) }
            if (error == null) {
                closeSheet()
                _messages.send("Xóa tài khoản thành công!")
                reload()
            }
        }
    }

    private fun writeError(r: WriteResult<Unit>, unknown: String): String? = when (r) {
        is WriteResult.Ok -> null
        is WriteResult.Forbidden -> forbiddenMessage(r.code)
        is WriteResult.Rejected -> r.message
        WriteResult.Unknown -> unknown
        WriteResult.NotSent -> NOT_SENT_WRITE_MESSAGE
        is WriteResult.ServerError -> "Máy chủ đang gặp lỗi. Vui lòng thử lại sau."
    }

    private companion object {
        const val K_KEYWORD = "fd_keyword"
        const val K_TYPE = "fd_type"
        const val K_STATUS = "fd_status"
        const val K_DRAFT = "fd_draft"
        const val K_PRISTINE = "fd_pristine"
    }
}
