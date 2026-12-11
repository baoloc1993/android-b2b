@file:Suppress("ktlint:standard:max-line-length", "ktlint:standard:property-naming", "ktlint:standard:function-naming")

package com.example.b2b.feature.booking.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.example.b2b.core.designsystem.LogoKind
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.RemoteLogo
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.isNarrowLayout

/*
 * Bộ dựng "giống web mobile" cho nhóm đặt vé (S15, S18, S19) — Authority 2026-10-02: hardcode dp / màu theo web, không qua design system.
 * Mọi số đo chép từ mã nguồn nhánh mobile của `b2b.example.com` (Tailwind: 1 px CSS = 1 dp). Ghi `// web: …` cạnh từng chỗ.
 */

internal val WbText = Color(0xFF3A3A3A) // web: text-main
internal val WbMuted = Color(0xFF6E6E6E) // web: text-secondary
internal val WbPrimary = Color(0xFF4558B6) // web: primary
internal val WbTeal = Color(0xFF54858C) // web: #54858C (bước đã qua, huy hiệu hãng, nút trang xác nhận)
internal val WbTealSoft = Color(0x3386CED9) // web: #86CED9/20
internal val WbCardBorder = Color(0xFFE0DDD8) // web: border-[#E0DDD8]
internal val WbCardLine = Color(0xFFF0EDE8) // web: border-[#F0EDE8]
internal val WbInputBorder = Color(0xFF8A8A8A) // web: border-[#D9D9D9]
internal val WbInputFocus = Color(0xFF4262E0) // web: hover/focus border-[#4262E0]
internal val WbError = Color(0xFFCB221B) // web: antd error
internal val WbSoftBlue = Color(0xFFE4E8FF) // web: bg-[#E4E8FF]
internal val WbOrange = AppColors.Orange // web #FF5E00 chỉ 3,06:1 với chữ trắng → token orange (vòng 12 AC-7)
internal val WbGold = AppColors.Warning // web #E3B057 chỉ 1,98:1 → token warning (vòng 12 AC-7)
internal val WbGreen = AppColors.Success // web: text-green-600
internal val WbPageBeige = Color(0xFFD8D4CE) // web: bg-[#D8D4CE] (trang nhập hành khách)
internal val WbPageMint = Color(0xFFF6F9FA) // web: bg-[#F6F9FA] (trang thanh toán, xác nhận)

internal fun wbIcon(name: String, vararg d: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        d.forEach {
            addPath(
                PathParser().parsePathString(it).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

internal object WbIcons {
    val Luggage by lazy {
        wbIcon(
            "luggage",
            "M6 20a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2",
            "M8 18V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v14",
            "M10 20v2",
            "M14 20v2",
        )
    }
    val ArrowRightCircle by lazy {
        wbIcon("arrow-right-circle", "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0", "m10 8 4 4-4 4")
    }
    val Repeat by lazy { wbIcon("repeat", "m17 2 4 4-4 4", "M3 11v-1a4 4 0 0 1 4-4h14", "m7 22-4-4 4-4", "M21 13v1a4 4 0 0 1-4 4H3") }
    val RefreshCcw by lazy {
        wbIcon(
            "refresh",
            "M21 12a9 9 0 0 0-9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
            "M3 3v5h5",
            "M3 12a9 9 0 0 0 9 9 9.75 9.75 0 0 0 6.74-2.74L21 16",
            "M16 16h5v5"
        )
    }
    val Ban by lazy { wbIcon("ban", "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0", "m4.9 4.9 14.2 14.2") }
}

/** Chữ một kiểu: cỡ / độ đậm / màu theo web, không tự thêm line-height. */
@Composable
internal fun Wb(
    text: String,
    size: Float = 13f,
    weight: FontWeight = FontWeight.Normal,
    color: Color = WbText,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    lineHeight: Float? = null,
    underline: Boolean = false,
) {
    Text(
        text,
        modifier,
        fontSize = size.sp,
        fontWeight = weight,
        color = color,
        textAlign = align,
        maxLines = maxLines,
        overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
        lineHeight = (lineHeight ?: (size * 1.35f)).sp,
        textDecoration = if (underline) androidx.compose.ui.text.style.TextDecoration.Underline else null,
    )
}

// ── Thẻ ────────────────────────────────────────────────────────────────────────

/** web: `bg-white rounded-[16px] border border-[#E0DDD8] shadow-sm overflow-hidden`. */
@Composable
internal fun WbCard(modifier: Modifier = Modifier, radius: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(radius)
    Column(
        modifier
            .fillMaxWidth()
            .shadow(1.dp, shape, ambientColor = Color(0x1A000000), spotColor = Color(0x1A000000))
            .background(Color.White, shape)
            .border(1.dp, WbCardBorder, shape)
            .clip(shape),
        content = content,
    )
}

/** web: `px-4 py-3 border-b border-[#F0EDE8]` + `h3 text-[15px] font-semibold`. */
@Composable
internal fun WbCardTitle(title: String, trailing: (@Composable RowScope.() -> Unit)? = null) {
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Wb(title, 15f, FontWeight.SemiBold, modifier = Modifier.weight(1f))
            trailing?.invoke(this)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(WbCardLine))
    }
}

/** web `SectionCard` (S16): đầu `bg-[#F5F5F5] px-4 py-3 border-b #EAEAEA`, tiêu đề 14 / bold; thân `p-4`. */
@Composable
internal fun WbSectionCard(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    WbCard(modifier, radius = 14.dp) {
        Column(Modifier.fillMaxWidth().background(Color(0xFFF5F5F5))) {
            Wb(title, 14f, FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEAEAEA)))
        }
        Column(Modifier.padding(16.dp), content = content)
    }
}

