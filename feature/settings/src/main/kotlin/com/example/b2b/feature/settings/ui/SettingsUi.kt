package com.example.b2b.feature.settings.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.example.b2b.core.designsystem.DashedAddButton
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.FormLabel
import com.example.b2b.core.designsystem.ImagePickerBox
import com.example.b2b.core.designsystem.InfoCard
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.OutlineButton
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.ServerErrorPanel
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.SkeletonList
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppShape
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppSwitch
import com.example.b2b.core.designsystem.AppTextField
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.NOT_SENT_WRITE_MESSAGE
import com.example.b2b.core.network.UNKNOWN_WRITE_MESSAGE
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.forbiddenMessage
import com.example.b2b.feature.settings.data.HistoryDto
import com.example.b2b.feature.settings.domain.Option
import com.example.b2b.feature.settings.domain.PaletteColor
import com.example.b2b.feature.settings.domain.TemplateRules

const val SERVER_WRITE_MESSAGE = "Máy chủ đang gặp lỗi. Vui lòng thử lại sau."

fun writeMessage(r: WriteResult<*>, unknown: String = UNKNOWN_WRITE_MESSAGE, forbiddenCode: String? = null): String? = when (r) {
    is WriteResult.Ok -> null
    is WriteResult.Forbidden -> forbiddenMessage(r.code ?: forbiddenCode)
    is WriteResult.Rejected -> r.message.ifBlank { SERVER_WRITE_MESSAGE }
    WriteResult.Unknown -> unknown
    WriteResult.NotSent -> NOT_SENT_WRITE_MESSAGE
    is WriteResult.ServerError -> SERVER_WRITE_MESSAGE
}

@Composable
fun <T> LoadableStates(
    load: Loadable<T>,
    failTitle: String,
    notFound: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    forbiddenCode: String? = null,
    networkTitle: String? = null,
    ready: @Composable (T) -> Unit,
) {
    when (load) {
        Loadable.Loading -> SkeletonList()
        is Loadable.Forbidden -> ForbiddenPanel(onBack = onBack, functionCode = load.code ?: forbiddenCode)
        Loadable.NotFound -> EmptyPanel(notFound, null, glyph = "?", actionLabel = "Quay lại", onAction = onBack)
        // Vòng 7 AC-6: chỉ mất mạng mới nói "Kiểm tra mạng"; lỗi máy chủ / nghiệp vụ dùng khuôn riêng.
        is Loadable.Failed -> if (load.network) {
            if (networkTitle == null) {
                NetworkErrorPanel(onRetry)
            } else {
                NetworkErrorPanel(onRetry, title = networkTitle, message = "Kiểm tra mạng rồi thử lại.")
            }
        } else {
            ServerErrorPanel(onRetry, title = failTitle)
        }
        is Loadable.Ready -> ready(load.value)
    }
}

/** Màn thấp (điện thoại xoay ngang): form đưa thanh nút đáy vào vùng cuộn, đầu danh sách thu lại khi cuộn (vòng 7 AC-1 / AC-2). */
@Composable
fun isCompactHeight(): Boolean = LocalConfiguration.current.screenHeightDp < COMPACT_HEIGHT_DP

private const val COMPACT_HEIGHT_DP = 480

/** Đầu danh sách (ô tìm + chip) ghim ở màn cao; màn thấp thì thu lại khi danh sách đã cuộn khỏi đầu (vòng 7 AC-2). */
@Composable
fun CollapsibleHeader(collapsed: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(visible = !(collapsed && isCompactHeight())) { content() }
}

/**
 * Hàng cuộn ngang có dấu "còn nữa" (mờ mép phải) như `ChipRow`, nhưng không có nền / lề riêng — dùng trong thẻ / tấm
 * (chip loại, ô màu C27). [fade] = màu nền phía sau để mờ hoà vào.
 */
