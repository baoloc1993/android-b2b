package com.example.b2b.feature.payment.data

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

/** `order-payment` (`ARCHITECTURE.md §5`) — nhóm `/api/flight/payment/…`, gắn `FLIGHT_BOOKING.View`. */
interface PaymentApi {
    @GET("flight/payment/order-info")
    suspend fun orderInfo(@Query("orderId") orderId: Long): PayOrderDto

    @POST("flight/payment/waiting-hold")
    suspend fun waitingHold(@Body body: OrderIdBody): HoldDto

    @GET("flight/payment/payment-methods")
    suspend fun methods(@Query("orderId") orderId: Long): MethodsDto

    @GET("flight/payment/credit-balance")
    suspend fun creditBalance(): BalanceDto

    @GET("flight/payment/bank-info")
    suspend fun bankInfo(@Query("orderId") orderId: Long): BankInfoDto

    @GET("flight/payment/office-info")
    suspend fun officeInfo(@Query("orderId") orderId: Long): OfficeInfoDto

    @GET("flight/payment/price-exchange")
    suspend fun priceExchange(@Query("orderId") orderId: Long): ExchangeDto

    @POST("flight/payment/process")
    suspend fun process(@Body body: ProcessBody): ProcessDto

    @POST("flight/payment/create-qr-mb")
    suspend fun createQr(@Body body: CreateQrBody): QrDto

    @POST("flight/payment/query-qr-mb")
    suspend fun queryQr(@Body body: QueryQrBody): QrStatusDto
}

// ── order-info (bản riêng của payment) ────────────────────────────────────────

@Serializable
data class PayOrderDto(
    @SerialName("Price") val price: PayPriceDto? = null,
    @SerialName("Passenger") val passengers: List<PayPaxDto> = emptyList(),
    @SerialName("Contact") val contact: PayContactDto? = null,
    @SerialName("Order") val order: PayStateDto? = null,
    // Chỉ để hiển thị (web S16 có thẻ "Chuyến bay của bạn" + "Hành lý mua thêm") — không dùng cho logic.
    @SerialName("Items") val items: List<PayLegDto> = emptyList(),
    @SerialName("Baggages") val baggages: List<PayBagDto> = emptyList(),
)

@Serializable
data class PayLegDto(
    @SerialName("WayIndex") val wayIndex: Int = 1,
    @SerialName("Airline") val airline: String? = null,
    @SerialName("DepAirport") val depAirport: String = "",
    @SerialName("ArrAirport") val arrAirport: String = "",
    @SerialName("DepDateTime") val depDateTime: String? = null,
    @SerialName("ArrDateTime") val arrDateTime: String? = null,
    @SerialName("Cabin") val cabin: String? = null,
    @SerialName("FreeBaggage") val freeBaggage: String? = null,
    @SerialName("CarryOnBaggage") val carryOnBaggage: String? = null,
    @SerialName("Segments") val segments: List<PaySegDto> = emptyList(),
)

@Serializable
data class PaySegDto(@SerialName("FlightNumber") val flightNumber: String? = null)

@Serializable
data class PayBagDto(
    @SerialName("DepAirport") val depAirport: String? = null,
    @SerialName("ArrAirport") val arrAirport: String? = null,
    @SerialName("OrderTravellerId") val orderTravellerId: Long = 0,
    @SerialName("Weight") val weight: String? = null,
    @SerialName("Price") val price: Double = 0.0,
)

@Serializable
data class PayPriceDto(
    @SerialName("Currency") val currency: String? = null,
    @SerialName("Items") val items: List<PayPaxPriceDto> = emptyList(),
    @SerialName("TotalDiscount") val totalDiscount: Double = 0.0,
    @SerialName("BaggagePrice") val baggagePrice: Double = 0.0,
)

@Serializable
data class PayPaxPriceDto(
    @SerialName("PaxType") val paxType: String = "",
    @SerialName("Number") val number: Int = 0,
    @SerialName("BasePrice") val basePrice: Double = 0.0,
    @SerialName("TaxAndFee") val taxAndFee: Double = 0.0,
    @SerialName("ServiceFee") val serviceFee: Double = 0.0,
    @SerialName("Discount") val discount: Double = 0.0,
)

@Serializable
data class PayPaxDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("DocumentNumber") val documentNumber: String? = null,
    @SerialName("Type") val type: String? = null,
    @SerialName("FullName") val fullName: String? = null,
    @SerialName("FirstName") val firstName: String? = null,
    @SerialName("LastName") val lastName: String? = null,
)

@Serializable
data class PayContactDto(
    @SerialName("FullName") val fullName: String? = null,
    @SerialName("Phone") val phone: String? = null,
    @SerialName("Email") val email: String? = null,
)