/** web `.card-section` + `.section-title` (S18): thẻ trắng viền #E5E7EB bo 12; tiêu đề 14 / 700, nền #FAFAFA, đệm 12 / 16, gạch dưới #F3F4F6. */
@Composable
internal fun WbPlainCard(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(modifier.fillMaxWidth().background(Color.White, shape).border(1.dp, Color(0xFFE5E7EB), shape).clip(shape)) {
        Column(Modifier.fillMaxWidth().background(Color(0xFFFAFAFA))) {
            Wb(title, 14f, FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF3F4F6)))
        }
        content()
    }
}

// ── Thanh bước ────────────────────────────────────────────────────────────────

internal enum class WbStepState { Done, Active, Todo }

internal data class WbStep(val label: String, val state: WbStepState, val number: String)

/**
 * web: dải đầu trang — nền trắng, bóng nhẹ; mỗi bước = vòng tròn (22 / 24) số hoặc ✓ + nhãn 12–14 / 600; giữa các bước mũi tên tròn #D9D9D9 18;
 * đường tiến độ 2px teal → máy bay → xám nằm vắt qua mép dưới. [thin] = bản 2 bước của trang nhập hành khách (`pt-4 pb-4`, vòng 22, nhãn 12),
 * còn lại bản 3 bước (`h-[70px]`, vòng 24, nhãn 14).
 */
@Composable
internal fun WbStepHeader(steps: List<WbStep>, doneFraction: Float, thin: Boolean = false, modifier: Modifier = Modifier) {
    val circle = if (thin) 22.dp else 24.dp
    val label = 12f // web: 12 (<sm) → 14; ở 375px ba nhãn 14 không vừa dòng nên web cũng xuống dòng
    Box(modifier.fillMaxWidth().background(Color.White).shadow(0.dp)) {
        Row(
            Modifier.fillMaxWidth().height(if (thin) 54.dp else 70.dp).padding(horizontal = if (thin) 11.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            steps.forEachIndexed { i, s ->
                val tone = when (s.state) {
                    WbStepState.Done -> WbTeal
                    WbStepState.Active -> WbPrimary
                    WbStepState.Todo -> WbMuted
                }
                val dot = if (s.state == WbStepState.Todo) Color(0xFFD9D9D9) else tone
                val align = when (i) {
                    0 -> Arrangement.Start
                    steps.lastIndex -> Arrangement.End
                    else -> Arrangement.Center
                }
                Row(
                    Modifier.weight(1f),
                    horizontalArrangement = align,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (thin) 8.dp else 6.dp)
                    ) {
                        Box(Modifier.size(circle).background(dot, CircleShape), contentAlignment = Alignment.Center) {
                            Wb(s.number, if (thin) 13f else 12f, FontWeight.SemiBold, Color.White)
                        }
                        Wb(s.label, label, FontWeight.SemiBold, tone, maxLines = 2, lineHeight = 14f)
                    }
                }
                if (i < steps.lastIndex) {
                    Icon(
                        WbIcons.ArrowRightCircle,
                        null,
                        tint = Color(0xFFD9D9D9),
                        modifier = Modifier.padding(horizontal = if (thin) 8.dp else 4.dp).size(18.dp),
                    )
                }
            }
        }
        // Đường tiến độ vắt qua mép dưới: cao 32–36, đường 2px ở giữa → nửa trên nằm trên dải trắng, nửa dưới đè lên nền trang.
        Row(
            Modifier.align(Alignment.BottomCenter).offset(y = 17.dp).fillMaxWidth().height(34.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(doneFraction.coerceIn(0.05f, 0.95f)).height(2.dp).background(WbTeal))
            Icon(Lucide.Plane, null, tint = WbTeal, modifier = Modifier.size(if (thin) 20.dp else 18.dp))
            Box(Modifier.weight((1f - doneFraction).coerceIn(0.05f, 0.95f)).height(2.dp).background(Color(0xFFD9D9D9)))
        }
    }
}

