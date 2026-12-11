package com.example.b2b.feature.customer.detail

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import com.example.b2b.core.designsystem.ActionBar
import com.example.b2b.core.designsystem.AdminSectionTitle
import com.example.b2b.core.designsystem.DangerButton
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.LabelValue
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.ListRow
import com.example.b2b.core.designsystem.LoadMoreEffect
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.PagingFooter
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.RowTitle
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTabs
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.StatTile
import com.example.b2b.core.designsystem.StatTilesRow
import com.example.b2b.core.designsystem.StatusTag
import com.example.b2b.core.designsystem.isCompactHeight
import com.example.b2b.core.model.Money
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.forbiddenMessage
import com.example.b2b.feature.customer.data.CustomerDto
import com.example.b2b.feature.customer.data.CustomerOrderDto
import com.example.b2b.feature.customer.data.CustomerPaymentDto
import com.example.b2b.feature.customer.data.CustomerRepository
import com.example.b2b.feature.customer.data.GroupDto
import com.example.b2b.feature.customer.data.TabPage
import com.example.b2b.feature.customer.domain.CustomerRules
import com.example.b2b.feature.customer.domain.CustomerType
import com.example.b2b.feature.customer.ui.LoadableStates
import com.example.b2b.feature.customer.ui.NETWORK_WRITE_MESSAGE
import com.example.b2b.feature.customer.ui.SERVER_WRITE_MESSAGE
import com.example.b2b.feature.customer.ui.map
import com.example.b2b.feature.customer.ui.writeMessage

/** Một tab phân trang tải riêng: [load] null = chưa mở lần nào. */
data class TabState<T>(
    val load: Loadable<Unit>? = null,
    val rows: List<T> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val loadingMore: Boolean = false,
    val moreError: Boolean = false,
) {
    val hasMore: Boolean get() = rows.size < total
}

data class CustomerDetailUi(
    val info: Loadable<CustomerDto> = Loadable.Loading,
    /** null = khách chưa phân nhóm. */
    val group: Loadable<GroupDto>? = null,
    val tab: Int = 0,
    val orders: TabState<CustomerOrderDto> = TabState(),
    val payments: TabState<CustomerPaymentDto> = TabState(),
    val confirmDelete: Boolean = false,
    val deleting: Boolean = false,
    val deleteError: String? = null,
    val deleted: Boolean = false,
)

