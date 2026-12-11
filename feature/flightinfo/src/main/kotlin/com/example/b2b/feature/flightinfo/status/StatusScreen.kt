package com.example.b2b.feature.flightinfo.status

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppDatePickerDialog
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.model.VnDate
import com.example.b2b.core.network.ApiException
import com.example.b2b.feature.flightinfo.DateLine
import com.example.b2b.feature.flightinfo.FlightInfoFormat
import com.example.b2b.feature.flightinfo.FormCard
import com.example.b2b.feature.flightinfo.GradientPage
import com.example.b2b.feature.flightinfo.InfoButton
import com.example.b2b.feature.flightinfo.InfoEmpty
import com.example.b2b.feature.flightinfo.InfoLine
import com.example.b2b.feature.flightinfo.InfoText
import com.example.b2b.feature.flightinfo.ScrollToResult
import com.example.b2b.feature.flightinfo.Slate500
import com.example.b2b.feature.flightinfo.WebBorder
import com.example.b2b.feature.flightinfo.WebDanger
import com.example.b2b.feature.flightinfo.WebIcons
import com.example.b2b.feature.flightinfo.WebMuted
import com.example.b2b.feature.flightinfo.WebPrimary
import com.example.b2b.feature.flightinfo.WebText
import com.example.b2b.feature.flightinfo.data.FlightInfoRepository
import com.example.b2b.feature.flightinfo.data.StatusItemDto

data class StatusUi(
    val number: String = "",
    val numberError: String? = null,
    val date: LocalDate = LocalDate.now(),
    val loading: Boolean = false,
    val error: Boolean = false,
    val errorMessage: String = FlightInfoFormat.LOAD_FAILED,
    /** null = chưa tra. */
    val items: List<StatusItemDto>? = null,
    /** Số hiệu + ngày của lần tra (câu rỗng). */
    val searchedLabel: Pair<String, LocalDate>? = null,
    val detail: StatusItemDto? = null,
)

/** S14 Trạng thái chuyến bay (AC-7): chỉ chế độ số hiệu (DECISIONS 2026-09-30). */
@HiltViewModel
class StatusViewModel @Inject constructor(
    private val repo: FlightInfoRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(
        StatusUi(
            number = saved.get<String>("number").orEmpty(),
            date = saved.get<String>("date")?.let(VnDate::parseIso) ?: LocalDate.now(),
        ),
    )
    val ui: StateFlow<StatusUi> = _ui.asStateFlow()

    /** Tự viết hoa khi gõ (như web). */
    fun onNumber(text: String) {
        val v = FlightInfoFormat.sanitizeInput(text)
        saved["number"] = v
        // Đổi số hiệu → bỏ kết quả của số hiệu cũ (dogfood breaker vòng 2).
        _ui.update { it.copy(number = v, numberError = null, items = null, error = false) }
    }

    fun setDate(d: LocalDate) {
        saved["date"] = VnDate.iso(d)
        _ui.update { it.copy(date = d) }
    }

    fun search() {
        val s = _ui.value
        if (s.loading) return
        val n = FlightInfoFormat.normalizeFlightNumber(s.number)
        if (n == null) {
            val msg = when {
                s.number.isBlank() -> "Bắt buộc" // để trống là thiếu, không phải "không hợp lệ" (báo cáo test 2026-10-01)
                FlightInfoFormat.isDigitAirline(s.number) -> "Hệ thống chưa tra được hãng có mã chứa số (ví dụ 9G, 0V)"
                else -> "Số hiệu không hợp lệ (ví dụ: VN1234)"
            }
            _ui.update { it.copy(numberError = msg, items = null, error = false) }
            return
        }
        _ui.update { it.copy(loading = true, error = false, number = n) }
        viewModelScope.launch {
            try {
                val items = repo.status(n, VnDate.iso(s.date))
                _ui.update { it.copy(loading = false, items = items, searchedLabel = n to s.date) }
            } catch (e: ApiException) {
                _ui.update { it.copy(loading = false, error = true, errorMessage = FlightInfoFormat.errorMessage(e), items = null) }
            }
        }
    }

    fun openDetail(item: StatusItemDto?) = _ui.update { it.copy(detail = item) }
}

