@file:Suppress("ktlint:standard:max-line-length")

package com.example.b2b.feature.payment

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.RadioCard
import com.example.b2b.core.designsystem.ServerErrorPanel
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.StatePanel
import com.example.b2b.core.designsystem.WaitingOverlay
import com.example.b2b.core.designsystem.isNarrowLayout
import com.example.b2b.core.model.Money
import com.example.b2b.core.model.OrderLabels
import com.example.b2b.feature.payment.data.MethodDto
import com.example.b2b.feature.payment.data.PaymentRepository
import com.example.b2b.feature.payment.domain.Countdown
import com.example.b2b.feature.payment.domain.PaymentRules

/**
 * S16 Thanh toán (AC-4, AC-5, AC-6). [onePayResult] = kết quả S17 trả về (`"failed"` / `"left"`), màn gọi
 * [consumeOnePayResult] sau khi xử lý. Bố cục theo `OrderPaymentPage.tsx` nhánh mobile.
 */
@Composable
fun PaymentScreen(
    vm: PaymentViewModel,
    onHome: () -> Unit,
    onBack: () -> Unit = onHome,
    onSearchAgain: () -> Unit,
    onConfirmation: () -> Unit,
    onOnePay: (String) -> Unit,
    onMessage: (String) -> Unit,
    onePayResult: String?,
    consumeOnePayResult: () -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onVisible() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onHidden() }
    LaunchedEffect(vm) {
        vm.events.collect {
            when (it) {
                PaymentEvent.Confirmation -> onConfirmation()
                is PaymentEvent.OnePay -> onOnePay(it.url)
            }
        }
    }
    LaunchedEffect(onePayResult) {
        if (onePayResult != null) {
            vm.onReturnFromOnePay(failed = onePayResult == "failed")
            consumeOnePayResult()
        }
    }

    Column(Modifier.fillMaxSize().background(WbPageMint)) { // web: bg-[#F6F9FA]
        AppTopBar("Thanh toán", "‹", "Quay lại", onBack)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                when (ui.load) {
                    PayLoad.LOADING -> Column {
                        PayStepHeader()
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            SkeletonBox(Modifier.fillMaxWidth().height(110.dp))
                            SkeletonBox(Modifier.fillMaxWidth().height(56.dp))
                            repeat(3) { SkeletonBox(Modifier.fillMaxWidth().height(60.dp)) }
                        }
                    }
                    PayLoad.NETWORK -> NetworkErrorPanel(onRetry = vm::load)
                    PayLoad.SERVER -> ServerErrorPanel(onRetry = vm::load)
                    PayLoad.FORBIDDEN -> ForbiddenPanel(onBack = onHome)
                    PayLoad.NOT_FOUND -> StatePanel(
                        "○",
                        "Không tìm thấy đơn hàng",
                        "Đơn DH${vm.orderId} không tồn tại hoặc đã bị huỷ.",
                        "Về trang chủ",
                        onHome
                    )
                    PayLoad.READY -> if (ui.hold == HoldState.FAILED) {
                        Column {
                            PayStepHeader()
                            // web: hộp `bg-[#FEF2F2] border-[#FECACA] rounded-[12px] p-4` — "Không thể giữ chỗ" + câu giải thích
                            Column(
                                Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                val shape = RoundedCornerShape(12.dp)
                                Row(
                                    Modifier.fillMaxWidth().background(
                                        Color(0xFFFEF2F2),
                                        shape
                                    ).border(1.dp, Color(0xFFFECACA), shape).padding(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        Lucide.TriangleAlert,
                                        null,
                                        tint = AppColors.Danger,
                                        modifier = Modifier.padding(top = 2.dp).size(20.dp)
                                    )
                                    Column {
                                        Wb("Không thể giữ chỗ", 14f, FontWeight.SemiBold, Color(0xFFB91C1C))
                                        Wb(
                                            "Chỗ ngồi đã không còn. Vui lòng quay lại tìm kiếm và chọn chuyến bay khác.",
                                            13f,
                                            color = AppColors.Danger,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                    }
                                }
                                WbButton("Tìm chuyến khác", onSearchAgain, Modifier.fillMaxWidth(), height = 46.dp, size = 15f)
                            }
                        }
                    } else {
                        Body(ui, vm, onHome, onMessage)
                    }
                }
            }
        }
    }

    if (ui.hold == HoldState.WAITING && ui.load == PayLoad.READY) {
        WaitingOverlay("Đang kiểm tra chỗ ngồi...", "Hệ thống đang xác nhận ghế. Vui lòng không tắt ứng dụng.")
    }
    if (ui.confirmCredit) {
        val m = ui.method
        AppConfirmDialog(
            title = "Xác nhận thanh toán",
            message = "Thanh toán ${m?.let {
                Money.format(
                    it.totalPayment,
                    it.currency
                )
            }.orEmpty()} bằng số dư tài khoản cho đơn DH${vm.orderId}?",
            confirmLabel = "Thanh toán",
            dismissLabel = "Hủy",
            onConfirm = vm::confirmCredit,
            onDismiss = vm::dismissCredit,
        )
    }
    if (ui.exchangeOpen) ExchangeSheet(ui, vm)
}

/** web: dải đầu trang 3 bước — ✓ Chi tiết chuyến đi · 2 Thanh toán · 3 Xác nhận; đường tiến độ teal 33 %. */
@Composable
private fun PayStepHeader() {
    WbStepHeader(
        listOf(
            WbStep("Chi tiết chuyến đi", WbStepState.Done, "✓"),
            WbStep("Thanh toán", WbStepState.Active, "2"),
            WbStep("Xác nhận", WbStepState.Todo, "3"),
        ),
        doneFraction = 0.33f,
    )
}