// ── Ô nhập ────────────────────────────────────────────────────────────────────

/** web: nhãn `text-[13px] font-semibold` cách ô 4 (`pb-1`), dấu `*` đỏ sau nhãn bắt buộc. */
@Composable
internal fun WbLabel(label: String, required: Boolean = false, modifier: Modifier = Modifier) {
    Row(modifier.padding(bottom = 4.dp)) {
        // antd: dấu * đỏ đứng TRƯỚC nhãn, cách 4
        if (required) Wb("*", 13f, FontWeight.SemiBold, WbError, modifier = Modifier.padding(end = 4.dp))
        Wb(label, 13f, FontWeight.SemiBold)
    }
}

@Composable
internal fun WbError(text: String) {
    // web: antd `ant-form-item-explain-error` 14px #ff4d4f, cách ô 4
    Wb(text, 13f, color = WbError, modifier = Modifier.padding(top = 4.dp))
}

/** web: `Input` antd — cao 40, bo 8 (`rounded-lg`), viền #D9D9D9 (focus #4262E0), chữ 14, đệm ngang 11. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WbInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    enabled: Boolean = true,
    error: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    clearable: Boolean = false,
    // `--field-h` 50dp (vòng 12 AC-4; trước 40dp theo web — dogfood picky #10).
    height: Dp = 50.dp,
    radius: Dp = 8.dp,
    focusColor: Color = WbInputFocus,
    textSize: Float = 14f,
    description: String = "",
    idleBorder: Color = WbInputBorder,
    lines: Int = 1,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val bring = remember { BringIntoViewRequester() }
    val imeVisible = WindowInsets.isImeVisible
    LaunchedEffect(focused, imeVisible) {
        if (focused && imeVisible) {
            delay(150)
            bring.bringIntoView()
        }
    }
    val border = when {
        error -> WbError
        focused && enabled -> focusColor
        else -> idleBorder
    }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = lines == 1,
        minLines = lines,
        interactionSource = interaction,
        textStyle = TextStyle(fontSize = textSize.sp, color = if (enabled) WbText else WbMuted),
        cursorBrush = SolidColor(WbPrimary),
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction, autoCorrectEnabled = false),
        keyboardActions = if (onImeAction != null) KeyboardActions(onAny = { onImeAction() }) else KeyboardActions.Default,
        modifier = modifier.fillMaxWidth().bringIntoViewRequester(bring).semantics {
            if (description.isNotEmpty()) contentDescription = description
        },
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .then(if (lines == 1) Modifier.height(height) else Modifier.heightIn(min = height))
                    .background(if (enabled) Color.White else Color(0xFFF5F5F5), RoundedCornerShape(radius))
                    .border(1.dp, border, RoundedCornerShape(radius))
                    .padding(start = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).then(if (lines > 1) Modifier.padding(vertical = 8.dp) else Modifier)) {
                    if (value.isEmpty() && placeholder != null) {
                        Wb(placeholder, textSize, color = Color(0xFF6E6E6E), maxLines = 1)
                    }
                    inner()
                }
                if (clearable && enabled && value.isNotEmpty()) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(40.dp)
                            .clickable(role = Role.Button, onClickLabel = "Xoá", onClick = { onValueChange("") })
                            .semantics { contentDescription = "Xoá từ khoá" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Lucide.X, null, tint = WbMuted, modifier = Modifier.size(16.dp)) }
                } else {
                    Spacer(Modifier.width(11.dp))
                }
            }
        },
    )
}

/** Nhãn + ô nhập + lỗi: một `Form.Item` của web. */
@Composable
internal fun WbField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    required: Boolean = false,
    placeholder: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    Column(modifier.fillMaxWidth()) {
        WbLabel(label, required)
        WbInput(
            value,
            onValueChange,
            placeholder = placeholder,
            enabled = enabled,
            error = error != null,
            keyboardType = keyboardType,
            imeAction = imeAction,
            onImeAction = onImeAction,
            visualTransformation = visualTransformation,
            description = label,
        )
        if (error != null) WbError(error)
    }
}

/** web: `Select` antd — cao 40, bo 8, chữ 14, mũi tên chevron 14 `#8C8C8C`; ở app chạm mở danh sách thả xuống / tấm chọn. */
@Composable
internal fun WbSelectBox(
    text: String?,
    placeholder: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    icon: ImageVector = Lucide.ChevronDown,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .background(Color.White, RoundedCornerShape(8.dp))
            .border(1.dp, if (error) WbError else WbInputBorder, RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 12.dp, end = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Wb(text ?: placeholder, 14f, color = if (text == null) Color(0xFF6E6E6E) else WbText, maxLines = 1, modifier = Modifier.weight(1f))
        Icon(icon, null, tint = Color(0xFF8C8C8C), modifier = Modifier.size(14.dp))
    }
}

