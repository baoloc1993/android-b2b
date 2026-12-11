package com.example.b2b.feature.accountadmin.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.ActionBar
import com.example.b2b.core.designsystem.AddFab
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.LoadMoreEffect
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.PagingFooter
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.PullableBox
import com.example.b2b.core.designsystem.SearchBox
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.StatusTag
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.designsystem.isCompactHeight
import com.example.b2b.core.network.Loadable
import com.example.b2b.feature.accountadmin.data.AccountAdminRepository
import com.example.b2b.feature.accountadmin.data.AccountDto
import com.example.b2b.feature.accountadmin.domain.AccountRules
import com.example.b2b.feature.accountadmin.ui.Avatar
import com.example.b2b.feature.accountadmin.ui.CollapsibleHeader
import com.example.b2b.feature.accountadmin.ui.LoadableStates
import com.example.b2b.feature.accountadmin.ui.map

data class AccountListUi(
    val keyword: String = "",
    val load: Loadable<Unit> = Loadable.Loading,
    val rows: List<AccountDto> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val loadingMore: Boolean = false,
    val moreError: Boolean = false,
    val refreshing: Boolean = false,
    /** Kéo tải lại lỗi: giữ danh sách cũ + dải báo (dogfood edge vòng 6 — trước đây nuốt lỗi im lặng). */
    val refreshError: Boolean = false,
    val avatars: Map<String, ImageBitmap> = emptyMap(),
) {
    val hasMore: Boolean get() = rows.size < total
}

/** S52 Danh sách tài khoản (AC-1). Từ khoá trong `SavedStateHandle`; tìm dừng gõ 300 ms, kết quả muộn bị bỏ. */
@HiltViewModel
class AccountListViewModel @Inject constructor(
    private val repo: AccountAdminRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(AccountListUi(keyword = saved.get<String>(K_KEYWORD).orEmpty()))
    val ui: StateFlow<AccountListUi> = _ui.asStateFlow()
    private var listJob: Job? = null
    private val requested = mutableSetOf<String>()

    init {
        reload()
    }

    fun reload(pull: Boolean = false, debounce: Boolean = false) {
        listJob?.cancel()
        _ui.update {
            if (pull && it.load is Loadable.Ready) {
                it.copy(refreshing = true, moreError = false)
            } else {
                it.copy(load = Loadable.Loading, rows = emptyList(), page = 0, total = 0, moreError = false, loadingMore = false)
            }
        }
        listJob = viewModelScope.launch {
            if (debounce) delay(AccountRules.SEARCH_DEBOUNCE_MS)
            val kw = _ui.value.keyword
            val r = repo.list(kw, 1)
            if (_ui.value.keyword != kw) return@launch
            _ui.update {
                when (r) {
                    is Loadable.Ready -> it.copy(
                        load = Loadable.Ready(Unit),
                        rows = r.value.rows, total = r.value.total, page = 1, refreshing = false, refreshError = false
                    )
                    else -> if (it.refreshing && r is Loadable.Failed) {
                        it.copy(refreshing = false, refreshError = true)
                    } else {
                        it.copy(load = r.map(), refreshing = false)
                    }
                }
            }
        }
    }

    fun loadMore() {
        val s = _ui.value
        if (s.load !is Loadable.Ready || s.loadingMore || !s.hasMore || s.moreError || s.refreshing) return
        _ui.update { it.copy(loadingMore = true) }
        listJob = viewModelScope.launch {
            val r = repo.list(s.keyword, s.page + 1)
            if (_ui.value.keyword != s.keyword) return@launch
            _ui.update {
                if (r is Loadable.Ready) {
                    val known = it.rows.map { a -> a.id }.toSet()
                    it.copy(
                        rows = it.rows + r.value.rows.filter { a -> a.id !in known },
                        total = r.value.total, page = s.page + 1, loadingMore = false
                    )
                } else {
                    it.copy(loadingMore = false, moreError = true)
                }
            }
        }
    }

    fun retryMore() {
        _ui.update { it.copy(moreError = false) }
        loadMore()
    }

    fun setKeyword(text: String) {
        _ui.update { it.copy(keyword = text) }
        saved[K_KEYWORD] = text
        reload(debounce = true)
    }

    /** Ảnh đại diện tải một lần mỗi URL; lỗi → giữ chữ cái đầu. */
    fun loadAvatar(url: String) {
        if (!requested.add(url)) return
        viewModelScope.launch {
            val img = repo.image(url) ?: return@launch
            _ui.update { it.copy(avatars = it.avatars + (url to img)) }
        }
    }

    private companion object {
        const val K_KEYWORD = "al_keyword"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountListScreen(
    vm: AccountListViewModel,
    canAdd: Boolean,
    onOpenMenu: (() -> Unit)?,
    onBack: (() -> Unit)?,
    onOpen: (id: Int) -> Unit,
    onAdd: () -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    LoadMoreEffect(listState, vm::loadMore)
    val title = "Danh sách tài khoản"

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
            when {
                onOpenMenu != null -> AppTopBar(title, "☰", "Menu", onOpenMenu)
                onBack != null -> AppTopBar(title, "‹", "Quay lại", onBack)
                else -> AppTopBar(title, null, "", {})
            }
            // Vòng 7 AC-2: ngang (màn thấp) thì ô tìm thu lại khi danh sách đã cuộn khỏi đầu.
            CollapsibleHeader(collapsed = listState.canScrollBackward) {
                SearchBox(ui.keyword, vm::setKeyword, "Tên tài khoản, họ tên, email")
            }
            if (ui.refreshError) {
                ErrorStrip(
                    "Không làm mới được danh sách — đang hiện dữ liệu cũ.",
                    "Thử lại",
                    { vm.reload(pull = true) },
                    Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs),
                )
            }
            PullToRefreshBox(ui.refreshing, { vm.reload(pull = true) }, Modifier.weight(1f).fillMaxWidth()) {
                LoadableStates(
                    load = ui.load,
                    failTitle = "Không tải được danh sách tài khoản",
                    notFound = "Không tìm thấy tài khoản.",
                    onRetry = { vm.reload() },
                    onBack = { onBack?.invoke() ?: onOpenMenu?.invoke() },
                    forbiddenCode = "USER_ACCOUNT",
                ) {
                    if (ui.rows.isEmpty()) {
                        PullableBox {
                            when {
                                ui.keyword.isNotBlank() -> EmptyPanel("Không tìm thấy tài khoản khớp với từ khoá.", null)
                                canAdd -> EmptyPanel("Chưa có tài khoản nào.", null, actionLabel = "Thêm tài khoản", onAction = onAdd)
                                else -> EmptyPanel("Chưa có tài khoản nào.", null)
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            // Màn thấp: nút nổi "Thêm" không che dòng cuối (vòng 12 AC-5).
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                bottom = if (isCompactHeight()) 88.dp else 0.dp
                            ),
                        ) {
                            item {
                                MutedText("${ui.total} tài khoản", Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm))
                            }
                            items(ui.rows, key = { it.id }) { a ->
                                a.avatarUrl?.takeIf { it.isNotBlank() }?.let { url -> LaunchedEffect(url) { vm.loadAvatar(url) } }
                                AccountRow(a, a.avatarUrl?.let { ui.avatars[it] }) { onOpen(a.id) }
                            }
                            item { PagingFooter(ui.loadingMore, ui.moreError, ui.hasMore, "Đã hiện hết tài khoản", vm::retryMore) }
                        }
                    }
                }
            }
            // Rỗng chưa tìm: nút Thêm nằm trong khuôn rỗng (DESIGN-SYSTEM §5 "đúng một nút").
            if (canAdd && ui.load is Loadable.Ready && !(ui.rows.isEmpty() && ui.keyword.isBlank()) && !isCompactHeight()) {
                ActionBar { PrimaryButton("Thêm mới", onAdd, Modifier.weight(1f)) }
            }
        }
        // Ngang: nút nổi thay thanh đáy — danh sách giữ trọn chiều cao (vòng 8 AC-3).
        if (canAdd && ui.load is Loadable.Ready && !(ui.rows.isEmpty() && ui.keyword.isBlank()) && isCompactHeight()) {
            AddFab(
                "Thêm mới",
                onAdd,
                Modifier.align(androidx.compose.ui.Alignment.BottomEnd)
            )
        }
    }
}

