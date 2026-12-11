@file:Suppress("ktlint:standard:max-line-length")

package com.example.b2b.feature.booking.confirm

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.ServerErrorPanel
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.StatePanel
import com.example.b2b.core.model.Money
import com.example.b2b.core.model.OrderLabels
import com.example.b2b.core.model.VnDate
import com.example.b2b.feature.booking.data.OrderInfoDto
import com.example.b2b.feature.booking.data.OrderLegDto
import com.example.b2b.feature.booking.ui.Wb
import com.example.b2b.feature.booking.ui.WbAirlineMark
import com.example.b2b.feature.booking.ui.WbBannerIcon
import com.example.b2b.feature.booking.ui.WbButton
import com.example.b2b.feature.booking.ui.WbError
import com.example.b2b.feature.booking.ui.WbInput
import com.example.b2b.feature.booking.ui.WbPageMint
import com.example.b2b.feature.booking.ui.WbPlainCard
import com.example.b2b.feature.booking.ui.WbPlainRow
import com.example.b2b.feature.booking.ui.WbStep
import com.example.b2b.feature.booking.ui.WbStepHeader
import com.example.b2b.feature.booking.ui.WbStepState
import com.example.b2b.feature.booking.ui.WbTeal
import com.example.b2b.feature.booking.ui.displayDateTime
import com.example.b2b.feature.booking.ui.skipOnNext
import com.example.b2b.feature.booking.ui.splitDateTime
import com.example.b2b.feature.booking.ui.wbDuration

/** S18 Xác nhận đơn + tấm S19 (AC-7). [canTicket] = `FLIGHT_TICKET` `canView`. Bố cục theo `ConfirmationPage.tsx` nhánh mobile. */
@Composable
fun ConfirmationScreen(
    vm: ConfirmationViewModel,
    canTicket: Boolean,
    onHome: () -> Unit,
    onPay: (Long) -> Unit,
    onTicket: (orderId: Long, contactEmail: String) -> Unit,
    onMessage: (String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(vm) { vm.messages.collect(onMessage) }
    // Quay lại từ S16 / S20 → luôn đọc lại trạng thái đơn.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (ui.load is OrderLoad.Ready) vm.load() }

    Column(Modifier.fillMaxSize().background(WbPageMint)) { // web: bg-[#F6F9FA]
        AppTopBar("Xác nhận đơn", "‹", "Về trang chủ", onHome)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                when (val l = ui.load) {
                    OrderLoad.Loading -> Column {
                        ConfirmStepHeader()
                        // web: 5 khối xám `animate-pulse rounded-xl bg-gray-100` (200 / 64 / 192 / 128 / 128), đệm `px-4 py-6`, cách 16
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            SkeletonBox(Modifier.fillMaxWidth().height(200.dp))
                            SkeletonBox(Modifier.fillMaxWidth().height(64.dp))
                            SkeletonBox(Modifier.fillMaxWidth().height(192.dp))
                            SkeletonBox(Modifier.fillMaxWidth().height(128.dp))
                        }
                    }
                    // Mất mạng và lỗi máy chủ hai khuôn khác nhau — 5xx không bao giờ bảo "kiểm tra mạng" (AC-6).
                    OrderLoad.Failed -> NetworkErrorPanel(onRetry = vm::load, title = "Không thể tải thông tin đơn hàng")
                    OrderLoad.ServerError -> ServerErrorPanel(onRetry = vm::load, title = "Không thể tải thông tin đơn hàng")
                    is OrderLoad.Forbidden -> ForbiddenPanel(onBack = onHome, functionCode = l.functionCode)
                    OrderLoad.NotFound -> StatePanel(
                        "○",
                        "Không tìm thấy đơn hàng",
                        "Đơn DH${vm.orderId} không tồn tại hoặc không thuộc đại lý của bạn.",
                        "Về trang chủ",
                        onHome
                    )
                    is OrderLoad.Ready -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        ConfirmStepHeader()
                        if (ui.refreshError) {
                            ErrorStrip(
                                "Không cập nhật được trạng thái đơn.",
                                "Thử lại",
                                vm::load,
                                Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp),
                            )
                        }
                        Body(
                            l.order,
                            vm.orderId,
                            canTicket,
                            onHome,
                            { onPay(vm.orderId) },
                            { onTicket(vm.orderId, l.order.contact?.email.orEmpty()) },
                            { vm.openInvoice(true) },
                            vm::load,
                            ui.holdPolling,
                        )
                    }
                }
            }
        }
    }

    if (ui.invoiceOpen) InvoiceSheet(ui, vm)
}