/** Màu chữ trạng thái chỗ / thanh toán theo bảng `orderFormatters.ts` của web (xanh lá · xanh dương · vàng · đỏ · xám). */
private fun statusInk(text: String): Color = when (text.trim().lowercase().removeSuffix(" ✓")) {
    "đã thanh toán", "đã thanh toán đủ", "đã xuất vé", "đã xác nhận", "thành công" -> AppColors.Success
    "đã giữ chỗ" -> Color(0xFF2563EB)
    "đang giữ chỗ", "đang xử lý", "chưa thanh toán", "thanh toán một phần" -> WbGold
    "đã hủy", "hết hạn", "thất bại" -> AppColors.Danger
    "chưa giữ chỗ", "đã hoàn tiền", "—" -> WbMuted
    else -> WbText
}

@Composable
private fun StatusCell(label: String, value: String, modifier: Modifier = Modifier, ink: Color = WbText, hint: String? = null) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Wb(label, 13f, color = WbMuted)
            if (hint != null) InfoHint(hint)
        }
        Wb(value, 13f, FontWeight.SemiBold, ink)
    }
}

@Composable
private fun Body(ui: PaymentUi, vm: PaymentViewModel, onHome: () -> Unit, onMessage: (String) -> Unit) {
    val o = ui.order ?: return
    val s = o.order
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PayStepHeader()
        // web: `container mx-auto px-4`, `py-8` = 32, cột trái `space-y-6` = 24, cột phải (xếp dưới) `gap-4`
        Column(
            Modifier.padding(horizontal = 16.dp).padding(top = 32.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            WbSectionCard("Mã đơn hàng: DH${vm.orderId}") {
                // web: lưới 2 cột gap 12, nhãn muted + giá trị 600
                val seat = OrderLabels.seatStatus(s?.seatStatus)
                val pay = OrderLabels.paymentStatus(s?.paymentStatus)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatusCell("Ngày đặt", Countdown.display(s?.orderDate), Modifier.weight(1f))
                        StatusCell("Trạng thái chỗ", seat, Modifier.weight(1f), statusInk(seat))
                    }
                    StatusCell("Trạng thái TT", pay, Modifier.fillMaxWidth(), statusInk(pay), hint = "Trạng thái TT")
                }
            }

            if (ui.hold == HoldState.SLOW) ErrorStrip("Giữ chỗ mất nhiều thời gian hơn dự kiến.", "Thử lại", vm::retryHold)
            if (ui.hold == HoldState.NETWORK) ErrorStrip("Chưa kiểm tra được chỗ ngồi lúc này. Vui lòng thử lại.", "Thử lại", vm::retryHold)

            if (ui.expired) {
                WbSectionCard("Thời gian thanh toán") {
                    Wb("Đã hết hạn thanh toán", 14f, FontWeight.SemiBold, AppColors.Danger)
                    Wb(
                        "Đơn đã quá thời hạn giữ chỗ. Vui lòng tìm và đặt lại chuyến bay.",
                        13f,
                        color = WbMuted,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                WbButton("Về trang chủ", onHome, Modifier.fillMaxWidth(), height = 46.dp, size = 15f)
            } else if (ui.hold == HoldState.NONE) {
                DeadlineCard(s?.timeLimit, vm::onCountdownOver)
            }

            ui.notice?.let { WbAlert(it) }

            o.contact?.let { c ->
                WbSectionCard("Thông tin liên hệ") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Màn hẹp / chữ lớn: họ tên và số điện thoại mỗi ô một hàng, số không rớt chữ số lẻ (vòng 12, dogfood mobile #6).
                        if (isNarrowLayout()) {
                            StatusCell("Họ tên", c.fullName.orEmpty(), Modifier.fillMaxWidth())
                            StatusCell("Điện thoại", c.phone.orEmpty().replace("++", "+"), Modifier.fillMaxWidth())
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                StatusCell("Họ tên", c.fullName.orEmpty(), Modifier.weight(1f))
                                StatusCell("Điện thoại", c.phone.orEmpty().replace("++", "+"), Modifier.weight(1f))
                            }
                        }
                        StatusCell("Email", c.email.orEmpty(), Modifier.fillMaxWidth())
                    }
                }
            }

            if (o.passengers.isNotEmpty()) {
                WbSectionCard("Danh sách hành khách") {
                    // web: bảng 4 cột — đầu nền #F5F5F5 chữ muted 600, dòng chẵn trắng / lẻ #FAFAFA, đệm ô px12 py8
                    // Vòng 11 AC-5 (QC N-10): cột "Giấy tờ" rộng đủ một số giấy tờ 12 ký tự theo cỡ chữ máy (CCCD không ngắt "0010900000 / 01"), phần còn lại chia cho Loại / Họ tên.
                    val docWidth = with(LocalDensity.current) { 13.sp.toDp() } * DOC_COLUMN_EMS + 12.dp
                    if (isNarrowLayout()) {
                        // Màn hẹp / chữ lớn: mỗi hành khách một khối dọc, không bẻ giữa từ "Người lớn" / tên (vòng 11, dogfood mobile #6).
                        Column(Modifier.fillMaxWidth()) {
                            o.passengers.forEachIndexed { i, p ->
                                val name = p.fullName?.takeIf { it.isNotBlank() } ?: listOfNotNull(p.lastName, p.firstName).joinToString(" ")
                                Column(
                                    Modifier.fillMaxWidth()
                                        .background(if (i % 2 == 0) Color.White else Color(0xFFFAFAFA))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Wb("${i + 1}. $name", 13f, FontWeight.SemiBold)
                                    Wb(
                                        "${OrderLabels.paxType(p.type)} · ${p.documentNumber?.takeIf { it.isNotBlank() } ?: "--"}",
                                        13f,
                                        color = WbMuted,
                                    )
                                }
                            }
                        }
                        return@WbSectionCard
                    }
                    Column(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().background(Color(0xFFF5F5F5), RoundedCornerShape(8.dp)).padding(vertical = 8.dp)) {
                            Wb("STT", 13f, FontWeight.SemiBold, WbMuted, Modifier.width(48.dp).padding(start = 12.dp))
                            Wb("Loại", 13f, FontWeight.SemiBold, WbMuted, Modifier.weight(0.8f))
                            Wb("Họ tên", 13f, FontWeight.SemiBold, WbMuted, Modifier.weight(1.4f).padding(end = 8.dp))
                            Wb("Giấy tờ", 13f, FontWeight.SemiBold, WbMuted, Modifier.width(docWidth).padding(end = 12.dp))
                        }
                        o.passengers.forEachIndexed { i, p ->
                            val name = p.fullName?.takeIf { it.isNotBlank() } ?: listOfNotNull(p.lastName, p.firstName).joinToString(" ")
                            Row(
                                Modifier.fillMaxWidth().background(
                                    if (i % 2 == 0) Color.White else Color(0xFFFAFAFA)
                                ).padding(vertical = 8.dp)
                            ) {
                                Wb("${i + 1}", 13f, color = WbMuted, modifier = Modifier.width(48.dp).padding(start = 12.dp))
                                Wb(OrderLabels.paxType(p.type), 13f, FontWeight.Medium, modifier = Modifier.weight(0.8f))
                                Wb(name, 13f, FontWeight.SemiBold, modifier = Modifier.weight(1.4f).padding(end = 8.dp))
                                Wb(
                                    p.documentNumber?.takeIf { it.isNotBlank() } ?: "--",
                                    13f,
                                    color = WbMuted,
                                    maxLines = 1,
                                    modifier = Modifier.width(docWidth).padding(end = 12.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (o.baggages.isNotEmpty()) {
                WbSectionCard("Hành lý mua thêm") {
                    val cur = o.price?.currency ?: "VND"
                    Column {
                        o.baggages.forEachIndexed { i, b ->
                            val pax = o.passengers.firstOrNull { it.id == b.orderTravellerId }
                            val who = pax?.let { p -> p.fullName?.takeIf { it.isNotBlank() } ?: listOfNotNull(p.lastName, p.firstName).joinToString(" ") }.orEmpty()
                            val w = b.weight?.takeIf { it.isNotBlank() }?.let { if (it.all(Char::isDigit)) "$it KG" else it }.orEmpty()
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(Modifier.size(36.dp).background(WbTealSoft, CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(WbIcons.Luggage, null, tint = WbTeal, modifier = Modifier.size(18.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Wb("Hành lý ký gửi · $w", 13f, FontWeight.SemiBold)
                                    Wb(
                                        "${b.depAirport} → ${b.arrAirport}" + if (who.isNotBlank()) " · $who" else "",
                                        12f,
                                        color = WbMuted,
                                        maxLines = 1,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                                Wb("+${Money.format(b.price, cur)}", 13f, FontWeight.SemiBold, WbPrimary)
                            }
                            if (i < o.baggages.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF0F0F0)))
                        }
                    }
                }
            }

            if (!ui.expired && ui.hold == HoldState.NONE) MethodsCard(ui, vm, onMessage)

            // web: cột phải — thẻ chuyến bay rồi chi tiết giá, cách nhau 16
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (o.items.isNotEmpty()) WbFlightsCard(wbLegs(o.items), null, null)
                PriceCard(ui, vm)
            }
        }
    }
}

/** web `PaymentCountdown`: "Vui lòng thanh toán trong" 14 + giờ 18 / bold vàng #E3B057; không parse được → chuỗi thô, không đếm. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeadlineCard(timeLimit: String?, onOver: () -> Unit) {
    val deadline = remember(timeLimit) { Countdown.parseDeadline(timeLimit) }
    if (deadline == null) {
        if (!timeLimit.isNullOrBlank()) WbSectionCard("Thời gian thanh toán") { Wb("Hạn thanh toán: $timeLimit", 14f) }
        return
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(deadline) {
        while (true) {
            now = System.currentTimeMillis()
            if (now >= deadline.toEpochMilli()) {
                onOver()
                break
            }
            delay(1_000)
        }
    }
    val left = (deadline.toEpochMilli() - now) / 1000
    WbSectionCard("Thời gian thanh toán") {
        // Chữ lớn / màn hẹp: nhãn và giờ xuống hai dòng thay vì bẻ "00:44:59" từng ký tự (vòng 11, dogfood mobile #1).
        FlowRow(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Wb("Vui lòng thanh toán trong", 14f)
            Wb(
                Countdown.hms(left),
                18f,
                FontWeight.Bold,
                WbGold,
                maxLines = 1,
                modifier = Modifier.semantics { contentDescription = "Còn lại ${Countdown.hms(left)}" },
            )
        }
        Wb("Hạn: ${Countdown.display(timeLimit)}", 12f, color = WbMuted, modifier = Modifier.padding(top = 4.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MethodsCard(ui: PaymentUi, vm: PaymentViewModel, onMessage: (String) -> Unit) {
    val m = ui.method
    WbSectionCard("Chọn phương thức thanh toán") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (ui.methodsError) {
                ErrorStrip("Không tải được phương thức thanh toán.", "Thử lại", vm::retryMethods)
            } else if (ui.methods.isEmpty()) {
                repeat(3) { SkeletonBox(Modifier.fillMaxWidth().height(52.dp)) }
            }
            ui.methods.forEach { x -> MethodRow(x, ui, vm, onMessage) }

            ui.submitError?.let { WbAlert(it) }

            // web: ô tick đồng ý điều khoản — chỉ với phương thức qua OnePay
            if (m?.id in PaymentRules.ONEPAY) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .skipOnNext()
                        .clickable(role = Role.Checkbox, onClick = { vm.setTerms(!ui.terms) }),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WbCheckbox(ui.terms, Modifier.size(20.dp))
                    Text(
                        buildAnnotatedString {
                            append("Tôi đã đọc và đồng ý với ")
                            withStyle(
                                SpanStyle(color = WbPrimary, textDecoration = TextDecoration.Underline)
                            ) { append("điều khoản đặt vé và thanh toán") }
                            append(".")
                        },
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = Color(0xFF475569),
                        modifier = Modifier.weight(1f),
                    )
                }
                ui.fieldErrors["terms"]?.let { WbAlert(it) }
            }

            // web: nút "Xác nhận thanh toán" (py-3.5, bo 14, chữ 16 / 600) — ở QR MB nút nằm trong khối QR
            if (m != null && m.id != PaymentRules.QR_MB) {
                val locked = m.id == PaymentRules.CREDIT && PaymentRules.creditLock(m, ui.balance) != null
                val busy = ui.submitting || ui.qrCreating
                WbButton(
                    if (busy) "Đang xử lý..." else "Xác nhận thanh toán",
                    vm::confirm,
                    Modifier.fillMaxWidth(),
                    enabled = !locked && !busy && ui.hold == HoldState.NONE,
                    radius = 14.dp,
                    height = 52.dp,
                    size = 16f,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MethodRow(m: MethodDto, ui: PaymentUi, vm: PaymentViewModel, onMessage: (String) -> Unit) {
    val lock = if (m.id == PaymentRules.CREDIT) PaymentRules.creditLock(m, ui.balance) else null
    // Đổi phương thức: khối mở rộng của dòng mới (và khối đóng của dòng cũ) làm nội dung dịch chuyển — cuộn để dòng vừa chọn
    // luôn nằm trong tầm nhìn thay vì chui dưới mép (AC-2). Lần dựng đầu (mở màn) không cuộn.
    val chosen = ui.selected == m.id && lock == null
    val bring = remember { BringIntoViewRequester() }
    var firstRun by remember { mutableStateOf(true) }
    LaunchedEffect(chosen) {
        if (firstRun) {
            firstRun = false
            return@LaunchedEffect
        }
        if (chosen) {
            delay(60)
            bring.bringIntoView()
        }
    }
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .bringIntoViewRequester(bring)
            .fillMaxWidth()
            .background(Color.White, shape)
            .border(1.dp, if (chosen) WbPrimary else WbCardBorder, shape)
            .clip(shape),
    ) {
        // web: đầu dòng `px-4 py-3`, nền #EFF3FF khi chọn; radio 20 (viền 2 + chấm 10), nhãn 14 / 600, giá 13 / 600 primary, phí 11 vàng
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (chosen) Color(0xFFEFF3FF) else Color.White)
                .heightIn(min = 52.dp)
                .clickable(role = Role.RadioButton, onClick = { vm.select(m.id) })
                .semantics { this.selected = chosen }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val dim = if (lock != null) 0.5f else 1f
            Box(
                Modifier.alpha(dim).size(20.dp).border(2.dp, if (chosen) WbPrimary else Color(0xFFD9D9D9), CircleShape),
                contentAlignment = Alignment.Center,
            ) { if (chosen) Box(Modifier.size(10.dp).background(WbPrimary, CircleShape)) }
            Wb(OrderLabels.paymentMethod(m.id), 14f, FontWeight.SemiBold, modifier = Modifier.weight(1f).alpha(dim))
            // Số tiền + "đ" nguyên khối (không ngắt giữa số / rớt "đ" xuống dòng riêng — dogfood mobile #7): cột giá giữ đúng bề rộng chữ.
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.alpha(dim).widthIn(min = 96.dp)) {
                Wb(Money.format(m.totalPayment, m.currency), 13f, FontWeight.SemiBold, WbPrimary, align = TextAlign.End, maxLines = 1)
                if (m.feePayment > 0) {
                    Wb(
                        "(Phí: ${Money.format(m.feePayment, m.currency)})",
                        11f,
                        color = WbGold,
                        align = TextAlign.End,
                        maxLines = 1
                    )
                }
            }
        }
        if (lock != null) {
            Wb(lock, 12f, color = Color(0xFFDC2626), modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp))
        }
        if (chosen) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(WbCardBorder))
            Column(
                Modifier.fillMaxWidth().background(Color(0xFFFAFBFF)).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (m.id) {
                    PaymentRules.CREDIT -> {
                        val bal = ui.balance
                        val enough = bal != null && PaymentRules.creditLock(m, bal) == null
                        Column(
                            Modifier.fillMaxWidth().background(
                                Color.White,
                                RoundedCornerShape(10.dp)
                            ).border(1.dp, WbCardBorder, RoundedCornerShape(10.dp)).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            KeyVal(
                                "Số dư hiện tại",
                                bal?.let { Money.format(it.balance, it.currency ?: "VND") } ?: "—",
                                if (bal == null) WbMuted else if (enough) AppColors.Success else Color(0xFFDC2626),
                                FontWeight.Bold,
                            )
                            KeyVal("Số tiền cần thanh toán", Money.format(m.totalPayment, m.currency), WbPrimary, FontWeight.Bold)
                            if (bal != null && enough) {
                                KeyVal(
                                    "Số dư sau thanh toán",
                                    Money.format(bal.balance - m.totalPayment, bal.currency ?: "VND"),
                                    WbText,
                                    FontWeight.SemiBold
                                )
                            }
                        }
                        if (lock != null) WbAlert(lock)
                    }
                    PaymentRules.QR_MB -> QrBlock(ui, vm)
                    PaymentRules.CARD_VN -> {
                        if (m.isMultiFee) {
                            RadioGroup(
                                "Loại thẻ",
                                listOf("VC" to "Visa, MasterCard, JCB, UnionPay", "AE" to "American Express"),
                                ui.card,
                                vm::setCard,
                                ui.fieldErrors["card"],
                            )
                            RadioGroup(
                                "Nơi phát hành",
                                listOf("VN" to "Phát hành tại Việt Nam", "NN" to "Phát hành quốc tế"),
                                ui.issuer,
                                vm::setIssuer,
                                ui.fieldErrors["issuer"],
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // web: 4 ô logo 32 cao (VISA, Mastercard, JCB, UnionPay) — vẽ rút gọn bằng chữ / hai vòng tròn
                            BrandBox("VISA", Color(0xFF1A1F71))
                            Box(
                                Modifier.height(
                                    32.dp
                                ).width(
                                    52.dp
                                ).background(Color.White, RoundedCornerShape(6.dp)).border(1.dp, WbCardBorder, RoundedCornerShape(6.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row {
                                    Box(Modifier.size(16.dp).background(Color(0xFFEB001B), CircleShape))
                                    Box(Modifier.offset(x = (-6).dp).size(16.dp).background(Color(0xCCF79E1B), CircleShape))
                                }
                            }
                            BrandBox("JCB", Color(0xFF003087))
                            BrandBox("UnionPay", Color(0xFFE21836), 66)
                        }
                        Wb("Bạn sẽ nhập thông tin thẻ trên trang bảo mật của OnePay.", 12f, color = WbMuted)
                    }
                    "ATM_VN" -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Wb("Thanh toán bằng thẻ ATM nội địa có đăng ký Internet Banking, qua cổng OnePay.", 12f, color = Color(0xFF475569))
                        if (m.feePayment > 0) {
                            Text(
                                buildAnnotatedString {
                                    append("* Phí thanh toán: ")
                                    withStyle(
                                        SpanStyle(color = WbGold, fontWeight = FontWeight.SemiBold)
                                    ) { append(Money.format(m.feePayment, m.currency)) }
                                    append(" — áp dụng cho tất cả thẻ ATM nội địa.")
                                },
                                fontSize = 11.sp,
                                color = WbMuted,
                            )
                        }
                    }
                    "QR_VN" -> Wb("Quét mã QR bằng ứng dụng ngân hàng hoặc ví điện tử trên trang OnePay.", 12f, color = Color(0xFF475569))
                    PaymentRules.BANK -> BankBlock(m, ui, vm, onMessage)
                    PaymentRules.OFFICE -> OfficeBlock(ui, vm)
                    else -> Wb("Bấm \"Xác nhận thanh toán\" để tiếp tục.", 12f, color = WbMuted)
                }
            }
        }
    }
}

@Composable
private fun BrandBox(text: String, ink: Color, width: Int = 52) {
    Box(
        Modifier.height(
            32.dp
        ).width(width.dp).background(Color.White, RoundedCornerShape(6.dp)).border(1.dp, WbCardBorder, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) { Wb(text, 11f, FontWeight.ExtraBold, ink, maxLines = 1) }
}

/** web: nhãn 13 / 600 muted-main + dấu `*` đỏ; mỗi lựa chọn là radio 16 + chữ 13, xếp `flex-wrap gap-4`. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RadioGroup(title: String, options: List<Pair<String, String>>, current: String?, onPick: (String) -> Unit, error: String?) {
    Column {
        Row(Modifier.padding(bottom = 8.dp)) {
            Wb(title, 13f, FontWeight.SemiBold)
            Wb(" *", 13f, FontWeight.SemiBold, AppColors.Danger)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            options.forEach { (v, label) ->
                Row(
                    Modifier.heightIn(min = 44.dp).skipOnNext().clickable(role = Role.RadioButton, onClick = {
                        onPick(v)
                    }).semantics { selected = current == v },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier.size(
                            16.dp
                        ).border(if (current == v) 5.dp else 1.dp, if (current == v) WbPrimary else Color(0xFF8C8C8C), CircleShape),
                    )
                    Wb(label, 13f)
                }
            }
        }
        if (error != null) InlineError(error)
    }
}

/** web: dòng `flex gap-2 text-[13px]` — nhãn muted rộng 160 + giá trị. */
@Composable
private fun KeyVal(
    label: String,
    value: String,
    ink: Color,
    weight: FontWeight,
    labelWidth: Int = 160,
    trailing: (@Composable () -> Unit)? = null
) {
    // Màn hẹp / chữ lớn (< 380): nhãn chiếm phần dư (xuống dòng được), giá trị căn phải **một dòng** — số tiền không bẻ giữa dãy
    // chữ số (vòng 12 dogfood mobile #2). Còn lại giữ cột nhãn cố định như web.
    if (isNarrowLayout()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Wb(label, 13f, color = WbMuted, modifier = Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Wb(value, 13f, weight, ink, maxLines = 1, align = TextAlign.End)
                trailing?.invoke()
            }
        }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Wb(label, 13f, color = WbMuted, modifier = Modifier.width(labelWidth.dp))
        Column(Modifier.weight(1f)) {
            Wb(value, 13f, weight, ink)
            trailing?.invoke()
        }
    }
}

@Composable
private fun QrBlock(ui: PaymentUi, vm: PaymentViewModel) {
    val q = ui.qr
    val busy = ui.qrCreating
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (q == null) {
            // web: nút `px-6 py-2.5 bg-primary rounded-[10px] text-[14px] font-semibold`
            WbButton(
                if (busy) "Đang tạo QR..." else "Tạo mã QR thanh toán",
                vm::confirm,
                enabled = !busy && ui.hold == HoldState.NONE,
                radius = 10.dp,
                height = 40.dp,
                size = 14f,
                modifier = Modifier.padding(horizontal = 0.dp),
            )
            return@Column
        }
        when (q.status) {
            QrStatus.PAID -> {
                QrImage(q.image, q.imageFailed, vm::retryQrImage)
                Wb("✓ Thanh toán thành công!", 14f, FontWeight.SemiBold, AppColors.Success)
                Wb("Đang mở xác nhận đơn…", 12f, color = WbMuted)
            }
            QrStatus.EXPIRED -> {
                Wb("QR đã hết hạn", 13f, FontWeight.Medium, AppColors.Danger)
                WbButton(
                    if (busy) "Đang tạo QR..." else "Tạo lại QR",
                    vm::confirm,
                    enabled = !busy && ui.hold == HoldState.NONE,
                    radius = 8.dp,
                    height = 36.dp,
                    size = 13f,
                )
            }
            QrStatus.WAITING -> {
                // QR vừa tạo nằm dưới mép màn — tự cuộn tới (dogfood edge + newbie vòng 3).
                val requester = remember { BringIntoViewRequester() }
                LaunchedEffect(q.reference) { requester.bringIntoView() }
                Column(
                    Modifier.fillMaxWidth().bringIntoViewRequester(requester),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QrImage(q.image, q.imageFailed, vm::retryQrImage)
                    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                    LaunchedEffect(q.reference) {
                        while (true) {
                            now = System.currentTimeMillis()
                            if (now >= q.expiresAt) {
                                vm.onQrTimeout()
                                break
                            }
                            delay(1_000)
                        }
                    }
                    Wb("Hết hạn sau: ${Countdown.mss((q.expiresAt - now) / 1000)}", 13f, FontWeight.Medium, WbGold)
                    Wb(
                        "Quét mã bằng ứng dụng ngân hàng. Màn hình tự chuyển khi nhận được thanh toán.",
                        12f,
                        color = WbMuted,
                        align = TextAlign.Center,
                    )
                }
                if (q.pollBroken) ErrorStrip("Không kiểm tra được trạng thái thanh toán.", "Thử lại", vm::retryQrPoll)
            }
        }
    }
}

@Composable
private fun QrImage(bytes: ByteArray?, failed: Boolean, onRetry: () -> Unit) {
    val bmp = remember(bytes) { bytes?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() } }
    // QR scale theo CẠNH NGẮN của màn (dọc: bề ngang; ngang: bề cao) — web: ảnh 200 × 200, viền, bo 12, đệm 8 (AC-2).
    val screenH = LocalConfiguration.current.screenHeightDp
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, (screenH * QR_HEIGHT_SHARE).dp, QR_MAX).coerceAtLeast(QR_MIN)
        val shape = RoundedCornerShape(12.dp)
        when {
            bmp != null -> Image(
                bmp.asImageBitmap(),
                contentDescription = "Mã QR thanh toán",
                modifier = Modifier.size(side).background(Color.White, shape).border(1.dp, WbCardBorder, shape).padding(8.dp),
            )
            failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                InlineError("Không tải được ảnh QR.")
                LinkButton("Tải lại ảnh", onRetry)
            }
            else -> SkeletonBox(Modifier.size(side))
        }
    }
}

