package com.example.b2b.feature.finance.ncc.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import com.example.b2b.core.designsystem.EmptyPanel
import com.example.b2b.core.designsystem.ForbiddenPanel
import com.example.b2b.core.designsystem.NetworkErrorPanel
import com.example.b2b.core.designsystem.ServerErrorPanel as CoreServerErrorPanel
import com.example.b2b.core.designsystem.SkeletonList
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppType
import com.example.b2b.core.designsystem.StatusTag as CoreStatusTag
import com.example.b2b.core.network.Loadable

// Khuôn dùng chung của phần nhà cung cấp + quỹ tiền (S33–S35, S44–S45).

/** Huy hiệu trạng thái chữ BE nguyên văn; màu theo chữ như `StatusCell` của web (`WEB-PARITY.md §4`, vòng 7 AC-3). */
@Composable
fun StatusTag(status: String?) {
    val s = status?.trim().orEmpty()
    if (s.isEmpty()) return
    CoreStatusTag(s)
}

/** Màn thấp (xoay ngang): đầu danh sách (ô tìm + chip) nằm trong danh sách cuộn thay vì ghim chiếm chỗ (vòng 7 AC-2). */
@Composable
fun isCompactHeight(): Boolean = LocalConfiguration.current.screenHeightDp < COMPACT_HEIGHT_DP

private const val COMPACT_HEIGHT_DP = 480

/** Khuôn lỗi máy chủ (không nói "kiểm tra mạng") — vd "Không tải được lịch sử thanh toán. Vui lòng thử lại." */
@Composable
fun ServerErrorPanel(title: String, onRetry: () -> Unit, message: String = "Vui lòng thử lại.") {
    CoreServerErrorPanel(onRetry, title = title, message = message)
}

/** Khuôn đọc chung: Loading / Forbidden / Failed(mạng | máy chủ) / NotFound; [ready] khi có dữ liệu. */
@Composable
fun LoadState(
    load: Loadable<*>,
    errorTitle: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    ready: @Composable () -> Unit,
) {
    when (load) {
        Loadable.Loading -> SkeletonList()
        is Loadable.Forbidden -> ForbiddenPanel(onBack = onBack, functionCode = load.code)
        is Loadable.Failed -> FailedPanel(load, errorTitle, onRetry)
        Loadable.NotFound -> EmptyPanel(errorTitle, null, Modifier.fillMaxSize())
        is Loadable.Ready<*> -> ready()
    }
}

/** Lỗi đọc: thật sự mất mạng → khuôn mạng; còn lại (5xx / nghiệp vụ) → khuôn máy chủ (vòng 7 AC-6). */
@Composable
fun FailedPanel(load: Loadable.Failed, errorTitle: String, onRetry: () -> Unit) {
    if (load.network) NetworkErrorPanel(onRetry, title = errorTitle) else ServerErrorPanel(errorTitle, onRetry)
}

/**
 * Như [LoadState] nhưng phát ra các mục của `LazyColumn` — để đầu danh sách (ô tìm + chip) cùng cuộn với khuôn tải / rỗng / lỗi
 * khi màn thấp (vòng 7 AC-2); [ready] thêm các dòng khi có dữ liệu.
 */
fun LazyListScope.loadItems(
    load: Loadable<*>,
    errorTitle: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    ready: LazyListScope.() -> Unit,
) {
    when (load) {
        Loadable.Loading -> item("load") { SkeletonList() }
        is Loadable.Forbidden -> item("load") { ForbiddenPanel(onBack = onBack, functionCode = load.code) }
        is Loadable.Failed -> item("load") { FailedPanel(load, errorTitle, onRetry) }
        Loadable.NotFound -> item("load") { EmptyPanel(errorTitle, null) }
        is Loadable.Ready<*> -> ready()
    }
}

/**
 * Ngày giờ BE (`yyyy-MM-dd HH:mm` hoặc ISO `yyyy-MM-ddTHH:mm:ss`) → `dd/MM/yyyy HH:mm` (hoặc `dd/MM/yyyy` khi không có giờ).
 * Không đọc được → chuỗi BE nguyên; rỗng → null. Chỉ đổi cách hiển thị, dữ liệu gửi lên không đổi (vòng 7 AC-4).
 */
fun displayDateTime(raw: String?): String? {
    val r = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val m = DATE_TIME.matchEntire(r) ?: return r
    val time = if (m.groupValues[4].isNotEmpty()) " ${m.groupValues[4]}:${m.groupValues[5]}" else ""
    return "${m.groupValues[3]}/${m.groupValues[2]}/${m.groupValues[1]}$time"
}

private val DATE_TIME = Regex("""(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2})(?::\d{2}(?:\.\d+)?)?)?Z?""")

/** Dòng phụ chữ nhỏ muted trong dòng danh sách, gộp các phần không rỗng bằng " · ". */
@Composable
fun MetaLine(vararg parts: String?) {
    val text = parts.mapNotNull { it?.trim()?.takeIf { s -> s.isNotEmpty() } }.joinToString(" · ")
    if (text.isNotEmpty()) Text(text, fontSize = AppType.Sm, color = AppColors.TextMuted)
}
