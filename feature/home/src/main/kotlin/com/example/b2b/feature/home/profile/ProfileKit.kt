package com.example.b2b.feature.home.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.example.b2b.core.designsystem.Lucide
import com.example.b2b.core.designsystem.AppColors

/*
 * Bộ dựng S5 / S6 theo `ProfileTab.tsx` + `ChangePasswordModal.tsx` của web (mobile 375px).
 * Authority (2026-10-02): dp / màu hardcode ngay trong màn, không qua design system.
 */

internal val PageBg = Color(0xFFF5F5F5) // web: --ant-color-bg-layout (trang tài khoản)
internal val WebText = Color(0xFF3A3A3A) // web: text-main
internal val CellBg = Color(0xFFF2F2F2) // web: ô thông tin (bg-bg-page)
internal val CellLabel = Color(0xFF535353) // web: nhãn ô text-[#535353]
internal val CardBorder = Color(0xFFEAEAEA) // web: viền thẻ
internal val CardTitle = Color(0xFF1E293B) // web: text-slate-800
internal val AntBorder = Color(0xFF8A8A8A) // web: antd colorBorder
internal val AntPlaceholder = Color(0xFF6E6E6E) // web: antd placeholder (rgba(0,0,0,.25) trên trắng)

/** Thẻ mục của web: trắng, bo 10, viền #EAEAEA, padding 12; tiêu đề 13 đậm HOA cách 12. */
@Composable
internal fun ProfileSection(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color.White, RoundedCornerShape(10.dp))
            .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
            .padding(12.dp),
    ) {
        Text(
            title.uppercase(),
            modifier = Modifier.padding(bottom = 12.dp).semantics { heading() },
            fontSize = 13.sp,
            lineHeight = 20.4.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.325.sp,
            color = CardTitle,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

/** Ô chỉ đọc của web: nền xám bo 10, padding 10 / 14; nhãn 12 #535353, giá trị 12 đậm, cách 4. */
@Composable
internal fun InfoCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().background(CellBg, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, fontSize = 12.sp, lineHeight = 18.857.sp, color = CellLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            value.ifBlank { "-" },
            fontSize = 12.sp,
            lineHeight = 18.857.sp,
            fontWeight = FontWeight.SemiBold,
            color = WebText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Ô bấm (mở màn khác) — như [InfoCell] có biểu tượng bút chì primary 15 bên phải (web: lucide-pencil). */
@Composable
internal fun ActionCell(label: String, value: String, onClick: () -> Unit, enabled: Boolean = true, describe: String = label) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(CellBg, RoundedCornerShape(10.dp))
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = describe }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, fontSize = 12.sp, lineHeight = 18.857.sp, color = CellLabel)
            Text(value, fontSize = 12.sp, lineHeight = 18.857.sp, fontWeight = FontWeight.SemiBold, color = WebText)
        }
        Icon(Lucide.Pencil, contentDescription = null, tint = AppColors.Primary, modifier = Modifier.size(15.dp))
    }
}

/**
 * Ô sửa tại chỗ: giữ nguyên diện mạo [InfoCell] (nền xám, nhãn 12, giá trị 12 đậm) + bút chì primary; gõ thẳng vào giá trị.
 * Focus: viền primary 1; lỗi: viền đỏ + câu 12 đỏ dưới ô.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditCell(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    val bring = remember { BringIntoViewRequester() }
    val imeVisible = WindowInsets.isImeVisible
    LaunchedEffect(focused, imeVisible) {
        if (focused && imeVisible) {
            delay(150)
            bring.bringIntoView()
        }
    }
    val shape = RoundedCornerShape(10.dp)
    val borderColor = when {
        error != null -> AppColors.Danger
        focused && enabled -> AppColors.Primary
        else -> Color.Transparent
    }
    Column(modifier.fillMaxWidth().bringIntoViewRequester(bring)) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(CellBg, shape)
                .border(1.dp, borderColor, shape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = enabled) {
                    focus.requestFocus()
                }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, fontSize = 12.sp, lineHeight = 18.857.sp, color = CellLabel)
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    enabled = enabled,
                    singleLine = true,
                    interactionSource = interaction,
                    textStyle = TextStyle(fontSize = 12.sp, lineHeight = 18.857.sp, fontWeight = FontWeight.SemiBold, color = WebText),
                    cursorBrush = SolidColor(AppColors.Primary),
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction, autoCorrectEnabled = false),
                    keyboardActions = if (onImeAction != null) KeyboardActions(onAny = { onImeAction() }) else KeyboardActions.Default,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = label },
                )
            }
            Icon(Lucide.Pencil, contentDescription = null, tint = AppColors.Primary, modifier = Modifier.size(15.dp))
        }
        if (error != null) {
            Text(
                error,
                fontSize = 12.sp,
                lineHeight = 18.857.sp,
                color = AppColors.Danger,
                modifier = Modifier.padding(top = 4.dp, start = 2.dp)
            )
        }
    }
}

/**
 * Ô nhập của hộp thoại antd (ChangePasswordModal.tsx): nhãn 14 thường có dấu * đỏ, ô cao 36 bo 8 viền #D9D9D9
 * (focus: primary), chữ 14, placeholder #BFBFBF, mắt hiện / ẩn. Lỗi: câu 14 đỏ dưới ô.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AntField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
) {
    var visible by rememberSaveable { mutableStateOf(false) }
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
    val shape = RoundedCornerShape(8.dp)
    val borderColor = when {
        error != null -> AppColors.Danger
        focused && enabled -> AppColors.Primary
        else -> AntBorder
    }
    Column(modifier.fillMaxWidth().bringIntoViewRequester(bring)) {
        Row(Modifier.padding(bottom = 8.dp)) {
            Text("* ", fontSize = 14.sp, lineHeight = 22.sp, color = AppColors.Danger)
            Text(label, fontSize = 14.sp, lineHeight = 22.sp, color = WebText)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            interactionSource = interaction,
            textStyle = TextStyle(fontSize = 14.sp, color = WebText),
            cursorBrush = SolidColor(AppColors.Primary),
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction, autoCorrectEnabled = false),
            keyboardActions = if (onImeAction != null) KeyboardActions(onAny = { onImeAction() }) else KeyboardActions.Default,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            decorationBox = { inner ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .background(Color.White, shape)
                        .border(1.dp, borderColor, shape)
                        .padding(start = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) Text(placeholder, fontSize = 14.sp, color = AntPlaceholder, maxLines = 1)
                        inner()
                    }
                    Box(
                        Modifier
                            .size(36.dp)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = if (visible) "Ẩn mật khẩu" else "Hiện mật khẩu"
                            ) { visible = !visible },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (visible) Lucide.Eye else Lucide.EyeOff,
                            contentDescription = null,
                            tint = Color.Black.copy(alpha = 0.45f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            },
        )
        if (error != null) {
            Text(error, fontSize = 14.sp, lineHeight = 22.sp, color = AppColors.Danger, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** Nút của hộp thoại antd: nhìn cao 36, bo 8, padding 15; vùng chạm cao 44. */
@Composable
internal fun AntButton(text: String, onClick: () -> Unit, primary: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier.height(44.dp).alpha(if (enabled) 1f else 0.6f).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val shape = RoundedCornerShape(8.dp)
        Box(
            Modifier
                .height(36.dp)
                .background(if (primary) AppColors.Primary else Color.White, shape)
                .then(if (primary) Modifier else Modifier.border(1.dp, AntBorder, shape))
                .padding(horizontal = 15.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, fontSize = 14.sp, lineHeight = 22.sp, color = if (primary) Color.White else WebText)
        }
    }
}
