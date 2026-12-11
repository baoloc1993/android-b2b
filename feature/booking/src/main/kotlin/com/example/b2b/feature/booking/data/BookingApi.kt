package com.example.b2b.feature.booking.data

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

/** `passenger-session`, `create-order`, `invoice`, `order-payment` (chỉ `order-info`) — `ARCHITECTURE.md §5`. */
interface BookingApi {
    @GET("flight/passenger/session-info")
    suspend fun sessionInfo(
        @Query("sessionId") sessionId: Long,
        @Query("currency") currency: String,
        @Query("item") item: String,
    ): SessionInfoDto

    @GET("flight/passenger/form-config")
    suspend fun formConfig(): FormConfigDto

    @GET("flight/passenger/baggages")
    suspend fun baggages(
        @Query("sessionId") sessionId: Long,
        @Query("currency") currency: String,
        @Query("item") item: String,
    ): List<BaggageRouteDto>

    @GET("flight/passenger/voucher-list")
    suspend fun voucherList(
        @Query("sessionId") sessionId: Long,
        @Query("currency") currency: String,
        @Query("item") item: String,
    ): VoucherListDto

    @POST("flight/passenger/check-voucher")
    suspend fun checkVoucher(@Body body: CheckVoucherRequest): VoucherDto

    @POST("flight/booking/request-invoice")
    suspend fun requestInvoice(@Body body: InvoiceRequest): StatusDto

    @GET("flight/payment/order-info")
    suspend fun orderInfo(@Query("orderId") orderId: Long): OrderInfoDto
}

/** `create-order` riêng một interface: chạy trên client timeout 90 giây (BE chờ giữ chỗ ≤ 30 giây) (DECISIONS pha I vòng 3). */
interface CreateOrderApi {
    @POST("flight/booking/create-order")
    suspend fun createOrder(@Body body: CreateOrderRequest): CreateOrderResponse
}

// ── session-info ─────────────────────────────────────────────────────────────

@Serializable
data class SessionInfoDto(
    @SerialName("Items") val items: List<SessionLegDto> = emptyList(),
    @SerialName("Price") val price: SessionPriceDto? = null,
    @SerialName("Passengers") val passengers: List<PassengerSlotDto> = emptyList(),
    @SerialName("TimeOut") val timeOut: Int? = null,
    @SerialName("IsVJ") val isVJ: Boolean = false,
    @SerialName("FlightType") val flightType: String? = null,
)

@Serializable
data class SessionLegDto(
    @SerialName("TripIndex") val tripIndex: Int = 1,
    @SerialName("DepAirport") val depAirport: String = "",
    @SerialName("ArrAirport") val arrAirport: String = "",
    @SerialName("DepDateTime") val depDateTime: String = "",
    @SerialName("ArrDateTime") val arrDateTime: String = "",
    @SerialName("MarketingAirline") val marketingAirline: String? = null,
    @SerialName("FlightNumber") val flightNumber: String? = null,
    @SerialName("ElapsedTime") val elapsedTime: Int? = null,
    @SerialName("NumberStop") val numberStop: Int? = null,
    @SerialName("CarryOnBaggage") val carryOnBaggage: String? = null,
    @SerialName("FreeBaggage") val freeBaggage: String? = null,
    @SerialName("Segments") val segments: List<SessionSegmentDto> = emptyList(),
)

@Serializable
data class SessionSegmentDto(
    @SerialName("Cabin") val cabin: String? = null,
    @SerialName("TicketClass") val ticketClass: String? = null,
)

@Serializable
data class SessionPriceDto(
    @SerialName("Currency") val currency: String? = null,
    @SerialName("FeeCancel") val feeCancel: Double? = null,
    @SerialName("FeeChange") val feeChange: Double? = null,
    @SerialName("TotalPrice") val totalPrice: Double = 0.0,
    @SerialName("Items") val items: List<PaxPriceDto> = emptyList(),
)