/** web: dải đầu trang 3 bước — ✓ Chi tiết chuyến đi · ✓ Thanh toán · 3 Xác nhận; đường tiến độ teal 83 %. */
@Composable
private fun ConfirmStepHeader() {
    WbStepHeader(
        listOf(
            WbStep("Chi tiết chuyến đi", WbStepState.Done, "✓"),
            WbStep("Thanh toán", WbStepState.Done, "✓"),
            WbStep("Xác nhận", WbStepState.Active, "3"),
        ),
        doneFraction = 0.83f,
    )
}

@Composable
private fun Body(
    o: OrderInfoDto,
    orderId: Long,
    canTicket: Boolean,
    onHome: () -> Unit,
    onPay: () -> Unit,
    onTicket: () -> Unit,
    onInvoice: () -> Unit,
    onReload: () -> Unit,
    holdPolling: Boolean,
) {
    val s = o.order
    val cur = o.price?.currency ?: "VND"
    val banner = ConfirmationRules.banner(s?.seatStatus, holdPolling)
    val paid = OrderLabels.isPaid(s?.paymentStatus)
    // web: nội dung `container px-4 py-8` — dải trạng thái, rồi `mt-6` các khối cách nhau `gap-4`
    Column(Modifier.padding(horizontal = 16.dp).padding(top = 32.dp, bottom = 32.dp)) {
        StatusBanner(banner, orderId, s?.timeLimit, paid, s?.seatStatus, onReload)

        Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            WbPlainCard("Thông tin đặt vé") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    WbPlainRow("Mã đặt chỗ (PNR)", s?.reservationCode?.takeIf { it.isNotBlank() } ?: "—", trailing = { InfoHint("PNR") })
                    WbPlainRow("Ngày đặt", displayDateTime(s?.orderDate))
                    WbPlainRow("Trạng thái chỗ", OrderLabels.seatStatus(s?.seatStatus))
                    WbPlainRow("Phương thức thanh toán", OrderLabels.paymentMethod(s?.paymentMethod))
                    val hasPayDate = !s?.paymentDate.isNullOrBlank()
                    WbPlainRow("Trạng thái thanh toán", OrderLabels.paymentStatus(s?.paymentStatus), last = !hasPayDate)
                    if (hasPayDate) WbPlainRow("Ngày thanh toán", displayDateTime(s?.paymentDate), last = true)
                }
            }

            if (o.items.isNotEmpty()) {
                WbPlainCard("Thông tin chuyến bay") {
                    Column(
                        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        o.items.sortedBy { it.wayIndex }.forEach { OrderFlight(it) }
                    }
                }
            }

            if (o.passengers.isNotEmpty()) {
                WbPlainCard("Thông tin hành khách") {
                    val seen = mutableMapOf<String, Int>()
                    o.passengers.forEachIndexed { i, p ->
                        val type = p.type?.uppercase().orEmpty()
                        val idx = (seen[type] ?: 0) + 1
                        seen[type] = idx
                        val name = p.fullName?.takeIf { it.isNotBlank() } ?: listOfNotNull(p.lastName, p.firstName).joinToString(" ")
                        val birth = splitDateTime(p.birthday).first?.let { VnDate.ddMMyyyy(it) }
                        val gender = when (p.gender) {
                            "M" -> "Nam"
                            "F" -> "Nữ"
                            "Mr" -> "Ông"
                            "Mrs" -> "Bà"
                            "Ms" -> "Cô"
                            "Mstr" -> "Cậu"
                            "Miss" -> "Bé gái"
                            else -> p.gender.orEmpty()
                        }
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Wb(
                                "${OrderLabels.paxType(p.type)} $idx".uppercase(),
                                12f,
                                FontWeight.SemiBold,
                                WbTeal,
                                modifier = Modifier.padding(bottom = 4.dp),
                            )
                            Wb("$gender $name".trim(), 14f, FontWeight.SemiBold, Color(0xFF1F2937))
                            if (birth != null) {
                                Wb(
                                    "Ngày sinh: $birth",
                                    12f,
                                    color = Color(0xFF6B7280),
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                            p.documentNumber?.takeIf { it.isNotBlank() }?.let {
                                val kind = if (p.documentType.equals("Passport", true)) "Hộ chiếu" else "CMND/CCCD"
                                Wb("$kind: $it", 12f, color = Color(0xFF6B7280), modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                        if (i < o.passengers.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF3F4F6)))
                    }
                }
            }

            if (o.baggages.isNotEmpty()) {
                WbPlainCard("Hành lý") {
                    val groups = o.baggages.groupBy { "${it.depAirport}-${it.arrAirport}" }
                    groups.entries.forEachIndexed { gi, (route, items) ->
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Wb(
                                "Chặng: ${route.replace("-", " → ")}",
                                12f,
                                FontWeight.SemiBold,
                                WbTeal,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items.forEach { b ->
                                    val w = b.weight?.takeIf { it.isNotBlank() }?.let {
                                        if (it.all(
                                                Char::isDigit
                                            )
                                        ) {
                                            "$it KG"
                                        } else {
                                            it
                                        }
                                    }.orEmpty()
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Wb("Hành lý ký gửi: $w", 14f, color = Color(0xFF374151), modifier = Modifier.weight(1f))
                                        if (b.price > 0) Wb(Money.format(b.price, cur), 14f, FontWeight.Medium, Color(0xFF1F2937))
                                    }
                                }
                            }
                        }
                        if (gi < groups.size - 1) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF3F4F6)))
                    }
                }
            }

            o.contact?.let { c ->
                WbPlainCard("Thông tin liên hệ") {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        WbPlainRow("Họ tên", c.fullName.orEmpty())
                        WbPlainRow("Điện thoại", ConfirmationViewModel.cleanPhone(c.phone))
                        WbPlainRow("Email", c.email.orEmpty(), last = true)
                    }
                }
            }

            o.price?.let { p ->
                var total = 0.0
                val rows = mutableListOf<Triple<String, String, Boolean>>()
                p.items.filter { it.number > 0 }.forEach {
                    val v = (it.basePrice + it.taxAndFee + it.serviceFee - it.discount) * it.number
                    total += v
                    rows += Triple("Giá vé (${OrderLabels.paxType(it.paxType)} x${it.number})", Money.format(v, cur), false)
                }
                if (p.baggagePrice > 0) {
                    total += p.baggagePrice
                    rows += Triple("Hành lý", Money.format(p.baggagePrice, cur), false)
                }
                if (p.totalDiscount > 0) {
                    total -= p.totalDiscount
                    rows += Triple("Giảm giá", Money.format(-p.totalDiscount, cur), false)
                }
                if (p.paymentFee > 0) {
                    total += p.paymentFee
                    rows += Triple("Phí thanh toán", Money.format(p.paymentFee, cur), false)
                }
                WbPlainCard("Chi tiết giá") {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        rows.forEach { (label, value, _) -> WbPlainRow(label, value, valueWeight = FontWeight.Normal) }
                        WbPlainRow(
                            "Tổng thanh toán",
                            Money.format(total, cur),
                            last = true,
                            valueColor = Color(0xFFF97316),
                            valueWeight = FontWeight.Bold,
                            labelColor = Color(0xFFF97316),
                            labelWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            o.invoice?.takeIf { !it.taxName.isNullOrBlank() }?.let { inv ->
                WbPlainCard("Thông tin hóa đơn") {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        val list = buildList {
                            add("Quốc gia" to (COUNTRIES[inv.taxCountry] ?: inv.taxCountry.orEmpty()))
                            add("Tên công ty" to inv.taxName.orEmpty())
                            add("Mã số thuế" to inv.taxNumber.orEmpty())
                            add("Địa chỉ" to inv.taxAddress.orEmpty())
                            add("Phương thức nhận" to if (inv.receiveBy == "address") "Địa chỉ" else "Email")
                            if (inv.receiveBy == "address") {
                                add("Người nhận" to inv.fullName.orEmpty())
                                add("Điện thoại" to inv.phone.orEmpty())
                                add("Địa chỉ nhận" to inv.address.orEmpty())
                            } else {
                                add("Email nhận" to inv.email.orEmpty())
                            }
                        }.filter { it.second.isNotBlank() }
                        list.forEachIndexed { i, (l, v) -> WbPlainRow(l, v, last = i == list.lastIndex) }
                    }
                }
            }

            // web `ConfirmationActions`: `flex-col gap-3 px-4 pb-6 pt-2` — nút cao ~46, bo 12, chữ 14 / bold
            Column(Modifier.fillMaxWidth().padding(top = 0.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (ConfirmationRules.canPay(o)) {
                    WbButton(
                        "Thanh toán ngay",
                        onPay,
                        Modifier.fillMaxWidth(),
                        height = 46.dp,
                        size = 14f,
                        container = Color(0xFFF97316),
                        weight = FontWeight.Bold
                    )
                }
                if (canTicket && banner != Banner.FAILED) {
                    // app thêm (web "In vé / Tải vé" mô phỏng): cùng kiểu nút viền teal 2px của "In vé"
                    WbOutlineButton("Xem vé điện tử", onTicket, WbTeal, WbTeal, 2.dp)
                }
                if (ConfirmationRules.canInvoice(o)) {
                    WbOutlineButton("Yêu cầu hóa đơn", onInvoice, Color(0xFF374151), Color(0xFFD1D5DB), 1.dp, height = 46.dp)
                }
                if (banner == Banner.FAILED) {
                    // Web: `<a href="tel:1900 0000">` — chạm để gọi (vòng 8, rà UX luồng đặt đơn).
                    val uri = androidx.compose.ui.platform.LocalUriHandler.current
                    Box(
                        Modifier.fillMaxWidth().height(46.dp).background(Color(0xFFFEF2F2), RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFFFECACA), RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button, onClickLabel = "Gọi hotline 1900 0000") {
                                runCatching { uri.openUri("tel:1900 0000") }
                            },
                        contentAlignment = Alignment.Center,
                    ) { Wb("Liên hệ hỗ trợ: 1900 0000", 14f, FontWeight.Bold, Color(0xFFDC2626)) }
                }
                WbOutlineButton(
                    "Về trang chủ",
                    onHome,
                    Color(0xFF4B5563),
                    Color(0xFFE5E7EB),
                    1.dp,
                    weight = FontWeight.SemiBold,
                    height = 44.dp
                )
            }
        }
    }
}

