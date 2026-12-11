package com.example.b2b.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Vòng 10 (DECISIONS 2026-10-03, CAP-UX-05): bộ khuôn "trang quản trị" theo web bản mobile — nhãn in hoa nhỏ, hai ô một hàng,
// thẻ có đầu, ô tint theo màu dữ liệu, ghi chú vàng. Chỉ dùng token có sẵn (không màu mới); chữ không nhỏ hơn `--text-sm`.

// ── Nhãn ô nhập in hoa (web: `text-[10px] font-bold uppercase tracking-wider`) ─────────────────────────────

/** Mặc định `true` (vòng 10: cả các màn quản trị theo web mobile); [SentenceLabels] tắt cho màn web viết nhãn thường (cổng thanh toán). `true` → nhãn ô nhập ([AppTextField], [SelectField], [AppDateField], [FormLabel]) in hoa nhỏ đậm như form quản trị của web. */
val LocalCapsLabels = compositionLocalOf { true }

/** Bọc một form quản trị: mọi nhãn ô nhập bên trong in hoa nhỏ đậm (màu `--color-text-muted`, đạt AA — web dùng slate-400 chỉ 2.6:1). */
@Composable
fun CapsLabels(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalCapsLabels provides true, content = content)
}

/** Màn mà web viết nhãn thường (S33, S47): nhãn ô nhập giữ kiểu cũ — sentence case, đậm, `--text-base`. */
@Composable
fun SentenceLabels(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalCapsLabels provides false, content = content)
}

/** Đầu mục khối trong form / thẻ quản trị: in hoa nhỏ đậm màu primary (web: "TÍNH NĂNG ĐẶT VÉ"); [LocalCapsLabels] tắt → như [SectionTitle]. */
@Composable
fun AdminSectionTitle(text: String, modifier: Modifier = Modifier) {
    if (LocalCapsLabels.current) {
        Text(
            text.uppercase(),
            modifier.semantics { heading() },
            fontSize = AppType.Sm,
            fontWeight = FontWeight.Bold,
            color = AppColors.Primary,
            letterSpacing = 0.6.sp,
        )
    } else {
        SectionTitle(text, modifier)
    }
}

/** Nhãn trên ô nhập: dấu `*` cuối nhãn luôn đỏ (web `text-red-500`); in hoa khi [LocalCapsLabels]. */
@Composable
fun FormLabel(text: String, modifier: Modifier = Modifier, color: Color = AppColors.Text) {
    val caps = LocalCapsLabels.current
    val shown = if (caps) text.uppercase() else text
    val star = shown.trimEnd().endsWith("*")
    val annotated: AnnotatedString = if (star) {
        buildAnnotatedString {
            append(shown.trimEnd().removeSuffix("*").trimEnd())
            append(' ')
            withStyle(SpanStyle(color = AppColors.Danger)) { append('*') }
        }
    } else {
        AnnotatedString(shown)
    }
    Text(
        annotated,
        modifier,
        fontSize = if (caps) AppType.Sm else AppType.Base,
        color = if (caps) AppColors.TextMuted else color,
        fontWeight = if (caps) FontWeight.Bold else FontWeight.SemiBold,
        letterSpacing = if (caps) 0.6.sp else 0.sp,
    )
}

// ── Hai ô một hàng ─────────────────────────────────────────────────────────────

/** Hai ô cạnh nhau như lưới 2 cột của web; màn hẹp (< 400dp, gồm 360dp) hoặc chữ ≥ 1.15 → xếp dọc, không cắt nhãn / số. */
@Composable
fun FieldPair(left: @Composable () -> Unit, right: @Composable () -> Unit, modifier: Modifier = Modifier) {
    val cfg = LocalConfiguration.current
    if (cfg.screenWidthDp >= 400 && cfg.fontScale <= 1.15f) {
        Row(
            modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm + AppSpace.Xs),
            verticalAlignment = Alignment.Top
        ) {
            Box(Modifier.weight(1f)) { left() }
            Box(Modifier.weight(1f)) { right() }
        }
    } else {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpace.Md)) {
            left()
            right()
        }
    }
}

/** Câu dẫn đầu form (web: dòng phụ dưới tiêu đề hộp thoại). */
@Composable
fun FormIntro(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.fillMaxWidth(), fontSize = AppType.Sm, color = AppColors.TextMuted)
}

// ── Thẻ có đầu (web: `Card` với tiêu đề in hoa + kẻ) ────────────────────────────────────────────────────

/** Tiêu đề khối in hoa nhỏ đậm. */
@Composable
fun CardTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier.semantics { heading() },
        fontSize = AppType.Sm,
        fontWeight = FontWeight.Bold,
        color = AppColors.Text,
        letterSpacing = 0.6.sp,
    )
}

/**
 * Thẻ có đầu: icon tint + tiêu đề in hoa + [trailing] bên phải, kẻ dưới đầu, rồi nội dung. Dùng cho khối thông tin ở màn chi
 * tiết / cấu hình quản trị.
 */
@Composable
fun InfoCard(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailing: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    androidx.compose.material3.Surface(
        modifier = modifier.fillMaxWidth().appShadow(RoundedCornerShape(AppShape.RadiusLg)),
        shape = RoundedCornerShape(AppShape.RadiusLg),
        color = AppColors.Surface,
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm + AppSpace.Xs),
                horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) Icon(icon, contentDescription = null, tint = AppColors.Primary, modifier = Modifier.size(18.dp))
                CardTitle(title, Modifier.weight(1f))
                trailing()
            }
            HorizontalDivider(color = AppColors.Divider)
            Column(Modifier.padding(AppSpace.Md), verticalArrangement = Arrangement.spacedBy(AppSpace.Md), content = content)
        }
    }
}

