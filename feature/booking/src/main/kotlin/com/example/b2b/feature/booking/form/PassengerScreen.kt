@file:Suppress("ktlint:standard:max-line-length")

package com.example.b2b.feature.booking.form

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.StatePanel
import com.example.b2b.core.designsystem.hideBarForKeyboard
import com.example.b2b.core.model.Money
import com.example.b2b.feature.booking.data.OptionDto
import com.example.b2b.feature.booking.domain.Booking
import com.example.b2b.feature.booking.domain.NameFormat
import com.example.b2b.feature.booking.domain.PaxDraft
import com.example.b2b.feature.booking.domain.PaxFields
import com.example.b2b.feature.booking.ui.Wb
import com.example.b2b.feature.booking.ui.WbAlert
import com.example.b2b.feature.booking.ui.WbBottomBar
import com.example.b2b.feature.booking.ui.WbButton
import com.example.b2b.feature.booking.ui.WbCard
import com.example.b2b.feature.booking.ui.WbCardLine
import com.example.b2b.feature.booking.ui.WbCardTitle
import com.example.b2b.feature.booking.ui.WbCheckbox
import com.example.b2b.feature.booking.ui.WbDateField
import com.example.b2b.feature.booking.ui.WbDropdownField
import com.example.b2b.feature.booking.ui.WbError
import com.example.b2b.feature.booking.ui.WbField
import com.example.b2b.feature.booking.ui.WbFlightsCard
import com.example.b2b.feature.booking.ui.WbIcons
import com.example.b2b.feature.booking.ui.WbInput
import com.example.b2b.feature.booking.ui.WbInputBorder
import com.example.b2b.feature.booking.ui.WbLabel
import com.example.b2b.feature.booking.ui.WbMuted
import com.example.b2b.feature.booking.ui.WbOrange
import com.example.b2b.feature.booking.ui.WbPageBeige
import com.example.b2b.feature.booking.ui.WbPriceRow
import com.example.b2b.feature.booking.ui.WbPriceTotal
import com.example.b2b.feature.booking.ui.WbPrimary
import com.example.b2b.feature.booking.ui.WbSelectField
import com.example.b2b.feature.booking.ui.WbSoftBlue
import com.example.b2b.feature.booking.ui.WbStep
import com.example.b2b.feature.booking.ui.WbStepHeader
import com.example.b2b.feature.booking.ui.WbStepState
import com.example.b2b.feature.booking.ui.WbTeal
import com.example.b2b.feature.booking.ui.WbTealSoft
import com.example.b2b.feature.booking.ui.WbText
import com.example.b2b.feature.booking.ui.skipOnNext
import com.example.b2b.feature.booking.ui.wbFee
import com.example.b2b.feature.booking.ui.wbLegs