@Composable
fun ScrollRow(modifier: Modifier = Modifier, fade: Color = AppColors.Surface, content: @Composable RowScope.() -> Unit) {
    val scroll = rememberScrollState()
    Row(
        modifier
            .fillMaxWidth()
            .drawWithContent {
                drawContent()
                if (scroll.canScrollForward) {
                    val w = 28.dp.toPx()
                    drawRect(
                        brush = Brush.horizontalGradient(listOf(Color.Transparent, fade), startX = size.width - w, endX = size.width),
                        topLeft = Offset(size.width - w, 0f),
                        size = Size(w, size.height),
                    )
                }
            }
            .horizontalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Suppress("UNCHECKED_CAST")
internal fun <T> Loadable<*>.map(): Loadable<T> = this as Loadable<T>

/** Lỗi mới xuất hiện ở ô → ô tự cuộn vào tầm nhìn (vòng 7 AC-6: lỗi nằm TẠI ô và thấy được, không khuất dưới thanh nút). */
@Composable
fun Modifier.bringOnError(error: String?): Modifier {
    val request = remember { BringIntoViewRequester() }
    LaunchedEffect(error) { if (error != null) request.bringIntoView() }
    return this.bringIntoViewRequester(request)
}

/** Nhãn nhỏ phía trên một nhóm điều khiển. */
@Composable
fun FieldLabel(text: String) {
    FormLabel(text)
}

/** Hàng chip chọn một (C10) có nhãn. */
@Composable
fun ChipChoice(label: String, options: List<Option>, selected: String?, onSelect: (String) -> Unit, enabled: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
        FieldLabel(label)
        ScrollRow {
            options.forEach { o -> AppChip(o.label, o.value == selected, { onSelect(o.value) }, enabled = enabled) }
        }
    }
}

/** Dòng nhãn + công tắc C24. */
@Composable
fun SwitchRow(label: String, checked: Boolean, onToggle: () -> Unit, enabled: Boolean = true, sub: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = AppType.Base)
            if (sub != null) MutedText(sub)
        }
        AppSwitch(checked, onToggle, label, enabled = enabled)
    }
}

/**
 * C27 ô chọn màu: vòng tròn 32dp tô bằng **màu dữ liệu** của mẫu, viền border; chọn = viền primary 2dp + tick;
 * khoá = mờ 50%. Dòng phụ "Đang dùng: {tên}".
 */
