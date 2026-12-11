package com.example.b2b.feature.order.reservations

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.SearchBox
import com.example.b2b.core.designsystem.ServerErrorPanel
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.shortQuote
import com.example.b2b.core.model.Money
import com.example.b2b.core.network.ApiException
import com.example.b2b.feature.order.data.OrderRepository
import com.example.b2b.feature.order.data.ReservationDto
import com.example.b2b.feature.order.domain.OrderRules
import com.example.b2b.feature.order.list.InfiniteScroll
import com.example.b2b.feature.order.list.ListLoad
import com.example.b2b.feature.order.ui.ListFooter
import com.example.b2b.feature.order.ui.ListSkeleton
import com.example.b2b.feature.order.ui.Muted

data class ReservationsUi(
    val load: ListLoad = ListLoad.Loading,
    val rows: List<ReservationDto> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val query: String = "",
    val loadingMore: Boolean = false,
    val moreError: Boolean = false,
    val refreshing: Boolean = false,
    val refreshError: Boolean = false,
) {
    val hasMore: Boolean get() = rows.size < total
    val visible: List<ReservationDto> get() = rows.filter { OrderRules.matchesReservation(it, query) }
}

/** S26 Danh sách đặt chỗ (AC-4): lọc từ khoá trên danh sách đã tải, như web `cb639f0` (DECISIONS 2026-10-01). */
@HiltViewModel
class ReservationsViewModel @Inject constructor(
    private val repo: OrderRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(ReservationsUi(query = saved.get<String>(K_QUERY).orEmpty()))
    val ui: StateFlow<ReservationsUi> = _ui.asStateFlow()
    private var job: Job? = null

    init {
        reload()
    }

    fun reload(pull: Boolean = false) {
        job?.cancel()
        _ui.update {
            if (pull && it.load == ListLoad.Ready) {
                it.copy(refreshing = true, moreError = false, refreshError = false)
            } else {
                it.copy(load = ListLoad.Loading, rows = emptyList(), page = 0, total = 0, moreError = false, refreshError = false)
            }
        }
        job = viewModelScope.launch {
            try {
                val r = repo.reservations(1)
                _ui.update {
                    it.copy(load = ListLoad.Ready, rows = r.items, total = r.total, page = 1, refreshing = false, refreshError = false)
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
                val r = repo.reservations(s.page + 1)
                _ui.update {
                    val known = it.rows.map { x -> x.orderId to x.flightNumber }.toSet()
                    val fresh = r.items.filter { x -> (x.orderId to x.flightNumber) !in known }
                    it.copy(rows = it.rows + fresh, total = r.total, page = s.page + 1, loadingMore = false)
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

    fun setQuery(q: String) {
        _ui.update { it.copy(query = q) }
        saved[K_QUERY] = q
    }

    private companion object {
        const val K_QUERY = "rs_query"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReservationsScreen(
    vm: ReservationsViewModel,
    onOpenMenu: (() -> Unit)?,
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    /** Có → khuôn rỗng mời "Tìm vé" (sang S3). App truyền khi vai có quyền tìm vé (vòng 7, AC-6). */
    onSearchFlights: (() -> Unit)? = null,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    // Đang lọc thì không tự tải thêm khi chạm cuối (danh sách ngắn lại sẽ kéo hết trang) — tải thêm bằng nút.
    if (ui.query.isBlank()) InfiniteScroll(listState, vm::loadMore)
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        if (onOpenMenu != null) {
            AppTopBar(
                "Danh sách đặt chỗ",
                "☰",
                "Menu",
                onOpenMenu
            )
        } else {
            AppTopBar("Danh sách đặt chỗ", null, "", {})
        }
        PullToRefreshBox(ui.refreshing, { vm.reload(pull = true) }, Modifier.weight(1f).fillMaxWidth()) {
            // Ô tìm là mục đầu của danh sách (xoay ngang cuộn đi được); khoảng cách thẻ do contentPadding + spacedBy.
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                item(key = "head") {
                    SearchBox(ui.query, vm::setQuery, "Mã đơn, chuyến bay, sân bay")
                }
                if (ui.refreshError) {
                    item(key = "refresh-error") {
                        ErrorStrip("Chưa cập nhật được — đang hiện dữ liệu cũ.", "Thử lại", { vm.reload(pull = true) })
                    }
                }
                reservationItems(ui, vm, onBack, onOpen, onSearchFlights)
            }
        }
    }
}

private fun LazyListScope.reservationItems(
    ui: ReservationsUi,
    vm: ReservationsViewModel,
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onSearchFlights: (() -> Unit)?,
) {
    when (val l = ui.load) {
        ListLoad.Loading -> item { ListSkeleton(5, 88.dp) }
        is ListLoad.Forbidden -> item { ForbiddenPanel(onBack = onBack, functionCode = l.code) }
        ListLoad.NetworkFailed -> item { NetworkErrorPanel({ vm.reload() }, title = "Không thể tải danh sách đặt chỗ") }
        ListLoad.Failed -> item {
            ServerErrorPanel(
                { vm.reload() },
                title = "Không thể tải danh sách đặt chỗ",
                message = "Máy chủ đang gặp lỗi. Vui lòng thử lại sau.",
            )
        }
        ListLoad.Ready -> {
            val rows = ui.visible
            if (ui.rows.isEmpty() && ui.query.isNotBlank()) {
                // Lọc rỗng ≠ chưa có đơn nào: câu riêng + "Xóa bộ lọc" (vòng 12 AC-2, dogfood edge #1).
                item {
                    EmptyPanel(
                        "Không tìm thấy đơn đặt chỗ nào khớp với “${ui.query.shortQuote()}”.",
                        null,
                        actionLabel = "Xóa bộ lọc",
                        onAction = { vm.setQuery("") },
                    )
                }
            } else if (ui.rows.isEmpty()) {
                item {
                    EmptyPanel(
                        "Không có đơn đặt chỗ chuyến bay nào.",
                        null,
                        actionLabel = if (onSearchFlights != null) "Tìm vé" else null,
                        onAction = { onSearchFlights?.invoke() },
                    )
                }
            } else if (rows.isEmpty()) {
                item {
                    EmptyPanel(
                        if (ui.query.isBlank()) {
                            "Không có đơn đặt chỗ chuyến bay nào."
                        } else {
                            "Không tìm thấy đơn đặt chỗ nào khớp với “${ui.query.shortQuote()}”."
                        },
                        if (ui.query.isNotBlank() && ui.hasMore) {
                            "Mới tìm trong ${ui.rows.size} / ${ui.total} đặt chỗ đã tải."
                        } else {
                            null
                        },
                        // Lọc rỗng luôn có "Xóa bộ lọc" (vòng 12 AC-2, picky (i)); còn trang sau thì thêm "Tải thêm".
                        actionLabel = if (ui.query.isNotBlank()) "Xóa bộ lọc" else null,
                        onAction = { vm.setQuery("") },
                    )
                }
                if (ui.query.isNotBlank() && ui.hasMore) {
                    item { LinkButton("Tải thêm", vm::loadMore, Modifier.padding(horizontal = AppSpace.Md)) }
                }
            } else {
                items(rows, key = { "${it.orderId}/${it.flightNumber}/${it.depDateTime}" }) { r ->
                    ReservationCard(r, Modifier.padding(horizontal = AppSpace.Md)) { onOpen(r.orderId) }
                }
                item {
                    when {
                        ui.loadingMore -> SkeletonBox(Modifier.padding(horizontal = AppSpace.Md).fillMaxWidth().height(56.dp))
                        ui.moreError -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Muted("Không tải được thêm")
                            LinkButton("Thử lại", vm::retryMore)
                        }
                        ui.hasMore && ui.query.isNotBlank() -> Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Muted("Mới tìm trong ${ui.rows.size} / ${ui.total} đặt chỗ đã tải")
                            LinkButton("Tải thêm", vm::loadMore)
                        }
                        !ui.hasMore -> ListFooter("Đã hiện hết đặt chỗ")
                    }
                }
            }
        }
    }
}

private fun airlineName(code: String?): String = when (code?.uppercase()) {
    "VN" -> "Vietnam Airlines"
    "VJ" -> "VietJet Air"
    "QH" -> "Bamboo Airways"
    "VU" -> "Vietravel Airlines"
    "BL" -> "Pacific Airlines"
    else -> code.orEmpty()
}

/**
 * Thẻ đặt chỗ: ba dòng (hãng · giá / mã đơn · ngày / chặng · giờ). Dòng đầu vừa thì một dòng "hãng · số hiệu"; chật (chữ 1.3 / 1.5,
 * tên hãng dài) thì tên hãng xuống dòng trên, **số hiệu chuyến luôn ở dòng riêng, không bị cắt "…"** (vòng 9).
 */
@Composable
fun ReservationCard(r: ReservationDto, modifier: Modifier = Modifier, onClick: () -> Unit) {
    AppCard(modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            val fn = r.flightNumber.orEmpty().let { n -> if (r.airline != null && !n.startsWith(r.airline, true)) r.airline + n else n }
            val name = airlineName(r.airline)
            val titleStyle = TextStyle(fontSize = AppType.Base, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
            // Đổi cỡ chữ / xoay màn → đo lại từ đầu (một dòng), không kẹt ở dạng hai dòng.
            val config = LocalConfiguration.current
            var stacked by remember(r.orderId, name, fn, config.screenWidthDp, config.fontScale) { mutableStateOf(false) }
            if (stacked && name.isNotBlank() && fn.isNotBlank()) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = titleStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(fn, style = titleStyle, maxLines = 1)
                }
            } else {
                Text(
                    listOf(name, fn).filter { it.isNotBlank() }.joinToString(" · "),
                    Modifier.weight(1f),
                    style = titleStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (it.hasVisualOverflow) stacked = true },
                )
            }
            Text(
                Money.format(r.totalPrice, r.currency),
                fontSize = AppType.Base,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Primary,
                maxLines = 1,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            Text("Mã đơn: ${r.orderId}", Modifier.weight(1f), fontSize = AppType.Sm, color = AppColors.Text, maxLines = 1)
            Muted(OrderRules.date(r.depDateTime))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            Muted("${r.depAirport.orEmpty()} → ${r.arrAirport.orEmpty()}", Modifier.weight(1f))
            Muted("${OrderRules.time(r.depDateTime)} - ${OrderRules.time(r.arrDateTime)}")
        }
    }
}
