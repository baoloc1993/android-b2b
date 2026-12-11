package com.example.b2b.feature.finance.f2.data

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import retrofit2.Retrofit
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.loadable
import com.example.b2b.core.network.write
import com.example.b2b.feature.finance.f2.domain.F2Rules

/** Một trang danh sách + phần tổng hợp (ô thống kê C23) của trang đó. */
data class Page<T, S>(val rows: List<T>, val total: Int, val summary: S? = null)

data class TopupSummary(val totalRevenue: Double?, val totalTransactions: Int?)

/** Chỉ repository gọi Retrofit (`ARCHITECTURE.md §8`). Lệnh ghi trả [WriteResult] — **không tự gửi lại**. */
@Singleton
class F2Repository @Inject constructor(private val api: F2Api) {
    // ── supplier ────────────────────────────────────────────────────────────────

    suspend fun suppliers(keyword: String, page: Int): Loadable<Page<SupplierDto, SupplierSummaryDto>> = loadable {
        val r = api.suppliers(keyword.trim().ifEmpty { null }, page, PAGE_SIZE)
        Page(r.suppliers, r.totalCount, r.summary)
    }

    suspend fun supplier(id: Long): Loadable<SupplierDto> = loadable { api.supplier(id) }

    suspend fun history(
        id: Long,
        from: LocalDate?,
        to: LocalDate?,
        keyword: String,
        page: Int,
    ): Loadable<Page<SupplierHistoryItemDto, Unit>> = loadable {
        val r = api.supplierHistory(id, from?.toString(), toDate(to), keyword.trim().ifEmpty { null }, page, PAGE_SIZE)
        Page(r.items, r.totalCount)
    }

    /** Chỉ F2 "Hoạt động" (BE lọc sẵn). */
    suspend fun dropdown(): Loadable<List<SupplierOptionDto>> = loadable { api.dropdown() }

    /** Tài khoản tiền cho S42 — chỉ tài khoản "Hoạt động" (trạng thái trống vẫn hiện). */
    suspend fun funds(): Loadable<List<FundOptionDto>> = loadable {
        api.funds().accounts.filter { it.status.isNullOrBlank() || it.status.trim() == F2Rules.ACTIVE }
    }

    suspend fun upsert(body: SupplierUpsertBody): WriteResult<Unit> = write { api.upsert(body) }.map { }.vi()

    suspend fun resetPassword(id: Long, newPassword: String): WriteResult<ResetPasswordDto> =
        write { api.resetPassword(id, ResetPasswordBody(newPassword)) }

    suspend fun deleteSupplier(id: Long): WriteResult<Unit> = write { api.deleteSupplier(id) }.map { }.vi()

    // ── f2-topup ────────────────────────────────────────────────────────────────

    suspend fun topups(
        agentId: Long?,
        from: LocalDate?,
        to: LocalDate?,
        keyword: String,
        page: Int,
    ): Loadable<Page<TopupDto, TopupSummary>> = loadable {
        val r = api.topups(agentId, from?.toString(), toDate(to), keyword.trim().ifEmpty { null }, page, PAGE_SIZE)
        Page(r.topups, r.totalCount, TopupSummary(r.totalRevenue, r.totalTransactions))
    }

    suspend fun topup(id: Long): Loadable<TopupDto> = loadable { api.topup(id) }

    suspend fun createTopup(body: TopupCreateBody): WriteResult<TopupDto> = write { api.createTopup(body) }.vi()

    /** Một lần gọi, một lần gửi: timeout / mất mạng → [WriteResult.Unknown] ("chưa rõ"), không thử lại. */
    suspend fun approve(id: Long): WriteResult<TopupDto> = write { api.approveTopup(id) }.vi()

    suspend fun deleteTopup(id: Long): WriteResult<Unit> = write { api.deleteTopup(id) }.map { }.vi()

    suspend fun paymentHistory(agentId: Long?, keyword: String, page: Int): Loadable<Page<PaymentHistoryItemDto, Unit>> = loadable {
        val r = api.paymentHistory(agentId, keyword.trim().ifEmpty { null }, page, PAGE_SIZE)
        Page(r.items, r.totalCount)
    }

    companion object {
        const val PAGE_SIZE = 20

        /** SP so `<= @ToDate` → gửi hết ngày (DECISIONS pha V vòng 5). */
        fun toDate(d: LocalDate?): String? = d?.let { "${it}T23:59:59" }
    }
}

private fun <T, R> WriteResult<T>.map(f: (T) -> R): WriteResult<R> = when (this) {
    is WriteResult.Ok -> WriteResult.Ok(f(value))
    is WriteResult.Forbidden -> this
    is WriteResult.Rejected -> this
    WriteResult.Unknown -> WriteResult.Unknown
    WriteResult.NotSent -> WriteResult.NotSent
    is WriteResult.ServerError -> this
}

/** Câu 400 tiếng Anh của BE (validate) → tiếng Việt theo bảng riêng của F2. */
private fun <T> WriteResult<T>.vi(): WriteResult<T> = if (this is WriteResult.Rejected) copy(message = F2Rules.translate(message)) else this

@Module
@InstallIn(SingletonComponent::class)
object F2Module {
    @Provides
    @Singleton
    fun f2Api(retrofit: Retrofit): F2Api = retrofit.create(F2Api::class.java)
}