private const val QR_HEIGHT_SHARE = 0.7f
private val QR_MAX = 200.dp
private val QR_MIN = 140.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BankBlock(m: MethodDto, ui: PaymentUi, vm: PaymentViewModel, onMessage: (String) -> Unit) {
    val clip = LocalClipboardManager.current

    // Snackbar nói rõ đã chép gì (dogfood mobile vòng 3).
    fun copy(what: String, v: String) {
        clip.setText(AnnotatedString(v))
        onMessage("Đã sao chép $what")
    }
    // web: hộp vàng nhạt `bg-[#FFF9EC] border-[#F5D87A] rounded-[10px] p-3`, nhãn muted rộng 160
    Column(
        Modifier.fillMaxWidth().background(
            Color(0xFFFFF9EC),
            RoundedCornerShape(10.dp)
        ).border(1.dp, Color(0xFFF5D87A), RoundedCornerShape(10.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        KeyVal("Số tiền chuyển khoản", Money.format(m.totalPayment, m.currency), WbPrimary, FontWeight.Bold, labelWidth = 118, trailing = {
            CopyText { copy("số tiền", Money.format(m.totalPayment, m.currency).substringBeforeLast(' ').replace(".", "")) }
        })
        KeyVal("Nội dung chuyển khoản", PaymentRules.transferNote(vm.orderId), WbGold, FontWeight.Bold, labelWidth = 118, trailing = {
            CopyText { copy("nội dung chuyển khoản", PaymentRules.transferNote(vm.orderId)) }
        })
    }
    val banks = ui.banks
    when {
        ui.infoError && banks == null -> ErrorStrip("Không tải được thông tin tài khoản.", "Thử lại", vm::retryInfo)
        banks == null -> SkeletonBox(Modifier.fillMaxWidth().height(120.dp))
        else -> {
            val list = (
                banks.firstOrNull {
                    it.currency.equals(m.currency, true)
                } ?: banks.firstOrNull()
                )?.banks.orEmpty().sortedBy { it.priority ?: Int.MAX_VALUE }
            if (list.isEmpty()) {
                Wb("Chưa có tài khoản ngân hàng cho loại tiền này.", 12f, color = WbMuted)
            } else {
                var tab by rememberSaveable { mutableIntStateOf(0) }
                val b = list[tab.coerceIn(0, list.lastIndex)]
                if (list.size > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        list.forEachIndexed { i, x ->
                            // web: chip `px-3 py-1 rounded-full text-[12px] font-semibold border` — chọn: nền primary, chữ trắng
                            val sel = i == tab
                            Box(
                                Modifier
                                    .heightIn(min = 32.dp)
                                    .background(if (sel) WbPrimary else Color.White, CircleShape)
                                    .border(1.dp, if (sel) WbPrimary else Color(0xFFD9D9D9), CircleShape)
                                    .skipOnNext()
                                    .clickable(role = Role.Button, onClick = { tab = i })
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) { Wb(x.bankCode ?: x.bankName.orEmpty(), 12f, FontWeight.SemiBold, if (sel) Color.White else WbText) }
                        }
                    }
                }
                // web: thẻ ngân hàng `bg-[#F7F8FF] border-[#E0E5FF] rounded-[12px] p-4 gap-4` — thông tin trái, QR 100 phải
                Row(
                    Modifier.fillMaxWidth().background(
                        Color(0xFFF7F8FF),
                        RoundedCornerShape(12.dp)
                    ).border(1.dp, Color(0xFFE0E5FF), RoundedCornerShape(12.dp)).padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Wb(b.bankName.orEmpty(), 14f, FontWeight.Bold, lineHeight = 18f)
                        if (!b.bankBranch.isNullOrBlank()) BankLine("Chi nhánh", b.bankBranch, WbText, FontWeight.Medium)
                        BankLine("Số tài khoản", b.accountNumber.orEmpty(), WbPrimary, FontWeight.Bold) {
                            CopyText { copy("số tài khoản", b.accountNumber.orEmpty()) }
                        }
                        BankLine("Chủ tài khoản", b.accountName.orEmpty().uppercase(), WbText, FontWeight.SemiBold)
                    }
                    b.qrCode?.takeIf { it.isNotBlank() }?.let { raw ->
                        val url = PaymentRepository.absolute(raw)
                        LaunchedEffect(url) { vm.loadImage(url) }
                        val bytes = ui.images[url]
                        val bmp =
                            remember(bytes) { bytes?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() } }
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val shape = RoundedCornerShape(8.dp)
                            if (bmp != null) {
                                Image(
                                    bmp.asImageBitmap(),
                                    contentDescription = "QR chuyển khoản",
                                    modifier = Modifier.size(
                                        100.dp
                                    ).background(Color.White, shape).border(1.dp, Color(0xFFE8E8E8), shape).padding(4.dp),
                                )
                            } else if (ui.images.containsKey(url)) {
                                LinkButton("Tải lại", { vm.loadImage(url) })
                            } else {
                                SkeletonBox(Modifier.size(100.dp))
                            }
                            Wb("Quét QR", 10f, color = WbMuted)
                        }
                    }
                }
            }
        }
    }
    Wb("* Vui lòng chuyển khoản đúng nội dung để đơn hàng được xử lý nhanh chóng.", 12f, FontWeight.Medium, WbGold)
    Wb(
        "Sau khi chuyển khoản, bấm \"Xác nhận thanh toán\" để ghi nhận phương thức. Đơn được xác nhận khi DemoTravel nhận được tiền.",
        12f,
        color = WbMuted,
    )
}