// ── Huy hiệu theo màu dữ liệu ────────────────────────────────────────────────────────────────────────

/**
 * Huy hiệu tint theo **màu dữ liệu** (màu nhóm khách hàng, màu mẫu…): nền màu 14 %, chữ màu đã tối đi 45 % để đạt AA — không phải
 * token trạng thái, màu do BE / người dùng chọn như [ColorDot].
 */
@Composable
fun ColorPill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.background(
            color.copy(alpha = 0.14f),
            RoundedCornerShape(50)
        ).padding(horizontal = AppSpace.Sm + AppSpace.Xs, vertical = 3.dp),
        fontSize = AppType.Sm,
        fontWeight = FontWeight.SemiBold,
        color = androidx.compose.ui.graphics.lerp(color, Color.Black, 0.45f),
        maxLines = 1,
    )
}

/** Ghi chú nền vàng nhạt (web: ô "Ghi chú" / mô tả nhóm): nền `--color-warning-soft`, chữ `--color-text`. */
@Composable
fun NoteBox(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.fillMaxWidth().background(
            AppColors.WarningSoft,
            RoundedCornerShape(AppShape.Radius)
        ).padding(AppSpace.Sm + AppSpace.Xs),
        fontSize = AppType.Base,
        color = AppColors.Text,
    )
}

/** Vòng tròn chữ cái đầu họ tên (web: avatar thành viên nhóm / khách) — nền primary, chữ trắng. */
@Composable
fun InitialAvatar(name: String?, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 36.dp) {
    val initial = name?.trim()?.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier.size(size).background(AppColors.Primary, androidx.compose.foundation.shape.CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(initial, fontSize = AppType.Base, fontWeight = FontWeight.Bold, color = AppColors.OnPrimary)
    }
}

/**
 * Đầu mục đánh số của form dài (web: vòng tròn số + tiêu đề in hoa màu primary + kẻ dưới): "1 THÔNG TIN GIAO DỊCH".
 * [number] null → chỉ tiêu đề (mục không đánh số).
 */
@Composable
fun FormSection(title: String, modifier: Modifier = Modifier, number: Int? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm), verticalAlignment = Alignment.CenterVertically) {
            if (number != null) {
                Box(
                    Modifier.size(24.dp).background(AppColors.Primary, androidx.compose.foundation.shape.CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(number.toString(), fontSize = AppType.Sm, fontWeight = FontWeight.Bold, color = AppColors.OnPrimary)
                }
            }
            Text(
                title.uppercase(),
                Modifier.weight(1f).semantics { heading() },
                fontSize = AppType.Sm,
                fontWeight = FontWeight.Bold,
                color = AppColors.Primary,
                letterSpacing = 0.6.sp,
            )
            trailing()
        }
        HorizontalDivider(color = AppColors.Divider)
    }
}

/** Khối nhấn nền primary-soft nhạt, viền primary mờ (web: hộp "Tài khoản đăng nhập (khởi tạo lần đầu)"): icon + tiêu đề in hoa + nội dung. */
@Composable
fun TintCard(title: String, modifier: Modifier = Modifier, icon: ImageVector? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(AppShape.RadiusLg)
    Column(
        modifier.fillMaxWidth()
            .background(AppColors.PrimarySoft.copy(alpha = 0.35f), shape)
            .border(1.dp, AppColors.Primary.copy(alpha = 0.3f), shape)
            .padding(AppSpace.Md),
        verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Icon(icon, contentDescription = null, tint = AppColors.Primary, modifier = Modifier.size(16.dp))
            Text(
                title.uppercase(),
                Modifier.semantics { heading() },
                fontSize = AppType.Sm,
                fontWeight = FontWeight.Bold,
                color = AppColors.Primary,
                letterSpacing = 0.6.sp,
            )
        }
        content()
    }
}

/** Nút thêm viền nét đứt tràn hàng (web: "+ Thêm header"): chữ primary, cao ≥ 48dp. */
@Composable
fun DashedAddButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val border = AppColors.Border
    val shape = RoundedCornerShape(AppShape.Radius)
    Box(
        modifier.fillMaxWidth().heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .clip(shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .drawBehind {
                drawRoundRect(
                    color = border,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                    ),
                )
            }
            .padding(horizontal = AppSpace.Md, vertical = AppSpace.Sm),
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.Plus, contentDescription = null, tint = AppColors.Primary, modifier = Modifier.size(16.dp))
            Text(text.removePrefix("+").trim(), fontSize = AppType.Base, fontWeight = FontWeight.SemiBold, color = AppColors.Primary)
        }
    }
}

/**
 * Đầu danh sách quản trị (lưới ô thống kê + ô tìm + chip lọc) cuộn **cùng danh sách** ở mọi hướng như trang web mobile — ghim cả đầu
 * chiếm 30–46 % màn dọc sau khi ô thống kê thành lưới 2 cột (dogfood picky vòng 10 #13). Trước đó chỉ cuộn khi màn thấp (< 480dp).
 */
@Composable
fun scrollHeadWithList(): Boolean = true