@Composable
fun StatusScreen(vm: StatusViewModel, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    ScrollToResult(ui.loading, listState)
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val submit = {
        keyboard?.hide()
        vm.search()
    }
    Column(Modifier.fillMaxSize().background(Color(0xFFF2F2F2))) {
        AppTopBar("Trạng thái chuyến bay", "‹", "Quay lại", onBack)
        GradientPage {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    Modifier.widthIn(max = 720.dp).fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item(key = "form") { StatusForm(ui, vm, submit) { picking = true } }
                    when {
                        ui.loading -> item(key = "loading") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                                InfoText("Đang tra cứu trạng thái chuyến bay...", color = Slate500, size = 14f)
                            }
                        }
                        ui.error -> item(key = "error") {
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                InfoText(ui.errorMessage, color = AppColors.Danger, size = 14f, maxLines = 3)
                                // Nút thật ≥ 48dp (vòng 13 AC-5d, dogfood edge #5) thay cho chữ trần 44dp.
                                LinkButton("Thử lại", vm::search, color = WebPrimary)
                            }
                        }
                        ui.items == null -> Unit
                        ui.items!!.isEmpty() -> item(key = "empty") {
                            val (n, d) = ui.searchedLabel ?: (ui.number to ui.date)
                            InfoEmpty("Không tìm thấy chuyến bay") {
                                Text(
                                    buildAnnotatedString {
                                        append("Số hiệu ")
                                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(n) }
                                        append(" ngày ")
                                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(longDate(d)) }
                                        append(" chưa có trong hệ thống. Dữ liệu chỉ gồm các chuyến đã đặt qua DemoTravel.")
                                    },
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                    color = Slate500,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        else -> {
                            item(key = "route") { RouteSummary(ui.items!!.first(), ui.searchedLabel?.second ?: ui.date) }
                            itemsIndexed(ui.items!!, key = { i, it -> "${it.depAirport}${it.arrAirport}#$i" }) { _, it ->
                                StatusCard(it) { vm.openDetail(it) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (picking) {
        AppDatePickerDialog(ui.date, LocalDate.now().minusDays(30), {
            vm.setDate(it)
            picking = false
        }, { picking = false })
    }
    ui.detail?.let { d -> StatusDetailSheet(d, ui.searchedLabel?.second ?: ui.date) { vm.openDetail(null) } }
}

private fun longDate(d: LocalDate): String {
    val dow = listOf("thứ hai", "thứ ba", "thứ tư", "thứ năm", "thứ sáu", "thứ bảy", "chủ nhật")[d.dayOfWeek.value - 1]
    return "$dow %02d tháng %02d, %d".format(d.dayOfMonth, d.monthValue, d.year)
}

/** web: thẻ form — px 16 / pt 12 / pb 16; dòng số hiệu (icon tìm primary 16), dòng ngày, nút "Tìm chuyến bay", chú thích 11. */
@Composable
private fun StatusForm(ui: StatusUi, vm: StatusViewModel, submit: () -> Unit, pickDate: () -> Unit) {
    FormCard {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp)) {
            InfoLine {
                Icon(Lucide.Search, null, tint = WebPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (ui.number.isEmpty()) InfoText("Nhập số hiệu chuyến bay (VD: VN1234)", color = Color(0xFFBFBFBF))
                    BasicTextField(
                        value = ui.number,
                        onValueChange = vm::onNumber,
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 12.sp, lineHeight = 18.857.sp, color = WebText),
                        cursorBrush = SolidColor(WebPrimary),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit() }),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Số hiệu chuyến bay" },
                    )
                }
                if (ui.number.isNotEmpty()) {
                    Box(
                        Modifier.size(32.dp).clickable(role = Role.Button) { vm.onNumber("") }.semantics { contentDescription = "Xoá chữ" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(12.dp).background(Color(0xFFBFBFBF), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Lucide.X, null, tint = Color.White, modifier = Modifier.size(9.dp))
                        }
                    }
                }
            }
            ui.numberError?.let { InfoText(it, Modifier.padding(top = 4.dp), color = WebDanger, maxLines = 3) }
            DateLine("Ngày bay", ui.date, pickDate)
            Spacer(Modifier.height(16.dp))
            InfoButton("Tìm chuyến bay", "Đang tìm…", ui.loading, submit)
            Text(
                FlightInfoFormat.STATUS_NOTE,
                Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp),
                fontSize = 11.sp,
                lineHeight = 17.286.sp,
                color = WebMuted,
            )
        }
    }
}