@Serializable
data class PayStateDto(
    @SerialName("OrderDate") val orderDate: String? = null,
    @SerialName("TimeLimit") val timeLimit: String? = null,
    @SerialName("SeatStatus") val seatStatus: String? = null,
    @SerialName("PaymentStatus") val paymentStatus: String? = null,
    @SerialName("IsTimeoutTimeLimit") val isTimeoutTimeLimit: Boolean = false,
    @SerialName("IsShowPayment") val isShowPayment: Boolean = false,
    @SerialName("IsDisablePayment") val isDisablePayment: Boolean = false,
)

// ── thanh toán ───────────────────────────────────────────────────────────────

@Serializable
data class OrderIdBody(@SerialName("OrderId") val orderId: String)

@Serializable
data class HoldDto(@SerialName("Status") val status: String? = null, @SerialName("TimeLimit") val timeLimit: String? = null)

@Serializable
data class MethodsDto(@SerialName("Items") val items: List<MethodDto> = emptyList())

@Serializable
data class MethodDto(
    @SerialName("Id") val id: String = "",
    @SerialName("TotalPrice") val totalPrice: Double = 0.0,
    @SerialName("FeePayment") val feePayment: Double = 0.0,
    @SerialName("TotalPayment") val totalPayment: Double = 0.0,
    @SerialName("CurrencyOrder") val currency: String? = null,
    @SerialName("IsMultiFee") val isMultiFee: Boolean = false,
)

@Serializable
data class BalanceDto(@SerialName("balance") val balance: Double = 0.0, @SerialName("currency") val currency: String? = null)

@Serializable
data class BankInfoDto(@SerialName("Items") val items: List<BankGroupDto> = emptyList())

@Serializable
data class BankGroupDto(@SerialName("Currency") val currency: String? = null, @SerialName("Banks") val banks: List<BankDto> = emptyList())

@Serializable
data class BankDto(
    @SerialName("BankCode") val bankCode: String? = null,
    @SerialName("BankName") val bankName: String? = null,
    @SerialName("BankBranch") val bankBranch: String? = null,
    @SerialName("AccountName") val accountName: String? = null,
    @SerialName("AccountNumber") val accountNumber: String? = null,
    @SerialName("QRCode") val qrCode: String? = null,
    @SerialName("Priority") val priority: Int? = null,
)

@Serializable
data class OfficeInfoDto(@SerialName("Items") val items: List<OfficeDto> = emptyList())

@Serializable
data class OfficeDto(
    @SerialName("Name") val name: String? = null,
    @SerialName("Address") val address: String? = null,
    @SerialName("Hotline") val hotline: String? = null,
    @SerialName("GoogleMap") val googleMap: String? = null,
    @SerialName("Priority") val priority: Int? = null,
)

@Serializable
data class ExchangeDto(@SerialName("Items") val items: List<ExchangeItemDto> = emptyList())

@Serializable
data class ExchangeItemDto(
    @SerialName("Currency") val currency: String = "",
    @SerialName("Name") val name: String? = null,
    @SerialName("Total") val total: Double = 0.0,
    @SerialName("IsActive") val isActive: Boolean = false,
)

@Serializable
data class ProcessBody(
    @SerialName("OrderId") val orderId: String,
    @SerialName("PaymentMethod") val paymentMethod: String,
    @SerialName("TotalPrice") val totalPrice: Double,
    @SerialName("FeePayment") val feePayment: Double,
    @SerialName("Currency") val currency: String,
    @SerialName("FeeType") val feeType: String,
    @SerialName("ReturnUrl") val returnUrl: String,
    @SerialName("PaymentLink") val paymentLink: String,
)

@Serializable
data class ProcessDto(
    @SerialName("RedirectUrl") val redirectUrl: String? = null,
    @SerialName("IsDirectConfirmation") val isDirectConfirmation: Boolean = false
)

@Serializable
data class CreateQrBody(
    @SerialName("OrderId") val orderId: String,
    @SerialName("Amount") val amount: Double,
    @SerialName("Fee") val fee: Double
)

@Serializable
data class QrDto(
    @SerialName("QRUrl") val qrUrl: String? = null,
    @SerialName("OrderReference") val orderReference: String? = null,
    @SerialName("ExpireTime") val expireTime: Int? = null,
)

@Serializable
data class QueryQrBody(@SerialName("OrderReference") val orderReference: String, @SerialName("OrderId") val orderId: String)

@Serializable
data class QrStatusDto(@SerialName("Status") val status: String? = null)

@Module
@InstallIn(SingletonComponent::class)
object PaymentModule {
    @Provides
    @Singleton
    fun paymentApi(retrofit: Retrofit): PaymentApi = retrofit.create(PaymentApi::class.java)
}
