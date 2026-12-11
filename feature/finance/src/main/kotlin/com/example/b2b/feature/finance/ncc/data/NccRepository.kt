package com.example.b2b.feature.finance.ncc.data

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.loadable
import com.example.b2b.core.network.write
import com.example.b2b.feature.finance.fund.data.FundApi
import com.example.b2b.feature.finance.ncc.domain.Page
import com.example.b2b.feature.finance.ncc.domain.QrCreated
import com.example.b2b.feature.finance.ncc.domain.TopupBank
import com.example.b2b.feature.finance.ncc.domain.TopupRules

/** Nguồn dữ liệu của S33 — interface để unit test máy trạng thái QR bằng nguồn giả (thời gian ảo). */
interface SelfTopupSource {
    suspend fun balance(): Loadable<Double>

    suspend fun banks(): Loadable<List<TopupBank>>

    suspend fun requestQr(amount: Long, bankCode: String, idempotencyKey: String): WriteResult<QrCreated>

    /** Ready(isCredited) · NotFound (không thuộc đại lý) · Failed / Forbidden. */
    suspend fun status(requestId: String): Loadable<Boolean>

    /** Byte ảnh QR (`qrCodeUrl` là ảnh VietQR tĩnh); null khi tải hỏng. */
    suspend fun qrImage(url: String): ByteArray?
}

data class TopupSummary(val totalDeposit: String?, val totalWithdraw: String?, val totalTransactions: String?)

data class TopupHistoryPage(val rows: List<TopupHistoryRowDto>, val total: Int, val summary: TopupSummary?)

/** Bộ lọc S34 (gửi nguyên nhãn chip cho `TransactionType` / `Status` — giả định, BE không khai giá trị). */
data class TopupHistoryFilter(
    val keyword: String = "",
    val type: String? = null,
    val status: String? = null,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
)

@Singleton
class NccRepository @Inject constructor(
    private val api: NccApi,
    private val http: OkHttpClient,
) : SelfTopupSource {
    override suspend fun balance(): Loadable<Double> = loadable { api.balance().balance ?: 0.0 }

    override suspend fun banks(): Loadable<List<TopupBank>> = loadable { TopupRules.parseBanks(api.banks(0)) }

    override suspend fun requestQr(amount: Long, bankCode: String, idempotencyKey: String): WriteResult<QrCreated> = write {
        val r = api.requestQr(idempotencyKey, QrRequestBody(amount, bankCode))
        val id = TopupRules.text(r.requestId) ?: throw ApiException.Server("Máy chủ không trả mã yêu cầu nạp quỹ.")
        QrCreated(id, r.reqCode, r.bankName, r.bankAccount, r.bankAccountName, r.amount, r.timeExpire, r.qrCodeUrl)
    }.translated()

    override suspend fun status(requestId: String): Loadable<Boolean> = loadable { api.status(requestId).isCredited == true }

    override suspend fun qrImage(url: String): ByteArray? = withContext(Dispatchers.IO) {
        try {
            http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.bytes()?.takeIf { it.isNotEmpty() } else null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // URL sai / mất mạng / không phải ảnh — UI hiện khung "Không tải được ảnh QR", thông tin chuyển khoản vẫn còn.
            null
        }
    }

    suspend fun history(filter: TopupHistoryFilter, page: Int): Loadable<TopupHistoryPage> = loadable {
        val r = api.history(
            from = TopupRules.fromParam(filter.from),
            to = TopupRules.toParam(filter.to),
            type = filter.type,
            status = filter.status,
            keyword = filter.keyword.trim().ifEmpty { null },
            page = page,
            pageSize = PAGE_SIZE,
        )
        val rows = r.transactions.orEmpty()
        TopupHistoryPage(
            rows = rows,
            total = r.totalRecords ?: rows.size,
            summary = r.summary?.let {
                TopupSummary(TopupRules.text(it.totalDeposit), TopupRules.text(it.totalWithdraw), TopupRules.text(it.totalTransactions))
            },
        )
    }

    /** `Success=false` → Rejected với câu của ca biên "Lịch sử nạp: xoá". */
    suspend fun deleteTopup(id: Long): WriteResult<Unit> = write {
        if (api.deleteTopup(id).success != true) throw ApiException.Business(DELETE_FAILED, status = 200)
    }

    suspend fun retailPayments(keyword: String, page: Int): Loadable<Page<RetailPaymentRowDto>> = loadable {
        val r = api.retailPayments(keyword.trim().ifEmpty { null }, page, PAGE_SIZE)
        val rows = r.payments.orEmpty()
        Page(rows, r.totalRecords ?: rows.size)
    }

    companion object {
        const val PAGE_SIZE = 20
        const val DELETE_FAILED = "Không xóa được giao dịch. Vui lòng thử lại."
    }
}

/** Câu tiếng Anh của BE `request-qr` → tiếng Việt; câu khác giữ nguyên. */
private fun <T> WriteResult<T>.translated(): WriteResult<T> {
    if (this !is WriteResult.Rejected) return this
    val vi = when (message.trim().lowercase()) {
        "amount and bankcode are required" -> "Vui lòng nhập số tiền và chọn ngân hàng."
        "idempotency-key header (or idempotencykey field) is required" -> "Thiếu khoá chống gửi trùng. Vui lòng bấm Tạo mã QR lại."
        else -> null
    }
    return if (vi != null) copy(message = vi) else this
}

@Module
@InstallIn(SingletonComponent::class)
object NccModule {
    @Provides
    @Singleton
    fun nccApi(retrofit: Retrofit): NccApi = retrofit.create(NccApi::class.java)

    @Provides
    @Singleton
    fun fundApi(retrofit: Retrofit): FundApi = retrofit.create(FundApi::class.java)

    @Provides
    fun selfTopupSource(repo: NccRepository): SelfTopupSource = repo
}