/** S28 Chi tiết khách hàng (AC-2): `detail` · `{id}/orders` · `{id}/payments` — mỗi tab tải riêng, lỗi riêng. */
@HiltViewModel
class CustomerDetailViewModel @Inject constructor(
    private val repo: CustomerRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    val id: Int = checkNotNull(saved.get<Int>("id"))
    private val _ui = MutableStateFlow(CustomerDetailUi(tab = saved.get<Int>(K_TAB) ?: 0))
    val ui: StateFlow<CustomerDetailUi> = _ui.asStateFlow()
    private var ordersJob: Job? = null
    private var paymentsJob: Job? = null

    init {
        loadInfo()
        openTab(_ui.value.tab)
    }

    fun loadInfo() {
        _ui.update { it.copy(info = Loadable.Loading) }
        viewModelScope.launch {
            val r = repo.detail(id)
            _ui.update { it.copy(info = r) }
            val gid = (r as? Loadable.Ready)?.value?.customerGroupId
            if (gid == null) {
                _ui.update { it.copy(group = null) }
            } else {
                _ui.update { it.copy(group = Loadable.Loading) }
                val g = repo.groupDetail(gid)
                _ui.update { s ->
                    s.copy(
                        group = if (g is Loadable.Ready) g.value.groupInfo?.let { Loadable.Ready(it) } ?: Loadable.NotFound else g.map()
                    )
                }
            }
        }
    }

    /** Sau khi sửa (S29 lưu) → tải lại hồ sơ + tab đã mở. */
    fun refresh() {
        loadInfo()
        if (_ui.value.orders.load != null) reloadOrders()
        if (_ui.value.payments.load != null) reloadPayments()
    }

    fun openTab(i: Int) {
        _ui.update { it.copy(tab = i) }
        saved[K_TAB] = i
        if (i == 1 && _ui.value.orders.load == null) reloadOrders()
        if (i == 2 && _ui.value.payments.load == null) reloadPayments()
    }

    fun reloadOrders() {
        ordersJob?.cancel()
        _ui.update { it.copy(orders = TabState(load = Loadable.Loading)) }
        ordersJob = viewModelScope.launch {
            val r = repo.orders(id, 1)
            _ui.update { it.copy(orders = firstPage(r)) }
        }
    }

    fun reloadPayments() {
        paymentsJob?.cancel()
        _ui.update { it.copy(payments = TabState(load = Loadable.Loading)) }
        paymentsJob = viewModelScope.launch {
            val r = repo.payments(id, 1)
            _ui.update { it.copy(payments = firstPage(r)) }
        }
    }

    fun loadMore() {
        val s = _ui.value
        when (s.tab) {
            1 -> if (canMore(s.orders)) {
                _ui.update { it.copy(orders = it.orders.copy(loadingMore = true)) }
                ordersJob = viewModelScope.launch {
                    val r = repo.orders(id, s.orders.page + 1)
                    _ui.update { it.copy(orders = nextPage(it.orders, r) { o -> o.id }) }
                }
            }
            2 -> if (canMore(s.payments)) {
                _ui.update { it.copy(payments = it.payments.copy(loadingMore = true)) }
                paymentsJob = viewModelScope.launch {
                    val r = repo.payments(id, s.payments.page + 1)
                    _ui.update { it.copy(payments = nextPage(it.payments, r) { p -> p.id }) }
                }
            }
        }
    }

    fun retryMore() {
        _ui.update {
            when (it.tab) {
                1 -> it.copy(orders = it.orders.copy(moreError = false))
                else -> it.copy(payments = it.payments.copy(moreError = false))
            }
        }
        loadMore()
    }

    fun askDelete(open: Boolean) = _ui.update { it.copy(confirmDelete = open, deleteError = if (open) null else it.deleteError) }

    /** Xoá: hộp đóng, nút khoá khi gửi; **không tự gửi lại**; lỗi hiện dưới nút. */
    fun delete() {
        if (_ui.value.deleting) return
        _ui.update { it.copy(confirmDelete = false, deleting = true, deleteError = null) }
        viewModelScope.launch {
            val r = repo.delete(id)
            _ui.update { it.copy(deleting = false, deleted = r is WriteResult.Ok, deleteError = writeMessage(r)) }
        }
    }

    private fun <T> canMore(t: TabState<T>) = t.load is Loadable.Ready && !t.loadingMore && !t.moreError && t.hasMore

    private fun <T> firstPage(r: Loadable<TabPage<T>>): TabState<T> = when (r) {
        is Loadable.Ready -> TabState(Loadable.Ready(Unit), r.value.rows, r.value.total, 1)
        else -> TabState(r.map())
    }

    private fun <T> nextPage(t: TabState<T>, r: Loadable<TabPage<T>>, key: (T) -> Long): TabState<T> = if (r is Loadable.Ready) {
        val known = t.rows.map(key).toSet()
        t.copy(rows = t.rows + r.value.rows.filter { key(it) !in known }, total = r.value.total, page = t.page + 1, loadingMore = false)
    } else {
        t.copy(loadingMore = false, moreError = true)
    }

    private companion object {
        const val K_TAB = "cd_tab"
    }
}

private val TABS = listOf("Thông tin", "Đơn hàng", "Thanh toán")