/**
 * Ô ngày (S15) kiểu `Select` antd nhưng **chạm mở lịch native** (vòng 10, C28) thay ô gõ `DD/MM/YYYY`. [digits] là chuỗi
 * `ddMMyyyy` đúng dạng nháp đang lưu; gõ dở / không ra ngày → coi là chưa chọn. Ngày ngoài `[minDate, maxDate]` bị khoá.
 */
@Composable
internal fun WbDateField(
    label: String,
    digits: String,
    onDigitsChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    required: Boolean = false,
    error: String? = null,
    minDate: java.time.LocalDate = com.example.b2b.core.designsystem.DateFieldMin,
    maxDate: java.time.LocalDate? = null,
) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val date = com.example.b2b.core.designsystem.DmyDate.parseDigits(digits)
    Column(modifier.fillMaxWidth()) {
        WbLabel(label, required)
        WbSelectBox(
            date?.let(com.example.b2b.core.designsystem.DmyDate::format),
            "Chọn ngày",
            Modifier.semantics { contentDescription = label },
            error != null,
            Lucide.CalendarDays,
        ) { open = true }
        if (error != null) WbError(error)
    }
    if (open) {
        com.example.b2b.core.designsystem.AppDatePickerDialog(
            initial = date ?: java.time.LocalDate.now(),
            minDate = minDate,
            maxDate = maxDate,
            onPick = {
                onDigitsChange(com.example.b2b.core.designsystem.DmyDate.digits(it))
                open = false
            },
            onDismiss = { open = false },
        )
    }
}

@Composable
internal fun WbSelectField(
    label: String,
    text: String?,
    placeholder: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    required: Boolean = false,
    error: String? = null,
) {
    Column(modifier.fillMaxWidth()) {
        WbLabel(label, required)
        WbSelectBox(text, placeholder, Modifier.semantics { contentDescription = label }, error != null, onClick = onClick)
        if (error != null) WbError(error)
    }
}

/** Select có danh sách thả xuống (giới tính, loại giấy tờ) — như antd `Select options`. */
@Composable
internal fun WbDropdownField(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    placeholder: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    required: Boolean = false,
    error: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        WbLabel(label, required)
        Box {
            WbSelectBox(
                options.firstOrNull {
                    it.first == selected
                }?.second,
                placeholder,
                Modifier.semantics { contentDescription = label },
                error != null
            ) { open = true }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = Color.White) {
                options.forEach { (v, t) ->
                    DropdownMenuItem(
                        text = {
                            Wb(
                                t,
                                14f,
                                if (v == selected) FontWeight.SemiBold else FontWeight.Normal,
                                if (v == selected) WbPrimary else WbText
                            )
                        },
                        onClick = {
                            onSelect(v)
                            open = false
                        },
                    )
                }
            }
        }
        if (error != null) WbError(error)
    }
}

/** Ô tick antd: vuông 16 bo 2 viền #D9D9D9, chọn → nền primary + dấu ✓ trắng (web `scale-105` ≈ 17). */
@Composable
internal fun WbCheckbox(checked: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(17.dp)
            .background(if (checked) WbPrimary else Color.White, RoundedCornerShape(3.dp))
            .border(1.dp, if (checked) WbPrimary else WbInputBorder, RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Lucide.Check, null, tint = Color.White, modifier = Modifier.size(12.dp))
    }
}

// ── Nút ────────────────────────────────────────────────────────────────────────

/** Nút web: bo 12 (thanh đáy mobile) / 14, chữ 15–16 / 600, nền primary; bị khoá → opacity 0.6 (web: `disabled:opacity-60`). */
@Composable
internal fun WbButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    radius: Dp = 12.dp,
    height: Dp = 42.dp,
    size: Float = 15f,
    container: Color = WbPrimary,
    content: Color = Color.White,
    border: Color? = null,
    weight: FontWeight = FontWeight.SemiBold,
) {
    val shape = RoundedCornerShape(radius)
    Box(
        modifier
            .height(height)
            .then(if (enabled) Modifier.shadow(2.dp, shape, ambientColor = Color(0x33000000), spotColor = Color(0x33000000)) else Modifier)
            // Vòng 11 AC-5 (QC N-07): vô hiệu = nền xám + chữ xám như antd `disabled`, không còn "cam nhạt 60 %" đọc như đang bật.
            .background(if (enabled) container else WbDisabledBg, shape)
            .then(if (border != null) Modifier.border(BorderStroke(1.dp, if (enabled) border else WbDisabledBg), shape) else Modifier)
            .clip(shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Wb(text, size, weight, if (enabled) content else WbDisabledText, maxLines = 1, modifier = Modifier.padding(horizontal = 12.dp))
    }
}

/** web: thanh dính đáy mobile `bg-white border-t border-[#EAEAEA] shadow-[0_-4px_10px_rgba(0,0,0,.05)] p-4`. */
@Composable
internal fun WbBottomBar(
    totalLabel: String,
    total: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(
        modifier
            .fillMaxWidth()
            .shadow(8.dp, ambientColor = Color(0x0D000000), spotColor = Color(0x0D000000))
            .background(Color.White),
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEAEAEA)))
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Wb(totalLabel, 12f, FontWeight.SemiBold, WbMuted)
                Wb(total, 18f, FontWeight.Bold, WbPrimary, maxLines = 1)
            }
            // web: flex-1 max-w-[160px] py-2.5 text-[15px] font-semibold rounded-[12px]
            WbButton(actionLabel, onAction, Modifier.widthIn160(), enabled = enabled, height = 42.dp)
        }
    }
}

