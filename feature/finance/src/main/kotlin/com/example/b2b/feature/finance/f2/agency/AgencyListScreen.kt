package com.example.b2b.feature.finance.f2.agency

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import com.example.b2b.core.designsystem.ActionBar
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.RowTitle
import com.example.b2b.core.designsystem.SearchBox
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.StatTile
import com.example.b2b.core.designsystem.StatTilesRow
import com.example.b2b.core.designsystem.shortQuote
import com.example.b2b.core.model.Money
import com.example.b2b.core.network.Loadable
import com.example.b2b.feature.finance.f2.data.F2Repository
import com.example.b2b.feature.finance.f2.data.SupplierDto
import com.example.b2b.feature.finance.f2.data.SupplierSummaryDto
import com.example.b2b.feature.finance.f2.ui.PageState
import com.example.b2b.feature.finance.f2.ui.PagedBody
import com.example.b2b.feature.finance.f2.ui.Pager
import com.example.b2b.feature.finance.f2.ui.RootTopBar
import com.example.b2b.feature.finance.f2.ui.StatusTag

/** S36 Danh mục đại lý F2 (AC-8): tìm "Mã, tên đại lý" dừng gõ 300 ms, 20 / trang. Từ khoá giữ trong `SavedStateHandle`. */
@HiltViewModel
class AgencyListViewModel @Inject constructor(
    private val repo: F2Repository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    val keyword: StateFlow<String> = saved.getStateFlow(K_KEYWORD, "")
    val pager = Pager<SupplierDto, SupplierSummaryDto>(viewModelScope, { it.id }) { page -> repo.suppliers(keyword.value, page) }

    init {
        pager.reload()
    }

    fun setKeyword(text: String) {
        saved[K_KEYWORD] = text
        pager.reload(debounceMs = 300)
    }

    fun reload() = pager.reload()

    private companion object {
        const val K_KEYWORD = "f2l_keyword"
    }
}

@Composable
fun AgencyListScreen(
    vm: AgencyListViewModel,
    canAdd: Boolean,
    onOpenMenu: (() -> Unit)?,
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    val keyword by vm.keyword.collectAsStateWithLifecycle()
    val state by vm.pager.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        RootTopBar("Danh mục đại lý", onOpenMenu, onBack, hint = "F2")
        PagedBody(
            state = state,
            pager = vm.pager,
            onBack = onBack,
            errorTitle = "Không tải được danh sách đại lý",
            emptyTitle = if (keyword.isBlank()) "Chưa có đại lý F2 nào." else "Không tìm thấy đại lý khớp với “${keyword.shortQuote()}”.",
            endText = "Đã hiện hết đại lý",
            key = { it.id },
            modifier = Modifier.weight(1f),
            emptyAction = if (canAdd && keyword.isBlank()) "Thêm đại lý" else null,
            onEmptyAction = onAdd,
            head = {
                StatTilesRow(stats(state))
                SearchBox(keyword, vm::setKeyword, "Mã, tên đại lý")
            },
        ) { s -> AgencyRow(s) { onOpen(s.id) } }
        if (canAdd && state.load is Loadable.Ready && state.rows.isNotEmpty()) {
            ActionBar { PrimaryButton("Thêm đại lý", onAdd) }
        }
    }
}

private fun stats(s: PageState<SupplierDto, SupplierSummaryDto>): List<StatTile> {
    val sum = s.summary
    // Lỗi tải → "—", không kẹt khung skeleton như đang tải mãi (dogfood edge vòng 5).
    val dash = if (s.load is Loadable.Loading) null else "—"
    return listOf(
        StatTile("Tổng đại lý", sum?.totalSuppliers?.toString() ?: dash, AppColors.Primary),
        StatTile("Hoạt động", sum?.activeSuppliers?.toString() ?: dash, AppColors.Success),
    )
}

/** Dòng S36: **tên** + trạng thái · mã · doanh nghiệp · "Số dư … · Được phép xuất …" · tài khoản ĐN. */
@Composable
private fun AgencyRow(s: SupplierDto, onClick: () -> Unit) {
    ListRow(onClick) {
        RowTitle(s.supplierName.orEmpty()) { StatusTag(s.status) }
        MutedText(listOfNotNull(s.supplierCode, s.businessName).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "—" })
        Text(
            "Số dư ${Money.vnd(s.balance)} · Được phép xuất ${Money.vnd(s.allowedIssueAmount)}",
            fontSize = AppType.Base,
            color = AppColors.Text,
        )
        s.loginAccount?.takeIf { it.isNotBlank() }?.let { MutedText("Tài khoản ĐN: $it") }
    }
}