/** S15 Thông tin hành khách (AC-1, AC-2, AC-3) — bố cục theo `FlightPaymentPage.tsx` nhánh mobile (cột trái rồi cột phải xếp dọc). */
@Composable
fun PassengerScreen(
    vm: PassengerViewModel,
    /** ‹ / BACK về S10 — mang theo khách + liên hệ để "Tiếp tục" lại không phải gõ lại (dogfood rushed vòng 3). */
    onBack: (carriedDraftJson: String) -> Unit,
    onSearchAgain: (carriedDraftJson: String) -> Unit,
    onOrder: (orderId: Long, holdFailed: Boolean) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val back = { onBack(vm.carryJson()) }
    androidx.activity.compose.BackHandler(enabled = !ui.submitting, onBack = back)
    LaunchedEffect(vm) { vm.events.collect { if (it is PassengerEvent.OrderCreated) onOrder(it.orderId, it.holdFailed) } }
    LaunchedEffect(vm) {
        while (true) {
            delay(5_000)
            vm.checkTimeout()
        }
    }

    Column(Modifier.fillMaxSize().background(WbPageBeige)) { // web: bg-[#D8D4CE]
        // Ngang + bàn phím mở: bỏ thanh tiêu đề để còn chỗ cho ≥ 2 ô nhập (vòng 8 AC-3); BACK của hệ thống vẫn quay lại.
        if (!hideBarForKeyboard()) AppTopBar("Thông tin hành khách", "‹", "Quay lại", back)
        // Thanh bước đứng yên chỉ khi chưa có form; khi có form nó cuộn cùng form (còn chỗ cho ≥ 2 ô khi bàn phím mở — AC-1).
        if (ui.load != Load.Ready) PassengerStepHeader()
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                when (ui.load) {
                    Load.Loading -> LoadingBody()
                    Load.Network -> NetworkErrorPanel(onRetry = vm::load)
                    Load.Expired -> StatePanel(
                        glyph = "!",
                        title = "Phiên tìm kiếm đã hết hạn",
                        message = "Giá và chỗ của chuyến đã chọn không còn giữ. Tìm lại để chọn chuyến mới — " +
                            "thông tin hành khách đã nhập vẫn được giữ.",
                        actionLabel = "Tìm lại",
                        onAction = { onSearchAgain(vm.carryJson()) },
                    )
                    Load.Ready -> Form(ui, vm)
                    is Load.Forbidden -> ForbiddenPanel(onBack = back, functionCode = (ui.load as Load.Forbidden).functionCode)
                }
            }
        }
        if (ui.load == Load.Ready) {
            // Lỗi khi gửi đặt sát thanh đáy — nằm cuối danh sách thì người dùng tưởng bấm không ăn (dogfood edge vòng 3).
            ui.submitError?.let { WbAlert(it, Modifier.background(Color.White).padding(horizontal = 16.dp, vertical = 8.dp)) }
            if (!hideBarForKeyboard()) {
                WbBottomBar(
                    totalLabel = "Tổng thanh toán",
                    total = Money.format(ui.pricing?.total ?: 0.0, ui.currency),
                    actionLabel = when {
                        ui.submitting -> "Đang xử lý..."
                        ui.uncertain -> "Thử lại"
                        else -> "Tiếp tục"
                    },
                    onAction = vm::submit,
                    enabled = !ui.submitting,
                    modifier = Modifier.imePadding(),
                )
            }
        }
    }

    if (ui.resumeOffer != null) {
        AppConfirmDialog(
            title = "Tiếp tục nháp?",
            message = "Bạn đã nhập thông tin hành khách cho chuyến bay này nhưng chưa đặt xong. " +
                "Tiếp tục với thông tin đã nhập hay bắt đầu lại?",
            confirmLabel = "Tiếp tục nháp",
            dismissLabel = "Bỏ nháp",
            onConfirm = vm::resumeDraft,
            onDismiss = vm::discardDraft,
        )
    }
    ui.duplicateOrderId?.let { id ->
        AppConfirmDialog(
            title = "Đơn hàng đã tồn tại",
            message = "Hệ thống đã có đơn DH$id với cùng hành khách và chuyến bay. " +
                "Thông tin liên hệ của đơn đó vừa được cập nhật theo lần đặt này.",
            confirmLabel = "Xem đơn",
            dismissLabel = "Đóng",
            onConfirm = vm::openDuplicate,
            onDismiss = vm::dismissDuplicate,
        )
    }
}

/** web: dải đầu trang 2 bước — "1 Chi tiết chuyến đi" (teal) ➝ "2 Thanh toán" (primary); đường tiến độ teal 33 %. */
@Composable
private fun PassengerStepHeader(modifier: Modifier = Modifier) {
    WbStepHeader(
        listOf(
            WbStep("Chi tiết chuyến đi", WbStepState.Done, "1"),
            WbStep("Thanh toán", WbStepState.Active, "2"),
        ),
        doneFraction = 0.33f,
        thin = true,
        modifier = modifier,
    )
}

