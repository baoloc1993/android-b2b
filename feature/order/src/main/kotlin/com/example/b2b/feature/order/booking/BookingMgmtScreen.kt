package com.example.b2b.feature.order.booking

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.ChipRow
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.LogoKind
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.RemoteLogo
import com.example.b2b.core.designsystem.ServerErrorPanel
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.model.Money
import com.example.b2b.core.network.ApiException
import com.example.b2b.feature.order.data.BookingRowDto
import com.example.b2b.feature.order.data.OrderRepository
import com.example.b2b.feature.order.domain.OrderRules
import com.example.b2b.feature.order.list.InfiniteScroll
import com.example.b2b.feature.order.list.ListLoad
import com.example.b2b.feature.order.ui.DateRangeSheet
import com.example.b2b.feature.order.ui.ListFooter
import com.example.b2b.feature.order.ui.ListSkeleton
import com.example.b2b.feature.order.ui.Muted
import com.example.b2b.feature.order.ui.dateRangeLabel

data class BookingMgmtUi(
    val status: String = "",
    val orderId: String = "",
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val pnrNames: Map<String, String> = emptyMap(),
    val load: ListLoad = ListLoad.Loading,
    val rows: List<BookingRowDto> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val loadingMore: Boolean = false,
    val moreError: Boolean = false,
    val refreshing: Boolean = false,
    val refreshError: Boolean = false,
    val dateSheet: Boolean = false,
) {
    val hasMore: Boolean get() = rows.size < total
}

