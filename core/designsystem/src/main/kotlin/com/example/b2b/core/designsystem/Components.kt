package com.example.b2b.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

// ── C1 Nút chính ───────────────────────────────────────────────────────────────

/** C1: mặc định · đang gửi (khoá + vòng quay, chữ "Đang…") · bị vô hiệu (mờ 50%). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    loadingText: String = "Đang xử lý…",
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    // Nhấn: nền --color-primary-pressed; tắt ripple M3 (nó làm SÁNG nền thành #5566BC — dogfood picky vòng 2).
    // `danger` (C1 biến thể vòng 7): nút Xóa / Khóa / Hủy đơn nền --color-danger, như `okButtonProps danger` của web.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val base = if (danger) AppColors.Danger else AppColors.Primary
    val container = if (pressed) (if (danger) AppColors.Danger.copy(alpha = 0.85f) else AppColors.PrimaryPressed) else base
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalRippleConfiguration provides null) {
        Button(
            onClick = onClick,
            interactionSource = interaction,
            enabled = enabled && !loading,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = AppShape.ButtonHeight)
                .alpha(if (!enabled && !loading) 0.5f else 1f),
            shape = RoundedCornerShape(AppShape.FieldRadius),
            colors = ButtonDefaults.buttonColors(
                containerColor = container,
                contentColor = AppColors.OnPrimary,
                disabledContainerColor = base,
                disabledContentColor = AppColors.OnPrimary,
            ),
            contentPadding = PaddingValues(horizontal = AppSpace.Md),
        ) {
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AppColors.OnPrimary, strokeWidth = 2.dp)
                Spacer(Modifier.width(AppSpace.Sm))
                Text(loadingText, fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold)
            } else {
                Text(text, fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Nút viền (hành động phụ trong khuôn 403: "Quay lại"). */
@Composable
fun OutlineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = AppColors.Text) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = AppShape.ButtonHeight),
        shape = RoundedCornerShape(AppShape.FieldRadius),
        border = BorderStroke(1.dp, AppColors.Border),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = AppColors.Surface, contentColor = color),
        contentPadding = PaddingValues(horizontal = AppSpace.Lg),
    ) {
        Text(text, fontSize = AppType.Lg, fontWeight = FontWeight.SemiBold)
    }
}

// ── C8 Nút phụ / link ──────────────────────────────────────────────────────────

@Composable
fun LinkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: androidx.compose.ui.graphics.Color = AppColors.Primary,
) {
    val tone = if (LocalOnPrimaryBar.current) AppColors.OnPrimary else color
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = AppShape.ControlHeight).alpha(if (enabled) 1f else 0.5f),
        colors = ButtonDefaults.textButtonColors(contentColor = tone, disabledContentColor = tone),
    ) {
        Text(text, fontSize = AppType.Base, fontWeight = FontWeight.Medium)
    }
}

// ── C2 Trường nhập ─────────────────────────────────────────────────────────────

