package com.example.b2b.feature.customer.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.ServerErrorPanel
import com.example.b2b.core.designsystem.SkeletonList
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.NOT_SENT_WRITE_MESSAGE
import com.example.b2b.core.network.UNKNOWN_WRITE_MESSAGE
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.forbiddenMessage
import com.example.b2b.feature.customer.domain.GroupColors

const val NETWORK_WRITE_MESSAGE = "Không có kết nối mạng. Kiểm tra mạng và thử lại."
const val SERVER_WRITE_MESSAGE = "Máy chủ đang gặp lỗi. Vui lòng thử lại sau."

/** Câu dưới nút / trong tấm khi lệnh ghi không thành (luật chung vòng 5); [WriteResult.Ok] → null. */
fun writeMessage(r: WriteResult<*>): String? = when (r) {
    is WriteResult.Ok -> null
    is WriteResult.Forbidden -> forbiddenMessage(r.code)
    is WriteResult.Rejected -> r.message.ifBlank { SERVER_WRITE_MESSAGE }
    WriteResult.Unknown -> UNKNOWN_WRITE_MESSAGE
    WriteResult.NotSent -> NOT_SENT_WRITE_MESSAGE
    is WriteResult.ServerError -> SERVER_WRITE_MESSAGE
}

/**
 * Ba khuôn đọc toàn màn (`DESIGN-SYSTEM.md §5`) cho mọi trạng thái trừ Ready: skeleton · 403 · 404 + Quay lại ·
 * lỗi mạng ("kiểm tra mạng") · lỗi máy chủ ([failTitle] + "Vui lòng thử lại.").
 */
@Composable
fun <T> LoadableStates(
    load: Loadable<T>,
    failTitle: String,
    notFound: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    forbiddenCode: String? = null,
    ready: @Composable (T) -> Unit,
) {
    when (load) {
        Loadable.Loading -> SkeletonList()
        is Loadable.Forbidden -> ForbiddenPanel(onBack = onBack, functionCode = load.code ?: forbiddenCode)
        Loadable.NotFound -> EmptyPanel(notFound, null, glyph = "?", actionLabel = "Quay lại", onAction = onBack)
        is Loadable.Failed -> if (load.network) {
            NetworkErrorPanel(onRetry, title = failTitle)
        } else {
            // Lỗi máy chủ / nghiệp vụ không nói "kiểm tra mạng" (vòng 7, AC-6).
            ServerErrorPanel(onRetry, title = failTitle, message = SERVER_WRITE_MESSAGE)
        }
        is Loadable.Ready -> ready(load.value)
    }
}

/**
 * Như [LoadableStates] nhưng đặt các khuôn trạng thái làm **mục** của một `LazyColumn` — để đầu màn (ô tìm + chip +
 * thống kê) là mục đầu và cuộn cùng danh sách, ô tìm không mất focus khi trạng thái đổi (vòng 7, AC-2).
 */
fun <T> LazyListScope.loadableItems(
    load: Loadable<T>,
    failTitle: String,
    notFound: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    forbiddenCode: String? = null,
    ready: LazyListScope.(T) -> Unit,
) {
    when (load) {
        Loadable.Loading -> item { SkeletonList(Modifier.fillMaxWidth()) }
        is Loadable.Forbidden -> item { ForbiddenPanel(onBack = onBack, functionCode = load.code ?: forbiddenCode) }
        Loadable.NotFound -> item { EmptyPanel(notFound, null, glyph = "?", actionLabel = "Quay lại", onAction = onBack) }
        is Loadable.Failed -> item {
            if (load.network) {
                NetworkErrorPanel(onRetry, title = failTitle)
            } else {
                ServerErrorPanel(onRetry, title = failTitle, message = SERVER_WRITE_MESSAGE)
            }
        }
        is Loadable.Ready -> ready(load.value)
    }
}

/** Màu nhóm từ hex BE (dữ liệu, không phải token); hex hỏng → Xanh mặc định. */
fun groupColor(hex: String?): Color = Color(GroupColors.argb(hex) ?: GroupColors.argb(GroupColors.DEFAULT.hex)!!)

/** Loadable khác Ready → cùng trạng thái, kiểu đích tuỳ ý (chỉ gọi khi không phải Ready). */
@Suppress("UNCHECKED_CAST")
internal fun <T> Loadable<*>.map(): Loadable<T> = this as Loadable<T>

/** Chữ web `StatusCell` xếp nhóm xanh dương; chữ không có trong bảng nào web hiện xám (`bg-slate-100`). */
private val WEB_INFO_STATUS = setOf(
    "draft", "processing", "đang xử lý", "bản nháp", "chờ xác nhận", "mới tạo", "mới cập nhật", "đơn mới", "danh sách chờ", "bảo lưu",
)

/**
 * Như `statusKind` nhưng chữ lạ ("Chưa có giao dịch"…) → xám như web, không phải xanh dương
 * (so web thật 2026-10-02, tab Đơn hàng của chi tiết khách). Đề xuất core: đổi mặc định của `statusKind`.
 */
fun webStatusKind(text: String?): com.example.b2b.core.designsystem.TagKind {
    val k = com.example.b2b.core.designsystem.statusKind(text)
    return if (k == com.example.b2b.core.designsystem.TagKind.Info && text?.trim()?.lowercase() !in WEB_INFO_STATUS) {
        com.example.b2b.core.designsystem.TagKind.Neutral
    } else {
        k
    }
}