@Composable
private fun LoadingBody() {
    Column(Modifier.fillMaxSize().padding(horizontal = 11.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SkeletonBox(Modifier.fillMaxWidth().height(150.dp))
        SkeletonBox(Modifier.fillMaxWidth().height(56.dp))
        SkeletonBox(Modifier.fillMaxWidth().height(260.dp))
    }
}

@Composable
private fun Form(ui: PassengerUi, vm: PassengerViewModel) {
    val info = ui.info ?: return
    val scroll = rememberScrollState()
    val positions = remember { mutableStateMapOf<String, Int>() }
    var countryPicker by remember { mutableStateOf<Pair<Int, String>?>(null) }
    // web: `expandedDoc = new Set([1])` — khối giấy tờ của khách 1 mở sẵn, khách khác đóng; có lỗi → mở.
    var docOpen by rememberSaveable { mutableStateOf(listOf(1)) }

    // Bấm "Tiếp tục" thiếu ô → cuộn tới khối có lỗi đầu tiên.
    LaunchedEffect(ui.scrollTick) {
        if (ui.scrollTick == 0) return@LaunchedEffect
        val key = ui.firstErrorKey ?: return@LaunchedEffect
        if (key.startsWith("p")) {
            key.substringBefore('.').drop(1).toIntOrNull()?.let { idx -> if (idx !in docOpen) docOpen = docOpen + idx }
        }
        val block = when {
            key.startsWith("p") -> key.substringBefore('.')
            key.startsWith("c.") -> "contact"
            else -> "terms"
        }
        delay(80)
        positions[block]?.let { scroll.animateScrollTo((it - 16).coerceAtLeast(0)) }
    }

    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        PassengerStepHeader()
        // web: `.container` đệm ngang 0.7rem ≈ 11, `py-5` = 20, các thẻ cách nhau `gap-4` = 16
        Column(
            Modifier.padding(horizontal = 11.dp).padding(top = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            WbCard {
                WbCardTitle("Thông tin hành khách")
                // web: dải cảnh báo `bg-[#FFF2E2] border-b border-[#FFE2C2] px-4 py-2.5`
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFFFFF2E2)).padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Lucide.TriangleAlert, null, tint = WbOrange, modifier = Modifier.padding(top = 2.dp).size(18.dp))
                    Wb(
                        "Nhập tên bằng tiếng Anh không dấu, chính xác như trên giấy tờ tùy thân.",
                        13f,
                        FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFFFE2C2)))
                ui.draft.passengers.forEach { p ->
                    Box(Modifier.onGloballyPositioned { positions["p${p.index}"] = it.positionInParent().y.toInt() }) {
                        PaxBlock(
                            p,
                            ui,
                            vm,
                            docIsOpen = p.index in docOpen,
                            onToggleDoc = { docOpen = if (p.index in docOpen) docOpen - p.index else docOpen + p.index },
                            onPickCountry = { field -> countryPicker = p.index to field },
                        )
                    }
                }
            }

            Box(Modifier.onGloballyPositioned { positions["contact"] = it.positionInParent().y.toInt() }) { ContactBlock(ui, vm) }

            if (ui.routes.isNotEmpty()) BaggageBlock(ui, vm)

            Box(Modifier.padding(top = 16.dp)) { VoucherBlock(ui, vm) } // web: `mt-4` cộng với `gap-4`

            // web: thẻ điều khoản `rounded-[16px] px-5 py-2.5`, ô tick + chữ 13 relaxed
            Box(Modifier.onGloballyPositioned { positions["terms"] = it.positionInParent().y.toInt() }) {
                WbCard {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .skipOnNext()
                                .clickable(role = Role.Checkbox, onClick = { vm.setAcceptTerms(!ui.draft.acceptTerms) }),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            WbCheckbox(ui.draft.acceptTerms)
                            val link =
                                SpanStyle(color = WbPrimary, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline)
                            Text(
                                buildAnnotatedString {
                                    append("Tôi đã đọc và đồng ý với ")
                                    withStyle(link) { append("Điều khoản sử dụng") }
                                    append(" và ")
                                    withStyle(link) { append("Chính sách bảo mật") }
                                },
                                fontSize = 13.sp,
                                lineHeight = 21.sp,
                                color = WbText,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        ui.errors["terms"]?.let { WbError(it) }
                    }
                }
            }

            // web: cột phải xếp dưới trên điện thoại — thẻ chuyến bay rồi chi tiết giá
            WbFlightsCard(wbLegs(info), wbFee(info.price?.feeChange), wbFee(info.price?.feeCancel))

            ui.pricing?.let { pr ->
                WbCard(radius = 14.dp) {
                    Column(Modifier.padding(16.dp)) {
                        Wb("Chi tiết giá", 15f, FontWeight.SemiBold, modifier = Modifier.padding(bottom = 12.dp).semantics { heading() })
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            pr.lines.forEach { (label, amount, neg) ->
                                if (neg) {
                                    WbPriceRow(label, Money.format(amount, ui.currency), Color(0xFF2E7D32), Color(0xFF2E7D32))
                                } else {
                                    WbPriceRow(label, Money.format(amount, ui.currency))
                                }
                            }
                            WbPriceTotal("Tổng thanh toán", Money.format(pr.total, ui.currency))
                        }
                    }
                }
            }
        }
    }

    countryPicker?.let { (paxIndex, field) ->
        CountrySheet(
            title = if (field == "nationality") "Quốc tịch" else "Quốc gia cấp hộ chiếu",
            options = ui.config.countries,
            onPick = { v ->
                if (field == "nationality") vm.setNationality(paxIndex, v) else vm.setDocumentCountry(paxIndex, v)
                countryPicker = null
            },
            onDismiss = { countryPicker = null },
        )
    }
}