private fun Modifier.widthIn160(): Modifier = this.then(Modifier.width(160.dp))

// ── Hàng nhãn – giá trị ─────────────────────────────────────────────────────────

/** web `Row` (S18): `flex justify-between py-2 border-b border-gray-100 last:border-0` — nhãn 14 / #6B7280, giá trị 14 / 500 / #1F2937. */
@Composable
internal fun WbPlainRow(
    label: String,
    value: String,
    last: Boolean = false,
    valueColor: Color = Color(0xFF1F2937),
    valueWeight: FontWeight = FontWeight.Medium,
    labelColor: Color = Color(0xFF6B7280),
    labelWeight: FontWeight = FontWeight.Normal,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Wb(label, 14f, labelWeight, labelColor)
                trailing?.invoke(this)
            }
            Wb(value, 14f, valueWeight, valueColor, align = TextAlign.End, modifier = Modifier.weight(1.1f))
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF3F4F6)))
    }
}

// ── Thẻ chuyến bay ──────────────────────────────────────────────────────────────

/** Một chặng cho thẻ "Chuyến bay của bạn" kiểu web (`FlightSummaryItem`). */
internal data class WbLeg(
    val reverse: Boolean,
    val title: String,
    val airline: String,
    val airlineName: String,
    val dep: String,
    val arr: String,
    val depTime: String,
    val arrTime: String,
    val depDate: String,
    val arrDate: String,
    val duration: String,
    val direct: Boolean,
    val luggage: String,
    val ticketClass: String,
)

private val CITY = mapOf(
    "HAN" to "Hà Nội", "SGN" to "TP. Hồ Chí Minh", "DAD" to "Đà Nẵng", "PQC" to "Phú Quốc", "CXR" to "Nha Trang",
    "HPH" to "Hải Phòng", "VII" to "Vinh", "HUI" to "Huế", "DLI" to "Đà Lạt", "VCA" to "Cần Thơ", "UIH" to "Quy Nhơn",
    "THD" to "Thanh Hóa", "VDO" to "Quảng Ninh", "BMV" to "Buôn Ma Thuột", "PXU" to "Pleiku", "TBB" to "Tuy Hòa",
    "VCS" to "Côn Đảo", "VKG" to "Rạch Giá", "CAH" to "Cà Mau", "DIN" to "Điện Biên", "DLI " to "Đà Lạt",
    "NRT" to "Tokyo", "HND" to "Tokyo", "KIX" to "Osaka", "ICN" to "Seoul", "BKK" to "Bangkok", "SIN" to "Singapore",
    "KUL" to "Kuala Lumpur", "TPE" to "Đài Bắc", "HKG" to "Hồng Kông", "CDG" to "Paris",
)

internal fun wbCity(code: String): String = CITY[code.uppercase()] ?: code

/** web `fmtDuration`: "1h 30m". */
internal fun wbDuration(m: Int?): String = m?.takeIf { it > 0 }?.let {
    when {
        it < 60 -> "${it}m"
        it % 60 == 0 -> "${it / 60}h"
        else -> "${it / 60}h ${it % 60}m"
    }
}.orEmpty()

internal fun wbAirline(code: String?): String = when (code?.uppercase()) {
    "VN" -> "Vietnam Airlines"
    "VJ" -> "Vietjet Air"
    "QH" -> "Bamboo Airways"
    "VU" -> "Vietravel Airlines"
    "BL" -> "Pacific Airlines"
    else -> code.orEmpty()
}

/** web `AirlineLogo` 20: ảnh logo hãng theo mã (vòng 11 AC-2, C37); chưa tải / lỗi → ô màu + mã hãng. */
@Composable
internal fun WbAirlineMark(code: String, size: Dp = 20.dp) {
    RemoteLogo(LogoKind.Airline, code, Modifier.size(size), fallbackSize = 9.sp)
}