@Composable
private fun BankLine(label: String, value: String, ink: Color, weight: FontWeight, trailing: (@Composable () -> Unit)? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        Wb(label, 13f, color = WbMuted, modifier = Modifier.width(92.dp))
        Column(Modifier.weight(1f)) {
            Wb(value, 13f, weight, ink)
            trailing?.invoke()
        }
    }
}

@Composable
private fun CopyText(onCopy: () -> Unit) {
    Box(
        Modifier.heightIn(min = 32.dp).skipOnNext().clickable(role = Role.Button, onClick = onCopy).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Wb("Sao chép", 12f, FontWeight.SemiBold, WbPrimary)
    }
}

@Composable
private fun OfficeBlock(ui: PaymentUi, vm: PaymentViewModel) {
    val ctx = LocalContext.current
    val list = ui.offices
    when {
        ui.infoError && list == null -> ErrorStrip("Không tải được danh sách văn phòng.", "Thử lại", vm::retryInfo)
        list == null -> SkeletonBox(Modifier.fillMaxWidth().height(120.dp))
        list.isEmpty() -> Wb("Chưa có thông tin văn phòng.", 13f, color = WbMuted)
        else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            list.forEach { o ->
                // web: thẻ `p-3 bg-white border-[#E0DDD8] rounded-[10px]` — tên 14 / 600, địa chỉ 12 muted, 📞 13 / 600 primary, 📍 12 teal
                Column(
                    Modifier.fillMaxWidth().background(
                        Color.White,
                        RoundedCornerShape(10.dp)
                    ).border(1.dp, WbCardBorder, RoundedCornerShape(10.dp)).padding(12.dp),
                ) {
                    Wb(o.name.orEmpty(), 14f, FontWeight.SemiBold)
                    if (!o.address.isNullOrBlank()) Wb(o.address, 12f, color = WbMuted, modifier = Modifier.padding(top = 4.dp))
                    o.hotline?.takeIf { it.isNotBlank() }?.let { h ->
                        Box(
                            Modifier.heightIn(min = 44.dp).clickable(role = Role.Button) {
                                runCatching {
                                    ctx.startActivity(
                                        Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + h.filter { c -> c.isDigit() || c == '+' }))
                                    )
                                }
                            },
                            contentAlignment = Alignment.CenterStart,
                        ) { Wb("📞 $h", 13f, FontWeight.SemiBold, WbPrimary) }
                    }
                    o.googleMap?.takeIf { it.startsWith("http") }?.let { g ->
                        Box(
                            Modifier.heightIn(min = 44.dp).clickable(role = Role.Button) {
                                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(g))) }
                            },
                            contentAlignment = Alignment.CenterStart,
                        ) { Wb("📍 Xem bản đồ", 12f, color = WbTeal) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PriceCard(ui: PaymentUi, vm: PaymentViewModel) {
    val p = ui.order?.price ?: return
    val m = ui.method
    val cur = m?.currency ?: p.currency ?: "VND"
    // Quy đổi chỉ để tham khảo (DECISIONS 2026-10-17): số tiền tệ gốc nhân tỉ lệ `price-exchange`; thanh toán thật vẫn theo [cur].
    val rate = ui.displayRate
    val shown = ui.viewCurrency
    fun show(amount: Double, curr: String? = cur): String =
        if (rate != null && curr.equals(cur, ignoreCase = true)) {
            Money.format(PaymentRules.convert(amount, rate, shown), shown)
        } else {
            Money.format(amount, curr)
        }
    WbCard(radius = 14.dp) {
        Column(Modifier.padding(16.dp)) {
            // web: đầu `flex justify-between mb-3` — "Chi tiết giá" 15 / 600 + chip tiền tệ `bg-[#E4E8FF] rounded-full px-3 py-1.5` chữ 13 / 600 primary + ▼ 10
            Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Wb("Chi tiết giá", 15f, FontWeight.SemiBold, modifier = Modifier.weight(1f).semantics { heading() })
                if (!ui.expired) {
                    Row(
                        Modifier
                            .heightIn(min = 44.dp)
                            .semantics { contentDescription = "Tiền tệ hiển thị: $shown" }
                            .clickable(role = Role.Button, onClick = { vm.openExchange(true) }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            Modifier.background(WbSoftBlue, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Wb(shown, 13f, FontWeight.SemiBold, WbPrimary)
                            Wb("▼", 10f, color = WbPrimary)
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                p.items.filter { it.number > 0 }.forEach {
                    val amount = (it.basePrice + it.taxAndFee + it.serviceFee - it.discount) * it.number
                    WbPriceRow("${OrderLabels.paxType(it.paxType)} x${it.number}", show(amount, p.currency))
                }
                if (p.baggagePrice > 0) WbPriceRow("Hành lý mua thêm", show(p.baggagePrice, p.currency))
                if (p.totalDiscount > 0) {
                    WbPriceRow("Giảm giá", show(-p.totalDiscount, p.currency), AppColors.Success, AppColors.Success)
                }
                if (m != null && m.feePayment > 0) WbPriceRow("Phí thanh toán", show(m.feePayment), WbGold, WbGold)
                // Chưa có phương thức (đơn hết hạn): tổng = cộng các dòng, không để "—" (dogfood edge vòng 3).
                val paxTotal = p.items.sumOf { (it.basePrice + it.taxAndFee + it.serviceFee - it.discount) * it.number }
                val total = m?.totalPayment ?: (paxTotal + p.baggagePrice - p.totalDiscount)
                val totalCur = m?.currency ?: p.currency
                WbPriceTotal(
                    "Tổng thanh toán",
                    (if (rate != null) "≈ " else "") + show(total, totalCur),
                    size = 24f,
                    weight = FontWeight.Bold
                )
                if (rate != null) {
                    Wb(
                        "Số tiền quy đổi chỉ để tham khảo. Thanh toán thực tế: ${Money.format(total, totalCur)}",
                        12f,
                        color = WbMuted,
                        align = TextAlign.End,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ExchangeSheet(ui: PaymentUi, vm: PaymentViewModel) {
    AppBottomSheet(title = "Chọn loại tiền tệ", onDismiss = { vm.openExchange(false) }) {
        val list = ui.exchanges
        when {
            list == null && ui.exchangeError == null -> repeat(3) { SkeletonBox(Modifier.fillMaxWidth().height(52.dp)) }
            list == null -> InlineError(ui.exchangeError.orEmpty())
            else -> list.forEach { x ->
                RadioCard(
                    title = x.currency,
                    subtitle = PaymentRules.CURRENCY_NAMES[x.currency.uppercase()] ?: x.name,
                    selected = x.currency.equals(ui.viewCurrency, true),
                    onSelect = { vm.pickCurrency(x.currency) },
                    trailing = Money.format(x.total, x.currency),
                )
            }
        }
        if (list != null) ui.exchangeError?.let { InlineError(it) }
        Box(Modifier.height(8.dp))
    }
}

/** Bề rộng cột "Giấy tờ" tính theo em: 12 ký tự số × ~0,62 em. */
private const val DOC_COLUMN_EMS = 7.6f
