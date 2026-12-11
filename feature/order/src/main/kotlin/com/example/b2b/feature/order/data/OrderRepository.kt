package com.example.b2b.feature.order.data

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Retrofit
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.safeApiCall

/** Kết quả một mục tải riêng (S22 / S25): lỗi một mục không chặn mục khác (`ARCHITECTURE.md §6`). */
sealed interface Section<out T> {
    data object Loading : Section<Nothing>

    data class Ready<T>(val value: T) : Section<T>

    data class Forbidden(val code: String?) : Section<Nothing>

    data object NotFound : Section<Nothing>

    data object Failed : Section<Nothing>

    /** Mất mạng thật (khác lỗi máy chủ): khuôn "Kiểm tra mạng" chỉ dùng cho nhánh này (vòng 7, AC-6). */
    data object NetworkFailed : Section<Nothing>
}

/** Gọi [block] → [Section]. 401 thành Failed — interceptor đã tự đưa về đăng nhập (ném tiếp trong `launch` là sập app). */
suspend fun <T> section(block: suspend () -> T): Section<T> = try {
    Section.Ready(safeApiCall { block() })
} catch (e: ApiException.Forbidden) {
    Section.Forbidden(e.functionCode)
} catch (e: ApiException.Business) {
    if (e.status == 404) Section.NotFound else Section.Failed
} catch (e: ApiException.Network) {
    Section.NetworkFailed
} catch (e: ApiException) {
    Section.Failed
}

data class OrderPage(val rows: List<OrderRowDto>, val total: Int, val statuses: List<StatusTabDto>)

/** Nơi `IssueGuard` cất `orderId → thời điểm gửi` — đĩa ở app, bộ nhớ ở unit test. */
interface GuardStore {
    fun load(): Map<Long, Long>

    fun save(entries: Map<Long, Long>)
}

class MemoryGuardStore : GuardStore {
    private var data: Map<Long, Long> = emptyMap()

    override fun load() = data

    override fun save(entries: Map<Long, Long>) {
        data = entries
    }
}

/** SharedPreferences, ghi **đồng bộ** (`commit`) — app bị kill ngay sau khi gửi vẫn còn khoá (dogfood rushed vòng 4). */
class PrefsGuardStore(context: Context) : GuardStore {
    private val prefs = context.getSharedPreferences("issue_guard", Context.MODE_PRIVATE)

    override fun load(): Map<Long, Long> = prefs.all.mapNotNull { (k, v) ->
        k.toLongOrNull()?.let { id ->
            (v as? Long)?.let {
                id to it
            }
        }
    }.toMap()

    override fun save(entries: Map<Long, Long>) {
        prefs.edit().clear().apply { entries.forEach { (k, v) -> putLong(k.toString(), v) } }.commit()
    }
}

/**
 * Lệnh xuất vé đã gửi: đơn còn hạn 10 phút thì S22 ẩn nút "Xuất vé" (DECISIONS 2026-10-01: không gửi lặp lệnh xuất vé;
 * ghi **trước** khi hiện kết quả). Lưu xuống đĩa: kill app / Android dọn app khi chạy nền không làm mất khoá.
 */
@Singleton
class IssueGuard internal constructor(private val store: GuardStore) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(PrefsGuardStore(context))

    @Synchronized
    fun mark(orderId: Long, nowMs: Long = System.currentTimeMillis()) {
        val live = store.load().filterValues { nowMs - it < WINDOW_MS }
        store.save(live + (orderId to nowMs))
    }

    /** Thời điểm gửi nếu còn trong hạn, ngược lại null. */
    @Synchronized
    fun active(orderId: Long, nowMs: Long = System.currentTimeMillis()): Long? =
        store.load()[orderId]?.takeIf { nowMs - it < WINDOW_MS }

    companion object {
        const val WINDOW_MS = 10 * 60 * 1000L
    }
}

/** "DH100219" / "dh 100219" → "100219": BE chỉ khớp mã đơn dạng số, còn app hiện "DH" (dogfood newbie vòng 4). */
fun normalizeKeyword(keyword: String): String {
    val k = keyword.trim()
    val m = Regex("^[Dd][Hh]\\s*(\\d+)$").find(k)
    return m?.groupValues?.get(1) ?: k
}

