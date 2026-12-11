package com.example.b2b.feature.ticket

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import com.example.b2b.core.model.Validation
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.safeApiCall

/** `eticket` (`ARCHITECTURE.md §5`): vé thật của BE + gửi lại email (DECISIONS 2026-09-30 E-ticket). */
interface TicketApi {
    @GET("flight/ticket/eticket")
    suspend fun eticket(@Query("orderId") orderId: Long): EticketDto

    @POST("flight/ticket/resend-eticket")
    suspend fun resend(@Body body: ResendBody): MessageDto

    @POST("flight/ticket/send-booking-email")
    suspend fun sendBookingEmail(@Body body: BookingEmailBody): MessageDto
}

@Serializable
data class EticketDto(
    @SerialName("EticketCode") val eticketCode: String? = null,
    @SerialName("Html") val html: String? = null,
    @SerialName("UpdatedDate") val updatedDate: String? = null,
)

@Serializable
data class ResendBody(@SerialName("OrderId") val orderId: Long, @SerialName("Email") val email: String? = null)

@Serializable
data class BookingEmailBody(
    @SerialName("OrderId") val orderId: Long,
    @SerialName("Recipients") val recipients: List<String>,
    @SerialName("Language") val language: String = "vi",
)

@Serializable
data class MessageDto(@SerialName("Status") val status: String? = null, @SerialName("Message") val message: String? = null)

sealed interface TicketLoad {
    data object Loading : TicketLoad

    data class Ready(val ticket: EticketDto) : TicketLoad

    data object NotIssued : TicketLoad

    data class Forbidden(val code: String?) : TicketLoad

    /** Mất mạng — khuôn "Không có kết nối mạng". */
    data object Failed : TicketLoad

    /** Máy chủ lỗi (5xx / nghiệp vụ không rõ) — khuôn "Máy chủ đang gặp lỗi", không nhắc mạng (AC-6). */
    data object ServerError : TicketLoad
}

class TicketRepository @Inject constructor(private val api: TicketApi) {
    suspend fun load(orderId: Long): TicketLoad = try {
        val t = safeApiCall { api.eticket(orderId) }
        if (t.html.isNullOrBlank()) TicketLoad.NotIssued else TicketLoad.Ready(t)
    } catch (e: ApiException.Forbidden) {
        TicketLoad.Forbidden(e.functionCode)
    } catch (e: ApiException.Business) {
        if (e.status == 404) TicketLoad.NotIssued else TicketLoad.ServerError
    } catch (e: ApiException.Unauthorized) {
        throw e
    } catch (e: ApiException.Network) {
        TicketLoad.Failed
    } catch (e: ApiException) {
        TicketLoad.ServerError
    }

    suspend fun resend(orderId: Long, email: String?): String =
        safeApiCall { api.resend(ResendBody(orderId, email?.takeIf { it.isNotBlank() })) }.let { "Đã đưa vé vào hàng gửi email" }

    suspend fun sendBookingEmail(orderId: Long, recipients: List<String>): String =
        safeApiCall { api.sendBookingEmail(BookingEmailBody(orderId, recipients)) }.let { "Đã gửi email đơn hàng thành công" }
}

object TicketRules {
    /** Tách "a@x.com, b@y.com; c@z.com" → danh sách; null nếu có email sai dạng. */
    fun parseEmails(text: String): List<String>? {
        val list = text.split(',', ';', ' ', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return if (list.all { Validation.isValidEmail(it) }) list else null
    }
}

@Module
@InstallIn(SingletonComponent::class)
object TicketModule {
    @Provides
    @Singleton
    fun ticketApi(retrofit: Retrofit): TicketApi = retrofit.create(TicketApi::class.java)
}