@Composable
fun CustomerDetailScreen(
    vm: CustomerDetailViewModel,
    canEdit: Boolean,
    canDelete: Boolean,
    onBack: () -> Unit,
    onEdit: (id: Int) -> Unit,
    onDeleted: () -> Unit,
    /** Chạm dòng ở tab Đơn hàng → S22 (mã `DH{n}` → n). App truyền khi vai xem được đơn hàng; null = dòng không chạm được (vòng 7). */
    onOpenOrder: ((orderId: Long) -> Unit)? = null,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(ui.deleted) { if (ui.deleted) onDeleted() }
    val listState = rememberLazyListState()
    LoadMoreEffect(listState, vm::loadMore)
    val c = (ui.info as? Loadable.Ready)?.value

    // Hai nút "Chỉnh sửa" / "Xóa": màn cao → thanh đáy; ngang (< 480dp) → cuối danh sách cuộn, không chiếm chỗ (vòng 8 AC-3).
    val actions: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().background(AppColors.Surface)) {
            ui.deleteError?.let { InlineError(it, Modifier.padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs)) }
            ActionBar {
                if (canEdit) PrimaryButton("Chỉnh sửa", { onEdit(c!!.id) }, Modifier.weight(1f), enabled = !ui.deleting)
                if (canDelete) {
                    if (ui.deleting) {
                        // Giữ nút đỏ khi đang xóa (không đổi sang xanh — vòng 7, AC-4).
                        PrimaryButton("Xóa", {}, Modifier.weight(1f), loading = true, loadingText = "Đang xóa...", danger = true)
                    } else {
                        DangerButton("Xóa", { vm.askDelete(true) }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
    val compact = isCompactHeight()
    val showActions = c != null && (canEdit || canDelete)

    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar(c?.fullName?.ifBlank { null } ?: "Chi tiết khách hàng", "‹", "Quay lại", onBack)
        Column(Modifier.weight(1f).fillMaxWidth()) {
            LoadableStates(
                load = ui.info,
                failTitle = "Không tải được thông tin khách hàng",
                notFound = "Không tìm thấy khách hàng.",
                onRetry = vm::loadInfo,
                onBack = onBack,
                forbiddenCode = "CUSTOMER_LIST",
            ) { d ->
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    item { Header(d, ui.group) }
                    item { AppTabs(TABS, ui.tab, vm::openTab) }
                    when (ui.tab) {
                        0 -> item { InfoTab(d, ui.group) }
                        1 -> tabItems(
                            tab = ui.orders,
                            empty = "Khách chưa có đơn hàng nào",
                            failTitle = "Không tải được đơn hàng",
                            endText = "Đã hiện hết đơn hàng",
                            onRetry = vm::reloadOrders,
                            onRetryMore = vm::retryMore,
                            key = { "o${it.id}" },
                        ) { o -> OrderRow(o, onOpenOrder) }
                        else -> tabItems(
                            tab = ui.payments,
                            empty = "Chưa có giao dịch thanh toán",
                            failTitle = "Không tải được lịch sử thanh toán",
                            endText = "Đã hiện hết giao dịch",
                            onRetry = vm::reloadPayments,
                            onRetryMore = vm::retryMore,
                            key = { "p${it.id}" },
                        ) { PaymentRow(it) }
                    }
                    if (showActions && compact) item(key = "actions") { actions() }
                }
            }
        }
        if (showActions && !compact) actions()
    }
    if (ui.confirmDelete && c != null) {
        AppConfirmDialog(
            title = "Xóa khách hàng",
            message = "Bạn có chắc muốn xóa khách hàng ${c.fullName.orEmpty()} (${c.customerCode.orEmpty()})? " +
                "Hành động này không thể hoàn tác.",
            confirmLabel = "Xóa",
            dismissLabel = "Hủy",
            onConfirm = vm::delete,
            onDismiss = { vm.askDelete(false) },
            destructive = true,
        )
    }
}

/** Dòng phụ "{mã} · {loại}" → trạng thái + nhóm → 3 ô thống kê. */
@Composable
private fun Header(d: CustomerDto, group: Loadable<GroupDto>?) {
    Column(Modifier.fillMaxWidth().background(AppColors.Surface).padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm)) {
        MutedText("${CustomerRules.codeLabel(d.customerCode)} · ${CustomerType.of(d.customerType).label}")
        androidx.compose.foundation.layout.FlowRow(
            Modifier.padding(top = AppSpace.Xs),
            horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs),
            verticalArrangement = Arrangement.spacedBy(AppSpace.Xs),
        ) {
            // "Hoạt động" xanh lá, "Không hoạt động" đỏ như trang chi tiết web (WEB-PARITY §4, vòng 7).
            if (CustomerRules.isActive(d.status)) StatusTag("Hoạt động") else StatusTag("Không hoạt động")
            val groupName = (group as? Loadable.Ready)?.value?.groupName?.takeIf { it.isNotBlank() }
                ?: d.customerGroupName?.takeIf { it.isNotBlank() }
            AppTag(if (d.customerGroupId == null) "Chưa phân nhóm" else groupName ?: "Nhóm #${d.customerGroupId}")
        }
    }
    StatTilesRow(
        listOf(
            // Web: "21 đơn" · "309.563.000 đ" · "0 điểm" (so 2026-10-02).
            StatTile("Tổng đơn hàng", "${d.totalOrders} đơn", AppColors.Primary),
            StatTile("Tổng doanh thu", Money.vnd(d.totalRevenue), AppColors.Success),
            StatTile("Điểm tích lũy", "${CustomerRules.points(d.rewardPoints)} điểm", AppColors.Warning),
        ),
    )
}