/** S24 Quản lý đặt chỗ (AC-3): mặc định 30 ngày gần nhất (như web), 20 / trang. */
@HiltViewModel
class BookingMgmtViewModel @Inject constructor(
    private val repo: OrderRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(
        BookingMgmtUi(
            status = saved.get<String>(K_STATUS).orEmpty(),
            orderId = saved.get<String>(K_ORDER).orEmpty(),
            from = saved.get<String>(K_FROM)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now().minusDays(30),
            to = saved.get<String>(K_TO)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now(),
        )
    )
    val ui: StateFlow<BookingMgmtUi> = _ui.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch { _ui.update { it.copy(pnrNames = repo.pnrStatusNames()) } }
        reload()
    }

    private fun persist() {
        val s = _ui.value
        saved[K_STATUS] = s.status
        saved[K_ORDER] = s.orderId
        saved[K_FROM] = s.from?.toString()
        saved[K_TO] = s.to?.toString()
    }

    fun reload(pull: Boolean = false, debounce: Boolean = false) {
        job?.cancel()
        _ui.update {
            if (pull && it.load == ListLoad.Ready) {
                it.copy(refreshing = true, moreError = false, refreshError = false)
            } else {
                it.copy(load = ListLoad.Loading, rows = emptyList(), total = 0, page = 0, moreError = false, refreshError = false)
            }
        }
        job = viewModelScope.launch {
            if (debounce) delay(400)
            val s = _ui.value
            try {
                val r = repo.bookingList(s.status.ifEmpty { null }, s.orderId.toLongOrNull(), s.from, s.to, 1)
                _ui.update {
                    it.copy(
                        load = ListLoad.Ready,
                        rows = OrderRules.sortBookings(r.items),
                        total = r.total,
                        page = 1,
                        refreshing = false,
                        refreshError = false
                    )
                }
            } catch (e: ApiException.Forbidden) {
                _ui.update { it.copy(load = ListLoad.Forbidden(e.functionCode), refreshing = false) }
            } catch (e: ApiException.Network) {
                _ui.update {
                    if (it.refreshing) it.copy(refreshing = false, refreshError = true) else it.copy(load = ListLoad.NetworkFailed)
                }
            } catch (e: ApiException) {
                _ui.update {
                    if (it.refreshing) it.copy(refreshing = false, refreshError = true) else it.copy(load = ListLoad.Failed)
                }
            }
        }
    }

    fun loadMore() {
        val s = _ui.value
        if (s.load != ListLoad.Ready || s.loadingMore || !s.hasMore || s.moreError) return
        _ui.update { it.copy(loadingMore = true) }
        job = viewModelScope.launch {
            try {
                val r = repo.bookingList(s.status.ifEmpty { null }, s.orderId.toLongOrNull(), s.from, s.to, s.page + 1)
                _ui.update {
                    it.copy(rows = it.rows + OrderRules.sortBookings(r.items), total = r.total, page = s.page + 1, loadingMore = false)
                }
            } catch (e: ApiException) {
                _ui.update { it.copy(loadingMore = false, moreError = true) }
            }
        }
    }

    fun retryMore() {
        _ui.update { it.copy(moreError = false) }
        loadMore()
    }

    fun setStatus(code: String) {
        _ui.update { it.copy(status = code) }
        persist()
        reload()
    }

    fun setOrderId(text: String) {
        val digits = text.filter(Char::isDigit).take(9)
        if (digits == _ui.value.orderId) return
        _ui.update { it.copy(orderId = digits) }
        persist()
        reload(debounce = true)
    }

    fun openDates(open: Boolean) = _ui.update { it.copy(dateSheet = open) }

    fun setDates(from: LocalDate?, to: LocalDate?) {
        _ui.update { it.copy(from = from, to = to, dateSheet = false) }
        persist()
        reload()
    }

    private companion object {
        const val K_STATUS = "bm_status"
        const val K_ORDER = "bm_order"
        const val K_FROM = "bm_from"
        const val K_TO = "bm_to"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookingMgmtScreen(
    vm: BookingMgmtViewModel,
    onOpenMenu: (() -> Unit)?,
    onBack: () -> Unit,
    onOpen: (orderId: Long, pnr: String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    InfiniteScroll(listState, vm::loadMore)
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        if (onOpenMenu != null) AppTopBar("Quản lý đặt chỗ", "☰", "Menu", onOpenMenu) else AppTopBar("Quản lý đặt chỗ", null, "", {})
        PullToRefreshBox(ui.refreshing, { vm.reload(pull = true) }, Modifier.weight(1f).fillMaxWidth()) {
            // Ô lọc + hàng chip là mục đầu của danh sách: xoay ngang cuộn đi được (vòng 7, AC-2).
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                item(key = "head") { BookingHead(ui, vm) }
                if (ui.refreshError) {
                    item(key = "refresh-error") {
                        ErrorStrip("Chưa cập nhật được — đang hiện dữ liệu cũ.", "Thử lại", { vm.reload(pull = true) })
                    }
                }
                bookingItems(ui, vm, onBack, onOpen)
            }
        }
    }
    if (ui.dateSheet) DateRangeSheet(ui.from, ui.to, vm::setDates, { vm.openDates(false) })
}

@Composable
private fun BookingHead(ui: BookingMgmtUi, vm: BookingMgmtViewModel) {
    Column(Modifier.fillMaxWidth().background(AppColors.Surface)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm)) {
            AppTextField(
                "",
                ui.orderId,
                vm::setOrderId,
                placeholder = "Mã đơn (số, vd 100231)",
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
                clearable = true,
            )
        }
        ChipRow {
            // Khoảng ngày là bộ lọc đang bật sẵn (30 ngày) → đứng đầu hàng, không phải vuốt mới thấy (dogfood edge vòng 4).
            AppChip(dateRangeLabel(ui.from, ui.to), ui.from != null || ui.to != null, { vm.openDates(true) })
            AppChip("Tất cả", ui.status.isEmpty(), { vm.setStatus("") })
            ui.pnrNames.forEach { (code, name) -> AppChip(name.ifBlank { code }, ui.status == code, { vm.setStatus(code) }) }
        }
    }
}