/** Hai ô cạnh nhau (`grid grid-cols-2 gap-3`); ô lẻ cuối chiếm nửa hàng. */
@Composable
private fun TwoCols(left: @Composable () -> Unit, right: (@Composable () -> Unit)?) {
    // Màn hẹp / chữ lớn (< 380): hai ô xếp dọc để ngày sinh, số giấy tờ hiện đủ (vòng 12 AC-4, dogfood mobile #5).
    if (com.example.b2b.core.designsystem.isNarrowLayout()) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            left()
            right?.invoke()
        }
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.weight(1f)) { left() }
        Box(Modifier.weight(1f)) { right?.invoke() }
    }
}

@Composable
private fun PaxBlock(
    p: PaxDraft,
    ui: PassengerUi,
    vm: PassengerViewModel,
    docIsOpen: Boolean,
    onToggleDoc: () -> Unit,
    onPickCountry: (String) -> Unit,
) {
    val info = ui.info ?: return
    val f = PaxFields.of(info.isVJ, info.flightType, p.type)
    val open = p.index in ui.expanded
    val k = "p${p.index}"
    val hasError = ui.errors.keys.any { it.startsWith("$k.") }
    Column {
        // web: đầu khách `px-4 py-3 bg-[#E4E8FF] border-y border-[#D1E0FF]/40`, chữ 14 / 600; khách 2+ bấm được + chevron primary 16
        Row(
            Modifier
                .fillMaxWidth()
                .background(WbSoftBlue)
                .then(
                    if (p.index > 1) {
                        Modifier.skipOnNext().clickable(
                            role = Role.Button,
                            onClick = { vm.toggleExpanded(p.index) }
                        )
                    } else {
                        Modifier
                    }
                )
                .heightIn(min = 44.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Wb(Booking.paxTitle(p), 14f, FontWeight.SemiBold, modifier = Modifier.weight(1f).semantics { heading() })
            if (p.index > 1) {
                Icon(
                    Lucide.ChevronDown,
                    contentDescription = if (open) "Thu gọn" else "Mở rộng",
                    tint = WbPrimary,
                    modifier = Modifier.size(16.dp).rotate(if (open) 180f else 0f),
                )
            }
        }
        if (!open) {
            // web: gợi ý `px-4 py-2.5 bg-[#FAFAFA] border-b border-[#F0F0F0]` chữ 12 muted
            Column(Modifier.fillMaxWidth().background(Color(0xFFFAFAFA)).padding(horizontal = 16.dp, vertical = 10.dp)) {
                Wb(
                    p.fullName.ifBlank { "Nhấn vào tiêu đề để nhập thông tin hành khách này" },
                    12f,
                    color = if (hasError) com.example.b2b.feature.booking.ui.WbError else WbMuted,
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF0F0F0)))
            return@Column
        }
        // Giới tính · Họ ; Chữ đệm và tên (lưới 2 cột, gap 12, đệm px16 py12)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TwoCols(
                {
                    WbDropdownField(
                        "Giới tính",
                        ui.config.genders.map { it.value to it.text },
                        p.gender,
                        "Giới tính",
                        { vm.setGender(p.index, it) },
                        Modifier.skipOnNext(),
                        required = true,
                    )
                },
                {
                    WbField(
                        "Họ",
                        p.lastName,
                        { vm.setLastName(p.index, it) },
                        required = true,
                        placeholder = "vd: NGUYEN",
                        error = ui.errors["$k.lastName"],
                    )
                },
            )
            WbField(
                "Chữ đệm và tên",
                p.firstName,
                { vm.setFirstName(p.index, it) },
                required = true,
                placeholder = "vd: VAN ANH",
                error = ui.errors["$k.firstName"],
            )
        }
        if (f.requiredCount > 0) {
            // web: dải `px-4 py-2.5 border-t border-[#F0F0F0] bg-[#F4F6FF]` chữ 13 / 600 primary + huy hiệu cam "n bắt buộc" + chevron 14
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF0F0F0)))
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF4F6FF))
                    .skipOnNext()
                    .clickable(role = Role.Button, onClick = onToggleDoc)
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Tiêu đề + huy hiệu xuống dòng được; huy hiệu không bẻ giữa từ ở chữ 1.5 (vòng 11 AC-7, dogfood mobile #4).
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Wb("Thông tin giấy tờ / hộ chiếu", 13f, FontWeight.SemiBold, WbPrimary)
                    Box(Modifier.background(AppColors.WarningSoft, CircleShape).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        // Huy hiệu cam theo cặp token `--color-warning` trên `--color-warning-soft` (vòng 12 AC-7; `#FF5E00` chỉ 2,55:1).
                        Wb("${f.requiredCount} bắt buộc", 11f, FontWeight.SemiBold, AppColors.Warning, maxLines = 1)
                    }
                }
                Icon(Lucide.ChevronDown, null, tint = WbPrimary, modifier = Modifier.size(14.dp).rotate(if (docIsOpen) 180f else 0f))
            }
            if (docIsOpen) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF0F0F0)))
                DocFields(p, ui, vm, f, k, onPickCountry)
            }
        }
    }
}

