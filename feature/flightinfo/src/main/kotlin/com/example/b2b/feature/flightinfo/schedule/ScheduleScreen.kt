package com.example.b2b.feature.flightinfo.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppDatePickerDialog
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.model.AirportChoice
import com.example.b2b.core.model.VnDate
import com.example.b2b.core.network.ApiException
import com.example.b2b.feature.flightinfo.DateLine
import com.example.b2b.feature.flightinfo.FlightInfoFormat
import com.example.b2b.feature.flightinfo.FormCard
import com.example.b2b.feature.flightinfo.GradientPage
import com.example.b2b.feature.flightinfo.InfoButton
import com.example.b2b.feature.flightinfo.InfoSwap
import com.example.b2b.feature.flightinfo.InfoText
import com.example.b2b.feature.flightinfo.PlaceLine
import com.example.b2b.feature.flightinfo.ScrollToResult
import com.example.b2b.feature.flightinfo.Slate500
import com.example.b2b.feature.flightinfo.WebBorder
import com.example.b2b.feature.flightinfo.WebIcons
import com.example.b2b.feature.flightinfo.WebMuted
import com.example.b2b.feature.flightinfo.WebPrimary
import com.example.b2b.feature.flightinfo.WebText
import com.example.b2b.feature.flightinfo.data.FlightInfoRepository
import com.example.b2b.feature.flightinfo.data.ScheduleItemDto

enum class ScheduleSort(val label: String) { DURATION("Thời gian bay"), DEPART("Thời gian khởi hành"), ARRIVE("Thời gian đến") }

data class ScheduleUi(
    val from: AirportChoice = AirportChoice("HAN", "Hà Nội"),
    val to: AirportChoice = AirportChoice("SGN", "TP. Hồ Chí Minh"),
    val date: LocalDate = LocalDate.now(),
    val searched: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: Boolean = false,
    val errorMessage: String = FlightInfoFormat.LOAD_FAILED,
    val moreError: Boolean = false,
    val items: List<ScheduleItemDto> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val sort: ScheduleSort = ScheduleSort.DURATION,
    /** Chặng + ngày của lần tra gần nhất (tiêu đề kết quả). */
    val title: String = "",
    /** Tham số của lần tra gần nhất — "Xem thêm" dùng lại, không lấy từ form đang sửa. */
    val last: Triple<String, String, LocalDate>? = null,
) {
    val sorted: List<ScheduleItemDto> get() = FlightInfoFormat.sortSchedule(items, sort)
    val hasMore: Boolean get() = items.size < total
}

/** S13 Tra cứu lịch bay (AC-6): form → `schedule/search`, 12 dòng / lượt + "Xem thêm". */
@HiltViewModel
class ScheduleViewModel @Inject constructor(
    private val repo: FlightInfoRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(restore())
    val ui: StateFlow<ScheduleUi> = _ui.asStateFlow()
    private var job: Job? = null

    private fun restore(): ScheduleUi {
        val base = ScheduleUi()
        val from = saved.get<String>("from")?.split("|")?.takeIf { it.size == 2 }?.let { AirportChoice(it[0], it[1]) } ?: base.from
        val to = saved.get<String>("to")?.split("|")?.takeIf { it.size == 2 }?.let { AirportChoice(it[0], it[1]) } ?: base.to
        val date = saved.get<String>("date")?.let(VnDate::parseIso)?.takeIf { !it.isBefore(LocalDate.now()) } ?: base.date
        return base.copy(from = from, to = to, date = date)
    }

    private fun persist() {
        val s = _ui.value
        saved["from"] = "${s.from.code}|${s.from.name}"
        saved["to"] = "${s.to.code}|${s.to.name}"
        saved["date"] = VnDate.iso(s.date)
    }

    fun setFrom(a: AirportChoice) = _ui.update { it.copy(from = a) }.also { persist() }

    fun setTo(a: AirportChoice) = _ui.update { it.copy(to = a) }.also { persist() }

    fun swap() = _ui.update { it.copy(from = it.to, to = it.from) }.also { persist() }

    fun setDate(d: LocalDate) = _ui.update { it.copy(date = d) }.also { persist() }

    fun setSort(s: ScheduleSort) = _ui.update { it.copy(sort = s) }

    /** Tra mới: về trang 1; bấm dồn khi đang tải → bỏ qua. */
    fun search() {
        if (_ui.value.loading) return
        val s = _ui.value
        _ui.update { it.copy(loading = true, error = false, searched = true, moreError = false) }
        job?.cancel()
        job = viewModelScope.launch {
            try {
                val p = repo.schedule(s.from.code, s.to.code, VnDate.iso(s.date), 1)
                _ui.update {
                    it.copy(
                        loading = false,
                        items = p.items,
                        total = p.total,
                        page = 1,
                        title = "${s.from.code} → ${s.to.code} · ${VnDate.display(s.date)}",
                        last = Triple(s.from.code, s.to.code, s.date),
                    )
                }
            } catch (e: ApiException) {
                val msg = FlightInfoFormat.errorMessage(e)
                _ui.update { it.copy(loading = false, error = true, errorMessage = msg, items = emptyList(), total = 0) }
            }
        }
    }

    fun loadMore() {
        val s = _ui.value
        val last = s.last ?: return
        if (s.loadingMore || s.loading || !s.hasMore) return
        _ui.update { it.copy(loadingMore = true, moreError = false) }
        job = viewModelScope.launch {
            try {
                val p = repo.schedule(last.first, last.second, VnDate.iso(last.third), s.page + 1)
                _ui.update { it.copy(loadingMore = false, items = it.items + p.items, total = p.total, page = s.page + 1) }
            } catch (e: ApiException) {
                _ui.update { it.copy(loadingMore = false, moreError = true) }
            }
        }
    }
}