/** Dòng tài khoản (C3): ảnh + **họ tên** + "@userName" · nhóm + Khóa/Kích hoạt · điện thoại · email · 5 huy hiệu quyền ✓/✕. */
@Composable
private fun AccountRow(a: AccountDto, avatar: ImageBitmap?, onClick: () -> Unit) {
    val compact = isCompactHeight()
    ListRow(onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm), verticalAlignment = Alignment.Top) {
            Avatar(a.fullName ?: a.userName, avatar, 40.dp, AppType.Base)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                val nameText: @Composable (Modifier) -> Unit = { m ->
                    Text(
                        a.fullName.orEmpty().ifBlank { a.userName.orEmpty() },
                        modifier = m,
                        fontSize = AppType.Lg,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = if (compact) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (compact) {
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm), verticalAlignment = Alignment.CenterVertically) {
                        nameText(Modifier.weight(1f, fill = false))
                        StatusTag(if (a.isLocked) "Khóa" else "Kích hoạt")
                    }
                } else {
                    nameText(Modifier)
                }
                if (compact) {
                    // Màn thấp (ngang): tên + trạng thái / "@tài khoản · SĐT · email" — hai dòng, bỏ nhóm + 5 huy hiệu quyền
                    // (có ở S53) để ≥ 3 dòng danh sách nằm vừa màn (vòng 8 AC-3).
                    val acct = a.userName.orEmpty().let { if ("@" in it) it else "@$it" }
                    MutedText(
                        listOf(acct, a.phone.orEmpty().ifBlank { "—" }, a.email.orEmpty().ifBlank { "—" }).joinToString(" · "),
                        maxLines = 1,
                    )
                    return@Column
                }
                MutedText(a.userName.orEmpty().let { if ("@" in it) it else "@$it" }, maxLines = 1)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)
                ) {
                    a.roleCode?.takeIf { it.isNotBlank() }?.let { AppTag(it, kind = TagKind.Info) }
                    // "Kích hoạt" xanh lá · "Khóa" đỏ (web StatusCell — DECISIONS pha I vòng 7).
                    StatusTag(if (a.isLocked) "Khóa" else "Kích hoạt")
                }
                a.roleName?.takeIf { it.isNotBlank() }?.let { MutedText(AccountRules.roleLine(a.roleCode, it), maxLines = 1) }
                MutedText(a.phone.orEmpty().ifBlank { "—" }, maxLines = 1)
                MutedText(a.email.orEmpty().ifBlank { "—" }, maxLines = 1)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)
                ) {
                    AccountRules.badges(a.permissions).forEach { (label, ok) ->
                        AppTag(
                            label,
                            kind = if (ok) TagKind.Success else TagKind.Failed,
                            icon = if (ok) Lucide.Check else Lucide.X,
                            iconDescription = if (ok) "$label: được phép" else "$label: không",
                        )
                    }
                }
            }
        }
    }
}
