package com.example.b2b.feature.order.detail

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDateTime
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.NoticeBanner
import com.example.b2b.core.designsystem.OutlineButton
import com.example.b2b.core.designsystem.PriceLine
import com.example.b2b.core.designsystem.PriceTable
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.SectionTitle
import com.example.b2b.core.designsystem.ServerErrorPanel
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppShape
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTabs
import com.example.b2b.core.designsystem.AppTag
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.model.Money
import com.example.b2b.feature.order.data.BookingContentDto
import com.example.b2b.feature.order.data.BookingDetailDto
import com.example.b2b.feature.order.data.Section
import com.example.b2b.feature.order.domain.OrderRules
import com.example.b2b.feature.order.ui.GdsText
import com.example.b2b.feature.order.ui.KeyValue
import com.example.b2b.feature.order.ui.LinkValueRow
import com.example.b2b.feature.order.ui.Muted
import com.example.b2b.feature.order.ui.SectionCard
import com.example.b2b.feature.order.ui.capitalizeFirst

/**
 * S22 Chi tiết đơn — chỉ xem (AC-2), nút sang S16 / S20, xuất vé (AC-5), lấy lại PNR (AC-6).
 * [canIssue] = `FLIGHT_TICKET` Add · [canTicket] = `FLIGHT_TICKET` View (PERSONAS §2).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderDetailScreen(
    vm: OrderDetailViewModel,
    canIssue: Boolean,
    canTicket: Boolean,
    onBack: () -> Unit,
    onPay: (Long) -> Unit,
    onTicket: (orderId: Long, email: String) -> Unit,
    onMessage: (String) -> Unit,
    /** Chạm mã PNR → S25 (vòng 7, AC-6). App truyền khi vai xem được S25; null = mã PNR không chạm được. */
    onOpenPnr: ((orderId: Long, pnr: String) -> Unit)? = null,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onVisible() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onHidden() }
    val g = (ui.general as? Section.Ready)?.value

    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        AppTopBar("DH${vm.orderId}", "‹", "Quay lại", onBack)
        g?.customerName?.takeIf { it.isNotBlank() }?.let {
            Text(
                it,
                // Dòng tên khách ghim (nhận ra đơn khi cuộn): đệm 8dp + kẻ chân, không dính thanh tiêu đề (vòng 12, QC A-09).
                Modifier.fillMaxWidth().background(AppColors.Surface).padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm),
                fontSize = AppType.Sm,
                color = AppColors.TextMuted
            )
            Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Divider))
        }
        when (val gs = ui.general) {
            Section.NotFound -> EmptyPanel(
                "Không tìm thấy đơn hàng",
                "Đơn DH${vm.orderId} không có hoặc không thuộc đại lý của bạn.",
                Modifier.fillMaxSize(),
                actionLabel = "Quay lại",
                onAction = onBack
            )
            is Section.Forbidden -> ForbiddenPanel(onBack = onBack, functionCode = gs.code)
            Section.NetworkFailed -> NetworkErrorPanel(vm::retry, title = "Không tải được đơn hàng")
            Section.Failed -> ServerErrorPanel(
                vm::retry,
                title = "Không tải được đơn hàng",
                message = "Máy chủ đang gặp lỗi. Vui lòng thử lại sau."
            )
            else -> PullToRefreshBox(ui.refreshing, { vm.loadAll(pull = true) }, Modifier.weight(1f).fillMaxWidth()) {
                Body(ui, vm, canIssue, canTicket, onPay, onTicket, onMessage, onOpenPnr)
            }
        }
    }

    if (ui.confirmIssue) {
        val n = ui.pnrList.count { OrderRules.pnrPending(it.status) }
        AppConfirmDialog(
            title = "Xuất vé cho đơn DH${vm.orderId}?",
            message = "Hệ thống sẽ gửi lệnh xuất vé thật tới hãng cho $n đặt chỗ chưa xuất. Thao tác này không hoàn tác được.",
            confirmLabel = "Xuất vé",
            dismissLabel = "Hủy",
            onConfirm = vm::issue,
            onDismiss = { vm.askIssue(false) },
        )
    }
    ui.retrieve?.let { RetrievePnrSheet(it, vm, onMessage) }
}