@Singleton
class OrderRepository @Inject constructor(private val api: OrderApi) {
    private val catalogLock = Mutex()
    private var orderStatuses: Map<String, String>? = null
    private var pnrStatuses: Map<String, String>? = null

    suspend fun list(statuses: Set<String>, from: LocalDate?, to: LocalDate?, page: Int): OrderPage {
        val r = safeApiCall {
            api.list(statuses.sorted().joinToString(",").ifEmpty { null }, from?.toString(), to?.toString(), page, PAGE_SIZE)
        }
        rememberStatuses(r.statuses)
        return OrderPage(r.items, r.total, r.statuses)
    }

    suspend fun search(keyword: String): List<OrderRowDto> = safeApiCall { api.search(normalizeKeyword(keyword)) }.items

    private fun rememberStatuses(tabs: List<StatusTabDto>) {
        if (tabs.isNotEmpty()) orderStatuses = tabs.mapNotNull { t -> t.code?.let { it to t.name.orEmpty() } }.toMap()
    }

    /** `OrderStatusCatalog`: nạp một lần; S22 vào thẳng → `list?PageSize=1`. Lỗi → map rỗng (hiện "Mã {code}"). */
    suspend fun orderStatusNames(): Map<String, String> = catalogLock.withLock {
        orderStatuses ?: runCatching {
            safeApiCall { api.list(null, null, null, 1, 1) }.statuses.also { rememberStatuses(it) }
            orderStatuses.orEmpty()
        }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else emptyMap() }
    }

    /** `PnrStatusCatalog` từ `status-options`; lỗi → map rỗng (hiện nguyên mã). */
    suspend fun pnrStatusNames(): Map<String, String> = catalogLock.withLock {
        pnrStatuses ?: runCatching {
            safeApiCall { api.pnrStatusOptions() }.items.mapNotNull { o -> o.code?.let { it to o.name.orEmpty() } }.toMap()
                .also { pnrStatuses = it }
        }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else emptyMap() }
    }

    suspend fun general(id: Long) = section { api.general(id) }

    suspend fun itinerary(id: Long) = section { api.itinerary(id).segments }

    suspend fun passengers(id: Long) = section { api.passengers(id).items.filter { it.isActive } }

    suspend fun services(id: Long) = section { api.services(id) }

    suspend fun contact(id: Long) = section { api.contact(id) }

    suspend fun price(id: Long) = section { api.price(id) }

    suspend fun payments(id: Long) = section { api.payments(id).items }

    suspend fun pnrs(id: Long) = section { api.bookingContent(id).items }

    suspend fun bookingList(status: String?, orderId: Long?, from: LocalDate?, to: LocalDate?, page: Int) =
        safeApiCall { api.bookingList(from?.toString(), to?.toString(), status, orderId, page, PAGE_SIZE) }

    suspend fun bookingDetail(orderId: Long, pnr: String) = section { api.bookingDetail(orderId, pnr) }

    suspend fun transactions(orderId: Long, pnr: String) = section { api.bookingTransactions(orderId, pnr).items }

    suspend fun history(orderId: Long, pnr: String) = section { api.bookingHistory(orderId, pnr).items }

    suspend fun reservations(page: Int) = safeApiCall { api.reservations(page, RESERVATION_PAGE) }

    /** Lệnh ghi duy nhất của vòng — **không tự gửi lại** (DECISIONS 2026-10-01). */
    suspend fun issue(orderId: Long): IssueResultDto = safeApiCall { api.issueTicket(IssueBody(orderId)) }

    suspend fun retrieve(orderId: Long, contentId: Long): RetrievePnrDto =
        safeApiCall { api.retrievePnr(RetrieveBody(orderId, contentId)) }

    companion object {
        const val PAGE_SIZE = 20
        const val RESERVATION_PAGE = 50
    }
}

@Module
@InstallIn(SingletonComponent::class)
object OrderModule {
    @Provides
    @Singleton
    fun orderApi(retrofit: Retrofit): OrderApi = retrofit.create(OrderApi::class.java)
}