@Composable
fun ColorPicker(palette: List<PaletteColor>, hex: String, onPick: (String) -> Unit, enabled: Boolean = true) {
    val selected = TemplateRules.selectedIndex(palette, hex)
    Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
        FieldLabel("Màu chủ đạo")
        ScrollRow(Modifier.alpha(if (enabled) 1f else 0.5f)) {
            palette.forEachIndexed { i, c ->
                val on = i == selected
                Box(
                    Modifier.size(44.dp).clickable(enabled = enabled, role = Role.RadioButton) { onPick(c.hex) }
                        .semantics {
                            contentDescription = c.name
                            this.selected = on
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(32.dp).background(Color(TemplateRules.argb(c.hex) ?: 0xFF000000), CircleShape)
                            .border(if (on) 2.dp else 1.dp, if (on) AppColors.Primary else AppColors.Border, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) {
                            Icon(
                                Lucide.Check,
                                contentDescription = null,
                                tint = AppColors.OnPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
        MutedText("Đang dùng: ${TemplateRules.colorName(palette, hex)}")
    }
}

/** Khối Header / Ghi chú / Footer: tắt → nút "Thêm …"; bật → tóm tắt + "Sửa" + "Bỏ". */
@Composable
fun BlockCard(title: String, on: Boolean, summary: String, addLabel: String, enabled: Boolean, onEdit: () -> Unit, onRemove: () -> Unit) {
    InfoCard(title, icon = Lucide.FileText) {
        if (!on) {
            DashedAddButton(addLabel, onEdit, enabled = enabled)
        } else {
            Text(summary, fontSize = AppType.Base, maxLines = 4)
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                LinkButton("Sửa", onEdit, enabled = enabled)
                LinkButton("Bỏ", onRemove, enabled = enabled, color = AppColors.Danger)
            }
        }
    }
}

/** Một ô của tấm S65. */
data class BlockField(val label: String, val value: String, val multiline: Boolean = false, val placeholder: String? = null)

/**
 * Tấm S65 dùng chung vé / email: các ô **điền sẵn giá trị cũ**; "Lưu" chỉ cập nhật nháp (chưa gọi API).
 * [image] (email header): C25 ảnh header — đang tải ảnh thì nút Lưu khoá.
 */
@Composable
fun BlockSheet(
    title: String,
    fields: List<BlockField>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    image: (@Composable () -> Unit)? = null,
    imageBusy: Boolean = false,
) {
    var values by rememberSaveable(title) { mutableStateOf(fields.map { it.value }) }
    AppBottomSheet(
        title = title,
        onDismiss = onDismiss,
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                OutlineButton("Hủy", onDismiss, Modifier.weight(1f))
                PrimaryButton("Lưu", { onSave(values) }, Modifier.weight(1f), loading = imageBusy, loadingText = "Đang tải ảnh...")
            }
        },
    ) {
        fields.forEachIndexed { i, f ->
            val onChange: (String) -> Unit = { v -> values = values.toMutableList().also { it[i] = v } }
            if (f.multiline) {
                // Ô nhiều dòng (vòng 7 AC-4): `AppTextField` chỉ một dòng — đề xuất core; tạm dùng ô riêng cùng token.
                MultilineField(f.label, values[i], onChange, placeholder = f.placeholder)
            } else {
                AppTextField(
                    f.label,
                    values[i],
                    onChange,
                    placeholder = f.placeholder,
                    imeAction = if (i == fields.lastIndex && image == null) ImeAction.Done else ImeAction.Next
                )
            }
        }
        image?.invoke()
        Box(Modifier.height(AppSpace.Sm))
    }
}

/**
 * Ô nhập nhiều dòng (S65 "Nội dung"): cùng token với C2 — nhãn trên, viền border / primary khi gõ, cao tối thiểu 3 dòng, cuộn cùng tấm,
 * tự cuộn vào tầm nhìn khi focus + bàn phím mở. Enter xuống dòng.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultilineField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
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
    Column(modifier.fillMaxWidth().bringIntoViewRequester(bring), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
        FieldLabel(label)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = false,
            minLines = 3,
            interactionSource = interaction,
            textStyle = TextStyle(fontSize = AppType.Base, color = AppColors.Text),
            cursorBrush = SolidColor(AppColors.Primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppShape.ControlHeight)
                        .background(AppColors.Surface, RoundedCornerShape(AppShape.Radius))
                        .border(
                            if (focused) 2.dp else 1.dp,
                            if (focused) AppColors.Primary else AppColors.Border,
                            RoundedCornerShape(AppShape.Radius)
                        )
                        .padding(AppSpace.Sm),
                ) {
                    if (value.isEmpty() && placeholder != null) Text(placeholder, fontSize = AppType.Base, color = AppColors.TextMuted)
                    inner()
                }
            },
        )
    }
}

/** Tấm "Lịch sử thay đổi" (mẫu vé / mail server): "{ChangedBy} · {ChangedAt} · {Description}". */
@Composable
fun HistorySheet(title: String, load: Loadable<List<HistoryDto>>, onRetry: () -> Unit, onDismiss: () -> Unit) {
    AppBottomSheet(title = title, onDismiss = onDismiss) {
        when (load) {
            Loadable.Loading -> repeat(3) { SkeletonBox(Modifier.fillMaxWidth().height(36.dp)) }
            is Loadable.Ready -> if (load.value.isEmpty()) {
                MutedText("Chưa có lịch sử thay đổi.")
            } else {
                load.value.forEach { h ->
                    // Web `ETicketHistoryModal`: người sửa đậm (trái) + thời gian (phải), dòng dưới là mô tả.
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = AppSpace.Xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                h.changedBy.orEmpty().ifBlank { "—" },
                                Modifier.weight(1f),
                                fontSize = AppType.Base,
                                fontWeight = FontWeight.SemiBold,
                            )
                            MutedText(TemplateRules.dateTime(h.changedAt))
                        }
                        MutedText(h.description.orEmpty().ifBlank { "—" })
                    }
                }
            }
            else -> {
                InlineError("Không tải được lịch sử, vui lòng thử lại.")
                LinkButton("Thử lại", onRetry)
            }
        }
        Box(Modifier.height(AppSpace.Sm))
    }
}

/** C25 logo / ảnh header dùng chung S63 / S65 / S66. */
@Composable
fun ImageField(
    label: String,
    preview: ImageBitmap?,
    url: String,
    uploading: Boolean,
    error: String?,
    note: String?,
    onPick: () -> Unit,
    onClear: () -> Unit,
) {
    ImagePickerBox(
        label = label,
        preview = preview,
        hasImage = url.isNotBlank(),
        uploading = uploading,
        error = error,
        onPick = onPick,
        onClear = onClear,
    )
    if (note != null) MutedText(note)
}

/**
 * Chặn chạm xuyên / chạm dồn ngay sau một mốc (lưu xong, đóng tấm, mở màn): mock / mạng nhanh trả trong vài ms nên
 * khoá "đang gửi" mở lại trước chạm thứ hai (dogfood rushed vòng 6 — S66 / S67 hai lệnh lưu; S62 / S55 xuyên xuống nút đáy).
 */
class TapGuard(private val windowMs: Long = 800L) {
    private var at = 0L

    fun mark() {
        at = android.os.SystemClock.uptimeMillis()
    }

    fun blocked(): Boolean = at != 0L && android.os.SystemClock.uptimeMillis() - at < windowMs
}
