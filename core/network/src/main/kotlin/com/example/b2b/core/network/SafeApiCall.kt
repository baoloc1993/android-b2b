package com.example.b2b.core.network

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException

/**
 * Bọc mọi lời gọi Retrofit ở repository: đổi lỗi HTTP/IO thành [ApiException].
 * Lỗi nghiệp vụ HTTP 200 `success:false` do repository tự kiểm bằng [requireSuccess].
 */
suspend fun <T> safeApiCall(block: suspend () -> T): T = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: ApiException) {
    throw e
} catch (e: HttpException) {
    throw mapHttpError(e.code(), e.response()?.errorBody()?.string())
} catch (e: IOException) {
    throw ApiException.Network(sent = !e.neverLeftDevice())
} catch (e: SerializationException) {
    throw ApiException.Server()
}

/** Lỗi xảy ra **trước** khi byte nào của request rời máy → lệnh ghi gửi lại được (DECISIONS pha I vòng 7). */
internal fun IOException.neverLeftDevice(): Boolean =
    this is java.net.ConnectException || this is java.net.UnknownHostException || this is java.net.NoRouteToHostException

/** Ném [ApiException.Business] nếu `success != true` — shape `{success, code?, message?}` của BE. */
fun requireSuccess(success: Boolean?, message: String?, code: String? = null) {
    if (success != true) throw ApiException.Business(BackendMessages.toVietnamese(message), code)
}

internal fun mapHttpError(status: Int, body: String?): ApiException = when {
    status == 401 -> ApiException.Unauthorized()
    status == 403 -> ApiException.Forbidden(parseFunctionCode(body))
    status in 400..499 -> {
        val obj = parseObject(body)
        // Thứ tự đọc `message`, `Message`, `error` (`ARCHITECTURE.md §5` mixed-shape; `error` thêm ở vòng 3).
        val message = obj?.string("message") ?: obj?.string("Message") ?: obj?.string("error") ?: body?.trim()?.trim('"')
        ApiException.Business(BackendMessages.toVietnamese(message), obj?.string("code"), status)
    }
    else -> parseObject(body).let {
        ApiException.Server(listOfNotNull(it?.string("error"), it?.string("detail")).joinToString(" ").ifBlank { null })
    }
}

private fun parseObject(body: String?): JsonObject? = try {
    if (body.isNullOrBlank()) null else ApiJson.parseToJsonElement(body) as? JsonObject
} catch (e: SerializationException) {
    null
} catch (e: IllegalArgumentException) {
    null
}

private fun JsonObject.string(key: String): String? = (this[key])?.let {
    runCatching { it.jsonPrimitive.contentOrNull }.getOrNull()
}

/** `Permission denied: FINANCE_F2_DEPOSIT.View` → `FINANCE_F2_DEPOSIT` (log đối chiếu ma trận). */
private fun parseFunctionCode(body: String?): String? {
    val text = body ?: return null
    val match = Regex("Permission denied:\\s*([A-Z0-9_]+)").find(text) ?: return null
    return match.groupValues[1]
}