@Composable
private fun WbOutlineButton(
    text: String,
    onClick: () -> Unit,
    ink: Color,
    line: Color,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp = 46.dp,
    weight: FontWeight = FontWeight.Bold,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.fillMaxWidth().height(height).background(Color.White, shape).border(width, line, shape).clip(shape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Wb(text, 14f, weight, ink) }
}

/** web `OrderStatusBanner`: cột giữa, `py-6 gap-3` — hình 150, tiêu đề 18 / bold, "Mã đặt vé: DH…" 16 / 500 (mã cam), ghi chú 14. */
@Composable
private fun StatusBanner(banner: Banner, orderId: Long, timeLimit: String?, paid: Boolean, seatStatus: String?, onReload: () -> Unit) {
    val ok = banner == Banner.SUCCESS || banner == Banner.ISSUED
    val title = when (banner) {
        Banner.SUCCESS -> "Đặt vé thành công"
        Banner.ISSUED -> "Vé đã được xuất"
        Banner.FAILED -> "Đặt vé thất bại"
        Banner.PROCESSING -> "Đơn đang được xử lý"
    }
    val titleColor = when (banner) {
        Banner.FAILED -> AppColors.Danger
        Banner.PROCESSING -> Color(0xFF3A3A3A)
        else -> AppColors.Success
    }
    val note = when (banner) {
        // Đã trả nhưng chưa xuất vé: nói rõ vé chưa có (dogfood newbie vòng 3).
        Banner.SUCCESS -> if (paid) "Đơn đã thanh toán. Vé điện tử có sau khi đơn được xuất vé." else null
        Banner.ISSUED -> "Cảm ơn bạn đã tin tưởng sử dụng dịch vụ của chúng tôi."
        Banner.FAILED -> "Rất tiếc, đã có lỗi xảy ra. Vui lòng liên hệ bộ phận hỗ trợ."
        Banner.PROCESSING -> "Trạng thái: ${OrderLabels.seatStatus(seatStatus)}"
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        WbBannerIcon(banner == Banner.FAILED, banner == Banner.ISSUED, ok)
        Wb(title, 18f, FontWeight.Bold, titleColor, align = TextAlign.Center, lineHeight = 24f, modifier = Modifier.semantics { heading() })
        Row {
            Wb("Mã đặt vé: ", 16f, FontWeight.Medium, Color(0xFF1F2937))
            Wb("DH$orderId", 16f, FontWeight.Medium, Color(0xFFF97316))
        }
        if (banner == Banner.SUCCESS && !paid && !timeLimit.isNullOrBlank()) {
            Row {
                Wb("Thời hạn thanh toán: ", 16f, FontWeight.Medium, Color(0xFF1F2937))
                Wb(displayDateTime(timeLimit), 16f, FontWeight.SemiBold, Color(0xFFF97316))
            }
        }
        if (note != null) Wb(note, 14f, FontWeight.Medium, Color(0xFF1F2937), align = TextAlign.Center)
        Wb("Hãy liên hệ hotline DemoTravel nếu bạn cần hỗ trợ.", 14f, color = Color(0xFF4B5563), align = TextAlign.Center)
        if (banner == Banner.PROCESSING) {
            Box(Modifier.clickable(role = Role.Button, onClick = onReload).heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                Wb("Tải lại", 14f, FontWeight.SemiBold, WbTeal)
            }
        }
    }
}

