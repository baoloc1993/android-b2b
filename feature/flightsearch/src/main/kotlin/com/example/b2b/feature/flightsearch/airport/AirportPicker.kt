package com.example.b2b.feature.flightsearch.airport

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.isCompactHeight
import com.example.b2b.core.designsystem.isNarrowLayout
import com.example.b2b.core.model.AirportChoice
import com.example.b2b.core.network.ApiException
import com.example.b2b.feature.flightsearch.WebBorderLight
import com.example.b2b.feature.flightsearch.WebMuted
import com.example.b2b.feature.flightsearch.WebPrimary
import com.example.b2b.feature.flightsearch.WebText
import com.example.b2b.feature.flightsearch.data.AirportGroup
import com.example.b2b.feature.flightsearch.data.FlightSearchRepository
import com.example.b2b.feature.flightsearch.domain.StaticAirports

data class AirportPickerUi(
    val keyword: String = "",
    val region: Int = 0,
    val loading: Boolean = false,
    val results: List<AirportGroup>? = null,
    val error: Boolean = false,
    /** Lỗi do mất mạng (`ApiException.Network`) — khác lỗi máy chủ (AC-6). */
    val offline: Boolean = false,
)

/** S8 (AC-2): chưa gõ → 8 vùng tĩnh; gõ → `search-airports` sau 500 ms. */
@HiltViewModel
class AirportPickerViewModel @Inject constructor(
    private val repo: FlightSearchRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(AirportPickerUi(keyword = saved.get<String>(KEY).orEmpty()))
    val ui: StateFlow<AirportPickerUi> = _ui.asStateFlow()
    private var job: Job? = null

    init {
        if (_ui.value.keyword.isNotBlank()) query(_ui.value.keyword, debounce = false)
    }

    fun onKeyword(text: String) {
        val v = text.take(50)
        saved[KEY] = v
        _ui.update { it.copy(keyword = v) }
        query(v, debounce = true)
    }

    fun retry() = query(_ui.value.keyword, debounce = false)

    fun selectRegion(i: Int) = _ui.update { it.copy(region = i) }

    private fun query(text: String, debounce: Boolean) {
        job?.cancel()
        if (text.isBlank()) {
            _ui.update { it.copy(loading = false, results = null, error = false, offline = false) }
            return
        }
        job = viewModelScope.launch {
            if (debounce) delay(DEBOUNCE_MS)
            _ui.update { it.copy(loading = true, error = false, offline = false) }
            try {
                val r = repo.airports(text)
                _ui.update { it.copy(loading = false, results = r) }
            } catch (e: ApiException) {
                _ui.update { it.copy(loading = false, error = true, offline = e is ApiException.Network) }
            }
        }
    }

    private companion object {
        const val KEY = "airport_keyword"
        const val DEBOUNCE_MS = 500L
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AirportPickerScreen(
    vm: AirportPickerViewModel,
    title: String,
    onBack: () -> Unit,
    onPick: (AirportChoice) -> Unit,
    selectedCode: String = "",
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // Mở đúng tab vùng chứa sân bay đang chọn (trước đây luôn "Việt Nam" — picky #16, vòng 12 AC-2).
    LaunchedEffect(selectedCode) {
        if (selectedCode.isNotBlank()) {
            StaticAirports.regions.indexOfFirst { (_, list) -> list.any { it.code == selectedCode } }.takeIf { it >= 0 }?.let(
                vm::selectRegion
            )
        }
    }

    Column(Modifier.fillMaxSize().background(Color.White).imePadding()) {
        // Xoay ngang + bàn phím mở: ẩn thanh tiêu đề để danh sách kết quả còn ≥ 2 dòng (vòng 12 AC-5; Back hệ thống vẫn thoát).
        val tight = isCompactHeight() && WindowInsets.isImeVisible
        if (!tight) AppTopBar(title, "‹", "Quay lại", onBack)
        // web: nội dung modal px-3 (12), ô tìm cao 40 bo 8, cách danh sách 10.
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = if (tight) 4.dp else 12.dp)) {
            WebSearchInput(ui.keyword, vm::onKeyword, focus)
            Spacer(Modifier.height(if (tight) 4.dp else 10.dp))
            when {
                ui.keyword.isBlank() -> StaticRegions(ui.region, vm::selectRegion, onPick, selectedCode)
                ui.error -> {
                    // Mất mạng và lỗi máy chủ nói khác nhau — không bao giờ bảo "kiểm tra mạng" khi máy chủ lỗi (AC-6).
                    val msg = if (ui.offline) {
                        "Không có kết nối mạng. Xoá chữ để chọn trong danh sách vùng."
                    } else {
                        "Máy chủ đang gặp lỗi. Xoá chữ để chọn trong danh sách vùng."
                    }
                    ErrorStrip(msg, "Thử lại", vm::retry)
                }
                ui.loading || ui.results == null -> Box(
                    Modifier.fillMaxWidth().padding(vertical = if (tight) 8.dp else 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // web: <Spin /> giữa vùng kết quả
                    CircularProgressIndicator(Modifier.size(24.dp), color = WebPrimary, strokeWidth = 2.5.dp)
                }
                ui.results!!.isEmpty() -> EmptyPanel(
                    "Không tìm thấy kết quả",
                    "Thử mã sân bay hoặc tên thành phố khác.",
                    Modifier.padding(vertical = if (tight) 4.dp else 24.dp),
                    // Xoay ngang + bàn phím: bỏ biểu tượng để câu + "Xóa chữ" còn vừa vùng kết quả (vòng 12 AC-5, dogfood edge #2).
                    icon = if (tight) null else Lucide.SearchX,
                    actionLabel = "Xóa chữ",
                    onAction = { vm.onKeyword("") },
                )
                else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ui.results!!, key = { it.title + it.choice?.code }) { g -> GroupRows(g, onPick) }
                }
            }
        }
    }
}