@Composable
fun ScheduleScreen(vm: ScheduleViewModel, onBack: () -> Unit, onPickPlace: (from: Boolean) -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    ScrollToResult(ui.loading, listState)
    Column(Modifier.fillMaxSize().background(Color(0xFFF2F2F2))) {
        AppTopBar("Tra cứu lịch bay", "‹", "Quay lại", onBack)
        GradientPage {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    Modifier.widthIn(max = 720.dp).fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "form") {
                        // web: px 16 / pt 8 / pb 16; hai dòng sân bay + nút đảo, dòng ngày, nút "Tra cứu" cách 16.
                        FormCard {
                            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) {
                                Box(Modifier.fillMaxWidth()) {
                                    Column {
                                        PlaceLine(WebIcons.PlaneTakeoff, "Khởi hành", ui.from.label, "Chọn điểm đi") { onPickPlace(true) }
                                        PlaceLine(WebIcons.PlaneLanding, "Điểm đến", ui.to.label, "Chọn điểm đến") { onPickPlace(false) }
                                    }
                                    InfoSwap(Modifier.align(Alignment.CenterEnd), vm::swap)
                                }
                                DateLine("Ngày bay", ui.date) { picking = true }
                                Spacer(Modifier.height(16.dp))
                                InfoButton("Tra cứu", "Đang tra cứu…", ui.loading, vm::search)
                            }
                        }
                    }
                    when {
                        !ui.searched -> Unit
                        ui.loading -> item(key = "loading") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                                InfoText("Đang tra cứu lịch bay...", color = Slate500, size = 14f)
                            }
                        }
                        ui.error -> item(key = "error") {
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                InfoText(ui.errorMessage, color = AppColors.Danger, size = 14f, maxLines = 3)
                                // Nút thật ≥ 48dp (vòng 13 AC-5d, dogfood edge #5) thay cho chữ trần 44dp.
                                LinkButton("Thử lại", vm::search, color = WebPrimary)
                            }
                        }
                        ui.items.isEmpty() -> item(key = "empty") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 64.dp), contentAlignment = Alignment.Center) {
                                InfoText("Không có chuyến bay nào trong ngày này", color = Color(0xFF7A7A7A), size = 14f)
                            }
                        }
                        else -> {
                            item(key = "title") { RouteCard(ui) }
                            item(key = "sort") { SortBar(ui.sort, vm::setSort) }
                            itemsIndexed(ui.sorted, key = { i, it -> "${it.airline}${it.flightNumber}#$i" }) { _, it -> ScheduleRow(it) }
                            if (ui.moreError) {
                                item(key = "more-error") { ErrorStrip("Không thể tải dữ liệu. Vui lòng thử lại.", "Thử lại", vm::loadMore) }
                            }
                            if (ui.hasMore) {
                                item(key = "more") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        Box(
                                            Modifier
                                                .height(40.dp)
                                                .background(Color.White, RoundedCornerShape(8.dp))
                                                .border(1.dp, WebBorder, RoundedCornerShape(8.dp))
                                                .clickable(enabled = !ui.loadingMore, role = Role.Button, onClick = vm::loadMore)
                                                .padding(horizontal = 24.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                if (ui.loadingMore) "Đang tải…" else "Xem thêm",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = WebText,
                                            )
                                        }
                                    }
                                }
                            }
                            item(key = "note") { InfoText(FlightInfoFormat.SOURCE_NOTE, color = WebMuted, size = 11f, maxLines = 4) }
                        }
                    }
                }
            }
        }
    }
    if (picking) {
        AppDatePickerDialog(ui.date, LocalDate.now(), {
            vm.setDate(it)
            picking = false
        }, { picking = false })
    }
}