/** web `FlightItemCard`: viền gray-200 bo 12; đầu nền gray-50 (icon + "Chiều đi" teal + "HAN → SGN" bold); hãng + giờ; chip hạng / hành lý. */
@Composable
private fun OrderFlight(l: OrderLegDto) {
    val shape = RoundedCornerShape(12.dp)
    val (depDate, dep) = splitDateTime(l.depDateTime?.replace('T', ' '))
    val (arrDate, arr) = splitDateTime(l.arrDateTime?.replace('T', ' '))
    val direct = l.segments.size <= 1
    val flightNo = l.segments.firstOrNull()?.let { sg ->
        sg.flightNumber?.takeIf { it.isNotBlank() }?.let { n -> if (n.first().isLetter()) n else (sg.marketingAirline ?: l.airline).orEmpty() + n }
    }
    val minutes = runCatching {
        val a = java.time.LocalDateTime.parse(l.depDateTime!!.take(16).replace(' ', 'T'))
        val b = java.time.LocalDateTime.parse(l.arrDateTime!!.take(16).replace(' ', 'T'))
        java.time.Duration.between(a, b).toMinutes().toInt()
    }.getOrNull()
    Column(Modifier.fillMaxWidth().border(1.dp, Color(0xFFE5E7EB), shape).clip(shape)) {
        Row(
            Modifier.fillMaxWidth().background(Color(0xFFF9FAFB)).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Lucide.Plane, null, tint = WbTeal, modifier = Modifier.size(18.dp).rotate(if (l.wayIndex == 2) 180f else 0f))
            Wb(if (l.wayIndex == 2) "Khứ hồi" else "Chiều đi", 14f, FontWeight.SemiBold, WbTeal)
            Wb(
                "${l.depAirport} → ${l.arrAirport}",
                14f,
                FontWeight.Bold,
                Color(0xFF1F2937),
                modifier = Modifier.weight(1f),
                align = TextAlign.End
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF3F4F6)))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WbAirlineMark(l.airline.orEmpty(), 32.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Wb(dep, 14f, FontWeight.Bold, Color(0xFF1F2937))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Wb(if (direct) "Bay thẳng" else "${l.segments.size - 1} điểm dừng", 10f, color = Color(0xFF9CA3AF), maxLines = 1)
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE5E7EB)))
                    }
                    Wb(arr, 14f, FontWeight.Bold, Color(0xFF1F2937))
                }
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Wb(depDate?.let { VnDate.ddMMyyyy(it) }.orEmpty(), 12f, color = Color(0xFF9CA3AF))
                    Wb(arrDate?.let { VnDate.ddMMyyyy(it) }.orEmpty(), 12f, color = Color(0xFF9CA3AF))
                }
            }
        }
        // chip: số hiệu · thời lượng, hạng (teal), hành lý ký gửi / xách tay (xám) — `px-2 py-0.5 text-xs font-semibold rounded-full`
        androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (direct && flightNo != null) {
                Chip(
                    "$flightNo · ${wbDuration(minutes)}".trimEnd(' ', '·'),
                    Color(0xFF4B5563),
                    Color(0xFFF3F4F6)
                )
            }
            l.cabin?.takeIf { it.isNotBlank() }?.let { Chip(it, WbTeal, Color(0x3386CED9)) }
            l.freeBaggage?.takeIf { it.isNotBlank() }?.let { Chip("Hành lý: $it", Color(0xFF4B5563), Color(0xFFF3F4F6)) }
            l.carryOnBaggage?.takeIf { it.isNotBlank() }?.let { Chip("Xách tay: $it", Color(0xFF4B5563), Color(0xFFF3F4F6)) }
        }
    }
}