@Composable
private fun DocFields(p: PaxDraft, ui: PassengerUi, vm: PassengerViewModel, f: PaxFields, k: String, onPickCountry: (String) -> Unit) {
    val cells = buildList<@Composable () -> Unit> {
        if (f.birthday) {
            add {
                WbDateField(
                    "Ngày sinh",
                    p.birthday,
                    { vm.setBirthday(p.index, it) },
                    required = true,
                    error = ui.errors["$k.birthday"],
                    // Khoảng theo loại hành khách (người lớn / trẻ em / em bé) như quy tắc kiểm; không có thì tới hôm nay.
                    minDate = p.minDate?.let { runCatching { java.time.LocalDate.parse(it.take(10)) }.getOrNull() }
                        ?: com.example.b2b.core.designsystem.DateFieldMin,
                    maxDate = p.maxDate?.let { runCatching { java.time.LocalDate.parse(it.take(10)) }.getOrNull() }
                        ?: java.time.LocalDate.now(),
                )
            }
        }
        if (f.documentType) {
            add {
                WbDropdownField(
                    "Loại giấy tờ",
                    ui.config.documentTypes.map { it.value to (if (it.value.equals("Passport", true)) "Hộ chiếu" else it.text) },
                    p.documentType,
                    "Loại giấy tờ",
                    { vm.setDocumentType(p.index, it) },
                    Modifier.skipOnNext(),
                )
            }
        }
        if (f.documentNumber) {
            add {
                WbField(
                    // Trẻ em / em bé thường chỉ có giấy khai sinh — nói rõ nhập số nào (dogfood newbie vòng 3).
                    if (p.type == "ADT") f.documentLabel else "${f.documentLabel}/Giấy khai sinh",
                    p.documentNumber,
                    { vm.setDocumentNumber(p.index, it) },
                    required = true,
                    placeholder = "Nhập số...",
                    error = ui.errors["$k.documentNumber"],
                )
            }
        }
        if (f.passportExtras) {
            add {
                WbSelectField(
                    "Quốc tịch",
                    countryName(ui.config.countries, p.nationality),
                    "Chọn quốc tịch",
                    { onPickCountry("nationality") },
                    Modifier.skipOnNext(),
                    required = true,
                    error = ui.errors["$k.nationality"],
                )
            }
            add {
                WbSelectField(
                    "Quốc gia cấp HC",
                    countryName(ui.config.countries, p.documentCountry),
                    "Chọn quốc gia",
                    { onPickCountry("documentCountry") },
                    Modifier.skipOnNext(),
                )
            }
            add {
                WbDateField(
                    "Ngày hết hạn HC",
                    p.documentExpired,
                    { vm.setDocumentExpired(p.index, it) },
                    error = ui.errors["$k.documentExpired"],
                    minDate = java.time.LocalDate.now().plusDays(1),
                    maxDate = java.time.LocalDate.now().plusYears(15),
                )
            }
        }
    }
    Column(
        Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        cells.chunked(2).forEach { row -> TwoCols(row[0], row.getOrNull(1)) }
    }
}

private fun countryName(list: List<OptionDto>, code: String): String? =
    if (code.isBlank()) null else list.firstOrNull { it.value == code }?.text ?: if (code == "VNM") "Việt Nam" else code

