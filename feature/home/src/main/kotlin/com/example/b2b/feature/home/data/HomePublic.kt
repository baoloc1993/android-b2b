package com.example.b2b.feature.home.data

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.loadable
import com.example.b2b.feature.home.domain.Activity
import com.example.b2b.feature.home.domain.DealFlight
import com.example.b2b.feature.home.domain.HomeRules
import com.example.b2b.feature.home.domain.LandingItem
import com.example.b2b.feature.home.domain.Voucher

/** Contract `home-public` (`ARCHITECTURE.md §5`, vòng 14): bốn endpoint công khai nuôi trang chủ. */
interface HomePublicApi {
    @GET("home-page/deal-flights")
    suspend fun dealFlights(
        @Query("culture") culture: String = "vi-VN",
        @Query("loc") loc: String = "VN",
        @Query("currency") currency: String = "VND",
    ): DealFlightsDto

    @GET("home-page/landing-links")
    suspend fun landingLinks(
        @Query("gr") group: String = "flight",
        @Query("lev") level: Int = 4,
        @Query("culture") culture: String = "vi-VN",
    ): LandingLinksDto

    @GET("tour/popular")
    suspend fun popularTours(@Query("pageSize") pageSize: Int = 4): List<TourDto>

    @GET("voucher/active-promotions")
    suspend fun promotions(@Query("pageNumber") page: Int = 0, @Query("pageSize") size: Int = 10): List<PromotionDto>
}

@Serializable
data class DealDto(
    val departText: String? = null,
    val arrivalText: String? = null,
    val routeDate: String? = null,
    val price: String? = null,
    val currency: String? = null,
    val thumb: String? = null,
    val dataSearch: String? = null,
    val priorityOrder: Int = 0,
)

@Serializable
data class DealTabDto(val id: String? = null, val label: String? = null)

@Serializable
data class DealFlightsDto(val tabs: List<DealTabDto>? = null, val dealsByTab: Map<String, List<DealDto>>? = null)

@Serializable
data class LandingItemDto(val pageName: String? = null, val pageUrl: String? = null, val imageUrl: String? = null)

@Serializable
data class LandingLinksDto(val items: List<LandingItemDto>? = null)

@Serializable
data class TourDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("TourName") val tourName: String? = null,
    @SerialName("ImageUrl") val imageUrl: String? = null,
    @SerialName("Price") val price: Double? = null,
    @SerialName("Currency") val currency: String? = null,
    @SerialName("IsHot") val isHot: Boolean? = null,
    @SerialName("Rate") val rate: Double? = null,
    @SerialName("ReviewCount") val reviewCount: Int? = null,
    @SerialName("BookCount") val bookCount: Int? = null,
    @SerialName("DiscountPercent") val discountPercent: Int? = null,
    @SerialName("LocationHighlight") val locationHighlight: String? = null,
)

@Serializable
data class PromotionDto(
    @SerialName("Name") val name: String? = null,
    @SerialName("Voucher") val voucher: String? = null,
    @SerialName("Description") val description: String? = null,
    @SerialName("IsBestDeal") val isBestDeal: Boolean? = null,
)

/**
 * Dữ liệu trang chủ: mỗi mục một lời gọi độc lập — mục lỗi / rỗng bị ẩn (web `return null`), không chặn mục khác.
 * Web lấy tối đa 5 chuyến (tab đầu, theo `priorityOrder`), 4 hoạt động; phiếu bỏ `IsBestDeal`.
 */
@Singleton
class HomePublicRepository @Inject constructor(private val api: HomePublicApi) {
    suspend fun deals(): Loadable<List<DealFlight>> = loadable {
        val dto = api.dealFlights()
        val tab = dto.tabs?.firstOrNull()?.id
        tab?.let { dto.dealsByTab?.get(it) }.orEmpty().sortedBy { it.priorityOrder }.take(MAX_DEALS).map {
            DealFlight(
                title = "${it.departText.orEmpty()} → ${it.arrivalText.orEmpty()}",
                price = HomeRules.price(it.price, it.currency),
                dates = it.routeDate.orEmpty().replace(" - ", " – "),
                imageUrl = HomeRules.imageUrl(it.thumb),
                search = HomeRules.parseDataSearch(it.dataSearch),
            )
        }
    }

    suspend fun landing(): Loadable<List<LandingItem>> = loadable {
        api.landingLinks().items.orEmpty().filter { !it.pageName.isNullOrBlank() && !it.pageUrl.isNullOrBlank() }
            .map { LandingItem(it.pageName.orEmpty(), it.pageUrl.orEmpty(), HomeRules.imageUrl(it.imageUrl)) }
    }

    suspend fun activities(): Loadable<List<Activity>> = loadable {
        api.popularTours().map {
            val discount = it.discountPercent ?: 0
            Activity(
                id = it.id,
                name = it.tourName.orEmpty(),
                imageUrl = HomeRules.imageUrl(it.imageUrl),
                location = it.locationHighlight.orEmpty().ifBlank { it.tourName.orEmpty() },
                tag = HomeRules.tag(it.isHot == true, discount),
                rating = HomeRules.rating(it.rate ?: 0.0),
                reviews = it.reviewCount ?: 0,
                booked = HomeRules.booked(it.bookCount ?: 0),
                price = HomeRules.price(it.price ?: 0.0, it.currency),
                discount = discount,
            )
        }
    }

    suspend fun vouchers(): Loadable<List<Voucher>> = loadable {
        api.promotions().filter { it.isBestDeal != true && !it.name.isNullOrBlank() && !it.voucher.isNullOrBlank() }
            .map { Voucher(it.name.orEmpty(), it.voucher.orEmpty(), it.description.orEmpty()) }
    }

    private companion object {
        const val MAX_DEALS = 5
    }
}

@Module
@InstallIn(SingletonComponent::class)
object HomePublicModule {
    @Provides
    @Singleton
    fun homePublicApi(retrofit: Retrofit): HomePublicApi = retrofit.create(HomePublicApi::class.java)
}
