package com.example.b2b.feature.payment.data

import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.safeApiCall

class PaymentRepository @Inject constructor(
    private val api: PaymentApi,
    private val client: OkHttpClient,
) {
    suspend fun order(orderId: Long): PayOrderDto = safeApiCall { api.orderInfo(orderId) }

    suspend fun hold(orderId: Long): HoldDto = safeApiCall { api.waitingHold(OrderIdBody(orderId.toString())) }

    suspend fun methods(orderId: Long): List<MethodDto> = safeApiCall { api.methods(orderId) }.items

    /** null = không tải được số dư (dòng CREDIT khoá, câu báo riêng). */
    suspend fun balance(): BalanceDto? = runCatching { safeApiCall { api.creditBalance() } }.getOrElse {
        if (it is ApiException.Unauthorized) throw it
        null
    }

    suspend fun banks(orderId: Long): List<BankGroupDto> = safeApiCall { api.bankInfo(orderId) }.items

    suspend fun offices(orderId: Long): List<OfficeDto> = safeApiCall {
        api.officeInfo(orderId)
    }.items.sortedBy { it.priority ?: Int.MAX_VALUE }

    suspend fun exchanges(orderId: Long): List<ExchangeItemDto> = safeApiCall { api.priceExchange(orderId) }.items

    suspend fun process(body: ProcessBody): ProcessDto = safeApiCall { api.process(body) }

    suspend fun createQr(orderId: Long, amount: Double, fee: Double): QrDto = safeApiCall {
        api.createQr(CreateQrBody(orderId.toString(), amount, fee))
    }

    suspend fun queryQr(orderId: Long, reference: String): String = safeApiCall {
        api.queryQr(QueryQrBody(reference, orderId.toString()))
    }.status.orEmpty()

    /** Ảnh QR (URL của MB / files.example.com) — tải bằng client chung, không thêm thư viện ảnh. */
    suspend fun image(url: String): ByteArray = withContext(Dispatchers.IO) {
        safeApiCall {
            client.newCall(Request.Builder().url(absolute(url)).build()).execute().use { r ->
                if (!r.isSuccessful) throw ApiException.Server()
                r.body?.bytes() ?: throw ApiException.Server()
            }
        }
    }

    companion object {
        private const val FILE_HOST = "https://files.example.com"

        /** `QRCode` / `BankLogo` có thể là đường dẫn tương đối → ghép `files.example.com` như web. */
        fun absolute(url: String): String = when {
            url.startsWith("http://") || url.startsWith("https://") -> url
            url.startsWith("/") -> FILE_HOST + url
            else -> "$FILE_HOST/$url"
        }
    }
}