/** C2: nhãn trên · viền border / primary khi gõ · sai: viền + câu lỗi danger dưới ô · bị khoá. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
    password: Boolean = false,
    placeholder: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    clearable: Boolean = false,
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    // Vòng 7 AC-1: ô đang focus tự cuộn vào vùng nhìn thấy khi bàn phím mở (vùng cuộn của cha lo phần còn lại).
    // Vòng 9: cuộn lại khi câu lỗi hiện / đổi — cả Column (ô + dòng lỗi) vào vùng nhìn, nếu không dòng lỗi nằm dưới thanh nút đáy (S33).
    val bring = remember { BringIntoViewRequester() }
    val imeVisible = WindowInsets.isImeVisible
    LaunchedEffect(focused, imeVisible, error) {
        if (focused && imeVisible) {
            delay(150)
            bring.bringIntoView()
        }
    }
    // Tự dựng thay OutlinedTextField: ô Material cao tối thiểu 56dp, token chốt 44dp (dogfood picky 2026-09-30).
    val borderColor = when {
        error != null -> AppColors.Danger
        focused && enabled -> AppColors.Primary
        !enabled -> AppColors.Divider // ô khoá một kiểu: viền divider + nền bg (AC-4 — bỏ #B5B5B5 ở S45)
        else -> AppColors.Border
    }
    Column(modifier.fillMaxWidth().bringIntoViewRequester(bring), verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
        if (label.isNotEmpty()) FormLabel(label)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            interactionSource = interaction,
            textStyle = TextStyle(fontSize = AppType.Base, color = if (enabled) AppColors.Text else AppColors.TextMuted),
            cursorBrush = SolidColor(AppColors.Primary),
            visualTransformation = if (password && !visible) PasswordVisualTransformation() else visualTransformation,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (password) KeyboardType.Password else keyboardType,
                imeAction = imeAction,
                autoCorrectEnabled = false,
            ),
            // Không có onImeAction → giữ hành vi mặc định (Next chuyển ô, Done ẩn bàn phím); onAny rỗng từng nuốt mất (dogfood mobile).
            keyboardActions = if (onImeAction != null) KeyboardActions(onAny = { onImeAction() }) else KeyboardActions.Default,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            decorationBox = { inner ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(AppShape.FieldHeight)
                        .background(if (enabled) AppColors.Surface else AppColors.Bg, RoundedCornerShape(AppShape.FieldRadius))
                        .border(if (focused || error != null) 2.dp else 1.dp, borderColor, RoundedCornerShape(AppShape.FieldRadius))
                        .padding(start = AppSpace.Sm + AppSpace.Xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty() && placeholder != null) {
                            Text(
                                placeholder,
                                fontSize = AppType.Base,
                                color = AppColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        inner()
                    }
                    if (clearable && enabled && value.isNotEmpty()) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .width(40.dp)
                                .clickable(role = Role.Button, onClickLabel = "Xoá từ khoá", onClick = { onValueChange("") })
                                .semantics { contentDescription = "Xoá từ khoá" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Lucide.X,
                                contentDescription = null,
                                tint = AppColors.TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else if (password) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .clickable(role = Role.Button, onClick = { visible = !visible })
                                .semantics { contentDescription = if (visible) "Ẩn mật khẩu" else "Hiện mật khẩu" }
                                .padding(horizontal = AppSpace.Sm),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(if (visible) "Ẩn" else "Hiện", fontSize = AppType.Sm, color = AppColors.TextMuted)
                        }
                    } else {
                        Spacer(Modifier.width(AppSpace.Sm))
                    }
                }
            },
        )
        if (error != null) InlineError(error)
    }
}

// ── C5 lỗi inline ──────────────────────────────────────────────────────────────

@Composable
fun InlineError(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, fontSize = AppType.Sm, color = AppColors.Danger)
}

// ── C3 Thẻ nổi + skeleton ──────────────────────────────────────────────────────

@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth().appShadow(RoundedCornerShape(AppShape.RadiusLg)),
        shape = RoundedCornerShape(AppShape.RadiusLg),
        color = AppColors.Surface,
    ) {
        Column(Modifier.padding(AppSpace.Md), verticalArrangement = Arrangement.spacedBy(AppSpace.Md), content = content)
    }
}

/** Khung xám giữ đúng chỗ + chiều cao nội dung sắp hiện (`DESIGN-SYSTEM.md §5` Đang tải). */
@Composable
fun SkeletonBox(modifier: Modifier = Modifier) {
    Box(modifier.background(AppColors.Skeleton, RoundedCornerShape(AppShape.Radius)))
}

// ── Huy hiệu "vòng N" ──────────────────────────────────────────────────────────

@Composable
fun RoundBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier
            .background(AppColors.PrimarySoft, RoundedCornerShape(AppShape.Radius))
            .padding(horizontal = AppSpace.Sm, vertical = 2.dp),
        fontSize = AppType.Sm,
        color = AppColors.Primary,
        fontWeight = FontWeight.Medium,
    )
}

// ── C4 / C5 khuôn toàn màn ─────────────────────────────────────────────────────

/**
 * Khuôn rỗng / lỗi toàn màn: icon + tiêu đề + một câu + đúng một nút.
 * `bad = true` → glyph màu danger (lỗi mạng, 403).
 */
