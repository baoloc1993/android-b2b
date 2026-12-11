package com.example.b2b.feature.customer.group

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.ActionBar
import com.example.b2b.core.designsystem.ColorPill
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.SearchBox
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.StatTile
import com.example.b2b.core.designsystem.StatTilesRow
import com.example.b2b.core.designsystem.shortQuote
import com.example.b2b.core.network.Loadable
import com.example.b2b.feature.customer.data.CustomerRepository
import com.example.b2b.feature.customer.data.GroupDto
import com.example.b2b.feature.customer.data.GroupListDto
import com.example.b2b.feature.customer.domain.CustomerRules
import com.example.b2b.feature.customer.domain.GroupDraft
import com.example.b2b.feature.customer.ui.groupColor
import com.example.b2b.feature.customer.ui.loadableItems

data class GroupListUi(
    val keyword: String = "",
    val load: Loadable<GroupListDto> = Loadable.Loading,
    val refreshing: Boolean = false,
    val refreshError: Boolean = false,
)

/** S30 Nhóm khách hàng (AC-4): `customer-group/list?Keyword`, không phân trang; từ khoá gửi BE (dừng gõ 300 ms). */
@HiltViewModel
class GroupListViewModel @Inject constructor(
    private val repo: CustomerRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(GroupListUi(keyword = saved.get<String>(K_KEYWORD).orEmpty()))
    val ui: StateFlow<GroupListUi> = _ui.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages: SharedFlow<String> = _messages.asSharedFlow()
    val editor = GroupEditor(repo, saved, viewModelScope) { msg ->
        _messages.tryEmit(msg)
        reload()
    }
    private var job: Job? = null

    init {
        reload()
    }

    fun reload(pull: Boolean = false, debounce: Boolean = false) {
        job?.cancel()
        _ui.update {
            if (pull && it.load is Loadable.Ready) {
                it.copy(
                    refreshing = true,
                    refreshError = false
                )
            } else {
                it.copy(load = Loadable.Loading, refreshError = false)
            }
        }
        job = viewModelScope.launch {
            if (debounce) delay(CustomerRules.SEARCH_DEBOUNCE_MS)
            val kw = _ui.value.keyword
            val r = repo.groups(kw)
            if (_ui.value.keyword != kw) return@launch
            _ui.update {
                if (it.refreshing && r is Loadable.Failed) {
                    it.copy(refreshing = false, refreshError = true)
                } else {
                    it.copy(load = r, refreshing = false, refreshError = false)
                }
            }
        }
    }

    fun setKeyword(text: String) {
        _ui.update { it.copy(keyword = text) }
        saved[K_KEYWORD] = text
        reload(debounce = true)
    }

    fun openAdd() = editor.open(GroupDraft())

    private companion object {
        const val K_KEYWORD = "gl_keyword"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupListScreen(
    vm: GroupListViewModel,
    canAdd: Boolean,
    onOpenMenu: (() -> Unit)?,
    onBack: (() -> Unit)?,
    onOpen: (id: Int) -> Unit,
    onMessage: (String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(vm) { vm.messages.collect(onMessage) }
    val sheet by vm.editor.ui.collectAsStateWithLifecycle()
    val data = (ui.load as? Loadable.Ready)?.value

    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        when {
            onOpenMenu != null -> AppTopBar("Nhóm khách hàng", "☰", "Menu", onOpenMenu)
            onBack != null -> AppTopBar("Nhóm khách hàng", "‹", "Quay lại", onBack)
            else -> AppTopBar("Nhóm khách hàng", null, "", {})
        }
        PullToRefreshBox(ui.refreshing, { vm.reload(pull = true) }, Modifier.weight(1f).fillMaxWidth()) {
            // Thống kê + ô tìm là mục đầu, cuộn cùng danh sách (vòng 7, AC-2); ô tìm giữ focus khi trạng thái tải đổi.
            LazyColumn(Modifier.fillMaxSize()) {
                item(key = "head") {
                    Column(Modifier.fillMaxWidth()) {
                        val s = data?.summary
                        if (data != null || ui.load == Loadable.Loading) {
                            StatTilesRow(
                                listOf(
                                    StatTile(
                                        "Tổng nhóm",
                                        if (data == null) null else (s?.totalGroups ?: 0).toString(),
                                        AppColors.Primary,
                                    ),
                                    StatTile(
                                        "Tổng KH được nhóm",
                                        if (data == null) null else (s?.totalCustomersGrouped ?: 0).toString(),
                                        AppColors.Success,
                                    ),
                                    StatTile(
                                        s?.vipGroupName?.takeIf { it.isNotBlank() } ?: "Nhóm VIP",
                                        // Web: "NHÓM VIP · 0 KH" (so 2026-10-02).
                                        if (data == null) null else "${s?.vipGroupCount ?: 0} KH",
                                        AppColors.Warning,
                                    ),
                                ),
                            )
                        }
                        SearchBox(ui.keyword, vm::setKeyword, "Mã nhóm, tên nhóm")
                    }
                }
                if (ui.refreshError) {
                    item(key = "refresh-error") {
                        ErrorStrip("Chưa cập nhật được — đang hiện dữ liệu cũ.", "Thử lại", { vm.reload(pull = true) })
                    }
                }
                loadableItems(
                    load = ui.load,
                    failTitle = "Không tải được nhóm khách hàng",
                    notFound = "Không tìm thấy nhóm khách hàng.",
                    onRetry = { vm.reload() },
                    onBack = { onBack?.invoke() ?: onOpenMenu?.invoke() },
                    forbiddenCode = "CUSTOMER_GROUP",
                ) { d ->
                    if (d.groups.isEmpty()) {
                        item {
                            when {
                                ui.keyword.isNotBlank() -> EmptyPanel("Không tìm thấy nhóm khớp với “${ui.keyword.shortQuote()}”.", null)
                                canAdd -> EmptyPanel(
                                    "Chưa có nhóm khách hàng nào.",
                                    null,
                                    actionLabel = "Thêm nhóm",
                                    onAction = vm::openAdd
                                )
                                else -> EmptyPanel("Chưa có nhóm khách hàng nào.", null)
                            }
                        }
                    } else {
                        items(d.groups, key = { it.id }) { g -> GroupRow(g) { onOpen(g.id) } }
                    }
                }
            }
        }
        // Rỗng chưa tìm: nút Thêm nằm trong khuôn rỗng (DESIGN-SYSTEM §5 "đúng một nút").
        if (canAdd && data != null && !(data.groups.isEmpty() && ui.keyword.isBlank())) {
            ActionBar { PrimaryButton("Thêm nhóm", vm::openAdd, Modifier.weight(1f)) }
        }
    }
    GroupSheet(sheet, vm.editor)
}

/** Dòng nhóm: chấm màu + **tên nhóm** + mã · "{n} KH · Chiết khấu {x}" · tiêu chí. */
@Composable
private fun GroupRow(g: GroupDto, onClick: () -> Unit) {
    ListRow(onClick) {
        // Web: tên nhóm là huy hiệu tô màu nhóm, mã bên cạnh; chiết khấu xanh lá.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            ColorPill(g.groupName.orEmpty().ifBlank { "—" }, groupColor(g.groupColor))
            MutedText(g.groupCode.orEmpty())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs), verticalAlignment = Alignment.CenterVertically) {
            MutedText("${g.totalCustomers} KH · Chiết khấu")
            Text(
                g.discount.orEmpty().ifBlank { "0%" },
                fontSize = AppType.Sm,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Success,
            )
        }
        g.criteria?.takeIf { it.isNotBlank() }?.let { MutedText(it, maxLines = 2) }
    }
}