/**
 * web `FlightSummaryItem`: viền #D9D9D9 bo 10; huy hiệu "Khởi hành" / "Khứ hồi" (nền teal 20 %, bo 8); hàng giờ (thành phố 12/600,
 * giờ 15/700, ngày 11 xám) với khối giữa rộng 76 (thời lượng · máy bay + nét đứt · "Bay thẳng"); hãng + hành lý + hạng; đổi / hoàn vé.
 */
@Composable
internal fun WbFlightItem(leg: WbLeg, feeChange: String?, feeCancel: String?) {
    val shape = RoundedCornerShape(10.dp)
    // Màn hẹp / chữ lớn: tên thành phố, "Bay thẳng", tên hãng xuống 2 dòng thay vì "Hà Nội (H…" (vòng 13 AC-5c).
    val legLines = if (isNarrowLayout()) 2 else 1
    Column(Modifier.fillMaxWidth().background(Color.White, shape).border(1.dp, WbInputBorder, shape).clip(shape)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                Modifier.background(WbTealSoft, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Lucide.Plane, null, tint = WbTeal, modifier = Modifier.size(16.dp).rotate(if (leg.reverse) 180f else 0f))
                Wb(leg.title, 13f, FontWeight.SemiBold, WbTeal)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Wb("${wbCity(leg.dep)} (${leg.dep})", 12f, FontWeight.SemiBold, maxLines = legLines, lineHeight = 15f)
                Wb(leg.depTime, 15f, FontWeight.Bold, modifier = Modifier.padding(top = 4.dp), lineHeight = 19f)
                Wb(leg.depDate, 11f, color = WbMuted, modifier = Modifier.padding(top = 2.dp), lineHeight = 14f)
            }
            Column(Modifier.width(76.dp).padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Wb(leg.duration, 11f, color = WbMuted, align = TextAlign.Center, lineHeight = 14f)
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Lucide.Plane, null, tint = Color(0xFFD9D9D9), modifier = Modifier.size(14.dp))
                    Box(
                        Modifier.weight(1f).padding(horizontal = 2.dp).height(2.dp).dashedLine(Color(0xFFD9D9D9)),
                    )
                    Box(Modifier.size(6.dp).background(Color(0xFFD9D9D9), CircleShape))
                }
                Wb(
                    if (leg.direct) "Bay thẳng" else "1 điểm dừng",
                    11f,
                    color = WbMuted,
                    align = TextAlign.Center,
                    maxLines = legLines,
                    lineHeight = 14f
                )
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Wb(
                    "${wbCity(leg.arr)} (${leg.arr})",
                    12f,
                    FontWeight.SemiBold,
                    maxLines = legLines,
                    align = TextAlign.End,
                    lineHeight = 15f
                )
                Wb(leg.arrTime, 15f, FontWeight.Bold, modifier = Modifier.padding(top = 4.dp), align = TextAlign.End, lineHeight = 19f)
                Wb(leg.arrDate, 11f, color = WbMuted, modifier = Modifier.padding(top = 2.dp), align = TextAlign.End, lineHeight = 14f)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(WbCardLineLight))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WbAirlineMark(leg.airline)
            Wb(leg.airlineName.ifBlank { leg.airline }, 13f, FontWeight.SemiBold, maxLines = legLines)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(WbCardLineLight))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(WbIcons.Luggage, null, tint = WbTeal, modifier = Modifier.size(18.dp))
            Wb(leg.luggage, 12f, FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (leg.ticketClass.isNotBlank()) {
                Row(
                    Modifier.background(WbTealSoft, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Lucide.Ticket, null, tint = WbTeal, modifier = Modifier.size(14.dp))
                    Wb(leg.ticketClass, 12f, FontWeight.SemiBold, WbTeal, maxLines = 1)
                }
            }
        }
        if (feeChange != null || feeCancel != null) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(WbCardLineLight))
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                feeChange?.let { FeeLine(Lucide.RefreshCw, "Đổi vé:", it) }
                feeCancel?.let { FeeLine(if (it == "Miễn phí") Lucide.Check else WbIcons.Ban, "Hoàn vé:", it) }
            }
        }
    }
}

private val WbCardLineLight = Color(0xFFF0F0F0)
private val WbDisabledBg = Color(0xFFE6E6E6)
private val WbDisabledText = Color(0xFF8A8A8A)

@Composable
private fun FeeLine(icon: ImageVector, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, tint = WbTeal, modifier = Modifier.size(16.dp))
        Wb(label, 12f, color = WbMuted)
        Wb(
            value,
            12f,
            FontWeight.SemiBold,
            when (value) {
                "Miễn phí" -> WbGreen
                "Liên hệ" -> AppColors.Warning
                else -> Color(0xFF1E293B)
            },
            modifier = Modifier.weight(1f),
            align = TextAlign.End,
        )
    }
}