@Composable
private fun Body(
    ui: OrderDetailUi,
    vm: OrderDetailViewModel,
    canIssue: Boolean,
    canTicket: Boolean,
    onPay: (Long) -> Unit,
    onTicket: (Long, String) -> Unit,
    onMessage: (String) -> Unit,
    onOpenPnr: ((Long, String) -> Unit)?,
) {
    val g = (ui.general as? Section.Ready)?.value
    val payments = (ui.payments as? Section.Ready)?.value
    val contact = (ui.contact as? Section.Ready)?.value
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(AppSpace.Md),
        verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
    ) {
        // Đầu màn: trạng thái + hạn thanh toán.
        AppCard {
            if (g == null) {
                SkeletonBox(Modifier.fillMaxWidth(0.5f).height(18.dp))
                SkeletonBox(Modifier.fillMaxWidth().height(16.dp))
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Trạng thái đơn", Modifier.weight(1f), fontSize = AppType.Base, color = AppColors.TextMuted)
                    val statusText = vm.statusLabel(g.status)
                    // Hoàn thành = xanh lá, huỷ = đỏ, còn lại theo chữ như `StatusCell` (WEB-PARITY §4, vòng 7).
                    AppTag(statusText, kind = OrderRules.orderKind(g.status, statusText))
                }
                KeyValue("Trạng thái chỗ", g.seatHoldStatus.orEmpty())
                val deadline = OrderRules.parseDateTime(g.deadline)
                // Đơn đã có giao dịch thanh toán thì không hiện hạn (đỏ khi đã qua dễ hiểu nhầm là chưa trả — dogfood meta vòng 4).
                val open = g.status?.trim() !in setOf(OrderRules.ORDER_DONE, OrderRules.ORDER_CANCELLED)
                if (deadline != null && payments?.isEmpty() == true && open) {
                    KeyValue(
                        "Hạn thanh toán",
                        OrderRules.dateTime(g.deadline),
                        valueColor = if (deadline.isBefore(LocalDateTime.now())) AppColors.Danger else AppColors.Text
                    )
                }
                KeyValue("Ngày đặt", OrderRules.date(g.bookedAt))
                KeyValue("Đặt bởi", g.bookedBy.orEmpty())
                val handler = g.handledBy?.takeIf { it.isNotBlank() } ?: g.assignName?.takeIf { it.isNotBlank() } ?: "Chưa giao"
                KeyValue("Xử lý", handler, hint = if (handler == "Chưa giao") "Chưa giao" else null)
            }
        }

        // Nút theo điều kiện.
        // Đơn đã quá hạn giữ chỗ thì không mời "Thanh toán" (S16 báo hết hạn) — nói rõ thay vì ẩn lặng (vòng 7, AC-6).
        val canPayNow = g != null && OrderRules.canPay(g.status, payments != null, payments?.size ?: 0)
        val overdue = g != null && payments != null && OrderRules.overdue(g.status, g.deadline, payments.size)
        val showPay = canPayNow && !overdue
        val showIssue = g != null && ui.guardedAt == null && !ui.issueForbidden &&
            OrderRules.canIssue(canIssue, g.status, (ui.pnrs as? Section.Ready)?.value, guarded = false)
        val showTicket = canTicket && ui.pnrList.any { OrderRules.pnrIssued(it.status) }
        // Hãng chưa / không giữ được chỗ (BE "Chưa giữ chỗ"): nói rõ thay vì để người dùng bấm "Thanh toán" rồi lặp ở S16 (dogfood newbie vòng 8).
        val holdFailed = g != null && g.status?.trim() != OrderRules.ORDER_CANCELLED &&
            g.seatHoldStatus?.contains("Chưa giữ chỗ", ignoreCase = true) == true
        if (holdFailed) {
            Muted("Đơn chưa giữ được chỗ. Nếu vừa đặt, kéo xuống để làm mới sau vài giây; nếu vẫn vậy, liên hệ hỗ trợ 1900 0000.")
        }
        if (showPay) PrimaryButton("Thanh toán", { onPay(vm.orderId) })
        if (canPayNow && overdue) Text("Đơn đã quá hạn thanh toán", fontSize = AppType.Base, color = AppColors.Danger)
        // Chỗ của nút "Xuất vé" / dải kết quả giữ chiều cao cố định: nút đổi thành dải không đẩy nội dung bên dưới tụt 24–51dp
        // (vòng 7, AC-5); phần còn lại đổi mượt bằng animateContentSize.
        val stripVisible = ui.banner != IssueBanner.None ||
            (canIssue && ui.guardedAt != null && ui.pnrList.any { OrderRules.pnrPending(it.status) })
        val reserveIssue = canIssue && g != null && g.status?.trim() != OrderRules.ORDER_CANCELLED &&
            (ui.pnrList.any { OrderRules.pnrPending(it.status) } || stripVisible || ui.issuing)
        if (reserveIssue || showIssue || ui.issuing || stripVisible) {
            Column(
                Modifier.fillMaxWidth().heightIn(min = if (reserveIssue) ISSUE_SLOT_MIN else 0.dp).animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
            ) {
                when {
                    ui.issuing -> PrimaryButton("Xuất vé", {}, loading = true, loadingText = "Đang gửi...")
                    showIssue && showPay -> OutlineButton("Xuất vé", { vm.askIssue(true) }, Modifier.fillMaxWidth())
                    showIssue -> PrimaryButton("Xuất vé", { vm.askIssue(true) })
                }
                IssueStrip(ui, vm, canIssue)
            }
        }
        if (showTicket) OutlineButton("Xem vé điện tử", { onTicket(vm.orderId, contact?.email.orEmpty()) }, Modifier.fillMaxWidth())
        // Thiếu FLIGHT_TICKET: nói rõ vì sao không có nút (dogfood newbie vòng 4 — STAFF tưởng app lỗi).
        val pendingPnr = ui.pnrList.any { OrderRules.pnrPending(it.status) }
        val noRight = (!canIssue && pendingPnr) || (!canTicket && !pendingPnr && ui.pnrList.isNotEmpty())
        if (g != null && g.status?.trim() != OrderRules.ORDER_CANCELLED && noRight) {
            Muted(
                if (!canIssue && pendingPnr) {
                    "Bạn không có quyền xuất vé — liên hệ quản lý đại lý để xuất hoặc gửi vé cho khách."
                } else {
                    "Bạn không có quyền xem vé điện tử — liên hệ quản lý đại lý để gửi vé cho khách."
                }
            )
        }

        // Đặt chỗ (PNR).
        SectionCard("Đặt chỗ (PNR)", ui.pnrs, vm::retry, hint = "PNR") { list ->
            if (list.isEmpty()) {
                // Web (so 2026-10-02, đơn 102595): đơn huỷ chưa có PNR nói "Đơn đã hủy trước khi phát sinh dữ liệu đặt chỗ".
                if (g?.status?.trim() == OrderRules.ORDER_CANCELLED) {
                    Text(
                        "Đơn đã hủy trước khi phát sinh dữ liệu đặt chỗ.",
                        fontSize = AppType.Base,
                        color = AppColors.Danger
                    )
                } else {
                    Muted("Đơn chưa có đặt chỗ.")
                }
            }
            list.forEachIndexed { i, p ->
                if (i > 0) HorizontalDivider(color = AppColors.Divider)
                PnrRow(
                    p,
                    ui.bookings[p.pnrNumber],
                    vm,
                    canTicket,
                    onMessage,
                    onOpenPnr?.let { open -> { open(vm.orderId, p.pnrNumber.orEmpty()) } }
                )
            }
        }

        if (!ui.cancelledBeforeBooking) {
            SectionCard("Hành trình", ui.itinerary, vm::retry) { segs ->
                if (segs.isEmpty()) Muted("Chưa có chặng bay.")
                segs.forEachIndexed { i, s ->
                    if (i > 0) HorizontalDivider(color = AppColors.Divider)
                    Text(
                        "${s.airlineCode.orEmpty()}${s.flightNumber.orEmpty().removePrefix(
                            s.airlineCode.orEmpty()
                        )} · ${s.depAirport.orEmpty()} → ${s.arrAirport.orEmpty()}",
                        fontSize = AppType.Base,
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.Text
                    )
                    Muted("${OrderRules.dateTime(s.depDateTime)} – ${OrderRules.time(s.arrDateTime)}")
                    val terminals = listOfNotNull(
                        s.depTerminal?.takeIf { it.isNotBlank() }?.let { "Nhà ga đi $it" },
                        s.arrTerminal?.takeIf { it.isNotBlank() }?.let { "nhà ga đến $it".capitalizeFirst() },
                    )
                    val klass = listOfNotNull(
                        s.cabin,
                        s.ticketClass
                    ).filter { it.isNotBlank() }.joinToString(" / ").ifBlank { null }?.let { "Hạng $it" }
                    if (terminals.isNotEmpty()) Muted(terminals.joinToString(" · "))
                    // Mã hạng (L1DLX, E…) là thuật ngữ hãng bay: ⓘ giải nghĩa cạnh dòng (vòng 8, AC-4).
                    if (klass != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Muted(klass)
                            InfoHint("Hạng vé / hạng đặt chỗ")
                        }
                    }
                }
            }
        }

        // Mặt booking (GDS) của từng đặt chỗ — khối web `BookingTerminalCard`; không có chữ thì không dựng khối.
        ui.pnrList.forEach { pnr ->
            val face = (ui.bookings[pnr.pnrNumber] as? Section.Ready)?.value?.bookingImage
            if (!face.isNullOrBlank()) {
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle(if (ui.pnrList.size > 1) "Mặt booking ${pnr.pnrNumber.orEmpty()}" else "Mặt booking")
                        InfoHint("Mặt booking")
                    }
                    GdsText(face)
                }
            }
        }

        SectionCard("Hành khách", ui.passengers, vm::retry) { list ->
            if (list.isEmpty()) Muted("Chưa có hành khách.")
            list.forEachIndexed { i, p ->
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
                        p.birthday?.let { "Sinh ${OrderRules.date(it)}" },
                    ).filter { !it.isNullOrBlank() }.joinToString(" · ")
                )
                val bag = OrderRules.freeBaggage(ui.readyBookings, p.index)
                if (bag.isNotEmpty()) Muted("Hành lý ký gửi: ${bag.joinToString(", ")}")
                p.documentNumber?.takeIf { it.isNotBlank() }?.let { doc ->
                    Muted(
                        listOfNotNull(
                            p.documentType?.takeIf { it.isNotBlank() } ?: "Giấy tờ",
                            doc,
                            p.nationality?.takeIf { it.isNotBlank() },
                            p.documentExpired?.let { "hết hạn ${OrderRules.date(it)}" }
                        ).joinToString(" · ")
                    )
                }
            }
        }

        val svc = (ui.services as? Section.Ready)?.value
        if (ui.services !is Section.Ready || svc?.items?.isNotEmpty() == true) {
            SectionCard("Dịch vụ / hành lý", ui.services, vm::retry) { s ->
                val names = s.addonTypes.associate { it.code.orEmpty() to it.name.orEmpty() }
                s.items.forEach { item ->
                    KeyValue(
                        item.travellerName.orEmpty() + " · " +
                            (names[item.addonType]?.takeIf { it.isNotBlank() } ?: item.addonType.orEmpty()),
                        listOfNotNull(
                            item.detail?.takeIf { it.isNotBlank() },
                            Money.format(item.price, item.currencyOrigin)
                        ).joinToString(" · ")
                    )
                }
            }
        }

        SectionCard("Liên hệ", ui.contact, vm::retry) { c ->
            val uri = LocalUriHandler.current
            KeyValue("Họ tên", c.fullName.orEmpty())
            val phone = OrderRules.contactPhone(c.dialCode, c.phone)
            LinkValueRow("Điện thoại", phone, {
                runCatching { uri.openUri("tel:" + phone.filter { it.isDigit() || it == '+' }) }
            })
            c.phone2?.takeIf { it.isNotBlank() }?.let { KeyValue("SĐT phụ", it) }
            val mail = c.email.orEmpty()
            LinkValueRow("Email", mail, { runCatching { uri.openUri("mailto:$mail") } })
            // "Đối tác" của web (`AgentContactCard`): mã đại lý của booking.
            ui.readyBookings.firstNotNullOfOrNull { it.agency?.takeIf { a -> a.isNotBlank() } }?.let {
                HorizontalDivider(color = AppColors.Divider)
                KeyValue("Mã đại lý", it)
            }
        }

        // Đơn huỷ trước khi có đặt chỗ: web chỉ ghi một câu ở mục đặt chỗ, không dựng giá (vòng 8 AC-1).
        if (!ui.cancelledBeforeBooking) {
            SectionCard("Chi tiết giá", ui.price, vm::retry) { p ->
                val loadingBookings = ui.pnrList.any { !it.pnrNumber.isNullOrBlank() && ui.bookings[it.pnrNumber] is Section.Loading } ||
                    (ui.pnrList.isNotEmpty() && ui.bookings.isEmpty())
                val priced = ui.pnrList.mapNotNull { pnr ->
                    (ui.bookings[pnr.pnrNumber] as? Section.Ready)?.value?.let(OrderRules::bookingPrice)?.let { pnr to it }
                }
                when {
                    loadingBookings -> {
                        SkeletonBox(Modifier.fillMaxWidth(0.6f).height(16.dp))
                        SkeletonBox(Modifier.fillMaxWidth().height(16.dp))
                    }
                    // Giá theo từng booking như web (`BookingDetailView`): Giá vé = tổng BasePrice, Thuế & phí, Tổng + tiền tệ của booking.
                    priced.isNotEmpty() -> {
                        priced.forEachIndexed { i, (pnr, bp) ->
                            if (priced.size > 1) {
                                if (i > 0) HorizontalDivider(color = AppColors.Divider)
                                Text(
                                    "PNR ${pnr.pnrNumber.orEmpty()}",
                                    fontSize = AppType.Base,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AppColors.Text
                                )
                            }
                            PriceTable(
                                listOf(
                                    PriceLine("Giá vé", Money.format(bp.ticket, bp.currency)),
                                    PriceLine("Thuế và phí", Money.format(bp.taxAndFee, bp.currency)),
                                ),
                                "Tổng tiền",
                                Money.format(bp.total, bp.currency),
                            )
                        }
                        if (p.addonPrice != 0.0 || p.promoAmount != 0.0) {
                            HorizontalDivider(color = AppColors.Divider)
                            PriceTable(
                                listOfNotNull(
                                    PriceLine("Dịch vụ cộng thêm", Money.format(p.addonPrice, p.currency)).takeIf { p.addonPrice != 0.0 },
                                    PriceLine("Khuyến mãi", Money.format(-kotlin.math.abs(p.promoAmount), p.currency), negative = true)
                                        .takeIf { p.promoAmount != 0.0 },
                                ),
                                "Tổng đơn",
                                Money.format(p.totalPrice, p.currency),
                            )
                        }
                    }
                    // Chưa có / không tải được chi tiết đặt chỗ: rơi về bảng giá của đơn.
                    else -> PriceTable(
                        listOf(
                            PriceLine("Giá vé", Money.format(p.ticketPrice, p.currency)),
                            PriceLine("Thuế và phí", Money.format(p.taxAndFee, p.currency)),
                            PriceLine("Dịch vụ cộng thêm", Money.format(p.addonPrice, p.currency)),
                            PriceLine(
                                "Khuyến mãi",
                                Money.format(-kotlin.math.abs(p.promoAmount), p.currency),
                                negative = p.promoAmount != 0.0
                            ),
                        ),
                        "Tổng tiền",
                        Money.format(p.totalPrice, p.currency),
                    )
                }
            }
        }

        SectionCard("Thanh toán", ui.payments, vm::retry) { list ->
            if (list.isEmpty()) Muted("Chưa có giao dịch thanh toán")
            list.forEachIndexed { i, p ->
                if (i > 0) HorizontalDivider(color = AppColors.Divider)
                KeyValue(
                    listOfNotNull(p.methodName, p.bankName).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Thanh toán" },
                    Money.format(p.totalOrigin.takeIf { it != 0.0 } ?: (p.amountOrigin + p.feeOrigin), p.currencyOrigin)
                )
                Muted(
                    listOfNotNull(
                        p.feeOrigin.takeIf { it != 0.0 }?.let { "Phí ${Money.format(it, p.currencyOrigin)}" },
                        p.userName?.takeIf { it.isNotBlank() },
                        OrderRules.dateTime(p.timeUpdate)
                    ).joinToString(" · ")
                )
            }
        }
        Box(Modifier.height(AppSpace.Md))
    }
}