@Composable
private fun ContactBlock(ui: PassengerUi, vm: PassengerViewModel) {
    val c = ui.draft.contact
    val pax1 = ui.draft.passengers.firstOrNull()
    WbCard {
        // web: đầu thẻ cột (mobile): tiêu đề 15 + "(nhận vé / phiếu thanh toán)" 12, rồi ô tick "Dùng chung với hành khách 1" 13 / 600 primary
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                buildAnnotatedString {
                    append("Thông tin liên hệ")
                    withStyle(
                        SpanStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = WbMuted)
                    ) { append(" (nhận vé / phiếu thanh toán)") }
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = WbText,
                modifier = Modifier.semantics { heading() },
            )
            Row(
                Modifier
                    .heightIn(min = 44.dp)
                    .skipOnNext()
                    .clickable(role = Role.Checkbox, onClick = { vm.setContact("fullName") { it.copy(sameAsPax1 = !it.sameAsPax1) } }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WbCheckbox(c.sameAsPax1)
                Wb("Dùng chung với hành khách 1", 13f, FontWeight.SemiBold, WbPrimary, modifier = Modifier.weight(1f))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(WbCardLine))
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (c.sameAsPax1) {
                WbField(
                    "Họ tên người liên hệ",
                    pax1?.fullName.orEmpty(),
                    {},
                    required = true,
                    enabled = false,
                    placeholder = "Theo hành khách 1"
                )
            } else {
                WbField(
                    "Họ tên người liên hệ",
                    c.fullName,
                    { v -> vm.setContact("fullName") { it.copy(fullName = v) } },
                    required = true,
                    placeholder = "vd: NGUYEN VAN AN (Họ + Tên đệm + Tên)",
                    error = ui.errors["c.fullName"],
                )
            }
            // web: nhãn "Điện thoại di động*" + ô mã vùng rộng 90 + ô số
            Column(Modifier.fillMaxWidth()) {
                WbLabel("Điện thoại di động", required = true)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    Row(
                        Modifier
                            .widthIn(min = 90.dp)
                            .heightIn(min = 50.dp)
                            .background(Color.White, RoundedCornerShape(8.dp))
                            .border(1.dp, WbInputBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(Modifier.size(16.dp).background(Color(0xFFCB221B), CircleShape), contentAlignment = Alignment.Center) {
                            Text("★", fontSize = 8.sp, color = Color(0xFFFFFF00))
                        }
                        Wb("+84", 13f, FontWeight.SemiBold, maxLines = 1)
                        Icon(Lucide.ChevronDown, null, tint = Color(0xFF8C8C8C), modifier = Modifier.size(14.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        WbInput(
                            c.phone,
                            { v -> vm.setContact("phone") { it.copy(phone = NameFormat.phone(v)) } },
                            placeholder = "Nhập số điện thoại",
                            error = ui.errors["c.phone"] != null,
                            keyboardType = KeyboardType.Phone,
                            description = "Điện thoại di động (+84)",
                        )
                        ui.errors["c.phone"]?.let { WbError(it) }
                    }
                }
            }
            WbField(
                "Email",
                c.email,
                { v -> vm.setContact("email") { it.copy(email = v.trim()) } },
                required = true,
                placeholder = "vd: email@gmail.com",
                keyboardType = KeyboardType.Email,
                error = ui.errors["c.email"],
            )
        }
    }
}

@Composable
private fun BaggageBlock(ui: PassengerUi, vm: PassengerViewModel) {
    WbCard {
        WbCardTitle("Hành lý ký gửi")
        ui.draft.passengers.forEachIndexed { i, p ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF0F0F0)))
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                // web `BaggageSelector`: vòng 32 teal 20 % + luggage 20; "Hành lý ký gửi" 14 / bold; "Dành cho hành khách {tên}" 11 muted (tên teal 600)
                Row(
                    Modifier.padding(bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(Modifier.size(32.dp).background(WbTealSoft, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(WbIcons.Luggage, null, tint = WbTeal, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Wb("Hành lý ký gửi", 14f, FontWeight.Bold, lineHeight = 17f)
                        Text(
                            buildAnnotatedString {
                                append("Dành cho hành khách ")
                                withStyle(SpanStyle(color = WbTeal, fontWeight = FontWeight.SemiBold)) {
                                    append(p.fullName.ifBlank { "Hành khách ${p.index}" })
                                }
                            },
                            fontSize = 11.sp,
                            color = WbMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    ui.routes.forEachIndexed { ri, r ->
                        val rk = Booking.routeKey(r)
                        val chosen = ui.draft.baggages["${p.index}|$rk"]
                        val shape = RoundedCornerShape(16.dp)
                        Column(Modifier.fillMaxWidth().background(Color.White, shape).border(1.dp, Color(0xFFE8E8E8), shape).clip(shape)) {
                            Row(
                                Modifier.fillMaxWidth().background(Color(0xFFFAFAFA)).padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Lucide.Plane, null, tint = WbPrimary, modifier = Modifier.size(16.dp).rotate(if (ri > 0) 180f else 0f))
                                Text(
                                    buildAnnotatedString {
                                        append("CHẶNG ${r.depAirport} ")
                                        withStyle(SpanStyle(color = WbMuted, fontWeight = FontWeight.Normal)) { append("➝") }
                                        append(" ${r.arrAirport}")
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = WbText,
                                    letterSpacing = 0.3.sp,
                                )
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE8E8E8)))
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp).skipOnNext(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                BagOption("0 KG", "Mặc định", chosen == null) { vm.setBaggage(p.index, rk, null) }
                                Booking.options(r, ui.currency).forEach { o ->
                                    BagOption(o.label, o.priceLabel, chosen == o.key) { vm.setBaggage(p.index, rk, o.key) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** web: ô 84 × 96, bo 12, viền 2 (chọn: primary + nền #F5F7FF; không: #E8E8E8), dấu ✓ tròn 20 ở góc phải trên. */
@Composable
private fun BagOption(unit: String, price: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            // Cao / rộng theo chữ, tối thiểu 84 × 96 (cố định từng cắt "+270.00" ở chữ 1.5 — dogfood mobile #5).
            .widthIn(min = 84.dp)
            .heightIn(min = 96.dp)
            .background(if (selected) Color(0xFFF5F7FF) else Color.White, shape)
            .border(2.dp, if (selected) WbPrimary else Color(0xFFE8E8E8), shape)
            .clip(shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "$unit, $price" },
    ) {
        Column(
            Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                WbIcons.Luggage,
                null,
                tint = if (selected) WbPrimary else Color(0xFFA0AABF),
                modifier = Modifier.padding(bottom = 6.dp).size(24.dp)
            )
            Wb(unit, 14f, FontWeight.Bold, if (selected) WbPrimary else WbText, lineHeight = 17f, maxLines = 1)
            Wb(
                price,
                10f,
                FontWeight.SemiBold,
                if (selected) WbPrimary else WbMuted,
                align = TextAlign.Center,
                lineHeight = 13f,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (selected) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(8.dp).size(20.dp).background(WbPrimary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Lucide.Check, null, tint = Color.White, modifier = Modifier.size(12.dp))
            }
        }
    }
}

@Composable
private fun VoucherBlock(ui: PassengerUi, vm: PassengerViewModel) {
    val applied = ui.appliedVoucher
    val green = AppColors.Success
    WbCard {
        Column(Modifier.padding(20.dp)) {
            // web `VoucherInput`: vòng 36 cam 10 % + ticket 20; "Mã giảm giá" 15 / bold; phụ đề 12 muted; cách đáy 16
            Row(
                Modifier.padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.size(36.dp).background(WbOrange.copy(alpha = 0.1f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Lucide.Ticket, null, tint = WbOrange, modifier = Modifier.size(20.dp))
                }
                Column {
                    Wb("Mã giảm giá", 15f, FontWeight.Bold, lineHeight = 18f, modifier = Modifier.semantics { heading() })
                    Wb("Nhập mã hoặc chọn từ danh sách bên dưới", 12f, color = WbMuted, lineHeight = 16f)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // web: ô cao 44, bo 10, chữ 15 / 500, focus + hover viền cam
                    WbInput(
                        ui.voucherCode,
                        vm::setVoucherCode,
                        placeholder = "VD: DEMOTRAVEL2024",
                        height = 44.dp,
                        radius = 10.dp,
                        focusColor = WbOrange,
                        textSize = 15f,
                        // Ô cuối form: Done (đóng bàn phím) + áp mã luôn, không "Tiếp" vào khoảng không (AC-1).
                        imeAction = ImeAction.Done,
                        onImeAction = vm::applyVoucher,
                        clearable = true,
                        description = "Mã giảm giá",
                    )
                    val isApplied = applied != null && applied.voucher.equals(ui.voucherCode, ignoreCase = true)
                    val checking = ui.voucher is VoucherState.Checking
                    val canApply = ui.voucherCode.isNotBlank() && !checking
                    WbButton(
                        when {
                            checking -> "Đang kiểm tra…"
                            isApplied -> "Đã áp dụng"
                            else -> "Áp dụng ngay"
                        },
                        vm::applyVoucher,
                        Modifier.fillMaxWidth().skipOnNext(),
                        enabled = canApply,
                        radius = 10.dp,
                        height = 44.dp,
                        size = 14f,
                        container = if (isApplied) green else WbOrange,
                    )
                }
                when (val v = ui.voucher) {
                    is VoucherState.Applied -> Row(verticalAlignment = Alignment.CenterVertically) {
                        // Đã gõ mã khác sau khi áp: nói rõ mã nào đang được dùng thay vì câu "thành công" (dogfood vòng 3).
                        val same = v.dto.voucher.equals(ui.voucherCode, ignoreCase = true)
                        Wb(
                            if (same) {
                                "Tuyệt vời! Áp dụng mã giảm giá thành công."
                            } else {
                                "Đang dùng mã ${v.dto.voucher}. Bấm \"Áp dụng ngay\" để thay bằng mã mới."
                            },
                            13f,
                            FontWeight.Medium,
                            green,
                            modifier = Modifier.weight(1f),
                        )
                        LinkButton("Bỏ mã", vm::removeVoucher)
                    }
                    is VoucherState.Invalid -> WbAlert(v.message)
                    else -> Unit
                }
                if (ui.vouchers.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).skipOnNext(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ui.vouchers.forEach { o ->
                            val code = o.voucher.replace(HTML_TAG, "").trim()
                            val active = ui.voucherCode.equals(code, ignoreCase = true) || applied?.voucher == o.voucher
                            var desc = o.text.replace(HTML_TAG, "").trim()
                            if (desc.lowercase().startsWith(code.lowercase())) {
                                desc = desc.substring(code.length).trim().replace(LEADING_MARK, "").removeSuffix(")").trim()
                            }
                            val pure = PURE_MONEY.matches(desc) || PURE_PERCENT.matches(desc)
                            VoucherCard(code, if (pure) "Giảm $desc" else desc, active, green) { vm.pickVoucher(o.voucher) }
                        }
                    }
                }
            }
        }
    }
}

private val HTML_TAG = Regex("<[^>]*>?")
private val LEADING_MARK = Regex("^[-:()]+\\s*")
private val PURE_MONEY = Regex("^\\d{1,3}([.,]\\d{3})*\\s*(VND|VNĐ|đ|d)$", RegexOption.IGNORE_CASE)
private val PURE_PERCENT = Regex("^\\d+(\\.\\d+)?\\s*%$")

/** web: thẻ 220 rộng, bo 12, viền 2 (chọn: cam + nền #FFF9F5), ticket 18 + mã 15 / bold, mô tả 13 / 500 (xanh #10B981 hoặc cam khi chọn). */
@Composable
private fun VoucherCard(code: String, desc: String, active: Boolean, green: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .width(220.dp)
            .background(if (active) Color(0xFFFFF9F5) else Color.White, shape)
            .border(2.dp, if (active) WbOrange else Color(0xFFF0F0F0), shape)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp),
    ) {
        Row(
            Modifier.padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Lucide.Ticket, null, tint = if (active) WbOrange else Color(0xFFA0AABF), modifier = Modifier.size(18.dp))
            Wb(code, 15f, FontWeight.Bold, if (active) WbOrange else WbText, maxLines = 1)
        }
        if (desc.isNotBlank()) Wb(desc, 13f, FontWeight.Medium, if (active) WbOrange else green, maxLines = 2, lineHeight = 16f)
    }
}

@Composable
private fun CountrySheet(title: String, options: List<OptionDto>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    AppBottomSheet(title = title, onDismiss = onDismiss) {
        AppTextField("Tìm quốc gia", q, { q = it }, placeholder = "VD: Nhật Bản", imeAction = ImeAction.Search, clearable = true)
        val key = q.trim().lowercase()
        options.filter { key.isEmpty() || it.text.lowercase().contains(key) || it.value.lowercase().contains(key) }.take(80).forEach { o ->
            Text(
                "${o.text} (${o.value})",
                fontSize = 14.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clickable(role = Role.Button, onClick = { onPick(o.value) })
                    .padding(vertical = 8.dp),
            )
        }
    }
}
