package com.example.b2b.feature.finance.f2.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ErrorStrip
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.InfoHint
import com.example.b2b.core.designsystem.LoadMoreEffect
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.PagingFooter
import com.example.b2b.core.designsystem.ServerErrorPanel
import com.example.b2b.core.designsystem.SkeletonList
import com.example.b2b.core.designsystem.AppConfirmDialog
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.StatusTag as CoreStatusTag
import com.example.b2b.core.designsystem.scrollHeadWithList
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.NOT_SENT_WRITE_MESSAGE
import com.example.b2b.core.network.UNKNOWN_WRITE_MESSAGE
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.forbiddenMessage

/**
 * Thanh tiêu đề màn gốc: "☰" khi có drawer trượt, ngược lại "‹" (máy tính bảng — drawer cố định).
 * [hint] = thuật ngữ có nút ⓘ cạnh tiêu đề (vd "F2", "Topup" — vòng 7 AC-6).
 */
@Composable
fun RootTopBar(title: String, onOpenMenu: (() -> Unit)?, onBack: () -> Unit, hint: String? = null) {
    val actions: @Composable RowScope.() -> Unit = { if (hint != null) InfoHint(hint) }
    if (onOpenMenu != null) {
        AppTopBar(title, "☰", "Menu", onOpenMenu, actions = actions)
    } else {
        AppTopBar(title, "‹", "Quay lại", onBack, actions = actions)
    }
}

@Composable
fun BackTopBar(title: String, onBack: () -> Unit, hint: String? = null) =
    AppTopBar(title, "‹", "Quay lại", onBack, actions = { if (hint != null) InfoHint(hint) })

/**
 * Huy hiệu trạng thái, màu theo chữ như `StatusCell` của web (`WEB-PARITY.md §4`, vòng 7 AC-3): "Hoạt động" / "Đã duyệt" = xanh lá;
 * "Chưa duyệt" = cam; "Từ chối" / "Tạm dừng" / "Ngưng hoạt động" = đỏ.
 */
@Composable
fun StatusTag(status: String?) {
    val s = status?.trim()?.takeIf { it.isNotEmpty() } ?: return
    CoreStatusTag(s)
}

/** Khuôn tải / 403 / lỗi cho một màn đọc ([Loadable] khác Ready). [serverMessage] thay câu lỗi máy chủ (S43). */
@Composable
fun LoadStatePanel(
    load: Loadable<*>,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    errorTitle: String,
    notFoundTitle: String = errorTitle,
    serverMessage: String? = null,
) {
    when (load) {
        Loadable.Loading -> SkeletonList()
        is Loadable.Forbidden -> ForbiddenPanel(onBack = onBack, functionCode = load.code)
        Loadable.NotFound -> EmptyPanel(notFoundTitle, null, glyph = "?", actionLabel = "Quay lại", onAction = onBack)
        // Chỉ mất mạng thật mới nói "kiểm tra mạng"; 5xx / nghiệp vụ → khuôn máy chủ (vòng 7 AC-6).
        is Loadable.Failed -> if (load.network) {
            NetworkErrorPanel(onRetry, title = errorTitle)
        } else {
            ServerErrorPanel(onRetry, title = errorTitle, message = serverMessage ?: load.message.ifBlank { "Vui lòng thử lại." })
        }
        is Loadable.Ready<*> -> Unit
    }
}

/** Thân danh sách phân trang: kéo tải lại · khuôn tải / rỗng / lỗi · tải thêm khi cuộn tới 3 dòng cuối · chân danh sách. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T, S> PagedBody(
    state: PageState<T, S>,
    pager: Pager<T, S>,
    onBack: () -> Unit,
    errorTitle: String,
    emptyTitle: String,
    endText: String,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    serverMessage: String? = null,
    emptyAction: String? = null,
    onEmptyAction: () -> Unit = {},
    head: (@Composable () -> Unit)? = null,
    row: @Composable (T) -> Unit,
) {
    val listState = rememberLazyListState()
    LoadMoreEffect(listState, pager::loadMore)
    // LazyColumn giữ vị trí theo key: phiếu mới chèn lên đầu bị khuất trên dòng cũ (dogfood newbie vòng 5). Tải lại trang 1
    // xong → về đầu; xoay màn hình không tính (generation không đổi).
    var seenGeneration by rememberSaveable { mutableStateOf(state.generation) }
    LaunchedEffect(state.generation) {
        if (state.generation != seenGeneration) {
            seenGeneration = state.generation
            listState.scrollToItem(0)
        }
    }
    // Đầu danh sách (số liệu + ô tìm + chip): dọc → ghim trên; xoay ngang → cuộn theo danh sách (vòng 7 AC-2).
    val compact = scrollHeadWithList()
    val showHead = head != null && state.load !is Loadable.Forbidden
    Column(modifier) {
        if (showHead && !compact) head?.invoke()
        PullToRefreshBox(state.refreshing, { pager.reload(pull = true) }, Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                if (showHead && compact) item("head") { head?.invoke() }
                if (state.refreshError) {
                    item("refresh-error") {
                        ErrorStrip("Chưa cập nhật được — đang hiện dữ liệu cũ.", "Thử lại", { pager.reload(pull = true) })
                    }
                }
                when (val l = state.load) {
                    is Loadable.Ready -> if (state.rows.isEmpty()) {
                        item("empty") { EmptyPanel(emptyTitle, null, actionLabel = emptyAction, onAction = onEmptyAction) }
                    } else {
                        items(state.rows, key = key) { row(it) }
                        item("footer") {
                            PagingFooter(state.loadingMore, state.moreError, state.hasMore, endText, pager::retryMore)
                        }
                    }
                    Loadable.Loading -> item("load") { SkeletonList() }
                    else -> item("load") {
                        Box(Modifier.fillMaxWidth()) {
                            LoadStatePanel(l, { pager.reload() }, onBack, errorTitle, serverMessage = serverMessage)
                        }
                    }
                }
            }
        }
    }
}

const val NET_FAIL = "Không có kết nối mạng. Kiểm tra mạng và thử lại."
const val SERVER_FAIL = "Máy chủ đang gặp lỗi. Vui lòng thử lại sau."

/** Câu lỗi dưới nút cho một lệnh ghi không thành công; null khi Ok. */
fun failMessage(r: WriteResult<*>, unknown: String = UNKNOWN_WRITE_MESSAGE, server: String = SERVER_FAIL): String? = when (r) {
    is WriteResult.Ok -> null
    is WriteResult.Forbidden -> forbiddenMessage(r.code)
    is WriteResult.Rejected -> r.message
    WriteResult.Unknown -> unknown
    WriteResult.NotSent -> NOT_SENT_WRITE_MESSAGE
    is WriteResult.ServerError -> server
}

/**
 * Form đã nhập dở mà bấm ‹ / Back → hộp "Bỏ thay đổi?" (dogfood newbie vòng 5: S42 Back mất trắng phiếu tiền).
 * Trả về hàm "rời màn" cho nút ‹ ở thanh tiêu đề.
 */
@Composable
fun discardGuard(dirty: Boolean, onBack: () -> Unit): () -> Unit {
    var ask by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = dirty) { ask = true }
    if (ask) {
        AppConfirmDialog(
            title = "Bỏ thay đổi?",
            message = "Những gì bạn vừa nhập sẽ không được lưu.",
            confirmLabel = "Bỏ thay đổi",
            dismissLabel = "Ở lại",
            onConfirm = {
                ask = false
                onBack()
            },
            onDismiss = { ask = false },
        )
    }
    return { if (dirty) ask = true else onBack() }
}