/** Nét đứt 1.5 dash 4 / gap 6 như `strokeDasharray="4 6"`. */
private fun Modifier.dashedLine(color: Color): Modifier = this.drawBehind {
    val y = size.height / 2
    var x = 0f
    val dash = 4.dp.toPx()
    val gap = 6.dp.toPx()
    while (x < size.width) {
        drawLine(color, Offset(x, y), Offset(minOf(x + dash, size.width), y), 1.5.dp.toPx())
        x += dash + gap
    }
}

/** web: khung ngoài `bg-[#F0EDEA] rounded-[14px]` + đầu trắng "Chuyến bay của bạn" 14 / bold + thân `p-3 space-y-3`. */
@Composable
internal fun WbFlightsCard(legs: List<WbLeg>, feeChange: String?, feeCancel: String?) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(1.dp, shape, ambientColor = Color(0x1A000000), spotColor = Color(0x1A000000))
            .background(Color(0xFFF0EDEA), shape)
            .border(1.dp, WbCardBorder, shape)
            .clip(shape),
    ) {
        Column(Modifier.fillMaxWidth().background(Color.White)) {
            Wb("Chuyến bay của bạn", 14f, FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEAEAEA)))
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            legs.forEach { WbFlightItem(it, feeChange, feeCancel) }
        }
    }
}

/** Dòng tiền của khối "Chi tiết giá" S15 / S16: `flex justify-between text-[13px]`, nhãn 600 text-main, số 600 text-secondary. */
@Composable
internal fun WbPriceRow(label: String, value: String, labelColor: Color = WbText, valueColor: Color = WbMuted) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Wb(label, 13f, FontWeight.SemiBold, labelColor, modifier = Modifier.weight(1f))
        Wb(value, 13f, FontWeight.SemiBold, valueColor, align = TextAlign.End)
    }
}

/** web: `border-t border-[#F0F0F0] pt-3 flex justify-between` — "Tổng thanh toán" 14 / 600, số 22 / 600 primary. */
@Composable
internal fun WbPriceTotal(label: String, value: String, size: Float = 22f, weight: FontWeight = FontWeight.SemiBold) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(WbCardLineLight))
        if (isNarrowLayout()) {
            // Màn hẹp / chữ lớn: nhãn một dòng, số tiền dưới một dòng riêng — không bẻ giữa dãy chữ số "1.356.00 / 0 đ"
            // (vòng 13 AC-5c, dogfood mobile #3).
            Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Wb(label, 14f, FontWeight.SemiBold)
                Wb(value, size, weight, WbPrimary, align = TextAlign.End, maxLines = 1, modifier = Modifier.fillMaxWidth())
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Wb(label, 14f, FontWeight.SemiBold)
                Wb(value, size, weight, WbPrimary, align = TextAlign.End, modifier = Modifier.weight(1f).padding(start = 8.dp))
            }
        }
    }
}

// ── Dựng chặng từ dữ liệu ──────────────────────────────────────────────────────

private fun wbDate(d: java.time.LocalDate?): String {
    if (d == null) return "--"
    val dow = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")[d.dayOfWeek.value - 1]
    return "$dow, ${d.dayOfMonth} thg ${d.monthValue} ${d.year}" // web fmtDate
}

private fun wbBaggage(code: String?): String {
    val c = code?.trim()?.uppercase().orEmpty()
    if (c.isEmpty() || c == "0N") return ""
    if (c.contains("KG")) return code.orEmpty()
    val n = c.dropLast(1)
    return when (c.last()) {
        'N', 'P' -> "$n kiện"
        'K' -> "$n kg"
        else -> c
    }
}

/** web `formatLuggageSummary`: "Xách tay: 7 kg · Ký gửi: 20 kg" hoặc "Không có hành lý". */
internal fun wbLuggage(free: String?, carry: String?): String =
    listOfNotNull(
        wbBaggage(carry).takeIf {
            it.isNotEmpty()
        }?.let { "Xách tay: $it" },
        wbBaggage(free).takeIf { it.isNotEmpty() }?.let { "Ký gửi: $it" }
    )
        .joinToString(" · ").ifEmpty { "Không có hành lý" }

private fun wbCabin(cabin: String?, ticketClass: String?): String {
    val label = when (cabin?.trim()?.uppercase()) {
        "Y", "ECONOMY" -> "Phổ thông"
        "W", "PREMIUM" -> "Phổ thông đặc biệt"
        "C", "BUSINESS" -> "Thương gia"
        "F", "FIRST" -> "Hạng nhất"
        else -> null
    }
    return label ?: ticketClass?.takeIf { it.isNotBlank() }?.let { "Hạng $it" } ?: "Phổ thông"
}