@Serializable
data class PaxPriceDto(
    @SerialName("PaxType") val paxType: String = "",
    @SerialName("Number") val number: Int = 0,
    @SerialName("BasePrice") val basePrice: Double = 0.0,
    @SerialName("TaxAndFee") val taxAndFee: Double = 0.0,
    @SerialName("ServiceFee") val serviceFee: Double = 0.0,
    @SerialName("Discount") val discount: Double = 0.0,
)

/** `Index` BE đánh lại từ 1 theo từng loại khách; `MinDate` / `MaxDate` dạng `yyyy-MM-dd`. */
@Serializable
data class PassengerSlotDto(
    @SerialName("Type") val type: String = "ADT",
    @SerialName("Index") val index: Int = 1,
    @SerialName("MinDate") val minDate: String? = null,
    @SerialName("MaxDate") val maxDate: String? = null,
)

@Serializable
data class FormConfigDto(
    @SerialName("Genders") val genders: List<OptionDto> = emptyList(),
    @SerialName("DocumentTypes") val documentTypes: List<OptionDto> = emptyList(),
    @SerialName("Countries") val countries: List<OptionDto> = emptyList(),
)

@Serializable
data class OptionDto(@SerialName("Text") val text: String = "", @SerialName("Value") val value: String = "")

@Serializable
data class BaggageRouteDto(
    @SerialName("DepAirport") val depAirport: String = "",
    @SerialName("ArrAirport") val arrAirport: String = "",
    @SerialName("Items") val items: List<BaggageItemDto> = emptyList(),
)

@Serializable
data class BaggageItemDto(
    @SerialName("AddonType") val addonType: String? = null,
    @SerialName("Unit") val unit: String? = null,
    @SerialName("Type") val type: String? = null,
    @SerialName("TotalOrigin") val totalOrigin: Double = 0.0,
    @SerialName("CurrencyOrigin") val currencyOrigin: String? = null,
    @SerialName("Total") val total: Double = 0.0,
    @SerialName("Currency") val currency: String? = null,
)

@Serializable
data class VoucherListDto(@SerialName("vouchers") val vouchers: List<VoucherOptionDto> = emptyList())

@Serializable
data class VoucherOptionDto(@SerialName("Voucher") val voucher: String = "", @SerialName("Text") val text: String = "")

@Serializable
data class CheckVoucherRequest(
    @SerialName("SessionId") val sessionId: Long,
    @SerialName("Currency") val currency: String,
    @SerialName("Item") val item: String,
    @SerialName("Voucher") val voucher: String,
)

/** Nguyên response `check-voucher` — số gửi `create-order` lấy từ đây (DECISIONS 2026-09-30). */
@Serializable
data class VoucherDto(
    @SerialName("IsValid") val isValid: Boolean = false,
    @SerialName("Message") val message: String? = null,
    @SerialName("TotalDiscount") val totalDiscount: Double = 0.0,
    @SerialName("Currency") val currency: String? = null,
    @SerialName("PromoId") val promoId: Int = 0,
    @SerialName("Voucher") val voucher: String? = null,
)

// ── create-order ─────────────────────────────────────────────────────────────

@Serializable
data class CreateOrderRequest(
    @SerialName("SessionId") val sessionId: Long,
    @SerialName("Currency") val currency: String,
    @SerialName("Item") val item: String,
    @SerialName("Contact") val contact: ContactRequest,
    @SerialName("Passengers") val passengers: List<PaxRequest>,
    @SerialName("Baggages") val baggages: List<BagRequest>,
    @SerialName("Voucher") val voucher: VoucherRequest? = null,
)

@Serializable
data class ContactRequest(
    @SerialName("Title") val title: String,
    @SerialName("FullName") val fullName: String,
    @SerialName("DialCode") val dialCode: String,
    @SerialName("Phone") val phone: String,
    @SerialName("Email") val email: String,
)

