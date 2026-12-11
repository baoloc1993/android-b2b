package com.example.b2b.feature.order.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.InlineError
import com.example.b2b.core.designsystem.LinkButton
import com.example.b2b.core.designsystem.OutlineButton
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.SectionTitle
import com.example.b2b.core.designsystem.SkeletonBox
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppDateField
import com.example.b2b.core.designsystem.AppShape
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.feature.order.data.Section
import com.example.b2b.feature.order.domain.OrderRules

/** `--font-mono` (DESIGN-SYSTEM §2.2, DECISIONS 2026-10-01) — chỉ cho "Mặt booking" GDS. */
val GdsFont: FontFamily = AppType.Mono

/** "Mặt booking": chữ đơn cách, giữ xuống dòng, cuộn ngang (S23, S25). */
@Composable
fun GdsText(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth()
            .background(AppColors.Bg, RoundedCornerShape(AppShape.Radius))
            .horizontalScroll(rememberScrollState())
            .padding(AppSpace.Sm),
    ) {
        Text(text.ifBlank { "—" }, fontFamily = GdsFont, fontSize = AppType.Sm, color = AppColors.Text, softWrap = false)
    }
}

/** Một mục của S22 / S25: tiêu đề + nội dung theo [Section]; lỗi → câu nhỏ + Thử lại trong mục. */
@Composable
fun <T> SectionCard(
    title: String,
    section: Section<T>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    /** Thuật ngữ có nút ⓘ cạnh tiêu đề (AC-6, `Glossary`). */
    hint: String? = null,
    content: @Composable ColumnScope.(T) -> Unit,
) {
    AppCard(modifier) {
        if (hint == null) {
            SectionTitle(title)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(title)
                InfoHint(hint)
            }
        }
        when (section) {
            Section.Loading -> {
                SkeletonBox(Modifier.fillMaxWidth(0.6f).height(16.dp))
                SkeletonBox(Modifier.fillMaxWidth().height(16.dp))
            }
            is Section.Ready -> content(section.value)
            is Section.Forbidden -> Text("Bạn không có quyền xem mục này.", fontSize = AppType.Sm, color = AppColors.TextMuted)
            Section.NotFound -> Text("Chưa có dữ liệu.", fontSize = AppType.Sm, color = AppColors.TextMuted)
            Section.Failed -> {
                InlineError("Máy chủ đang gặp lỗi. Vui lòng thử lại sau.")
                LinkButton("Thử lại", onRetry)
            }
            Section.NetworkFailed -> {
                InlineError("Không có kết nối mạng. Kiểm tra mạng và thử lại.")
                LinkButton("Thử lại", onRetry)
            }
        }
    }
}

/**
 * Dòng nhãn – giá trị (giá trị căn phải, xuống dòng được). Nhãn gãy tối đa 2 dòng (AC-2); [hint] = thuật ngữ cần nút ⓘ
 * cạnh nhãn (AC-6, `Glossary`). Hai cột cùng đỉnh, cùng cỡ chữ → cùng baseline dòng đầu (AC-4).
 */
@Composable
fun KeyValue(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: androidx.compose.ui.graphics.Color = AppColors.Text,
    hint: String? = null,
) {
    // Có nút ⓘ (vùng chạm cao hơn chữ) thì căn giữa cả hai cột — nếu để Top, nhãn bị đẩy xuống thấp hơn giá trị (đo vòng 9, S22 "Xử lý").
    Row(
        modifier.fillMaxWidth().padding(vertical = AppSpace.Xs),
        horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm),
        verticalAlignment = if (hint != null) Alignment.CenterVertically else Alignment.Top,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                Modifier.weight(1f, fill = false),
                fontSize = AppType.Base,
                color = AppColors.TextMuted,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            if (hint != null) InfoHint(hint)
        }
        Text(
            value.ifBlank {
                "—"
            },
            Modifier.weight(1.4f),
            fontSize = AppType.Base,
            color = valueColor,
            textAlign = androidx.compose.ui.text.style.TextAlign.End
        )
    }
}

/**
 * Dòng "nhãn – giá trị chạm được" (SĐT gọi, email gửi thư) của khối Liên hệ S22 / S25. **Nhãn đo trước, đúng bề rộng chữ**
 * (không bao giờ bị bẻ từng chữ); giá trị nhận phần còn lại và xuống dòng được — trước đây nút link không ngắt được đo
 * trước nên email dài chiếm hết hàng, nhãn "Email" còn ~1 chữ (vòng 9, chữ 1.3 / 1.5). Vùng chạm cao ≥48dp.
 */
@Composable
fun LinkValueRow(label: String, value: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = AppType.Base, color = AppColors.TextMuted)
        if (value.isBlank()) {
            Text("—", Modifier.weight(1f), fontSize = AppType.Base, color = AppColors.Text, textAlign = TextAlign.End)
        } else {
            Text(
                // Cho phép ngắt dòng sau "@" (email dài không bị cắt giữa tên) — ký tự rộng 0 không đổi nội dung hiển thị.
                value.replace("@", "@​"),
                Modifier.weight(1f).heightIn(min = AppShape.ButtonHeight)
                    .clickable(role = Role.Button, onClick = onClick)
                    .wrapContentHeight(Alignment.CenterVertically),
                fontSize = AppType.Base,
                fontWeight = FontWeight.Medium,
                color = AppColors.Primary,
                textAlign = TextAlign.End,
            )
        }
    }
}

