package com.example.b2b.feature.order.booking

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.Glossary
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.OutlineButton
import com.example.b2b.core.designsystem.ServerErrorPanel
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTabs
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.model.Money
import com.example.b2b.feature.order.data.BookingDetailDto
import com.example.b2b.feature.order.data.HistoryDto
import com.example.b2b.feature.order.data.OrderRepository
import com.example.b2b.feature.order.data.Section
import com.example.b2b.feature.order.data.TransactionDto
import com.example.b2b.feature.order.domain.OrderRules
import com.example.b2b.feature.order.ui.GdsText
import com.example.b2b.feature.order.ui.KeyValue
import com.example.b2b.feature.order.ui.LinkValueRow
import com.example.b2b.feature.order.ui.Muted

data class BookingDetailUi(
    val detail: Section<BookingDetailDto> = Section.Loading,
    val transactions: Section<List<TransactionDto>> = Section.Loading,
    val history: Section<List<HistoryDto>> = Section.Loading,
    val pnrNames: Map<String, String> = emptyMap(),
    val tab: Int = 0,
)

/** S25 Chi tiết đặt chỗ (AC-3): ba tab Thông tin · Giao dịch · Lịch sử. */
@HiltViewModel
class BookingDetailViewModel @Inject constructor(
    private val repo: OrderRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    val orderId: Long = checkNotNull(saved.get<Long>("orderId"))
    val pnr: String = checkNotNull(saved.get<String>("pnr"))

    private val _ui = MutableStateFlow(BookingDetailUi(tab = saved.get<Int>(K_TAB) ?: 0))
    val ui: StateFlow<BookingDetailUi> = _ui.asStateFlow()

    init {
        load()
    }

    fun load() {
        _ui.update { it.copy(detail = Section.Loading, transactions = Section.Loading, history = Section.Loading) }
        viewModelScope.launch {
            val d = async { repo.bookingDetail(orderId, pnr) }
            val t = async { repo.transactions(orderId, pnr) }
            val h = async { repo.history(orderId, pnr) }
            val n = async { repo.pnrStatusNames() }
            _ui.update { it.copy(detail = d.await(), transactions = t.await(), history = h.await(), pnrNames = n.await()) }
        }
    }

    fun setTab(i: Int) {
        _ui.update { it.copy(tab = i) }
        saved[K_TAB] = i
    }

    fun label(code: String?, detail: BookingDetailDto? = null): String {
        val c = code?.trim().orEmpty()
        return detail?.statusList?.firstOrNull { it.status == c }?.statusText?.takeIf { it.isNotBlank() }
            ?: _ui.value.pnrNames[c]?.takeIf { it.isNotBlank() } ?: c.ifEmpty { "—" }
    }

    private companion object {
        const val K_TAB = "bd_tab"
    }
}

