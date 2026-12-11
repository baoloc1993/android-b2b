package com.example.b2b.feature.finance.ncc.payment

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.LabelValue
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.LoadMoreEffect
import com.example.b2b.core.designsystem.PagingFooter
import com.example.b2b.core.designsystem.RowTitle
import com.example.b2b.core.designsystem.SearchBox
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.scrollHeadWithList
import com.example.b2b.core.model.Money
import com.example.b2b.feature.finance.ncc.data.NccRepository
import com.example.b2b.feature.finance.ncc.data.RetailPaymentRowDto
import com.example.b2b.feature.finance.ncc.domain.PagedList
import com.example.b2b.feature.finance.ncc.domain.TopupRules
import com.example.b2b.feature.finance.ncc.ui.MetaLine
import com.example.b2b.feature.finance.ncc.ui.StatusTag
import com.example.b2b.feature.finance.ncc.ui.displayDateTime
import com.example.b2b.feature.finance.ncc.ui.loadItems

data class RetailPaymentUi(val keyword: String = "", val selected: RetailPaymentRowDto? = null)

/** S35 Lịch sử thanh toán NCC — tối giản chỉ đọc (AC-7, DECISIONS "CAP-FIN-03 / CAP-FIN-06 tối giản"). */
@HiltViewModel
class RetailPaymentViewModel @Inject constructor(
    private val repo: NccRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(RetailPaymentUi(keyword = saved.get<String>(K_KEYWORD).orEmpty()))
    val ui: StateFlow<RetailPaymentUi> = _ui.asStateFlow()

    val list = PagedList<RetailPaymentRowDto>(viewModelScope, { TopupRules.text(it.id) ?: it.hashCode().toString() }) { page ->
        repo.retailPayments(_ui.value.keyword, page)
    }

    init {
        list.reload()
    }

    fun setKeyword(text: String) {
        _ui.update { it.copy(keyword = text) }
        saved[K_KEYWORD] = text
        list.reload(debounceMs = 300)
    }

    fun select(row: RetailPaymentRowDto?) = _ui.update { it.copy(selected = row) }

    private companion object {
        const val K_KEYWORD = "rp_keyword"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RetailPaymentScreen(vm: RetailPaymentViewModel, navGlyph: String?, onNav: () -> Unit, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val page by vm.list.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    LoadMoreEffect(listState, vm.list::loadMore)

    val compact = scrollHeadWithList()
    val head: @Composable () -> Unit = { SearchBox(ui.keyword, vm::setKeyword, "Mã giao dịch, nhà cung cấp, mã ĐH") }
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar("Lịch sử thanh toán", navGlyph, if (navGlyph == "☰") "Menu" else "Quay lại", onNav, actions = { InfoHint("NCC") })
        if (!compact) head()
        PullToRefreshBox(page.refreshing, { vm.list.reload(pull = true) }, Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                if (compact) item("head") { head() }
                if (page.refreshError) {
                    item("refresh-error") {
                        ErrorStrip("Chưa cập nhật được — đang hiện dữ liệu cũ.", "Thử lại", { vm.list.reload(pull = true) })
                    }
                }
                // Lỗi 5xx → khuôn máy chủ, mất mạng thật → khuôn mạng (core đã tách, vòng 7 AC-6).
                loadItems(page.load, "Không tải được lịch sử thanh toán", { vm.list.reload() }, onBack) {
                    if (page.rows.isEmpty()) {
                        item("empty") { EmptyPanel("Chưa có giao dịch thanh toán nhà cung cấp nào.", null) }
                    } else {
                        items(
                            page.rows,
                            key = { TopupRules.text(it.id) ?: it.hashCode().toString() }
                        ) { r -> PaymentRow(r) { vm.select(r) } }
                        item { PagingFooter(page.loadingMore, page.moreError, page.hasMore, "Đã hiện hết giao dịch", vm.list::retryMore) }
                    }
                }
            }
        }
    }
    ui.selected?.let { DetailSheet(it) { vm.select(null) } }
}

@Composable
private fun PaymentRow(r: RetailPaymentRowDto, onClick: () -> Unit) {
    ListRow(onClick) {
        RowTitle(r.transactionCode.orEmpty()) { StatusTag(r.status) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                TopupRules.amountText(r.amount, r.currency),
                Modifier.weight(1f),
                fontSize = AppType.Base,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Text,
            )
            MetaLine(displayDateTime(r.paymentDate))
        }
        MetaLine(r.provider, TopupRules.text(r.orderCode)?.let { "ĐH $it" })
    }
}

/** "Chi tiết lịch sử thanh toán" — từ dữ liệu dòng, không gọi API (như web). */
@Composable
private fun DetailSheet(r: RetailPaymentRowDto, onDismiss: () -> Unit) {
    AppBottomSheet(title = "Chi tiết lịch sử thanh toán", onDismiss = onDismiss) {
        LabelValue("Mã giao dịch", r.transactionCode)
        LabelValue("Trạng thái TT", r.status)
        LabelValue("Số tiền", TopupRules.amountText(r.amount, r.currency))
        LabelValue("Đã TT", TopupRules.amountText(r.paidAmount, r.currency))
        LabelValue("Loại tiền", Money.currencyLabel(r.currency).ifEmpty { r.currency })
        LabelValue("Ngày thanh toán", displayDateTime(r.paymentDate))
        LabelValue("Tài khoản nhận", r.receivingAccount)
        LabelValue("Nhà cung cấp", r.provider)
        LabelValue("Loại dịch vụ", r.serviceType)
        LabelValue("Mã đơn hàng", TopupRules.text(r.orderCode))
        LabelValue("Mã đặt chỗ", r.bookingCode)
        LabelValue("Số vé", r.ticketNumber)
        LabelValue("Hãng hàng không", r.airline)
        LabelValue("Hành trình", listOfNotNull(r.departure, r.destination).filter { it.isNotBlank() }.joinToString(" → "))
        LabelValue("Ngày đi", r.departureDate)
        LabelValue("Hành khách", TopupRules.text(r.passengerCount))
        LabelValue("Nội dung", r.content)
        LabelValue("Diễn giải", r.note)
    }
}