@Serializable
data class PaxRequest(
    @SerialName("Index") val index: Int,
    @SerialName("Type") val type: String,
    @SerialName("Gender") val gender: String,
    @SerialName("FirstName") val firstName: String,
    @SerialName("LastName") val lastName: String,
    @SerialName("Birthday") val birthday: String,
    @SerialName("DocumentType") val documentType: String,
    @SerialName("DocumentNumber") val documentNumber: String,
    @SerialName("DocumentCountry") val documentCountry: String? = null,
    @SerialName("DocumentExpired") val documentExpired: String? = null,
)

@Serializable
data class BagRequest(
    @SerialName("Index") val index: Int,
    @SerialName("DepAirport") val depAirport: String,
    @SerialName("ArrAirport") val arrAirport: String,
    @SerialName("Unit") val unit: String?,
    @SerialName("Type") val type: String?,
    @SerialName("AddonType") val addonType: String?,
    @SerialName("PriceOrigin") val priceOrigin: Double,
    @SerialName("CurrencyOrigin") val currencyOrigin: String?,
    @SerialName("Price") val price: Double,
)

@Serializable
data class VoucherRequest(
    @SerialName("Voucher") val voucher: String,
    @SerialName("PromoId") val promoId: Int,
    @SerialName("TotalDiscount") val totalDiscount: Double,
    @SerialName("Currency") val currency: String?,
)

@Serializable
data class CreateOrderResponse(
    @SerialName("IsDuplicate") val isDuplicate: Boolean = false,
    @SerialName("OrderId") val orderId: Long = 0,
    /** `DONE` / `WAITING` / `ERROR` — BE chờ giữ chỗ tối đa 30 giây rồi mới trả. */
    @SerialName("HoldStatus") val holdStatus: String? = null,
    @SerialName("PNRNumber") val pnrNumber: String? = null,
)

// ── hoá đơn ──────────────────────────────────────────────────────────────────

@Serializable
data class InvoiceRequest(
    @SerialName("OrderId") val orderId: String,
    @SerialName("TaxCountry") val taxCountry: String,
    @SerialName("TaxName") val taxName: String,
    @SerialName("TaxType") val taxType: String,
    @SerialName("TaxNumber") val taxNumber: String,
    @SerialName("TaxAddress") val taxAddress: String,
    @SerialName("Note") val note: String,
    @SerialName("ReceiveBy") val receiveBy: String,
    @SerialName("FullNameReceive") val fullNameReceive: String,
    @SerialName("PhoneReceive") val phoneReceive: String,
    @SerialName("EmailReceive") val emailReceive: String,
    @SerialName("AddressReceive") val addressReceive: String,
)

@Serializable
data class StatusDto(@SerialName("Status") val status: String? = null)

// ── order-info (bản riêng của booking — DECISIONS 2026-09-30 ranh giới module) ─

@Serializable
data class OrderInfoDto(
    @SerialName("Items") val items: List<OrderLegDto> = emptyList(),
    @SerialName("Price") val price: OrderPriceDto? = null,
    @SerialName("Passenger") val passengers: List<OrderPaxDto> = emptyList(),
    @SerialName("Contact") val contact: OrderContactDto? = null,
    @SerialName("Invoice") val invoice: OrderInvoiceDto? = null,
    @SerialName("Baggages") val baggages: List<OrderBagDto> = emptyList(),
    @SerialName("Order") val order: OrderStateDto? = null,
)

@Serializable
data class OrderLegDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("WayIndex") val wayIndex: Int = 1,
    @SerialName("Airline") val airline: String? = null,
    @SerialName("DepAirport") val depAirport: String = "",
    @SerialName("ArrAirport") val arrAirport: String = "",
    @SerialName("DepDateTime") val depDateTime: String? = null,
    @SerialName("ArrDateTime") val arrDateTime: String? = null,
    @SerialName("Cabin") val cabin: String? = null,
    @SerialName("FreeBaggage") val freeBaggage: String? = null,
    @SerialName("CarryOnBaggage") val carryOnBaggage: String? = null,
    @SerialName("Segments") val segments: List<OrderSegmentDto> = emptyList(),
)

