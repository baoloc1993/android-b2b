package com.example.b2b.feature.flightsearch.data

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

/** `flight-session`, `airport-suggest`, `fare-rule` (`ARCHITECTURE.md §5`) — PascalCase, không RBAC. */
interface FlightSearchApi {
    @POST("flight/search")
    suspend fun search(@Body body: SearchRequestDto): SearchResponseDto

    /** Body là chuỗi JSON (`"waiting"` hoặc base64-gzip) — đọc thô, giải ở [SessionPayloadDecoder]. */
    @GET("flight/result/GetSessionResult")
    suspend fun sessionResult(
        @Query("sessionId") sessionId: Long,
        @Query("currency") currency: String,
        @Query("_") nocache: Long,
        @Header("Cache-Control") cacheControl: String = "no-cache",
    ): ResponseBody

    @GET("flight/search-airports")
    suspend fun searchAirports(@Query("keyword") keyword: String): List<AirportSuggestDto>

    /** 204 / 404 = chưa có dữ liệu → cần `Response` để đọc mã. */
    @GET("flight/result/fare-rule-raw")
    suspend fun fareRule(
        @Query("sessionId") sessionId: Long,
        @Query("currency") currency: String,
        @Query("item") item: String,
        @Query("leg") leg: Int,
    ): Response<ResponseBody>
}

@Serializable
data class SearchItemDto(
    @SerialName("DepAirport") val depAirport: String,
    @SerialName("ArrAirport") val arrAirport: String,
    @SerialName("Date") val date: String,
)

/** Null giữ nguyên key (`explicitNulls=false` bỏ key) — BE coi thiếu key như null. */
@Serializable
data class SearchRequestDto(
    @SerialName("TripType") val tripType: String,
    @SerialName("Adult") val adult: Int,
    @SerialName("Child") val child: Int,
    @SerialName("Infant") val infant: Int,
    @SerialName("IsDirect") val isDirect: Boolean,
    @SerialName("Cabin") val cabin: String? = null,
    @SerialName("PriceTypes") val priceTypes: String? = null,
    @SerialName("Items") val items: List<SearchItemDto>,
)

@Serializable
data class SearchResponseDto(@SerialName("SessionId") val sessionId: Long? = null)

@Serializable
data class AirportSuggestDto(
    @SerialName("Type") val type: String? = null,
    @SerialName("Text") val text: String? = null,
    @SerialName("City") val city: String? = null,
    @SerialName("CityCode") val cityCode: String? = null,
)

@Module
@InstallIn(SingletonComponent::class)
object FlightSearchModule {
    @Provides
    @Singleton
    fun flightSearchApi(retrofit: Retrofit): FlightSearchApi = retrofit.create(FlightSearchApi::class.java)
}