@Composable
private fun InfoTab(d: CustomerDto, group: Loadable<GroupDto>?) {
    val context = LocalContext.current
    val business = CustomerType.of(d.customerType) == CustomerType.BUSINESS
    Column(Modifier.padding(AppSpace.Md), verticalArrangement = Arrangement.spacedBy(AppSpace.Md)) {
        AppCard {
            Column {
                LabelValue(if (business) "Tên công ty" else "Họ và tên", d.fullName)
                if (business) {
                    LabelValue("Mã số thuế", d.taxCode)
                    LabelValue("Người liên hệ", d.contactPerson)
                } else {
                    LabelValue("Ngày sinh", CustomerRules.isoDate(d.dateOfBirth)?.let { CustomerRules.date(d.dateOfBirth) })
                }
                LabelValue("Điện thoại", d.phone, onValueClick = {
                    // Mở trình gọi (không gọi thẳng — không cần quyền CALL_PHONE).
                    try {
                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + d.phone.orEmpty().trim())))
                    } catch (e: ActivityNotFoundException) {
                        // Máy không có trình gọi (máy tính bảng chỉ Wi-Fi) — bỏ qua.
                    }
                })
                LabelValue("Email", d.email)
                LabelValue("Địa chỉ", d.address)
                LabelValue("Ghi chú", d.note)
                LabelValue("Ngày đăng ký", CustomerRules.isoDate(d.registrationDate)?.let { CustomerRules.date(d.registrationDate) })
                LabelValue("Đơn gần nhất", CustomerRules.isoDate(d.lastOrderDate)?.let { CustomerRules.date(d.lastOrderDate) })
            }
        }
        AppCard {
            AdminSectionTitle("Điểm thưởng & hạng thành viên")
            when {
                group == null -> MutedText("Thông tin hạng thành viên sẽ được cập nhật từ nhóm khách hàng.")
                group == Loadable.Loading -> SkeletonBox(Modifier.fillMaxWidth().height(48.dp))
                group is Loadable.Ready -> Column {
                    LabelValue("Tên nhóm", group.value.groupName)
                    LabelValue("Chiết khấu", group.value.discount, valueColor = AppColors.Primary)
                    LabelValue("Tiêu chí", group.value.criteria)
                }
                // Lỗi / thiếu quyền CUSTOMER_GROUP: vẫn hiện tên nhóm từ hồ sơ.
                else -> Column {
                    LabelValue("Tên nhóm", d.customerGroupName)
                    MutedText("Không tải được chiết khấu và tiêu chí của nhóm.")
                }
            }
        }
    }
}