@Composable
fun StatePanel(
    glyph: String,
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    bad: Boolean = false,
    badge: String? = null,
    outlineAction: Boolean = false,
    icon: ImageVector? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(AppSpace.Lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
    ) {
        Box(
            Modifier.size(72.dp).background(AppColors.PrimarySoft, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            val vector = icon ?: iconForGlyph(glyph)
            val tint = if (bad) AppColors.Danger else AppColors.Primary
            if (vector != null) {
                Icon(vector, contentDescription = null, tint = tint, modifier = Modifier.size(36.dp))
            } else {
                Text(glyph, fontSize = AppType.Xl, fontWeight = FontWeight.Bold, color = tint)
            }
        }
        if (badge != null) RoundBadge(badge)
        Text(
            title,
            fontSize = AppType.Lg,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(message, fontSize = AppType.Base, color = AppColors.TextMuted, textAlign = TextAlign.Center)
        if (outlineAction) {
            OutlineButton(actionLabel, onAction)
        } else {
            PrimaryButton(actionLabel, onAction, modifier = Modifier.defaultMinSize(minWidth = 160.dp).width(200.dp))
        }
    }
}

/** Ký tự cũ của khuôn C4 / C5 → icon Material (vòng 7, AC-3): "!" lỗi · "✕" 403 · "○" rỗng · "?" không tìm thấy. */
internal fun iconForGlyph(glyph: String): ImageVector? = when (glyph) {
    "!" -> Lucide.CircleAlert
    "✕" -> Lucide.Lock
    "○" -> Lucide.Inbox
    "?" -> Lucide.SearchX
    else -> null
}

/** Khuôn lỗi mất mạng (đọc): chỉ dùng khi thật sự không có kết nối — lỗi máy chủ dùng [ServerErrorPanel]. */
@Composable
fun NetworkErrorPanel(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = NETWORK_ERROR_TITLE,
    message: String = "Kiểm tra mạng rồi thử lại.",
) {
    // Tiêu đề luôn là "Không có kết nối mạng" (vòng 8 AC-2); [title] do màn truyền vào nói *cái gì* không tải được → xuống dòng mô tả.
    StatePanel(
        glyph = "!",
        title = NETWORK_ERROR_TITLE,
        message = if (title == NETWORK_ERROR_TITLE) message else "$title. $message",
        actionLabel = "Thử lại",
        onAction = onRetry,
        modifier = modifier,
        bad = true,
        icon = Lucide.CloudOff,
    )
}

const val NETWORK_ERROR_TITLE = "Không có kết nối mạng"

/** Khuôn lỗi máy chủ / nghiệp vụ khi đọc: không nói "kiểm tra mạng" (vòng 7, AC-6). */
@Composable
fun ServerErrorPanel(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Máy chủ đang gặp lỗi",
    message: String = "Vui lòng thử lại sau.",
) {
    StatePanel(
        glyph = "!",
        title = title,
        message = message,
        actionLabel = "Thử lại",
        onAction = onRetry,
        modifier = modifier,
        bad = true,
        icon = Lucide.CircleAlert,
    )
}

@Composable
fun ForbiddenPanel(onBack: () -> Unit, modifier: Modifier = Modifier, functionCode: String? = null) {
    StatePanel(
        glyph = "✕",
        title = "Bạn không có quyền dùng chức năng này",
        message = "Liên hệ quản trị đại lý để được cấp quyền" + (functionCode?.let { " (mã $it)." } ?: "."),
        actionLabel = "Quay lại",
        onAction = onBack,
        modifier = modifier,
        bad = true,
        outlineAction = true,
    )
}

// ── C6 Thanh tiêu đề ───────────────────────────────────────────────────────────

/**
 * Chữ / nút trên thanh tiêu đề màu primary (web: header nền `#4558B6`, chữ + icon trắng) — các nút phụ ([LinkButton],
 * [InfoHint]) đổi sang trắng khi nằm trong `actions` của [AppTopBar].
 */
val LocalOnPrimaryBar = androidx.compose.runtime.compositionLocalOf { false }

/**
 * C6 (vòng 7 theo web `HeaderMobile`): thanh nền `--color-primary` cao 48dp có bóng, icon + chữ trắng; nút menu (☰) hoặc quay
 * lại (‹) trái, tiêu đề `--text-lg` đậm. [logo] = true (trang chủ): logo DemoTravel thay chữ tiêu đề như web.
 */
@Composable
fun AppTopBar(
    title: String,
    navGlyph: String?,
    navDescription: String,
    onNav: () -> Unit,
    modifier: Modifier = Modifier,
    logo: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Surface(color = AppColors.Primary, shadowElevation = 4.dp, modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().height(48.dp).padding(horizontal = AppSpace.Xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpace.Xs),
        ) {
            // navGlyph null → không có nút (vd. ☰ khi drawer đã cố định ở màn rộng).
            if (navGlyph != null) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clickable(role = Role.Button, onClick = onNav)
                        .semantics { contentDescription = navDescription },
                    contentAlignment = Alignment.Center,
                ) {
                    // ☰ / ‹ vẽ bằng icon Lucide như web; ký tự khác giữ nguyên chữ.
                    when (navGlyph) {
                        "☰" -> Icon(Lucide.Menu, contentDescription = null, tint = AppColors.OnPrimary, modifier = Modifier.size(22.dp))
                        "‹" -> Icon(
                            Lucide.ArrowLeft,
                            contentDescription = null,
                            tint = AppColors.OnPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        else -> Text(navGlyph, fontSize = AppType.Xl, color = AppColors.OnPrimary)
                    }
                }
            } else {
                Spacer(Modifier.width(AppSpace.Md - AppSpace.Xs))
            }
            if (logo) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(R.drawable.logo_header),
                    contentDescription = title,
                    // Không weight: Spacer bên dưới nhận TOÀN BỘ chỗ trống còn lại, nút bên phải mới sát lề.
                    // (Image weight 1 + Spacer weight 1 chia đôi chỗ trống, phần Image không dùng hết bị bỏ phí.)
                    modifier = Modifier.height(30.dp).widthIn(max = 160.dp),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                )
                Spacer(Modifier.weight(1f))
            } else {
                Text(
                    title,
                    fontSize = AppType.Lg,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.OnPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalOnPrimaryBar provides true) { actions() }
        }
    }
}

