package com.example.b2b.feature.paymentconfig.data

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.safeApiCall
import com.example.b2b.feature.paymentconfig.domain.FeeDraft
import com.example.b2b.feature.paymentconfig.domain.FeeRules
import com.example.b2b.feature.paymentconfig.domain.GatewayDraft
import com.example.b2b.feature.paymentconfig.domain.GatewayRules
import com.example.b2b.feature.paymentconfig.domain.PaymentTypeCatalog
import com.example.b2b.feature.paymentconfig.domain.TransactionRules

const val PAGE_SIZE = 20

data class GatewayPage(val rows: List<GatewayDto>, val total: Int, val summary: GatewaySummaryDto?)

data class FeePage(val rows: List<FeeDto>, val total: Int)

data class TransactionPage(val rows: List<TransactionDto>, val total: Int, val summary: TransactionSummaryDto?)

/** Chỉ nơi này gọi Retrofit của `paymentconfig`; lỗi HTTP/IO → [ApiException] qua [safeApiCall]. */
@Singleton
class PaymentConfigRepository @Inject constructor(private val api: PaymentConfigApi) {
    private val typeMutex = Mutex()

    @Volatile
    private var catalog: PaymentTypeCatalog? = null

    /** `PaymentTypeCatalog` nạp một lần mỗi tiến trình; lỗi → null (lần sau thử lại), UI ẩn chip kiểu + hiện mã. */
    suspend fun paymentTypes(): PaymentTypeCatalog? {
        catalog?.let { return it }
        return typeMutex.withLock {
            catalog ?: try {
                PaymentTypeCatalog(safeApiCall { api.paymentTypes() }.items.sortedBy { it.sortOrder }).also { catalog = it }
            } catch (e: ApiException) {
                null
            }
        }
    }

    fun cachedTypes(): PaymentTypeCatalog? = catalog

    suspend fun gateways(paymentTypeId: Int?, status: String?, page: Int): GatewayPage = safeApiCall {
        val r = api.gateways(paymentTypeId, status, page, PAGE_SIZE)
        GatewayPage(r.items, r.totalCount, r.summary)
    }

    suspend fun toggle(id: Long): ToggleDto = safeApiCall { api.toggleActive(id) }

    suspend fun saveGateway(d: GatewayDraft, paymentTypeId: Int, defaultOrder: Int): Long =
        safeApiCall { api.upsertGateway(GatewayRules.toBody(d, paymentTypeId, defaultOrder)).id }

    suspend fun deleteGateway(id: Long) {
        safeApiCall { api.deleteGateway(id) }
    }

    /** Ảnh đã nén (JPEG) → `upload-image` multipart part `file` → `Url`. */
    suspend fun uploadImage(bytes: ByteArray, fileName: String = "image.jpg"): String = safeApiCall {
        val part = MultipartBody.Part.createFormData("file", fileName, bytes.toRequestBody("image/jpeg".toMediaType()))
        api.uploadImage(part).url?.takeIf { it.isNotBlank() } ?: throw ApiException.Server()
    }

    suspend fun fees(paymentTypeId: Int?, channel: String?, status: String?, page: Int): FeePage = safeApiCall {
        val r = api.fees(paymentTypeId, channel, status, page, PAGE_SIZE)
        FeePage(r.items, r.totalCount)
    }

    suspend fun saveFee(d: FeeDraft): Long = safeApiCall { api.upsertFee(FeeRules.toBody(d)).id }

    suspend fun deleteFee(id: Long) {
        safeApiCall { api.deleteFee(id) }
    }

    suspend fun transactions(
        from: LocalDate?,
        to: LocalDate?,
        status: String?,
        method: String?,
        keyword: String?,
        page: Int,
    ): TransactionPage = safeApiCall {
        val r = api.transactions(
            TransactionRules.fromDate(from),
            TransactionRules.toDate(to),
            status,
            method,
            keyword?.trim()?.ifBlank { null },
            page,
            PAGE_SIZE,
        )
        TransactionPage(r.items, r.summary?.totalCount?.takeIf { it > 0 } ?: r.totalCount, r.summary)
    }

    suspend fun transaction(id: Long): TransactionDto = safeApiCall { api.transaction(id) }
}

@Module
@InstallIn(SingletonComponent::class)
object PaymentConfigModule {
    @Provides
    @Singleton
    fun paymentConfigApi(retrofit: Retrofit): PaymentConfigApi = retrofit.create(PaymentConfigApi::class.java)
}
