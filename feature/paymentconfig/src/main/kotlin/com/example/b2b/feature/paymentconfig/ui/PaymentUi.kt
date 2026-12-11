package com.example.b2b.feature.paymentconfig.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.flow.Flow
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.ServerErrorPanel
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.network.NOT_SENT_WRITE_MESSAGE
import com.example.b2b.core.network.UNKNOWN_WRITE_MESSAGE
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.forbiddenMessage
import com.example.b2b.feature.paymentconfig.domain.SERVER_WRITE_MESSAGE

/** Câu dưới nút cho một lệnh ghi lỗi (contract vòng 5): 403 kèm mã · 400 câu BE · mất mạng · 5xx. Ok → null. */
fun writeError(r: WriteResult<*>): String? = when (r) {
    is WriteResult.Ok -> null
    is WriteResult.Forbidden -> forbiddenMessage(r.code)
    is WriteResult.Rejected -> r.message
    WriteResult.Unknown -> UNKNOWN_WRITE_MESSAGE
    WriteResult.NotSent -> NOT_SENT_WRITE_MESSAGE
    is WriteResult.ServerError -> SERVER_WRITE_MESSAGE
}

/** Màn gốc: "☰" khi có drawer kéo ra, ngược lại "‹" về. [hint] = thuật ngữ có nút ⓘ cạnh tiêu đề (vòng 7 AC-6). */
@Composable
internal fun RootTopBar(title: String, onOpenMenu: (() -> Unit)?, onBack: () -> Unit, hint: String? = null) {
    val actions: @Composable RowScope.() -> Unit = { if (hint != null) InfoHint(hint) }
    if (onOpenMenu != null) {
        AppTopBar(title, "☰", "Menu", onOpenMenu, actions = actions)
    } else {
        AppTopBar(title, "‹", "Quay lại", onBack, actions = actions)
    }
}

/** Khuôn lỗi đọc: mất mạng thật → "kiểm tra mạng"; máy chủ / nghiệp vụ → câu của AC, không nói "kiểm tra mạng" (vòng 7 AC-6). */
@Composable
internal fun LoadErrorPanel(title: String, network: Boolean, onRetry: () -> Unit) {
    if (network) {
        NetworkErrorPanel(onRetry, title = title)
    } else {
        ServerErrorPanel(onRetry, title = title, message = "Máy chủ trả lỗi. Thử lại sau ít phút.")
    }
}

/** Màn thấp (xoay ngang): đầu danh sách (số liệu + ô tìm + chip) nằm trong danh sách cuộn thay vì ghim (vòng 7 AC-2). */
@Composable
internal fun isCompactHeight(): Boolean = LocalConfiguration.current.screenHeightDp < COMPACT_HEIGHT_DP

private const val COMPACT_HEIGHT_DP = 480

/**
 * Khối hàng chip (mỗi hàng một `ChipRow`) dưới thanh tiêu đề / ô thống kê: chừa 8dp phía trên để chip không sát vạch tiêu đề khi ô thống kê ẩn (xoay ngang),
 * nền surface liền mạch (vòng 7 AC-4, S46 / S48).
 */
@Composable
internal fun HeadChips(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.background(AppColors.Surface).padding(top = AppSpace.Sm), content = content)
}

/** Đọc lỗi / đang tải trong một `LazyColumn` (đầu danh sách cùng cuộn khi màn thấp). */
internal fun LazyListScope.errorItem(title: String, network: Boolean, onRetry: () -> Unit) {
    item("error") { LoadErrorPanel(title, network, onRetry) }
}

/** Thông báo một lần từ ViewModel → snackbar của app. */
@Composable
internal fun CollectMessages(messages: Flow<String>, onMessage: (String) -> Unit) {
    LaunchedEffect(messages) { messages.collect { onMessage(it) } }
}