private fun <T> LazyListScope.tabItems(
    tab: TabState<T>,
    empty: String,
    failTitle: String,
    endText: String,
    onRetry: () -> Unit,
    onRetryMore: () -> Unit,
    key: (T) -> String,
    row: @Composable (T) -> Unit,
) {
    when (val l = tab.load) {
        null, Loadable.Loading -> item {
            Column(Modifier.padding(AppSpace.Md), verticalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                repeat(3) { SkeletonBox(Modifier.fillMaxWidth().height(64.dp)) }
            }
        }
        is Loadable.Ready -> if (tab.rows.isEmpty()) {
            item { EmptyPanel(empty, null) }
        } else {
            items(tab.rows, key = key) { row(it) }
            item { PagingFooter(tab.loadingMore, tab.moreError, tab.hasMore, endText, onRetryMore) }
        }
        // Khối lỗi nhỏ trong tab + Thử lại (lỗi tab không chặn tab khác).
        else -> item {
            Column(Modifier.fillMaxWidth().padding(AppSpace.Md), horizontalAlignment = Alignment.CenterHorizontally) {
                val msg = when (l) {
                    is Loadable.Forbidden -> forbiddenMessage(l.code ?: "CUSTOMER_LIST")
                    is Loadable.Failed -> if (l.network) NETWORK_WRITE_MESSAGE else SERVER_WRITE_MESSAGE
                    else -> "$failTitle. Vui lòng thử lại."
                }
                InlineError(msg)
                LinkButton("Thử lại", onRetry)
            }
        }
    }
}

/** Đơn: mã đơn + 3 huy hiệu trạng thái (chữ BE) · ngày tạo · loại dịch vụ · tổng tiền · ngày khởi hành. */
@Composable
private fun OrderRow(o: CustomerOrderDto, onOpenOrder: ((Long) -> Unit)?) {
    // `Id` là mã đơn thật; `OrderCode` BE trả mã ĐẠI LÝ ("AG0001") nên không dùng làm tiêu đề / đích mở (dogfood production 2026-10-02).
    val orderId = o.id.takeIf { it > 0 }
    ListRow(if (onOpenOrder != null && orderId != null) ({ onOpenOrder(orderId) }) else null) {
        RowTitle(if (orderId != null) "DH$orderId" else o.orderCode.orEmpty().ifBlank { "—" })
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs),
            verticalArrangement = Arrangement.spacedBy(AppSpace.Xs),
        ) {
            listOfNotNull(o.orderStatus, o.bookingStatus, o.paymentStatus).filter {
                it.isNotBlank()
            }.forEach { AppTag(it, kind = com.example.b2b.feature.customer.ui.webStatusKind(it)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            MutedText("Tạo ${CustomerRules.date(o.orderDate)} · ${o.serviceType.orEmpty().ifBlank { "—" }}", Modifier.weight(1f))
            Text(Money.vnd(o.totalPrice), fontSize = AppType.Base, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
        }
        MutedText("Khởi hành ${CustomerRules.date(o.departDate)}")
    }
}

/** Giao dịch: mã thanh toán + huy hiệu trạng thái · ngày TT (chuỗi BE) · mã đơn · loại dịch vụ · tổng tiền ĐH. */
@Composable
private fun PaymentRow(p: CustomerPaymentDto) {
    ListRow(null) {
        RowTitle(p.transactionCode?.takeIf { it.isNotBlank() } ?: "#${p.id}") {
            p.status?.takeIf { it.isNotBlank() }?.let { AppTag(it, kind = com.example.b2b.feature.customer.ui.webStatusKind(it)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            MutedText(p.paymentDate?.takeIf { it.isNotBlank() } ?: "—", Modifier.weight(1f))
            Text(
                Money.format(p.orderPrice, Money.currencyLabel(p.currency)),
                fontSize = AppType.Base,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Text,
            )
        }
        MutedText("Đơn ${p.orderCode.orEmpty().ifBlank { "—" }} · ${p.serviceType.orEmpty().ifBlank { "—" }}")
    }
}