internal fun wbLegs(info: com.example.b2b.feature.booking.data.SessionInfoDto): List<WbLeg> =
    info.items.sortedBy { it.tripIndex }.mapIndexed { i, l ->
        val (date, dep) = splitDateTime(l.depDateTime)
        val (arrDate, arr) = splitDateTime(l.arrDateTime)
        val seg = l.segments.firstOrNull()
        WbLeg(
            reverse = i > 0,
            title = if (i == 0) "Khởi hành" else "Khứ hồi",
            airline = l.marketingAirline.orEmpty(),
            airlineName = wbAirline(l.marketingAirline),
            dep = l.depAirport,
            arr = l.arrAirport,
            depTime = dep,
            arrTime = arr,
            depDate = wbDate(date),
            arrDate = wbDate(arrDate),
            duration = wbDuration(l.elapsedTime),
            direct = (l.numberStop ?: 0) == 0,
            luggage = wbLuggage(l.freeBaggage, l.carryOnBaggage),
            ticketClass = wbCabin(seg?.cabin, seg?.ticketClass),
        )
    }

internal fun wbLegs(items: List<com.example.b2b.feature.booking.data.OrderLegDto>): List<WbLeg> =
    items.sortedBy { it.wayIndex }.mapIndexed { i, l ->
        val (date, dep) = splitDateTime(l.depDateTime?.replace('T', ' '))
        val (arrDate, arr) = splitDateTime(l.arrDateTime?.replace('T', ' '))
        val minutes = runCatching {
            val a = java.time.LocalDateTime.parse(l.depDateTime!!.take(16).replace(' ', 'T'))
            val b = java.time.LocalDateTime.parse(l.arrDateTime!!.take(16).replace(' ', 'T'))
            java.time.Duration.between(a, b).toMinutes().toInt()
        }.getOrNull()
        WbLeg(
            reverse = i > 0,
            title = if (i == 0) "Khởi hành" else "Khứ hồi",
            airline = l.airline.orEmpty(),
            airlineName = wbAirline(l.airline),
            dep = l.depAirport,
            arr = l.arrAirport,
            depTime = dep,
            arrTime = arr,
            depDate = wbDate(date),
            arrDate = wbDate(arrDate),
            duration = wbDuration(minutes),
            direct = l.segments.size <= 1,
            luggage = wbLuggage(l.freeBaggage, l.carryOnBaggage),
            ticketClass = wbCabin(l.cabin, null),
        )
    }

/** web `formatFeeLabel`: `< 0` "Liên hệ" · `0` "Miễn phí" · `> 0` "{số} đ". */
internal fun wbFee(fee: Double?): String? = fee?.let {
    when {
        it < 0 -> "Liên hệ"
        it == 0.0 -> "Miễn phí"
        else -> java.text.NumberFormat.getInstance(java.util.Locale("vi", "VN")).format(it) + " đ"
    }
}

/** web: hộp cảnh báo/thông báo bo 10 — đỏ `bg-[#FEF2F2] border-[#FECACA]` hoặc cam `bg-[#FFF2E2]`; icon 18 + chữ 13 / 500. */
@Composable
internal fun WbAlert(text: String, modifier: Modifier = Modifier, tone: Int = 0) {
    val (bg, line, ink, icon) = when (tone) {
        1 -> listOf(Color(0xFFFFF2E2), Color(0xFFFFE2C2), WbText, WbOrange)
        2 -> listOf(Color(0xFFEFF6FF), Color(0xFFBFDBFE), WbText, WbPrimary)
        else -> listOf(Color(0xFFFEF2F2), Color(0xFFFECACA), Color(0xFFB91C1C), AppColors.Danger)
    }
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier.fillMaxWidth().background(bg, shape).border(1.dp, line, shape).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Lucide.TriangleAlert, null, tint = icon, modifier = Modifier.size(18.dp))
        Wb(text, 13f, FontWeight.Medium, ink, modifier = Modifier.weight(1f))
    }
}

/** web: ô hoạt hình Lottie 150 × 150 (máy bay / vé) — app không có Lottie, vẽ vòng mờ 112 + icon 56 cùng tông tiêu đề. */
@Composable
internal fun WbBannerIcon(failed: Boolean, issued: Boolean, ok: Boolean) {
    val tone = when {
        failed -> AppColors.Danger
        ok -> AppColors.Success
        else -> WbPrimary
    }
    Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(112.dp).background(tone.copy(alpha = 0.12f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(
                when {
                    failed -> Lucide.TriangleAlert
                    issued -> Lucide.Ticket
                    else -> Lucide.Plane
                },
                null,
                tint = tone,
                modifier = Modifier.size(56.dp),
            )
        }
    }
}
