package com.example.b2b.feature.finance.f2.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.network.Loadable
import com.example.b2b.feature.finance.f2.data.Page

/** Trạng thái một danh sách phân trang 20 / trang (S36, S37 tab lịch sử, S40, S43). */
data class PageState<T, S>(
    val load: Loadable<Unit> = Loadable.Loading,
    val rows: List<T> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val summary: S? = null,
    val loadingMore: Boolean = false,
    val moreError: Boolean = false,
    val refreshing: Boolean = false,
    /** Kéo tải lại hỏng: giữ dữ liệu cũ và báo (vòng 12 AC-3). */
    val refreshError: Boolean = false,
    /** Tăng mỗi lần tải lại trang 1 xong — danh sách cuộn về đầu (dòng mới tạo nằm trên cùng). */
    val generation: Int = 0,
) {
    val hasMore: Boolean get() = rows.size < total
}

/**
 * Khuôn phân trang dùng chung trong phần F2: [reload] huỷ lệnh cũ (kết quả muộn bị bỏ), [debounceMs] = dừng gõ 300 ms
 * (`ARCHITECTURE.md §6` "Vòng 5: tải thêm trang / tìm / xoay"). [fetch] đọc bộ lọc hiện tại của ViewModel lúc gọi.
 */
class Pager<T, S>(
    private val scope: CoroutineScope,
    private val key: (T) -> Any,
    private val fetch: suspend (page: Int) -> Loadable<Page<T, S>>,
) {
    private val _state = MutableStateFlow(PageState<T, S>())
    val state: StateFlow<PageState<T, S>> = _state.asStateFlow()
    private var job: Job? = null
    private var moreJob: Job? = null

    /** [pull] = kéo xuống: giữ danh sách cũ trong lúc tải, lỗi thì giữ nguyên. */
    fun reload(pull: Boolean = false, debounceMs: Long = 0) {
        job?.cancel()
        moreJob?.cancel()
        val keepRows = pull && _state.value.load is Loadable.Ready
        job = scope.launch {
            // Đang gõ: danh sách cũ giữ tới khi dừng gõ đủ lâu mới chuyển sang skeleton.
            if (debounceMs > 0) delay(debounceMs)
            _state.update {
                if (keepRows) {
                    it.copy(refreshing = true, moreError = false, refreshError = false)
                } else {
                    PageState(summary = it.summary, generation = it.generation)
                }
            }
            when (val r = fetch(1)) {
                is Loadable.Ready -> _state.update {
                    PageState(Loadable.Ready(Unit), r.value.rows, r.value.total, 1, r.value.summary, generation = it.generation + 1)
                }
                Loadable.Loading -> Unit
                else -> _state.update {
                    if (keepRows) {
                        it.copy(refreshing = false, refreshError = true)
                    } else {
                        it.copy(load = if (r == Loadable.NotFound) Loadable.Failed("", false) else r.asUnit(), refreshing = false)
                    }
                }
            }
        }
    }

    fun loadMore() {
        val s = _state.value
        if (s.load !is Loadable.Ready || s.loadingMore || !s.hasMore || s.moreError || s.refreshing || job?.isActive == true) return
        _state.update { it.copy(loadingMore = true) }
        moreJob = scope.launch {
            when (val r = fetch(s.page + 1)) {
                is Loadable.Ready -> _state.update {
                    val known = it.rows.map(key).toSet()
                    val fresh = r.value.rows.filter { row -> key(row) !in known }
                    // Trang rỗng mà tổng chưa đủ (dữ liệu đổi giữa chừng) → coi như hết, tránh gọi lặp.
                    val total = if (fresh.isEmpty()) it.rows.size else r.value.total
                    it.copy(rows = it.rows + fresh, total = total, page = s.page + 1, loadingMore = false)
                }
                else -> _state.update { it.copy(loadingMore = false, moreError = true) }
            }
        }
    }

    fun retryMore() {
        _state.update { it.copy(moreError = false) }
        loadMore()
    }
}

private fun Loadable<*>.asUnit(): Loadable<Unit> = when (this) {
    is Loadable.Ready -> Loadable.Ready(Unit)
    Loadable.Loading -> Loadable.Loading
    is Loadable.Forbidden -> this
    Loadable.NotFound -> Loadable.NotFound
    is Loadable.Failed -> this
}
