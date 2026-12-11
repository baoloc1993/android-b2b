package com.example.b2b.feature.flightinfo.data

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query
import com.example.b2b.core.network.safeApiCall

/** `flight-info` contract (`ARCHITECTURE.md §5`) — camelCase, không gắn RBAC. */
interface FlightInfoApi {
    @GET("flight/info/schedule/search")
    suspend fun schedule(
        @Query("depAirport") depAirport: String,
        @Query("arrAirport") arrAirport: String,
        @Query("date") date: String,
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int,
    ): ScheduleResponseDto

    @GET("flight/info/status/search")
    suspend fun status(@Query("flightNumber") flightNumber: String, @Query("date") date: String): StatusResponseDto
}

@Serializable
data class ScheduleItemDto(
    val airline: String? = null,
    val flightNumber: String? = null,
    val depAirport: String? = null,
    val arrAirport: String? = null,
    val depCity: String? = null,
    val arrCity: String? = null,
    val depTime: String? = null,
    val arrTime: String? = null,
    val duration: String? = null,
    val isDirect: Boolean? = null,
    val aircraftType: String? = null,
    val depTerminal: String? = null,
    val arrTerminal: String? = null,
)

@Serializable
data class ScheduleResponseDto(
    val items: List<ScheduleItemDto>? = null,
    val total: Int? = null,
    val page: Int? = null,
    val pageSize: Int? = null,
)

@Serializable
data class StatusItemDto(
    val airline: String? = null,
    val flightNumber: String? = null,
    val depAirport: String? = null,
    val arrAirport: String? = null,
    val depCity: String? = null,
    val arrCity: String? = null,
    val scheduledDep: String? = null,
    val scheduledArr: String? = null,
    val actualDep: String? = null,
    val actualArr: String? = null,
    val status: String? = null,
    val isDirect: Boolean? = null,
)

@Serializable
data class StatusResponseDto(val flightNumber: String? = null, val date: String? = null, val items: List<StatusItemDto>? = null)

data class SchedulePage(val items: List<ScheduleItemDto>, val total: Int, val page: Int)

class FlightInfoRepository @Inject constructor(private val api: FlightInfoApi) {
    suspend fun schedule(dep: String, arr: String, date: String, page: Int): SchedulePage {
        val res = safeApiCall { api.schedule(dep, arr, date, page, PAGE_SIZE) }
        val items = res.items.orEmpty()
        return SchedulePage(items, res.total ?: items.size, res.page ?: page)
    }

    suspend fun status(flightNumber: String, date: String): List<StatusItemDto> =
        safeApiCall { api.status(flightNumber, date) }.items.orEmpty()

    companion object {
        /** 12 dòng / lượt như web (`PRD.md §3` AC-6). */
        const val PAGE_SIZE = 12
    }
}

@Module
@InstallIn(SingletonComponent::class)
object FlightInfoModule {
    @Provides
    @Singleton
    fun flightInfoApi(retrofit: Retrofit): FlightInfoApi = retrofit.create(FlightInfoApi::class.java)
}