/** web `route summary`: thẻ bo 14 viền `#dbdbdb`, giữa: "✈ Chặng bay" (14 / 600 primary), hai đầu mút 13 / 600, dòng ngày 12 / 600. */
@Composable
private fun RouteSummary(first: StatusItemDto, date: LocalDate) {
    val shape = RoundedCornerShape(14.dp)
    fun city(name: String?, code: String?) = (name?.takeIf { it.isNotBlank() } ?: code.orEmpty()) + " (${code.orEmpty()}), Việt Nam"
    Column(
        Modifier.fillMaxWidth().background(Color.White, shape).border(1.dp, WebBorder, shape).padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.Plane, null, tint = WebPrimary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Chặng bay", fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = WebPrimary)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                city(first.depCity, first.depAirport),
                Modifier.weight(1f),
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = WebText,
                textAlign = TextAlign.End,
            )
            Icon(WebIcons.PlaneTakeoff, null, tint = WebMuted, modifier = Modifier.size(22.dp))
            Text(
                city(first.arrCity, first.arrAirport),
                Modifier.weight(1f),
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = WebText,
            )
        }
        Text(
            longDate(date),
            Modifier.padding(top = 6.dp),
            fontSize = 12.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = WebText
        )
    }
}

/** web `FlightStatusCard`: bo 20, viền `#eaeaea`; đầu p 8 (hãng 12 / 600 + số hiệu 12 + "Xem chi tiết ›"), kẻ, hàng giờ px 12 py 8. */
@Composable
private fun StatusCard(it: StatusItemDto, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val line = Color(0xFFEAEAEA)
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(1.dp, shape)
            .background(Color.White, shape)
            .border(1.dp, line, shape)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                InfoText(it.airline.orEmpty(), Modifier.weight(1f, fill = false), weight = FontWeight.SemiBold)
                InfoText(FlightInfoFormat.flightNumber(it.airline, it.flightNumber), color = Color(0xFF7A7A7A))
            }
            Spacer(Modifier.width(8.dp))
            Text("Xem chi tiết", fontSize = 12.sp, lineHeight = 18.857.sp, fontWeight = FontWeight.SemiBold, color = WebPrimary)
            Icon(Lucide.ChevronRight, null, tint = WebPrimary, modifier = Modifier.size(14.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(line))
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Endpoint(it.scheduledDep, it.depAirport)
            Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE2E2E2)))
                Text(
                    if (it.isDirect != false) "Bay thẳng" else "Nối chuyến",
                    Modifier
                        .background(Color.White, RoundedCornerShape(50))
                        .border(1.dp, Color(0xFFE2E2E2), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                    color = WebText,
                    maxLines = 1,
                )
            }
            Endpoint(it.scheduledArr, it.arrAirport)
        }
    }
}