/** antd `Input` cao 40, bo 8, viền #d9d9d9 (focus: primary), icon tìm 18 `#909090`, chữ 14, nút xoá tròn. */
@Composable
private fun WebSearchInput(value: String, onChange: (String) -> Unit, focus: FocusRequester) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(Color.White, shape)
            .border(1.dp, if (focused) WebPrimary else Color(0xFFD9D9D9), shape)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.Search, null, tint = WebMuted, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f).padding(start = 10.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text("Tìm kiếm thành phố, sân bay...", fontSize = 14.sp, color = Color(0xFFBFBFBF))
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(fontSize = 14.sp, lineHeight = 22.sp, color = WebText),
                cursorBrush = SolidColor(WebPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = "Tìm sân bay" },
            )
        }
        if (value.isNotEmpty()) {
            Box(
                Modifier.size(32.dp).clickable(role = Role.Button) { onChange("") }.semantics { contentDescription = "Xoá chữ" },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(12.dp).background(Color(0xFFBFBFBF), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Lucide.X, null, tint = Color.White, modifier = Modifier.size(9.dp))
                }
            }
        }
    }
}

@Composable
private fun StaticRegions(selected: Int, onSelect: (Int) -> Unit, onPick: (AirportChoice) -> Unit, selectedCode: String) {
    val regions = StaticAirports.regions
    val sel = selected.coerceIn(regions.indices)
    val shape = RoundedCornerShape(8.dp)
    // web: <section> viền #f4f4f4 bo 8; hàng tab cao 36 (13 / 600, px 12, tab chọn: nền #f4f4f4 + chữ primary + gạch 2),
    // lưới 2 cột gap 6 trên nền #f4f4f4 (pt 10, px 10), ô cao 36 bo 8.
    Column(Modifier.fillMaxSize().border(1.dp, WebBorderLight, shape).clip(shape).background(Color.White)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            regions.forEachIndexed { i, (name, _) ->
                val on = i == sel
                Box(
                    Modifier
                        .height(36.dp)
                        .background(if (on) WebBorderLight else Color.White)
                        .clickable(role = Role.Tab) { onSelect(i) }
                        .drawBehind {
                            if (on) {
                                drawLine(
                                    WebPrimary,
                                    Offset(0f, size.height - 1.dp.toPx()),
                                    Offset(size.width, size.height - 1.dp.toPx()),
                                    2.dp.toPx()
                                )
                            }
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        name,
                        fontSize = 13.sp,
                        lineHeight = 20.4.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (on) WebPrimary else WebMuted,
                        maxLines = 1,
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(WebBorderLight))
        val list = regions[sel].second
        // Màn hẹp / chữ lớn: một cột, tên thành phố xuống dòng thay vì "Tp Hồ …" (vòng 13 AC-5c, dogfood mobile #1).
        val narrow = isNarrowLayout()
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (narrow) 1 else 2),
            modifier = Modifier.fillMaxSize().background(WebBorderLight),
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(list, key = { it.code }) { a ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 36.dp)
                        // web: ô sân bay đang chọn nền primary, chữ trắng.
                        .background(if (a.code == selectedCode) WebPrimary else Color.White, RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { onPick(a) }
                        .padding(horizontal = 8.dp)
                        .semantics { contentDescription = a.label },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        a.name,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (a.code == selectedCode) Color.White else WebText,
                        maxLines = if (narrow) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "(${a.code})",
                        fontSize = 11.sp,
                        color = if (a.code == selectedCode) Color.White.copy(alpha = 0.85f) else WebMuted,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Kết quả gõ tìm. Web mobile xếp các thành phố thành dải ngang cuộn (Collapse nền primary, bo 6, chữ trắng 14 / 600 + dòng
 * phụ 12 trắng 85 %); app xếp dọc cho dễ chạm, giữ nguyên diện mạo từng thẻ.
 */
@Composable
private fun GroupRows(g: AirportGroup, onPick: (AirportChoice) -> Unit) {
    if (g.children.isEmpty()) {
        CityHeader(
            g.title,
            g.subtitle,
            expandable = false,
            expanded = false,
            onClick = g.choice?.let { c -> { onPick(c) } },
            filled = false
        )
        return
    }
    var open by rememberSaveable(g.title) { mutableStateOf(false) }
    Column {
        CityHeader(g.title, g.subtitle, expandable = true, expanded = open, onClick = { open = !open })
        if (open) {
            g.choice?.let { c -> SubRow(g.title, onClick = { onPick(c) }) }
            g.children.forEach { o -> SubRow(o.row, onClick = { onPick(o.choice) }) }
        }
    }
}

@Composable
private fun CityHeader(
    title: String,
    sub: String?,
    expandable: Boolean,
    expanded: Boolean,
    onClick: (() -> Unit)?,
    filled: Boolean = true
) {
    // Vòng 11 AC-4 (QC N-06): dòng chọn được ngay (sân bay lẻ) nền trắng viền primary — chỉ dòng thành phố mở rộng được là nền đặc,
    // để không đọc như "đang được chọn sẵn".
    val titleColor = if (filled) Color.White else WebPrimary
    val subColor = if (filled) Color.White.copy(alpha = 0.85f) else WebMuted
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (filled) WebPrimary else Color.White, RoundedCornerShape(6.dp))
            .then(if (filled) Modifier else Modifier.border(1.dp, WebPrimary, RoundedCornerShape(6.dp)))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                fontSize = 14.sp,
                lineHeight = 19.25.sp,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = if (isNarrowLayout()) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (sub != null) {
                Text(
                    sub,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = subColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (expandable) {
            Icon(if (expanded) Lucide.ChevronDown else Lucide.ChevronRight, null, tint = titleColor, modifier = Modifier.size(12.dp))
        }
    }
}

@Composable
private fun SubRow(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = WebText,
            maxLines = if (isNarrowLayout()) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