@Composable
fun BookingDetailScreen(
    vm: BookingDetailViewModel,
    canOpenOrder: Boolean,
    onBack: () -> Unit,
    onOpenOrder: (Long) -> Unit,
    onMessage: (String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val d = (ui.detail as? Section.Ready)?.value
    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar("Booking ${vm.pnr}", "‹", "Quay lại", onBack) {
            LinkButton("Sao chép", {
                clipboard.setText(AnnotatedString(vm.pnr))
                onMessage("Đã sao chép mã PNR: ${vm.pnr}")
            })
        }
        Text(
            listOfNotNull(
                d?.contact?.fullName?.takeIf { it.isNotBlank() },
                d?.timePurchase?.let { OrderRules.date(it) },
                "DH${vm.orderId}"
            ).joinToString(" · "),
            Modifier.fillMaxWidth().background(AppColors.Surface).padding(horizontal = AppSpace.Md, vertical = AppSpace.Xs),
            fontSize = AppType.Sm,
            color = AppColors.TextMuted,
        )
        when (val ds = ui.detail) {
            is Section.Forbidden -> return@Column ForbiddenPanel(onBack = onBack, functionCode = ds.code)
            Section.NetworkFailed -> return@Column NetworkErrorPanel(vm::load, title = "Không tải được thông tin đặt chỗ")
            Section.Failed -> return@Column ServerErrorPanel(
                vm::load,
                title = "Không tải được thông tin đặt chỗ",
                message = "Máy chủ đang gặp lỗi. Vui lòng thử lại sau."
            )
            Section.NotFound -> return@Column EmptyPanel(
                "Không tìm thấy đặt chỗ ${vm.pnr}",
                "Đơn DH${vm.orderId} không có đặt chỗ này.",
                glyph = "?",
                actionLabel = "Quay lại",
                onAction = onBack,
            )
            else -> Unit
        }
        AppTabs(listOf("Thông tin", "Giao dịch", "Lịch sử"), ui.tab, vm::setTab)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(AppSpace.Md),
            verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
        ) {
            when (ui.tab) {
                0 -> if (d == null) {
                    SkeletonBox(Modifier.fillMaxWidth().height(androidx.compose.ui.unit.Dp(120f)))
                    SkeletonBox(Modifier.fillMaxWidth().height(androidx.compose.ui.unit.Dp(120f)))
                } else {
                    InfoTab(d, vm, onMessage)
                }
                1 -> TransactionsTab(ui.transactions, vm::load)
                else -> HistoryTab(ui.history, vm, d, vm::load)
            }
            if (canOpenOrder) OutlineButton("Xem đơn DH${vm.orderId}", { onOpenOrder(vm.orderId) }, Modifier.fillMaxWidth())
            Box(Modifier.height(AppSpace.Sm))
        }
    }
}