@Serializable
data class OrderSegmentDto(
    @SerialName("FlightNumber") val flightNumber: String? = null,
    @SerialName("MarketingAirline") val marketingAirline: String? = null,
)

@Serializable
data class OrderPriceDto(
    @SerialName("Currency") val currency: String? = null,
    @SerialName("Items") val items: List<PaxPriceDto> = emptyList(),
    @SerialName("TotalDiscount") val totalDiscount: Double = 0.0,
    @SerialName("BaggagePrice") val baggagePrice: Double = 0.0,
    @SerialName("PaymentFee") val paymentFee: Double = 0.0,
)

@Serializable
data class OrderPaxDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("Type") val type: String? = null,
    @SerialName("Gender") val gender: String? = null,
    @SerialName("FullName") val fullName: String? = null,
    @SerialName("FirstName") val firstName: String? = null,
    @SerialName("LastName") val lastName: String? = null,
    @SerialName("Birthday") val birthday: String? = null,
    @SerialName("DocumentNumber") val documentNumber: String? = null,
    @SerialName("DocumentType") val documentType: String? = null,
)

@Serializable
data class OrderContactDto(
    @SerialName("FullName") val fullName: String? = null,
    @SerialName("Phone") val phone: String? = null,
    @SerialName("Email") val email: String? = null,
)

@Serializable
data class OrderInvoiceDto(
    @SerialName("TaxCountry") val taxCountry: String? = null,
    @SerialName("TaxName") val taxName: String? = null,
    @SerialName("TaxNumber") val taxNumber: String? = null,
    @SerialName("TaxAddress") val taxAddress: String? = null,
    @SerialName("ReceiveBy") val receiveBy: String? = null,
    @SerialName("Email") val email: String? = null,
    @SerialName("FullName") val fullName: String? = null,
    @SerialName("Phone") val phone: String? = null,
    @SerialName("Address") val address: String? = null,
)

@Serializable
data class OrderBagDto(
    @SerialName("DepAirport") val depAirport: String? = null,
    @SerialName("ArrAirport") val arrAirport: String? = null,
    @SerialName("OrderTravellerId") val orderTravellerId: Long = 0,
    @SerialName("Weight") val weight: String? = null,
    @SerialName("Price") val price: Double = 0.0,
)

@Serializable
data class OrderStateDto(
    @SerialName("OrderDate") val orderDate: String? = null,
    @SerialName("TimeLimit") val timeLimit: String? = null,
    @SerialName("SeatStatus") val seatStatus: String? = null,
    @SerialName("PaymentStatus") val paymentStatus: String? = null,
    @SerialName("PaymentMethod") val paymentMethod: String? = null,
    @SerialName("IsTimeoutTimeLimit") val isTimeoutTimeLimit: Boolean = false,
    @SerialName("IsShowPayment") val isShowPayment: Boolean = false,
    @SerialName("IsDisablePayment") val isDisablePayment: Boolean = false,
    @SerialName("PaymentDate") val paymentDate: String? = null,
    @SerialName("ReservationCode") val reservationCode: String? = null,
)

@Module
@InstallIn(SingletonComponent::class)
object BookingModule {
    private const val CREATE_ORDER_TIMEOUT_SECONDS = 90L

    @Provides
    @Singleton
    fun bookingApi(retrofit: Retrofit): BookingApi = retrofit.create(BookingApi::class.java)

    /** Cùng cookie jar + interceptor 401 của client chung, chỉ nới timeout đọc/ghi lên 90 giây. */
    @Provides
    @Singleton
    fun createOrderApi(retrofit: Retrofit, client: OkHttpClient): CreateOrderApi = retrofit.newBuilder()
        .client(
            client.newBuilder()
                .readTimeout(CREATE_ORDER_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .writeTimeout(CREATE_ORDER_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .callTimeout(CREATE_ORDER_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build(),
        )
        .build()
        .create(CreateOrderApi::class.java)
}
