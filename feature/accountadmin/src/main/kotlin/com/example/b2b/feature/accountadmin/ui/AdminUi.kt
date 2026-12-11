package com.example.b2b.feature.accountadmin.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.ServerErrorPanel
import com.example.b2b.core.designsystem.SkeletonList
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.NOT_SENT_WRITE_MESSAGE
import com.example.b2b.core.network.UNKNOWN_WRITE_MESSAGE
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.forbiddenMessage
import com.example.b2b.feature.accountadmin.domain.AccountRules

const val SERVER_WRITE_MESSAGE = "Máy chủ đang gặp lỗi. Vui lòng thử lại sau."

/** Câu dưới nút / trong tấm khi lệnh ghi không thành (luật chung vòng 5–6); [WriteResult.Ok] → null. */
fun writeMessage(r: WriteResult<*>, unknown: String = UNKNOWN_WRITE_MESSAGE): String? = when (r) {
    is WriteResult.Ok -> null
    is WriteResult.Forbidden -> forbiddenMessage(r.code)
    is WriteResult.Rejected -> AccountRules.message(r.message).ifBlank { SERVER_WRITE_MESSAGE }
    WriteResult.Unknown -> unknown
    WriteResult.NotSent -> NOT_SENT_WRITE_MESSAGE
    is WriteResult.ServerError -> SERVER_WRITE_MESSAGE
}

/** Ba khuôn đọc toàn màn (`DESIGN-SYSTEM.md §5`) cho mọi trạng thái trừ Ready — như `feature/customer`. */
@Composable
fun <T> LoadableStates(
    load: Loadable<T>,
    failTitle: String,
    notFound: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    forbiddenCode: String? = null,
    notFoundAction: String = "Quay lại",
    ready: @Composable (T) -> Unit,
) {
    when (load) {
        Loadable.Loading -> SkeletonList()
        is Loadable.Forbidden -> ForbiddenPanel(onBack = onBack, functionCode = load.code ?: forbiddenCode)
        Loadable.NotFound -> EmptyPanel(notFound, null, glyph = "?", actionLabel = notFoundAction, onAction = onBack)
        // Vòng 7 AC-6: chỉ mất mạng mới nói "Kiểm tra mạng"; lỗi máy chủ / nghiệp vụ dùng khuôn riêng.
        is Loadable.Failed -> if (load.network) {
            NetworkErrorPanel(
                onRetry,
                title = failTitle
            )
        } else {
            ServerErrorPanel(onRetry, title = failTitle)
        }
        is Loadable.Ready -> ready(load.value)
    }
}

/** Loadable khác Ready → cùng trạng thái, kiểu đích tuỳ ý (chỉ gọi khi không phải Ready). */
@Suppress("UNCHECKED_CAST")
internal fun <T> Loadable<*>.map(): Loadable<T> = this as Loadable<T>

/** Màn thấp (điện thoại xoay ngang): form đưa thanh nút đáy vào vùng cuộn, đầu danh sách thu lại khi cuộn (vòng 7 AC-1 / AC-2). */
@Composable
fun isCompactHeight(): Boolean = LocalConfiguration.current.screenHeightDp < COMPACT_HEIGHT_DP

private const val COMPACT_HEIGHT_DP = 480

/** Đầu danh sách (ô tìm + chip) ghim ở màn cao; màn thấp thì thu lại khi danh sách đã cuộn khỏi đầu (vòng 7 AC-2). */
@Composable
fun CollapsibleHeader(collapsed: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(visible = !(collapsed && isCompactHeight())) { content() }
}

/** Dòng nhãn – giá trị của S53: cột giá trị rộng hơn bản chung để email không gãy ba dòng (vòng 7 AC-2). */
@Composable
fun DetailRow(label: String, value: String?, modifier: Modifier = Modifier, onValueClick: (() -> Unit)? = null) {
    val v = value?.takeIf { it.isNotBlank() }
    Row(modifier.fillMaxWidth().padding(vertical = AppSpace.Xs), horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
        Text(label, Modifier.weight(0.34f), fontSize = AppType.Base, color = AppColors.TextMuted)
        Text(
            v ?: "—",
            Modifier.weight(0.66f).let {
                if (onValueClick != null && v != null) {
                    it.heightIn(min = 32.dp).clickable(role = Role.Button, onClick = onValueClick)
                } else {
                    it
                }
            },
            fontSize = AppType.Base,
            color = if (onValueClick != null && v != null) AppColors.Primary else AppColors.Text,
            textAlign = TextAlign.End,
        )
    }
}

/** Ảnh đại diện tròn: ảnh đã tải, không thì chữ cái đầu trên nền primary-soft (S52 / S53). */
@Composable
fun Avatar(name: String?, image: ImageBitmap?, size: Dp, textSize: TextUnit, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(AppColors.PrimarySoft), contentAlignment = Alignment.Center) {
        if (image != null) {
            Image(image, contentDescription = "Ảnh đại diện", Modifier.size(size), contentScale = ContentScale.Crop)
        } else {
            Text(AccountRules.initials(name), color = AppColors.Primary, fontSize = textSize, fontWeight = FontWeight.SemiBold)
        }
    }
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