@Composable
private fun Chip(text: String, ink: Color, bg: Color) {
    Box(Modifier.background(bg, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Wb(text, 12f, FontWeight.SemiBold, ink, maxLines = 1)
    }
}

/** Giới hạn ô chữ tấm hoá đơn (dogfood breaker vòng 3 — 700 ký tự từng lọt). */
private const val MAX_TEXT = 200

private val COUNTRIES = mapOf("VN" to "Việt Nam", "JP" to "Nhật Bản", "FR" to "Pháp")
private val FLAGS = mapOf("VN" to "🇻🇳", "JP" to "🇯🇵", "FR" to "🇫🇷")

/** web `Field` của drawer hoá đơn: nhãn 14 / 500 gray-700 (+ `*` đỏ sau nhãn), cách ô 4; lỗi 12 / red-500. */
@Composable
private fun InvField(label: String, required: Boolean = false, error: String? = null, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Wb(label, 14f, FontWeight.Medium, Color(0xFF374151))
            if (required) Wb("*", 14f, FontWeight.Medium, AppColors.Danger, modifier = Modifier.padding(start = 2.dp))
        }
        content()
        if (error != null) Wb(error, 12f, color = AppColors.Danger)
    }
}

@Composable
private fun InvInput(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    error: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    lines: Int = 1,
    label: String,
) {
    // web: `rounded-lg border px-3 py-2 text-sm` (border gray-200; focus teal; lỗi red-400) → cao 38
    WbInput(
        value,
        onChange,
        placeholder = placeholder,
        error = error != null,
        keyboardType = keyboardType,
        imeAction = imeAction,
        height = 38.dp,
        focusColor = WbTeal,
        idleBorder = Color(0xFFE5E7EB),
        lines = lines,
        description = label,
    )
}