@Composable
private fun Endpoint(time: String?, code: String?) {
    Column(Modifier.widthIn(min = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(time.orEmpty(), fontSize = 16.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = WebText)
        Text(
            code.orEmpty().uppercase(),
            Modifier.padding(top = 6.dp),
            fontSize = 13.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.65.sp,
            color = WebText,
        )
    }
}

/** Tấm chi tiết theo `FlightStatusDetailModal`: hai đầu "Đã lên lịch / Thực tế", giờ lớn 18, trục 2 có tiến độ, mã sân bay 14, tên + huy hiệu, nhà ga, ngày. */
@Composable
private fun StatusDetailSheet(d: StatusItemDto, date: LocalDate, onDismiss: () -> Unit) {
    val (badge, kind) = FlightInfoFormat.statusBadge(d.status)
    val cancelled = d.status.equals("cancelled", ignoreCase = true)
    val departed = d.status.equals("departed", ignoreCase = true)
    val landed = d.status.equals("landed", ignoreCase = true)
    val showActual = !cancelled && !d.status.equals("rescheduled", ignoreCase = true)
    val progress = when {
        landed -> 1f
        departed -> 0.55f
        else -> 0f
    }
    val (bg, fg) = when (kind) {
        TagKind.Failed -> Color(0xFFFFDDDD) to Color(0xFF960000)
        TagKind.Pending -> Color(0xFFFFEEC0) to Color(0xFF973A00)
        else -> Color(0xFFBBF5BD) to Color(0xFF07620A)
    }
    val green = Color(0xFF07620A)
    AppBottomSheet("${d.airline.orEmpty()} ${FlightInfoFormat.flightNumber(d.airline, d.flightNumber)}".trim(), onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    InfoText(if (cancelled) "Đã hủy" else "Đã lên lịch ${d.scheduledDep.orEmpty()}", size = 12f)
                    if (showActual) InfoText("Thực tế", Modifier.padding(top = 2.dp), size = 11f)
                }
                Column(horizontalAlignment = Alignment.End) {
                    InfoText(if (cancelled) "Đã hủy" else "Đã lên lịch ${d.scheduledArr.orEmpty()}", size = 12f)
                    if (showActual) InfoText("Thực tế", Modifier.padding(top = 2.dp), size = 11f)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    d.actualDep?.takeIf { it.isNotBlank() } ?: d.scheduledDep.orEmpty(),
                    Modifier.width(90.dp),
                    fontSize = 18.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WebText,
                )
                Box(Modifier.weight(1f).padding(horizontal = 8.dp).height(16.dp), contentAlignment = Alignment.CenterStart) {
                    Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0xFFE2E2E2)))
                    Box(Modifier.fillMaxWidth(progress).height(2.dp).background(green))
                    Row(Modifier.fillMaxWidth()) {
                        if (progress > 0f) Spacer(Modifier.weight(progress))
                        Icon(Lucide.Plane, null, tint = green, modifier = Modifier.size(16.dp))
                        if (progress < 1f) Spacer(Modifier.weight(1f - progress))
                    }
                }
                Text(
                    d.actualArr?.takeIf { it.isNotBlank() } ?: d.scheduledArr.orEmpty(),
                    Modifier.width(90.dp),
                    fontSize = 18.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WebText,
                    textAlign = TextAlign.End,
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    d.depAirport.orEmpty().uppercase(),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.7.sp,
                    color = WebText
                )
                Text(
                    d.arrAirport.orEmpty().uppercase(),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.7.sp,
                    color = WebText
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(d.depCity.orEmpty(), Modifier.weight(1f), fontSize = 12.sp, lineHeight = 18.sp, color = WebText)
                Text(
                    badge,
                    Modifier
                        .background(bg, RoundedCornerShape(20.dp))
                        .border(1.dp, fg, RoundedCornerShape(20.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                    color = fg,
                    maxLines = 1,
                )
                Text(
                    d.arrCity.orEmpty(),
                    Modifier.weight(1f),
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = WebText,
                    textAlign = TextAlign.End
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                InfoText(FlightInfoFormat.NOT_UPDATED, size = 12f)
                InfoText(FlightInfoFormat.NOT_UPDATED, size = 12f)
            }
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                InfoText(VnDate.ddMMyyyy(date), color = Color(0xFF7A7A7A))
                InfoText(VnDate.ddMMyyyy(date), color = Color(0xFF7A7A7A))
            }
        }
    }
}