/** web `ScheduleResultSection` — khối "Chặng bay": icon + tiêu đề, viên thuốc `#f1f1f1` viền primary chứa tuyến. */
@Composable
private fun RouteCard(ui: ScheduleUi) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().background(Color.White, shape).border(1.dp, WebBorder, shape).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(WebIcons.PlaneTakeoff, null, tint = WebText, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Chặng bay", fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = WebText)
        }
        Text(
            ui.title,
            Modifier
                .background(Color(0xFFF1F1F1), RoundedCornerShape(50))
                .border(1.dp, WebPrimary, RoundedCornerShape(50))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            fontSize = 14.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.SemiBold,
            color = WebText,
            maxLines = 2,
        )
    }
}

/** web: "Sắp xếp theo" + ba tab chữ 16 (chọn: primary, đậm, gạch chân) trên thanh trắng kẻ dưới `#eaeaea`; mobile: cuộn ngang. */
@Composable
private fun SortBar(sort: ScheduleSort, onSort: (ScheduleSort) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color.White, shape)
            .border(1.dp, Color(0xFFEAEAEA), shape)
            .clip(shape)
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Sắp xếp theo",
            Modifier.padding(horizontal = 16.dp),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = WebText,
            maxLines = 1
        )
        ScheduleSort.entries.forEach { s ->
            val on = s == sort
            Box(
                Modifier.height(48.dp).clickable(role = Role.Tab) { onSort(s) }.padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    s.label,
                    fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) WebPrimary else WebText,
                    textDecoration = if (on) TextDecoration.Underline else TextDecoration.None,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * web `FlightRow`: khung `#e2e2e2` bo 10, đầu cao 40 "Thời gian bay …", giờ 20 / 600 + sân bay 16 / 600 hai đầu, viên thuốc
 * "Bay thẳng" giữa trục; khối hãng ("… được khai thác bởi") web để bên phải — di động xếp dưới, kẻ ngăn.
 */
@Composable
private fun ScheduleRow(it: ScheduleItemDto) {
    val shape = RoundedCornerShape(10.dp)
    val line = Color(0xFFE2E2E2)
    Column(Modifier.fillMaxWidth().background(Color.White, shape).border(1.dp, line, shape).clip(shape)) {
        Box(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) {
            val dur = FlightInfoFormat.duration(it.duration)
            Text(
                if (dur.isNotEmpty()) "Thời gian bay $dur" else " ",
                fontSize = 14.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold,
                color = WebText,
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(line))
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Place(it.depTime, it.depAirport, it.depTerminal, Modifier.weight(1f))
            Column(
                Modifier.weight(1f).padding(horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(Modifier.fillMaxWidth().height(16.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(line))
                    Box(Modifier.background(Color.White).padding(horizontal = 4.dp)) {
                        Icon(WebIcons.PlaneTakeoff, null, tint = WebMuted, modifier = Modifier.size(16.dp))
                    }
                }
                Text(
                    if (it.isDirect != false) "Bay thẳng" else "Nối chuyến",
                    Modifier.border(1.dp, line, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 2.dp),
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = WebText,
                    maxLines = 1,
                )
            }
            Place(it.arrTime, it.arrAirport, it.arrTerminal, Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(line))
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(WebIcons.PlaneTakeoff, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "${FlightInfoFormat.flightNumber(it.airline, it.flightNumber)} được khai thác bởi",
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WebPrimary,
                )
            }
            Text(
                it.airline.orEmpty(),
                Modifier.padding(start = 28.dp),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = WebPrimary
            )
            it.aircraftType?.takeIf { t -> t.isNotBlank() }?.let { t ->
                Text("Máy bay $t", Modifier.padding(start = 28.dp), fontSize = 12.sp, lineHeight = 18.sp, color = WebMuted)
            }
        }
    }
}

@Composable
private fun Place(time: String?, airport: String?, terminal: String?, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(time.orEmpty(), fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold, color = WebText)
        Text(
            airport.orEmpty(),
            Modifier.padding(top = 2.dp),
            fontSize = 16.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.SemiBold,
            color = WebText
        )
        FlightInfoFormat.terminal(terminal)?.let {
            Text(it, Modifier.padding(top = 2.dp), fontSize = 13.sp, lineHeight = 19.5.sp, color = WebText, maxLines = 1)
        }
    }
}
