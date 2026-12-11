package com.example.b2b.feature.finance.ncc.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.b2b.core.network.Loadable

data class Page<T>(val rows: List<T>, val total: Int)

data class PageState<T>(
    val load: Loadable<Unit> = Loadable.Loading,
    val rows: List<T> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val loadingMore: Boolean = false,
    val moreError: Boolean = false,
    val refreshing: Boolean = false,
    /** Kéo tải lại hỏng: giữ dữ liệu cũ và báo (vòng 12 AC-3) — trước đây im lặng, số cũ trông như số mới. */
    val refreshError: Boolean = false,
) {
    val hasMore: Boolean get() = rows.size < total
}

/**
 * Danh sách phân trang 20 / trang (S34, S35): tải lại trang 1 (có dừng gõ 300 ms khi tìm, huỷ lệnh cũ — kết quả muộn
 * bị bỏ vì job cũ đã huỷ), tải thêm, kéo tải lại giữ dữ liệu cũ. [fetch] trả `Loadable` của một trang.
 */
class PagedList<T>(
    private val scope: CoroutineScope,
    private val key: (T) -> Any,
    private val fetch: suspend (page: Int) -> Loadable<Page<T>>,
) {
    private val _state = MutableStateFlow(PageState<T>())
    val state: StateFlow<PageState<T>> = _state.asStateFlow()
    private var job: Job? = null

    fun reload(pull: Boolean = false, debounceMs: Long = 0) {
        job?.cancel()
        _state.update {
            if (pull && it.load is Loadable.Ready) {
                it.copy(refreshing = true, moreError = false, refreshError = false)
            } else {
                it.copy(load = Loadable.Loading, rows = emptyList(), page = 0, total = 0, moreError = false, loadingMore = false)
            }
        }
        job = scope.launch {
            if (debounceMs > 0) delay(debounceMs)
            when (val r = fetch(1)) {
                is Loadable.Ready -> _state.update {
                    it.copy(
                        load = Loadable.Ready(Unit),
                        rows = r.value.rows,
                        total = r.value.total,
                        page = 1,
                        refreshing = false,
                        refreshError = false,
                    )
                }
                // Kéo tải lại hỏng: giữ danh sách cũ (như S21).
                is Loadable.Failed -> _state.update {
                    if (it.refreshing) it.copy(refreshing = false, refreshError = true) else it.copy(load = r)
                }
                Loadable.Loading -> Unit
                else -> _state.update { it.copy(load = r.asUnit(), refreshing = false) }
            }
        }
    }

    fun loadMore() {
        val s = _state.value
        if (s.load !is Loadable.Ready || s.loadingMore || !s.hasMore || s.moreError || s.refreshing) return
        _state.update { it.copy(loadingMore = true) }
        job = scope.launch {
            when (val r = fetch(s.page + 1)) {
                is Loadable.Ready -> _state.update {
                    val known = it.rows.map(key).toSet()
                    it.copy(
                        rows = it.rows + r.value.rows.filter { row -> key(row) !in known },
                        total = r.value.total,
                        page = s.page + 1,
                        loadingMore = false,
                    )
                }
                else -> _state.update { it.copy(loadingMore = false, moreError = true) }
            }
        }
    }

    fun retryMore() {
        _state.update { it.copy(moreError = false) }
        loadMore()
    }

    private fun Loadable<*>.asUnit(): Loadable<Unit> = map { }
}

/** Đổi giá trị của `Ready`, giữ nguyên các nhánh lỗi. */
fun <A, B> Loadable<A>.map(f: (A) -> B): Loadable<B> = when (this) {
    is Loadable.Ready -> Loadable.Ready(f(value))
    is Loadable.Forbidden -> Loadable.Forbidden(code)
    Loadable.NotFound -> Loadable.NotFound
    is Loadable.Failed -> Loadable.Failed(message, network)
    Loadable.Loading -> Loadable.Loading
}
