package com.example.b2b.feature.flightsearch.domain

import kotlinx.coroutines.delay
import com.example.b2b.core.network.ApiException
import com.example.b2b.feature.flightsearch.data.PollResult

/** Vì sao poll dừng (`ARCHITECTURE.md §6` "Tìm vé: poll"). */
enum class PollStop {
    /** `done` + 2 lần nữa. */
    DONE,

    /** Phiên hết hạn / 500. */
    EXPIRED,

    /** 3 lần lỗi mạng liên tiếp — giữ danh sách + dải lỗi + Thử lại. */
    NETWORK,

    /** Quá 90 giây kể từ lúc vào S10 mà chưa `done`. */
    TIMEOUT,
}

/**
 * Poll `GetSessionResult` 3 giây/lần. Giữ bộ đếm qua các lần [run] để rời màn (dừng) rồi quay lại
 * (chạy tiếp) không đếm lại từ đầu. `now` là đồng hồ đơn điệu (test dùng thời gian ảo).
 */
class SessionPoller(
    private val fetch: suspend () -> PollResult,
    private val now: () -> Long,
    private val intervalMs: Long = INTERVAL_MS,
    private val maxMs: Long = MAX_MS,
) {
    private var elapsedMs = 0L
    private var networkErrors = 0
    private var doneCount = 0

    /** Dừng hẳn (không chạy tiếp khi quay lại màn). */
    var finished: PollStop? = null
        private set

    /** Thử lại từ dải lỗi: xoá bộ đếm lỗi + đồng hồ 90 giây. */
    fun reset() {
        elapsedMs = 0
        networkErrors = 0
        finished = null
    }

    suspend fun run(onSnapshot: (ResultSnapshot) -> Unit): PollStop {
        finished?.let { return it }
        while (true) {
            val start = now()
            try {
                val r = fetch()
                networkErrors = 0
                if (r is PollResult.Ready) {
                    onSnapshot(r.snapshot)
                    if (r.snapshot.isExpired) return stop(PollStop.EXPIRED)
                    if (r.snapshot.isDone && ++doneCount >= DONE_EXTRA + 1) return stop(PollStop.DONE)
                }
            } catch (e: ApiException.Server) {
                return stop(PollStop.EXPIRED)
            } catch (e: ApiException) {
                if (++networkErrors >= MAX_ERRORS) return stop(PollStop.NETWORK)
            }
            delay(intervalMs)
            elapsedMs += now() - start
            if (doneCount == 0 && elapsedMs >= maxMs) return stop(PollStop.TIMEOUT)
        }
    }

    private fun stop(s: PollStop): PollStop {
        finished = s
        return s
    }

    companion object {
        const val INTERVAL_MS = 3_000L
        const val MAX_MS = 90_000L
        const val MAX_ERRORS = 3
        const val DONE_EXTRA = 2
    }
}