@Composable
private fun InvoiceSheet(ui: ConfirmationUi, vm: ConfirmationViewModel) {
    val f = ui.invoice
    val e = ui.invoiceErrors
    AppBottomSheet(
        title = "Yêu cầu hóa đơn",
        onDismiss = { vm.openInvoice(false) },
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ui.invoiceError?.let { WbError(it) }
                // web: `flex gap-3`, mỗi nút `py-3 rounded-xl text-sm font-semibold` — Hủy viền gray-200, Xác nhận nền teal
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f)) {
                        WbOutlineButton(
                            "Hủy",
                            { vm.openInvoice(false) },
                            Color(0xFF4B5563),
                            Color(0xFFE5E7EB),
                            1.dp,
                            height = 44.dp,
                            weight = FontWeight.SemiBold
                        )
                    }
                    WbButton(
                        if (ui.invoiceSending) "Đang gửi..." else "Xác nhận",
                        vm::submitInvoice,
                        Modifier.weight(1f),
                        enabled = !ui.invoiceSending,
                        height = 44.dp,
                        size = 14f,
                        container = WbTeal,
                    )
                }
            }
        },
    ) {
        InvField("Quốc gia xuất hóa đơn", required = true) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.skipOnNext()) {
                COUNTRIES.forEach { (code, name) ->
                    val sel = f.country == code
                    val shape = RoundedCornerShape(12.dp)
                    Column(
                        Modifier
                            .weight(1f)
                            .background(if (sel) WbTeal.copy(alpha = 0.1f) else Color.White, shape)
                            .border(2.dp, if (sel) WbTeal else Color(0xFFE5E7EB), shape)
                            .clip(shape)
                            .clickable(role = Role.RadioButton, onClick = { vm.editInvoice("taxNumber") { it.copy(country = code) } })
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            FLAGS[code].orEmpty(),
                            fontSize = androidx.compose.ui.unit.TextUnit(20f, androidx.compose.ui.unit.TextUnitType.Sp)
                        )
                        Wb(name, 14f, FontWeight.Medium, if (sel) WbTeal else Color(0xFF4B5563))
                    }
                }
            }
        }
        InvField("Tên công ty / Người nộp thuế", required = true, error = e["taxName"]) {
            InvInput(f.taxName, { v ->
                vm.editInvoice("taxName") {
                    it.copy(taxName = v.take(MAX_TEXT))
                }
            }, "Nhập tên công ty", e["taxName"], label = "Tên công ty / Người nộp thuế")
        }
        if (f.country == "VN") {
            InvField("Mã số thuế", required = true, error = e["taxNumber"]) {
                InvInput(
                    f.taxNumber,
                    { v -> vm.editInvoice("taxNumber") { it.copy(taxNumber = v.filter { c -> c.isDigit() || c == '-' }.take(14)) } },
                    "Nhập mã số thuế",
                    e["taxNumber"],
                    label = "Mã số thuế",
                )
            }
        }
        if (f.country == "JP") {
            InvField("Loại hóa đơn", required = true) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "Seikyusho" to "Seikyusho (Hóa đơn thanh toán)",
                        "Ryoshusho" to "Ryoshusho (Biên lai thanh toán)",
                        "Seikyusho_Ryoshusho" to "Cả Seikyusho và Ryoshusho",
                    ).forEach { (v, label) ->
                        val sel = f.taxType == v
                        val shape = RoundedCornerShape(12.dp)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(if (sel) WbTeal.copy(alpha = 0.05f) else Color.White, shape)
                                .border(1.dp, if (sel) WbTeal else Color(0xFFE5E7EB), shape)
                                .clip(shape)
                                .skipOnNext()
                                .clickable(role = Role.RadioButton, onClick = { vm.editInvoice("taxType") { it.copy(taxType = v) } })
                                .heightIn(min = 44.dp)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(Modifier.size(16.dp).border(if (sel) 5.dp else 1.dp, if (sel) WbTeal else Color(0xFF9CA3AF), CircleShape))
                            Wb(label, 14f, color = Color(0xFF374151))
                        }
                    }
                }
            }
        }
        InvField("Địa chỉ") {
            InvInput(
                f.address,
                { v -> vm.editInvoice("address") { it.copy(address = v.take(MAX_TEXT)) } },
                "Nhập địa chỉ",
                label = "Địa chỉ"
            )
        }
        InvField("Ghi chú") {
            InvInput(f.note, { v ->
                vm.editInvoice("note") {
                    it.copy(note = v.take(MAX_TEXT))
                }
            }, "Ghi chú thêm (nếu có)", lines = 2, label = "Ghi chú")
        }
        InvField("Phương thức nhận hóa đơn", required = true) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.skipOnNext()) {
                listOf("email" to "📧 Email", "address" to "📦 Địa chỉ").forEach { (v, label) ->
                    val sel = f.receiveBy == v
                    val shape = RoundedCornerShape(12.dp)
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .background(if (sel) WbTeal.copy(alpha = 0.1f) else Color.White, shape)
                            .border(2.dp, if (sel) WbTeal else Color(0xFFE5E7EB), shape)
                            .clip(shape)
                            .clickable(role = Role.RadioButton, onClick = { vm.editInvoice("receiveBy") { it.copy(receiveBy = v) } }),
                        contentAlignment = Alignment.Center,
                    ) { Wb(label, 14f, FontWeight.Medium, if (sel) WbTeal else Color(0xFF4B5563)) }
                }
            }
        }
        if (f.receiveBy == "email") {
            InvField("Email nhận hóa đơn", required = true, error = e["email"]) {
                InvInput(
                    f.email,
                    { v -> vm.editInvoice("email") { it.copy(email = v.trim()) } },
                    "example@email.com",
                    e["email"],
                    KeyboardType.Email,
                    ImeAction.Done,
                    label = "Email nhận hóa đơn",
                )
            }
        } else {
            InvField("Họ và tên người nhận", required = true, error = e["fullName"]) {
                InvInput(f.fullName, { v ->
                    vm.editInvoice("fullName") {
                        it.copy(fullName = v)
                    }
                }, "Nhập họ và tên", e["fullName"], label = "Họ và tên người nhận")
            }
            InvField("Số điện thoại", required = true, error = e["phone"]) {
                InvInput(f.phone, { v ->
                    vm.editInvoice("phone") {
                        it.copy(phone = v)
                    }
                }, "Nhập số điện thoại", e["phone"], KeyboardType.Phone, label = "Số điện thoại")
            }
            InvField("Địa chỉ nhận", required = true, error = e["receiveAddress"]) {
                InvInput(
                    f.receiveAddress,
                    { v -> vm.editInvoice("receiveAddress") { it.copy(receiveAddress = v) } },
                    "Nhập địa chỉ nhận hóa đơn",
                    e["receiveAddress"],
                    imeAction = ImeAction.Done,
                    label = "Địa chỉ nhận",
                )
            }
        }
        Box(Modifier.height(8.dp))
    }
}