@Composable
private fun InfoTab(d: BookingDetailDto, vm: BookingDetailViewModel, onMessage: (String) -> Unit) {
    val clipboard = LocalClipboardManager.current
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Trạng thái", Modifier.weight(1f), fontSize = AppType.Base, color = AppColors.TextMuted)
            val label = vm.label(d.status, d)
            if (d.status?.trim() == "2" || label.contains("void", ignoreCase = true)) InfoHint("Void vé")
            AppTag(label, Modifier.padding(start = AppSpace.Xs), kind = OrderRules.pnrKind(d.status, label))
        }
        // "1A" là mã hệ thống Amadeus (một GDS) — ⓘ giải nghĩa đúng thuật ngữ đang hiện (vòng 7, AC-6).
        KeyValue("Hệ thống", d.system.orEmpty(), hint = d.system?.trim()?.takeIf { Glossary.find(it) != null } ?: "GDS")
        KeyValue(
            "Hành khách",
            d.flightFare?.fareInfo?.farePax.orEmpty().joinToString(", ") { "${it.number} ${it.paxType.orEmpty()}" },
            hint = "ADT",
        )
        // Web `FlightInfoCard` có thêm "Hạng chỗ" (gộp Cabin các chặng) và "Ngày tạo" kèm giờ.
        val cabins = d.flightFare?.fareInfo?.farePax.orEmpty()
            .flatMap { p -> p.fareInfo.mapNotNull { it.cabin?.takeIf { c -> c.isNotBlank() } } }
            .distinct()
        if (cabins.isNotEmpty()) KeyValue("Hạng chỗ", cabins.joinToString(", "))
        d.timePurchase?.takeIf { it.isNotBlank() }?.let { KeyValue("Ngày tạo", OrderRules.dateTime(it)) }
        d.totalPrice?.let { KeyValue("Giá tiền", Money.format(it.amount, it.currency)) }
    }
    AppCard {
        Text("Chuyến bay", fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
        val flights = d.flightFare?.fareInfo?.flights.orEmpty().sortedBy { it.leg }
        if (flights.isEmpty()) Muted("Chưa có chặng bay.")
        flights.forEachIndexed { i, f ->
            if (i > 0) HorizontalDivider(color = AppColors.Divider)
            Text(
                "Chuyến ${i + 1} · ${f.airline.orEmpty()}${f.flightNumber.orEmpty().removePrefix(
                    f.airline.orEmpty()
                )} · ${f.depAirport.orEmpty()} → ${f.arrAirport.orEmpty()}",
                fontSize = AppType.Base,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Text
            )
            val stops = if (f.stopNumber > 0) "${f.stopNumber} điểm dừng" else "Bay thẳng"
            Muted("${OrderRules.dateTime(f.depDateTime)} – ${OrderRules.time(f.arrDateTime)} · $stops${elapsed(f.elapsedTime)}")
        }
    }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Mặt booking", fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
            InfoHint("Mặt booking")
            Box(Modifier.weight(1f))
            if (!d.bookingImage.isNullOrBlank()) {
                LinkButton("Sao chép", {
                    clipboard.setText(AnnotatedString(d.bookingImage))
                    onMessage("Đã sao chép mặt booking")
                })
            }
        }
        GdsText(d.bookingImage.orEmpty())
    }
    AppCard {
        Text("Thông tin xuất vé", fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
        // BE trả `IssuedBy` ("OLA") cả cho booking đã hủy → chỉ tin trạng thái PNR "đã xuất" hoặc có thời gian xuất (dogfood production 2026-10-02).
        if (OrderRules.pnrIssued(d.status) || !d.timeIssued.isNullOrBlank()) {
            KeyValue("Trạng thái", "Đã xuất" + (d.ticketTotal?.let { " · $it vé" } ?: ""))
            KeyValue("Xuất bởi", d.issuedBy.orEmpty())
            KeyValue("Thời gian", OrderRules.dateTime(d.timeIssued))
        } else {
            Muted("Chưa xuất vé")
        }
    }
    AppCard {
        Text("Hành khách", fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
        if (d.passengers.isEmpty()) Muted("Chưa có hành khách.")
        d.passengers.sortedBy { it.index }.forEachIndexed { i, p ->
            if (i > 0) HorizontalDivider(color = AppColors.Divider)
            Text(
                "${i + 1}. ${listOfNotNull(p.lastName, p.firstName).joinToString(" ").trim().ifBlank { "—" }}",
                fontSize = AppType.Base,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Text
            )
            Muted(
                listOf(
                    OrderRules.paxType(p.type),
                    OrderRules.gender(p.gender),
                    p.birthday?.let {
                        "Sinh ${OrderRules.date(it)}"
                    }
                ).filter { !it.isNullOrBlank() }.joinToString(" · ")
            )
            p.baggage.filter { it.type.equals("FreeBaggage", true) && !it.value.isNullOrBlank() }.map { it.value }.distinct()
                .takeIf { it.isNotEmpty() }?.let { Muted("Hành lý ký gửi: ${it.joinToString(", ")}") }
            p.document?.takeIf { !it.number.isNullOrBlank() }?.let { doc ->
                Muted(
                    listOfNotNull(
                        doc.type?.takeIf { it.isNotBlank() } ?: "Giấy tờ",
                        doc.number,
                        doc.nationality?.takeIf { it.isNotBlank() },
                        doc.expired?.takeIf { it.isNotBlank() }?.let { "hết hạn ${OrderRules.date(it)}" },
                    ).joinToString(" · ")
                )
            }
        }
    }
    val pax = d.flightFare?.fareInfo?.farePax.orEmpty()
    if (pax.isNotEmpty()) {
        AppCard {
            Text("Giá theo loại khách", fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
            pax.forEach {
                KeyValue("${OrderRules.paxType(it.paxType)} x${it.number}", Money.format(it.totalPrice, d.totalPrice?.currency))
                // Web chia từng khách: giá vé · thuế & phí (`FarePaxTable`); cột "Dịch vụ" web luôn "—" nên bỏ.
                if (it.basePrice > 0 || it.taxAndFee > 0) {
                    val cur = d.totalPrice?.currency
                    Muted("Giá vé ${Money.format(it.basePrice, cur)} · Thuế & phí ${Money.format(it.taxAndFee, cur)}")
                }
            }
        }
    }
    d.contact?.let { c ->
        AppCard {
            Text("Liên hệ", fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
            val uri = androidx.compose.ui.platform.LocalUriHandler.current
            KeyValue("Họ tên", c.fullName.orEmpty())
            // SĐT / email chạm được (mở trình gọi / thư) như S22 — dogfood vòng 4 (vòng 7, AC-8).
            val phone = c.phone.orEmpty().trim()
            LinkValueRow("Điện thoại", phone, { runCatching { uri.openUri("tel:" + phone.filter { it.isDigit() || it == '+' }) } })
            val mail = c.email.orEmpty().trim()
            LinkValueRow("Email", mail, { runCatching { uri.openUri("mailto:$mail") } })
        }
    }
}

@Composable
private fun TransactionsTab(s: Section<List<TransactionDto>>, retry: () -> Unit) {
    when (s) {
        Section.Loading -> SkeletonBox(Modifier.fillMaxWidth().height(androidx.compose.ui.unit.Dp(80f)))
        is Section.Ready -> if (s.value.isEmpty()) {
            EmptyPanel("Không có giao dịch", null)
        } else {
            AppCard {
                s.value.forEachIndexed { i, t ->
                    if (i > 0) HorizontalDivider(color = AppColors.Divider)
                    val refund = t.type.equals("Refund", true)
                    KeyValue(
                        (if (refund) "Hoàn tiền" else "Thanh toán") + (t.methodName?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                        Money.format(t.amountOrigin, t.currencyOrigin)
                    )
                    Muted(
                        listOfNotNull(
                            "#${t.id}",
                            t.userName?.takeIf { it.isNotBlank() },
                            OrderRules.dateTime(t.timeUpdate)
                        ).joinToString(" · ")
                    )
                }
            }
        }
        Section.NetworkFailed -> NetworkErrorPanel(retry, title = "Không tải được dữ liệu giao dịch")
        else -> ServerErrorPanel(retry, title = "Không tải được dữ liệu giao dịch", message = "Máy chủ đang gặp lỗi. Vui lòng thử lại sau.")
    }
}

@Composable
private fun HistoryTab(s: Section<List<HistoryDto>>, vm: BookingDetailViewModel, d: BookingDetailDto?, retry: () -> Unit) {
    when (s) {
        Section.Loading -> SkeletonBox(Modifier.fillMaxWidth().height(androidx.compose.ui.unit.Dp(80f)))
        is Section.Ready -> if (s.value.isEmpty()) {
            EmptyPanel("Chưa có lịch sử thay đổi", null)
        } else {
            AppCard {
                Text("Lịch sử đặt chỗ", fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
                s.value.forEachIndexed { i, h ->
                    if (i > 0) HorizontalDivider(color = AppColors.Divider)
                    Text("${vm.label(h.status, d)} → ${vm.label(h.newStatus, d)}", fontSize = AppType.Base, color = AppColors.Text)
                    Muted(listOfNotNull(h.changedBy?.takeIf { it.isNotBlank() }, OrderRules.dateTime(h.createdAt)).joinToString(" · "))
                }
            }
        }
        Section.NetworkFailed -> NetworkErrorPanel(retry, title = "Không tải được lịch sử")
        else -> ServerErrorPanel(retry, title = "Không tải được lịch sử", message = "Máy chủ đang gặp lỗi. Vui lòng thử lại sau.")
    }
}

/** Thời gian bay như `formatElapsedMinutes` của web: 334 → " · 5h34m"; 0 → rỗng. */
private fun elapsed(minutes: Int): String {
    if (minutes <= 0) return ""
    val h = minutes / 60
    val m = minutes % 60
    return " · " + when {
        h == 0 -> "${m}m"
        m == 0 -> "${h}h"
        else -> "${h}h${m}m"
    }
}