// ── C7 Mục menu drawer ─────────────────────────────────────────────────────────

@Composable
fun DrawerGroupTitle(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = AppSpace.Md, end = AppSpace.Md, top = AppSpace.Md, bottom = AppSpace.Xs),
        fontSize = AppType.Sm,
        color = AppColors.OnPrimary.copy(alpha = 0.7f),
        fontWeight = FontWeight.SemiBold,
    )
}

/** C7 (vòng 7 theo web): drawer nền `--color-sidebar`, chữ trắng 14px, icon Lucide `#D7DEFF`, chọn = trắng 12 %, mục con có chấm. */
@Composable
fun DrawerItem(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    badge: String? = null,
    color: Color = AppColors.OnPrimary,
    icon: ImageVector? = null,
    child: Boolean = false,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            // Vòng 12 (AC-7): mục đang chọn nền `--color-primary-pressed` (trắng trên đó 8,2:1; trắng 12 % chỉ 4,06:1).
            .background(if (selected) AppColors.PrimaryPressed else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = if (child) 28.dp else AppSpace.Md, end = AppSpace.Md, top = AppSpace.Xs, bottom = AppSpace.Xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = AppColors.SidebarIcon, modifier = Modifier.size(20.dp))
        } else if (child) {
            Box(Modifier.size(6.dp).background(AppColors.SidebarDot.copy(alpha = 0.6f), CircleShape))
        }
        Text(
            label,
            modifier = Modifier.weight(1f),
            fontSize = AppType.Base,
            color = color,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
        if (badge != null) RoundBadge(badge)
    }
}

// ── C9 Lối tắt ─────────────────────────────────────────────────────────────────

@Composable
fun ShortcutTile(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, badge: String? = null, icon: ImageVector? = null) {
    Surface(
        modifier = modifier.appShadow(RoundedCornerShape(AppShape.RadiusLg)).clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(AppShape.RadiusLg),
        color = AppColors.Surface,
    ) {
        Column(
            Modifier.padding(vertical = AppSpace.Md, horizontal = AppSpace.Sm).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpace.Sm),
        ) {
            Box(
                Modifier.size(40.dp).background(AppColors.PrimarySoft, RoundedCornerShape(AppShape.Radius)),
                contentAlignment = Alignment.Center,
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = AppColors.Primary, modifier = Modifier.size(24.dp))
                } else {
                    Text(label.take(1), color = AppColors.Primary, fontWeight = FontWeight.Bold, fontSize = AppType.Base)
                }
            }
            Text(
                label,
                fontSize = AppType.Sm,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                color = AppColors.Text
            )
            if (badge != null) RoundBadge(badge)
        }
    }
}

/**
 * `--shadow: 0 1px 3px rgba(0,0,0,.10)` — bóng Material mặc định đậm gần gấp đôi (dogfood picky
 * 2026-09-30), nên hạ alpha của cả ambient lẫn spot về 10%.
 */
fun Modifier.appShadow(shape: androidx.compose.ui.graphics.Shape): Modifier = this.shadow(
    elevation = AppShape.ShadowElevation * 2,
    shape = shape,
    clip = false,
    ambientColor = Color.Black.copy(alpha = 0.10f),
    spotColor = Color.Black.copy(alpha = 0.10f),
)

/**
 * Màn thấp (xoay ngang, < 480dp) mà bàn phím đang mở: thanh nút đáy cố định ăn hết chỗ của form (vòng 7 AC-1: S15 xoay
 * ngang chỉ còn tiêu đề + nút, không thấy ô đang gõ) → ẩn thanh, cất bàn phím thì thanh hiện lại.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun hideBarForKeyboard(): Boolean =
    WindowInsets.isImeVisible && androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480