private fun LazyListScope.bookingItems(
    ui: BookingMgmtUi,
    vm: BookingMgmtViewModel,
    onBack: () -> Unit,
    onOpen: (Long, String) -> Unit,
) {
    when (val l = ui.load) {
        ListLoad.Loading -> item { ListSkeleton(4, 72.dp) }
        is ListLoad.Forbidden -> item { ForbiddenPanel(onBack = onBack, functionCode = l.code) }
        ListLoad.NetworkFailed -> item { NetworkErrorPanel({ vm.reload() }, title = "Không tải được danh sách đặt chỗ") }
        ListLoad.Failed -> item {
            ServerErrorPanel(
                { vm.reload() },
                title = "Không tải được danh sách đặt chỗ",
                message = "Máy chủ đang gặp lỗi. Vui lòng thử lại sau."
            )
        }
        ListLoad.Ready -> if (ui.rows.isEmpty()) {
            item {
                EmptyPanel(
                    if (ui.orderId.isNotEmpty()) {
                        "Không có đặt chỗ nào của đơn DH${ui.orderId} trong khoảng thời gian này."
                    } else {
                        "Không có đặt chỗ nào trong khoảng thời gian này."
                    },
                    null,
                )
            }
        } else {
            item { Muted("${ui.total} đặt chỗ", Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm)) }
            items(ui.rows, key = { "${it.orderId}/${it.bookingCode}/${it.timePurchase}" }) { r ->
                BookingRow(r, ui.pnrNames) { r.bookingCode?.takeIf { it.isNotBlank() }?.let { onOpen(r.orderId, it) } }
            }
            item {
                when {
                    ui.loadingMore -> SkeletonBox(Modifier.padding(AppSpace.Md).fillMaxWidth().height(56.dp))
                    ui.moreError -> Column(
                        Modifier.fillMaxWidth().padding(AppSpace.Md),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Muted("Không tải được thêm")
                        LinkButton("Thử lại", vm::retryMore)
                    }
                    !ui.hasMore -> ListFooter("Đã hiện hết đặt chỗ")
                }
            }
        }
    }
}

@Composable
private fun BookingRow(r: BookingRowDto, names: Map<String, String>, onClick: () -> Unit) {
    val f = r.listFlight.firstOrNull()
    Column(
        Modifier.fillMaxWidth().background(AppColors.Surface).clickable(onClick = onClick)
            .padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm),
        verticalArrangement = Arrangement.spacedBy(AppSpace.Xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                r.bookingCode.orEmpty().ifBlank {
                    "—"
                },
                Modifier.weight(1f),
                fontSize = AppType.Lg,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Text
            )
            r.status?.let {
                val label = names[it]?.takeIf { n -> n.isNotBlank() } ?: it
                AppTag(label, Modifier.padding(start = AppSpace.Sm), kind = OrderRules.pnrKind(it, label))
            }
        }
        // Chặng và chuyến mỗi thứ một dòng, khoảng trắng không ngắt quanh "→": máy 360dp chữ to từng tách "HAN →" / "TYO" (dogfood mobile vòng 4).
        Muted(
            listOfNotNull(
                "DH${r.orderId}",
                f?.let { "${it.depAirport.orEmpty()} → ${it.arrAirport.orEmpty()}" }
            ).joinToString(" · ")
        )
        f?.let {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                // Logo hãng (vòng 11 AC-2, C37); chưa tải / lỗi → ô màu + mã hãng.
                RemoteLogo(LogoKind.Airline, it.airlineCode, Modifier.size(AIRLINE_LOGO_SIZE), fallbackSize = 8.sp)
                Muted(
                    "${it.airlineCode.orEmpty()}${it.flightNumber.orEmpty().removePrefix(
                        it.airlineCode.orEmpty()
                    )} · ${OrderRules.dateTime(it.depDateTime)}",
                    Modifier.weight(1f, fill = false),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Muted(
                listOfNotNull(
                    "Đặt ${OrderRules.date(r.timePurchase)}",
                    r.system?.takeIf {
                        it.isNotBlank()
                    }
                ).joinToString(" · "),
                Modifier.weight(1f)
            )
            Text(Money.format(r.amount, r.currency), fontSize = AppType.Base, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
        }
    }
    HorizontalDivider(color = AppColors.Divider)
}

private val AIRLINE_LOGO_SIZE = 20.dp