@Composable
private fun IssueStrip(ui: OrderDetailUi, vm: OrderDetailViewModel, canIssue: Boolean) {
    when (val b = ui.banner) {
        // Mọi PNR đã về trạng thái cuối thì dòng khoá thừa (dogfood rushed vòng 4).
        IssueBanner.None -> ui.guardedAt?.takeIf { canIssue && ui.pnrList.any { p -> OrderRules.pnrPending(p.status) } }?.let {
            Muted("Lệnh xuất vé đã gửi (hoặc thử gửi) lúc $it. Nếu đặt chỗ vẫn chưa xuất, nút Xuất vé mở lại lúc ${ui.guardUntil}.")
        }
        IssueBanner.Tracking -> NoticeBanner("Đang xuất vé…", message = "Hệ thống đang gửi lệnh xuất tới hãng. Màn hình tự cập nhật.")
        IssueBanner.Issued -> NoticeBanner(
            "Vé đã được xuất",
            message = "Mọi đặt chỗ của đơn đã chuyển sang trạng thái đã xuất.",
            glyph = "✓"
        )
        is IssueBanner.SomeFailed -> NoticeBanner("Một số đặt chỗ không xuất được", message = b.text, warning = true)
        // Việc chưa thất bại → biến thể thông tin của C22, không tô đỏ (dogfood edge / picky vòng 4).
        IssueBanner.StillRunning -> NoticeBanner(
            "Hệ thống vẫn đang xuất vé",
            message = "Hãng chưa trả kết quả sau 2 phút — tải lại sau ít phút.",
        ) { LinkButton("Tải lại trạng thái", vm::reloadPnrs) }
        IssueBanner.Uncertain -> NoticeBanner(
            "Chưa rõ lệnh xuất vé đã được gửi hay chưa",
            message = "Tải lại trạng thái đặt chỗ trước khi thử lại. Nút Xuất vé mở lại lúc ${ui.guardUntil} nếu đặt chỗ vẫn chưa xuất.",
            warning = true
        ) { LinkButton("Tải lại trạng thái", vm::reloadPnrs) }
        is IssueBanner.Error -> NoticeBanner("Không xuất được vé", message = b.message, warning = true)
    }
}

