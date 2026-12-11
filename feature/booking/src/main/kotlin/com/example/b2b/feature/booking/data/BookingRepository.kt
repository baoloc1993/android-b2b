package com.example.b2b.feature.booking.data

import javax.inject.Inject
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.safeApiCall

/** Kết quả `create-order` đã phân loại cho S15 (AC-3). */
sealed interface CreateResult {
    /** [holdFailed] = `HoldStatus=ERROR`: đơn đã tạo nhưng chưa giữ được chỗ → sang S18, không phải S16. */
    data class Created(val orderId: Long, val holdFailed: Boolean = false) : CreateResult

    data class Duplicate(val orderId: Long) : CreateResult

    /** Phiên tìm hết hạn / không thuộc đại lý → khuôn "Phiên tìm kiếm đã hết hạn". */
    data object SessionExpired : CreateResult

    /** Timeout / lỗi sau khi có thể đã gửi: chưa rõ đơn đã tạo chưa — không tự gửi lại, nút đáy đổi thành "Thử lại". */
    data object Uncertain : CreateResult

    /** Chưa có byte nào rời máy (không mạng / không phân giải được tên máy chủ): chắc chắn chưa tạo đơn — gửi lại được (AC-6). */
    data object NotSent : CreateResult

    /** 403 khi tạo đơn (thiếu `FLIGHT_BOOKING`) → khuôn "không có quyền" đầy đủ tại S15, nháp còn nguyên (vòng 8 AC-2). */
    data class Forbidden(val functionCode: String?) : CreateResult

    data class Failed(val message: String) : CreateResult
}

class BookingRepository @Inject constructor(
    private val api: BookingApi,
    private val orderApi: CreateOrderApi,
) {
    /** 500 / 404 của `session-info` = phiên hết hạn hoặc `item` sai → [SessionExpiredException]. */
    suspend fun sessionInfo(sessionId: Long, currency: String, item: String): SessionInfoDto = try {
        safeApiCall { api.sessionInfo(sessionId, currency, item) }
    } catch (e: ApiException.Server) {
        throw SessionExpiredException()
    } catch (e: ApiException.Business) {
        throw SessionExpiredException()
    }

    /** Lỗi → danh sách dự phòng như web (Nam / Nữ, CCCD / Hộ chiếu, Việt Nam). */
    suspend fun formConfig(): FormConfigDto = runCatching { safeApiCall { api.formConfig() } }
        .getOrNull()
        ?.let { c ->
            FormConfigDto(
                genders = c.genders.ifEmpty { FALLBACK.genders },
                documentTypes = c.documentTypes.ifEmpty { FALLBACK.documentTypes },
                countries = c.countries.ifEmpty { FALLBACK.countries },
            )
        } ?: FALLBACK

    /** Lỗi → rỗng (khối hành lý ẩn, không chặn đặt vé). */
    suspend fun baggages(sessionId: Long, currency: String, item: String): List<BaggageRouteDto> =
        runCatching { safeApiCall { api.baggages(sessionId, currency, item) } }.getOrElse {
            if (it is ApiException.Unauthorized) throw it
            emptyList()
        }.filter { it.items.isNotEmpty() }

    suspend fun vouchers(sessionId: Long, currency: String, item: String): List<VoucherOptionDto> =
        runCatching { safeApiCall { api.voucherList(sessionId, currency, item) }.vouchers }.getOrElse {
            if (it is ApiException.Unauthorized) throw it
            emptyList()
        }

    suspend fun checkVoucher(sessionId: Long, currency: String, item: String, code: String): VoucherDto =
        safeApiCall { api.checkVoucher(CheckVoucherRequest(sessionId, currency, item, code)) }

    suspend fun createOrder(body: CreateOrderRequest): CreateResult = try {
        val r = safeApiCall { orderApi.createOrder(body) }
        when {
            r.orderId <= 0 -> CreateResult.Failed(GENERIC_FAIL)
            r.isDuplicate -> CreateResult.Duplicate(r.orderId)
            else -> CreateResult.Created(r.orderId, holdFailed = r.holdStatus.equals("ERROR", ignoreCase = true))
        }
    } catch (e: ApiException.Network) {
        if (e.sent) CreateResult.Uncertain else CreateResult.NotSent
    } catch (e: ApiException.Business) {
        classify(e)
    } catch (e: ApiException.Forbidden) {
        CreateResult.Forbidden(e.functionCode)
    } catch (e: ApiException.Unauthorized) {
        // 401 = BE chưa nhận đơn; lớp phủ đăng nhập hiện ra, bản nháp còn nguyên.
        CreateResult.Failed(e.message.orEmpty())
    } catch (e: ApiException.Server) {
        CreateResult.Failed(GENERIC_FAIL)
    }

    suspend fun requestInvoice(body: InvoiceRequest) {
        safeApiCall { api.requestInvoice(body) }
    }

    /** 404 rỗng → [ApiException.Business] "Không tìm thấy đơn hàng" (bắt ở ViewModel). */
    suspend fun orderInfo(orderId: Long): OrderInfoDto = safeApiCall { api.orderInfo(orderId) }

    companion object {
        const val GENERIC_FAIL = "Không tạo được đơn hàng. Vui lòng thử lại."

        internal fun classify(e: ApiException.Business): CreateResult {
            val m = e.message.orEmpty()
            return when {
                e.code == "SESSION_AGENT_MISMATCH" || m.contains("Session not found", true) || m.contains("hết hạn", true) ->
                    CreateResult.SessionExpired
                m.contains(
                    "Booking not allowed",
                    true
                ) -> CreateResult.Failed("Đại lý hiện không được phép đặt vé. Vui lòng liên hệ DemoTravel.")
                m.contains("Request body", true) -> CreateResult.Failed(GENERIC_FAIL)
                else -> CreateResult.Failed(m.ifBlank { GENERIC_FAIL })
            }
        }

        val FALLBACK = FormConfigDto(
            genders = listOf(OptionDto("Nam", "M"), OptionDto("Nữ", "F")),
            documentTypes = listOf(OptionDto("CCCD", "CCCD"), OptionDto("Hộ chiếu", "Passport")),
            countries = listOf(OptionDto("Việt Nam", "VNM")),
        )
    }
}

class SessionExpiredException : Exception("Phiên tìm kiếm đã hết hạn")
