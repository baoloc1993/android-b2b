package com.example.b2b.feature.flightsearch.data

import java.io.ByteArrayInputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.example.b2b.core.network.ApiJson

/** Body của `GetSessionResult` sau khi giải: còn chờ, hoặc snapshot JSON. */
sealed interface SessionPayload {
    data object Waiting : SessionPayload

    data class Snapshot(val json: JsonObject) : SessionPayload
}

/**
 * `GetSessionResult` trả một **chuỗi JSON**: `"waiting"` hoặc base64(gzip(JSON))
 * (`.ToJSON().Zip()`, DECISIONS 2026-09-30). Chấp nhận cả JSON thường
 * như `sessionResultPayload.ts` của web. Ném [IllegalArgumentException] khi không đọc được.
 */
object SessionPayloadDecoder {
    fun decode(raw: String): SessionPayload {
        var text = raw.trim()
        if (text.isEmpty()) throw IllegalArgumentException("body rỗng")
        if (isWaiting(text)) return SessionPayload.Waiting
        val element = runCatching { ApiJson.parseToJsonElement(text) }.getOrNull()
        when {
            element is JsonObject -> return SessionPayload.Snapshot(element)
            element is JsonPrimitive && element.isString -> text = element.content.trim()
        }
        if (isWaiting(text)) return SessionPayload.Waiting
        if (text.startsWith("{")) return SessionPayload.Snapshot(ApiJson.parseToJsonElement(text) as JsonObject)
        val json = gunzip(base64(text))
        val obj = ApiJson.parseToJsonElement(json) as? JsonObject ?: throw IllegalArgumentException("không phải object")
        return SessionPayload.Snapshot(obj)
    }

    private fun isWaiting(text: String) = text == "waiting" || text == "\"waiting\""

    private fun base64(text: String): ByteArray {
        var s = text.replace('-', '+').replace('_', '/')
        while (s.length % 4 != 0) s += "="
        return Base64.getDecoder().decode(s)
    }

    private fun gunzip(bytes: ByteArray): String = GZIPInputStream(
        ByteArrayInputStream(bytes)
    ).use { it.readBytes().toString(Charsets.UTF_8) }
}