@Composable
private fun PnrRow(
    p: BookingContentDto,
    booking: Section<BookingDetailDto>?,
    vm: OrderDetailViewModel,
    canTicket: Boolean,
    onMessage: (String) -> Unit,
    onOpenPnr: (() -> Unit)?,
) {
    val clipboard = LocalClipboardManager.current
    Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val code = p.pnrNumber.orEmpty().ifBlank { "—" }
            if (onOpenPnr != null && !p.pnrNumber.isNullOrBlank()) {
                // Chạm mã PNR → chi tiết đặt chỗ S25 (vòng 7, AC-6).
                Text(
                    code,
                    Modifier.heightIn(
                        min = AppShape.ControlHeight
                    ).clickable(role = Role.Button, onClickLabel = "Xem đặt chỗ", onClick = onOpenPnr)
                        .wrapContentHeight(Alignment.CenterVertically),
                    fontSize = AppType.Lg,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.Primary,
                )
            } else {
                Text(code, fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
            }
            if (!p.pnrNumber.isNullOrBlank()) {
                LinkButton("Sao chép", {
                    clipboard.setText(AnnotatedString(p.pnrNumber))
                    onMessage("Đã sao chép mã PNR: ${p.pnrNumber}")
                })
            }
            Box(Modifier.weight(1f))
            val label = vm.pnrLabel(p.status)
            // Đã void (mã 2) có nút ⓘ giải nghĩa; màu theo mã: đã xuất xanh lá · giữ chỗ cam · void xám · huỷ đỏ · hoàn thông tin.
            if (p.status?.trim() == "2" || label.contains("void", ignoreCase = true)) InfoHint("Void vé")
            AppTag(label, kind = OrderRules.pnrKind(p.status, label))
        }
        Muted(
            listOfNotNull(
                OrderRules.wayType(p.wayType).ifBlank { null },
                // Tiền theo web: `TotalPrice` của booking (VND), không phải `Currency` tiền gốc của hãng (JPY) ở `booking-content`.
                // Đang tải → chưa hiện số (tránh nháy sai); tải lỗi → rơi về số của `booking-content`.
                when (booking) {
                    null, Section.Loading -> null
                    is Section.Ready -> booking.value.totalPrice?.let { Money.format(it.amount, it.currency) }
                    else -> Money.format(p.totalPrice, p.currency)
                },
                p.issuedBy?.takeIf { it.isNotBlank() && OrderRules.pnrIssued(p.status) }?.let { "Xuất bởi: $it" },
            ).joinToString(" · ")
        )
        if (canTicket && !p.pnrNumber.isNullOrBlank()) LinkButton("Lấy lại PNR", { vm.openRetrieve(p) })
    }
}

