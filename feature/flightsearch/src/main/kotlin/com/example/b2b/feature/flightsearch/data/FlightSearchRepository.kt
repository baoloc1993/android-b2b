package com.example.b2b.feature.flightsearch.data

import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import com.example.b2b.core.model.AirportChoice
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.safeApiCall
import com.example.b2b.feature.flightsearch.domain.ResultMapper
import com.example.b2b.feature.flightsearch.domain.ResultSnapshot
import com.example.b2b.feature.flightsearch.domain.SearchQuery
import com.example.b2b.feature.flightsearch.domain.StaticAirports

/** Một lượt poll: còn chờ, hoặc snapshot đã map. */
sealed interface PollResult {
    data object Waiting : PollResult

    data class Ready(val snapshot: ResultSnapshot) : PollResult
}

/** Dòng gợi ý sân bay đã nhóm: thành phố (không bấm được khi có sân bay con) kèm sân bay con. */
data class AirportGroup(val title: String, val subtitle: String?, val choice: AirportChoice?, val children: List<AirportOption>)

/** Một dòng bấm được: [row] là chữ API hiện trong danh sách, [choice] là giá trị + nhãn điền vào ô. */
data class AirportOption(val row: String, val choice: AirportChoice)

class FlightSearchRepository @Inject constructor(private val api: FlightSearchApi) {
    /** `SessionId = 0` là lỗi (BE nuốt exception, HTTP 200) → [ApiException.Business]. */
    suspend fun search(query: SearchQuery): Long {
        val id = safeApiCall { api.search(query.toRequest()) }.sessionId ?: 0L
        if (id <= 0L) throw ApiException.Business("Không thể tìm chuyến bay. Vui lòng thử lại sau.")
        return id
    }

    /** 500 (phiên không tồn tại) → [ApiException.Server]; body hỏng cũng coi là Server. */
    suspend fun poll(sessionId: Long, now: Long = System.currentTimeMillis()): PollResult {
        val body = safeApiCall { api.sessionResult(sessionId, CURRENCY, now).string() }
        return withContext(Dispatchers.Default) { decode(body) }
    }

    suspend fun airports(keyword: String): List<AirportGroup> {
        val k = keyword.trim()
        if (k.isEmpty()) return emptyList() // keyword rỗng → BE ném 500, không bao giờ gọi
        return group(safeApiCall { api.searchAirports(k) })
    }

    /** null = chưa có dữ liệu (204 / 404). */
    suspend fun fareRule(sessionId: Long, item: String, leg: Int): FareRuleDto? {
        val res = safeApiCall { api.fareRule(sessionId, CURRENCY, item, leg) }
        if (res.code() == 204 || res.code() == 404) return null
        if (!res.isSuccessful) throw if (res.code() == 401) ApiException.Unauthorized() else ApiException.Server()
        val text = res.body()?.string().orEmpty()
        if (text.isBlank()) return null
        return try {
            ApiJson.decodeFromString(FareRuleDto.serializer(), text)
        } catch (e: SerializationException) {
            throw ApiException.Server()
        }
    }

    companion object {
        const val CURRENCY = "VND"

        internal fun decode(body: String): PollResult = try {
            when (val p = SessionPayloadDecoder.decode(body)) {
                SessionPayload.Waiting -> PollResult.Waiting
                is SessionPayload.Snapshot -> PollResult.Ready(
                    ResultMapper.map(ApiJson.decodeFromJsonElement(SessionResultDto.serializer(), p.json))
                )
            }
        } catch (e: SerializationException) {
            throw ApiException.Server()
        } catch (e: IllegalArgumentException) {
            throw ApiException.Server()
        } catch (e: java.io.IOException) {
            throw ApiException.Server()
        }

        /** Nhóm như `airportSearch.ts`: thành phố + sân bay con ngay sau; bỏ dòng quốc gia. */
        internal fun group(rows: List<AirportSuggestDto>): List<AirportGroup> {
            val out = mutableListOf<AirportGroup>()
            var city: AirportGroup? = null
            fun flush() {
                city?.let { out += it }
                city = null
            }
            rows.forEach { r ->
                val type = r.type.orEmpty().lowercase().replace('_', '-').let {
                    when (it) {
                        "subcity" -> "sub-city"
                        "subairport" -> "sub-airport"
                        else -> it
                    }
                }
                if (type == "country") return@forEach
                val choice = choiceOf(r)
                when (type) {
                    "sub-airport", "sub-city" -> {
                        val c = city
                        if (c != null && choice != null) {
                            // Nhãn ô theo thành phố ("Tokyo (TYO)"), không theo dòng con ("All Airports") — giá trị gửi là CityCode.
                            val named = if (c.choice?.code == choice.code) choice.copy(name = localName(choice.code) ?: c.title) else choice
                            city = c.copy(children = c.children + AirportOption(displayName(r), named))
                        } else if (choice != null) {
                            out += AirportGroup(displayName(r), null, choice, emptyList())
                        }
                    }
                    "airport" -> {
                        flush()
                        if (choice != null) out += AirportGroup(displayName(r), null, choice, emptyList())
                    }
                    else -> {
                        flush()
                        city = AirportGroup(r.text.orEmpty(), r.city?.takeIf { !r.cityCode.isNullOrBlank() }, choice, emptyList())
                    }
                }
            }
            flush()
            // BE trả cùng một sân bay hai lần (dòng `airport` + dòng con của thành phố): gõ "sgn" ra hai dòng
            // "Tan Son Nhat International Airport (SGN)" — web chỉ một (báo cáo test 2026-10-01 A-04). Giữ dòng đầu theo chữ + mã.
            val seen = HashSet<String>()
            fun fresh(row: String, c: AirportChoice?) = seen.add("$row|${c?.code.orEmpty()}")
            return out.mapNotNull { g ->
                val children = g.children.filter { fresh(it.row, it.choice) }
                if (g.children.isEmpty() && !fresh(g.title, g.choice)) null else g.copy(children = children)
            }
        }

        private fun displayName(r: AirportSuggestDto): String {
            val text = r.text.orEmpty()
            val code = r.cityCode?.trim().orEmpty()
            return if (code.isEmpty() || text.contains("($code)")) text else "$text ($code)"
        }

        /** Gửi `CityCode` như web; không có mã → không chọn được. Nhãn ô = "Tên (MÃ)". */
        private fun choiceOf(r: AirportSuggestDto): AirportChoice? {
            val code = r.cityCode?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val name = localName(code) ?: r.text.orEmpty().replace("($code)", "").trim().ifEmpty { code }
            return AirportChoice(code, name)
        }

        /** Mã có trong danh sách tĩnh → tên tiếng Việt như khi chọn bằng chip vùng ("Đà Nẵng (DAD)"). */
        private fun localName(code: String): String? =
            StaticAirports.regions.firstNotNullOfOrNull { (_, list) -> list.firstOrNull { it.code == code }?.name }
    }
}