/** Khung xương danh sách đặt trong `LazyColumn` (mục đầu của vùng thân khi đang tải). */
@Composable
fun ListSkeleton(count: Int, rowHeight: androidx.compose.ui.unit.Dp) {
    Column(Modifier.fillMaxWidth().padding(AppSpace.Md), verticalArrangement = Arrangement.spacedBy(AppSpace.Md)) {
        repeat(count) { SkeletonBox(Modifier.fillMaxWidth().height(rowHeight)) }
    }
}

/** Viết hoa chữ đầu câu cho nhãn ghép từ dữ liệu BE (BE trả chữ thường đầu câu). */
fun String.capitalizeFirst(): String = replaceFirstChar { it.uppercaseChar() }

/** Chú thích nhỏ màu muted. */
@Composable
fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, fontSize = AppType.Sm, color = AppColors.TextMuted)
}

/** Tấm "Ngày đặt" (S21, S24): hai ô chọn ngày C28 mở lịch, "Xóa" + "Áp dụng". */
@Composable
fun DateRangeSheet(
    from: LocalDate?,
    to: LocalDate?,
    onApply: (LocalDate?, LocalDate?) -> Unit,
    onDismiss: () -> Unit,
) {
    var f by rememberSaveable { mutableStateOf(from?.let(OrderRules::dmy).orEmpty().filter(Char::isDigit)) }
    var t by rememberSaveable { mutableStateOf(to?.let(OrderRules::dmy).orEmpty().filter(Char::isDigit)) }
    var errTo by rememberSaveable { mutableStateOf<String?>(null) }
    val fromDate = OrderRules.parseDmy(maskDmy(f))
    val toDate = OrderRules.parseDmy(maskDmy(t))
    // Năm ngoài khoảng hợp lý làm BE quét cả lịch sử (dogfood vòng 4) → lịch chỉ cho chọn trong khoảng này.
    val minDate = LocalDate.of(OrderRules.MIN_FILTER_YEAR, 1, 1)
    val maxDate = LocalDate.of(LocalDate.now().year + 1, 12, 31)
    // Xoay màn hình lúc tấm đang hiện từng làm tấm gọi onDismiss (cửa sổ tấm bị dựng lại) → mất ngày vừa chọn (vòng 7, AC-1).
    // Bỏ qua lệnh đóng đến trong lúc Activity đang đổi cấu hình hoặc ngay sau khi tấm dựng lại; người dùng chủ động đóng vẫn đóng.
    val activity = androidx.compose.ui.platform.LocalContext.current.findActivity()
    val shownAt = remember { android.os.SystemClock.elapsedRealtime() }
    val safeDismiss = {
        val rebuilding = activity?.isChangingConfigurations == true || android.os.SystemClock.elapsedRealtime() - shownAt < REBUILD_GUARD_MS
        if (!rebuilding) onDismiss()
    }
    AppBottomSheet(
        title = "Ngày đặt",
        onDismiss = safeDismiss,
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                OutlineButton("Xóa", { onApply(null, null) }, Modifier.weight(1f))
                PrimaryButton(
                    "Áp dụng",
                    {
                        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
                            errTo = "Đến ngày phải sau hoặc bằng từ ngày"
                        } else {
                            onApply(fromDate, toDate)
                        }
                    },
                    Modifier.weight(1f),
                )
            }
        },
    ) {
        AppDateField("Từ ngày", f, {
            f = it
            errTo = null
        }, minDate = minDate, maxDate = toDate ?: maxDate)
        AppDateField("Đến ngày", t, {
            t = it
            errTo = null
        }, error = errTo, minDate = fromDate ?: minDate, maxDate = maxDate)
        Box(Modifier.height(AppSpace.Sm))
    }
}

/** Sau khi tấm dựng lại (xoay màn hình) bỏ qua lệnh đóng trong ngần này ms. */
private const val REBUILD_GUARD_MS = 600L

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Chữ số `ddMMyyyy` → `dd/mm/yyyy` để parse (ô `AppDateField` lưu chữ số). */
fun maskDmy(raw: String): String {
    val d = raw.filter(Char::isDigit).take(8)
    return buildString {
        d.forEachIndexed { i, c ->
            if (i == 2 || i == 4) append('/')
            append(c)
        }
    }
}

/** Nhãn nút "Ngày đặt" khi đã chọn khoảng. */
fun dateRangeLabel(from: LocalDate?, to: LocalDate?, fallback: String = "Ngày đặt"): String =
    if (from == null && to == null) fallback else "Ngày đặt: ${from?.let(OrderRules::dmy) ?: "…"} – ${to?.let(OrderRules::dmy) ?: "…"}"

/** Khuôn rỗng / lỗi đặt trong vùng cuộn được — để "kéo xuống tải lại" vẫn chạy khi danh sách trống. */
@Composable
fun Pullable(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), content = content)
}

/** Khối căn giữa cho dòng chú cuối danh sách. */
@Composable
fun ListFooter(text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(AppSpace.Md), horizontalAlignment = Alignment.CenterHorizontally) {
        Muted(text)
    }
}