/** S23 Lấy lại PNR (tấm trượt) — chỉ đọc từ hãng (AC-6). */
@Composable
private fun RetrievePnrSheet(sheet: RetrieveSheet, vm: OrderDetailViewModel, onMessage: (String) -> Unit) {
    val clipboard = LocalClipboardManager.current
    AppBottomSheet(
        title = "Lấy lại PNR ${sheet.pnr.pnrNumber.orEmpty()}",
        onDismiss = { vm.openRetrieve(null) },
        footer = {
            val ready = sheet.state as? RetrieveState.Ready
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                if (ready != null) {
                    OutlineButton("Sao chép", {
                        val text = (if (sheet.showNew) ready.data.new else ready.data.old)?.booking.orEmpty()
                        clipboard.setText(AnnotatedString(text))
                        onMessage("Đã sao chép mặt booking")
                    }, Modifier.weight(1f))
                }
                PrimaryButton("Đóng", { vm.openRetrieve(null) }, Modifier.weight(1f))
            }
        },
    ) {
        when (val st = sheet.state) {
            RetrieveState.Loading -> {
                Muted("Đang lấy dữ liệu từ hãng...")
                SkeletonBox(Modifier.fillMaxWidth().height(20.dp))
                SkeletonBox(Modifier.fillMaxWidth().height(96.dp))
            }
            is RetrieveState.Failed -> {
                com.example.b2b.core.designsystem.InlineError(st.message)
                // 403: thử lại vô ích (dogfood breaker vòng 4).
                if (!st.forbidden) LinkButton("Thử lại", { vm.retryRetrieve() })
            }
            is RetrieveState.Ready -> {
                val d = st.data
                // Chỉ báo khi giờ / chặng / số hiệu đổi — cờ của BE dương tính giả khi chỉ khác chữ mặt booking (vòng 8 AC-1).
                val changed = OrderRules.scheduleChanged(d.hasScheduleChange, d.old?.booking, d.new?.booking)
                AppTag(
                    if (changed) "Có thay đổi lịch bay" else "Không có thay đổi lịch bay",
                    kind = if (changed) TagKind.Pending else TagKind.Success,
                )
                KeyValue("Hạn giữ chỗ cũ", OrderRules.dateTime(d.old?.timeLimit))
                KeyValue("Hạn giữ chỗ mới", OrderRules.dateTime(d.new?.timeLimit))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Muted("Mặt booking")
                    InfoHint("Mặt booking")
                }
                AppTabs(listOf("Mặt booking mới", "Mặt booking cũ"), if (sheet.showNew) 0 else 1, { vm.retrieveTab(it == 0) })
                GdsText((if (sheet.showNew) d.new else d.old)?.booking.orEmpty())
            }
        }
        Box(Modifier.height(AppSpace.Sm))
    }
}

/** Chiều cao tối thiểu giữ chỗ cho nút "Xuất vé" / dải kết quả xuất vé (AC-5: không đẩy nội dung tụt). */
private val ISSUE_SLOT_MIN = 72.dp
