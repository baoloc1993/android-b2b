package com.example.b2b.feature.order.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Vòng 4 — `order-mgmt`, `booking-mgmt`, `reservations`, `ticketing` (`ARCHITECTURE.md §5`).
 * Chỉ **đọc** + một lệnh ghi `issue-ticket` (DECISIONS 2026-10-01). Mọi lệnh ghi khác của `flight/order/...` không khai ở đây.
 */
interface OrderApi {
    @GET("flight/order/list")
    suspend fun list(
        @Query("Status") status: String?,
        @Query("DateFrom") dateFrom: String?,
        @Query("DateTo") dateTo: String?,
        @Query("Page") page: Int,
        @Query("PageSize") pageSize: Int,
    ): OrderListDto

    @GET("flight/order/search")
    suspend fun search(@Query("Keyword") keyword: String, @Query("TopItem") top: Int = 20): OrderSearchDto

    @GET("flight/order/{id}")
    suspend fun general(@Path("id") id: Long): OrderGeneralDto

    @GET("flight/order/{id}/itinerary")
    suspend fun itinerary(@Path("id") id: Long): ItineraryDto

    @GET("flight/order/{id}/passengers")
    suspend fun passengers(@Path("id") id: Long): ItemsDto<OrderPassengerDto>

    @GET("flight/order/{id}/services")
    suspend fun services(@Path("id") id: Long): ServicesDto

    @GET("flight/order/{id}/contact")
    suspend fun contact(@Path("id") id: Long): ContactDto

    @GET("flight/order/{id}/price-breakdown")
    suspend fun price(@Path("id") id: Long): PriceBreakdownDto

    @GET("flight/order/{id}/payments")
    suspend fun payments(@Path("id") id: Long): ItemsDto<OrderPaymentDto>

    @GET("flight/order/{id}/booking-content")
    suspend fun bookingContent(@Path("id") id: Long): ItemsDto<BookingContentDto>

    @GET("flight/booking-management/list")
    suspend fun bookingList(
        @Query("DateFrom") dateFrom: String?,
        @Query("DateTo") dateTo: String?,
        @Query("Status") status: String?,
        @Query("OrderId") orderId: Long?,
        @Query("Page") page: Int,
        @Query("PageSize") pageSize: Int,
    ): BookingListDto

    @GET("flight/booking-management/status-options")
    suspend fun pnrStatusOptions(): ItemsDto<CodeNameDto>

    @GET("flight/booking-management/{orderId}/{pnr}")
    suspend fun bookingDetail(@Path("orderId") orderId: Long, @Path("pnr") pnr: String): BookingDetailDto

    @GET("flight/booking-management/{orderId}/{pnr}/transactions")
    suspend fun bookingTransactions(@Path("orderId") orderId: Long, @Path("pnr") pnr: String): ItemsDto<TransactionDto>

    @GET("flight/booking-management/{orderId}/{pnr}/history")
    suspend fun bookingHistory(@Path("orderId") orderId: Long, @Path("pnr") pnr: String): ItemsDto<HistoryDto>

    @GET("flight/booking/reservations")
    suspend fun reservations(
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int,
        @Query("status") status: String = "all",
    ): ReservationsDto

    @POST("flight/ticket/issue-ticket")
    suspend fun issueTicket(@Body body: IssueBody): IssueResultDto

    @POST("flight/ticket/retrieve-pnr")
    suspend fun retrievePnr(@Body body: RetrieveBody): RetrievePnrDto
}

@Serializable
data class ItemsDto<T>(@SerialName("Items") val items: List<T> = emptyList())

@Serializable
data class CodeNameDto(@SerialName("Code") val code: String? = null, @SerialName("Name") val name: String? = null)

@Serializable
data class StatusTabDto(
    @SerialName("Code") val code: String? = null,
    @SerialName("Name") val name: String? = null,
    @SerialName("CssClass") val cssClass: String? = null,
)

@Serializable
data class OrderListDto(
    @SerialName("Items") val items: List<OrderRowDto> = emptyList(),
    @SerialName("Total") val total: Int = 0,
    @SerialName("Page") val page: Int = 1,
    @SerialName("PageSize") val pageSize: Int = 20,
    @SerialName("Statuses") val statuses: List<StatusTabDto> = emptyList(),
)

/** Dòng chung cho `list` và `search` — `search` thiếu `TotalPaid` / `Remain` (để 0). */
@Serializable
data class OrderRowDto(
    @SerialName("OrderCode") val orderCode: String? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("StatusName") val statusName: String? = null,
    @SerialName("TotalPrice") val totalPrice: Double = 0.0,
    @SerialName("TotalPaid") val totalPaid: Double = 0.0,
    @SerialName("Remain") val remain: Double = 0.0,
    @SerialName("CustomerName") val customerName: String? = null,
    @SerialName("Airlines") val airlines: String? = null,
    @SerialName("Route") val route: String? = null,
    @SerialName("Currency") val currency: String? = null,
    @SerialName("ProcessName") val processName: String? = null,
    @SerialName("OrderDate") val orderDate: String? = null,
)

@Serializable
data class OrderSearchDto(@SerialName("Items") val items: List<OrderRowDto> = emptyList())

@Serializable
data class OrderGeneralDto(
    @SerialName("OrderCode") val orderCode: String? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("SeatHoldStatus") val seatHoldStatus: String? = null,
    @SerialName("BookedAt") val bookedAt: String? = null,
    @SerialName("Deadline") val deadline: String? = null,
    @SerialName("CustomerName") val customerName: String? = null,
    @SerialName("BookedBy") val bookedBy: String? = null,
    @SerialName("HandledBy") val handledBy: String? = null,
    @SerialName("AssignName") val assignName: String? = null,
)

@Serializable
data class ItineraryDto(@SerialName("Segments") val segments: List<SegmentDto> = emptyList())

@Serializable
data class SegmentDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("AirlineCode") val airlineCode: String? = null,
    @SerialName("FlightNumber") val flightNumber: String? = null,
    @SerialName("DepAirport") val depAirport: String? = null,
    @SerialName("DepDateTime") val depDateTime: String? = null,
    @SerialName("DepTerminal") val depTerminal: String? = null,
    @SerialName("ArrAirport") val arrAirport: String? = null,
    @SerialName("ArrDateTime") val arrDateTime: String? = null,
    @SerialName("ArrTerminal") val arrTerminal: String? = null,
    @SerialName("TicketClass") val ticketClass: String? = null,
    @SerialName("Cabin") val cabin: String? = null,
)

@Serializable
data class OrderPassengerDto(
    @SerialName("Index") val index: Int = 0,
    @SerialName("Type") val type: String? = null,
    @SerialName("Gender") val gender: String? = null,
    @SerialName("LastName") val lastName: String? = null,
    @SerialName("FirstName") val firstName: String? = null,
    @SerialName("Birthday") val birthday: String? = null,
    @SerialName("Nationality") val nationality: String? = null,
    @SerialName("DocumentType") val documentType: String? = null,
    @SerialName("DocumentNumber") val documentNumber: String? = null,
    @SerialName("DocumentExpired") val documentExpired: String? = null,
    @SerialName("IsActive") val isActive: Boolean = true,
)

@Serializable
data class ServicesDto(
    @SerialName("Items") val items: List<ServiceDto> = emptyList(),
    @SerialName("AddonTypes") val addonTypes: List<CodeNameDto> = emptyList(),
)

@Serializable
data class ServiceDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("TravellerName") val travellerName: String? = null,
    @SerialName("AddonType") val addonType: String? = null,
    @SerialName("Detail") val detail: String? = null,
    @SerialName("Price") val price: Double = 0.0,
    @SerialName("CurrencyOrigin") val currencyOrigin: String? = null,
)

@Serializable
data class ContactDto(
    @SerialName("FullName") val fullName: String? = null,
    @SerialName("DialCode") val dialCode: String? = null,
    @SerialName("Phone") val phone: String? = null,
    @SerialName("Phone2") val phone2: String? = null,
    @SerialName("Email") val email: String? = null,
)

@Serializable
data class PriceBreakdownDto(
    @SerialName("TicketPrice") val ticketPrice: Double = 0.0,
    @SerialName("TaxAndFee") val taxAndFee: Double = 0.0,
    @SerialName("AddonPrice") val addonPrice: Double = 0.0,
    @SerialName("PromoAmount") val promoAmount: Double = 0.0,
    @SerialName("TotalPrice") val totalPrice: Double = 0.0,
    @SerialName("Currency") val currency: String? = null,
)

@Serializable
data class OrderPaymentDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("MethodName") val methodName: String? = null,
    @SerialName("BankName") val bankName: String? = null,
    @SerialName("AmountOrigin") val amountOrigin: Double = 0.0,
    @SerialName("FeeOrigin") val feeOrigin: Double = 0.0,
    @SerialName("TotalOrigin") val totalOrigin: Double = 0.0,
    @SerialName("CurrencyOrigin") val currencyOrigin: String? = null,
    @SerialName("UserName") val userName: String? = null,
    @SerialName("TimeUpdate") val timeUpdate: String? = null,
)

@Serializable
data class BookingContentDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("WayType") val wayType: String? = null,
    @SerialName("PNRNumber") val pnrNumber: String? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("TotalPrice") val totalPrice: Double = 0.0,
    @SerialName("Currency") val currency: String? = null,
    @SerialName("IssuedBy") val issuedBy: String? = null,
)

@Serializable
data class BookingListDto(
    @SerialName("Items") val items: List<BookingRowDto> = emptyList(),
    @SerialName("Total") val total: Int = 0,
    @SerialName("Page") val page: Int = 1,
    @SerialName("PageSize") val pageSize: Int = 20,
)

@Serializable
data class BookingRowDto(
    @SerialName("BookingCode") val bookingCode: String? = null,
    @SerialName("OrderId") val orderId: Long = 0,
    @SerialName("TimePurchase") val timePurchase: String? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("Amount") val amount: Double = 0.0,
    @SerialName("Currency") val currency: String? = null,
    @SerialName("System") val system: String? = null,
    @SerialName("ListFlight") val listFlight: List<BookingFlightDto> = emptyList(),
)

@Serializable
data class BookingFlightDto(
    @SerialName("DepAirport") val depAirport: String? = null,
    @SerialName("ArrAirport") val arrAirport: String? = null,
    @SerialName("DepDateTime") val depDateTime: String? = null,
    @SerialName("AirlineCode") val airlineCode: String? = null,
    @SerialName("FlightNumber") val flightNumber: String? = null,
)

@Serializable
data class BookingDetailDto(
    @SerialName("OrderId") val orderId: Long = 0,
    @SerialName("Status") val status: String? = null,
    @SerialName("System") val system: String? = null,
    @SerialName("BookingCode") val bookingCode: String? = null,
    @SerialName("BookingImage") val bookingImage: String? = null,
    @SerialName("TimePurchase") val timePurchase: String? = null,
    @SerialName("Issued") val issued: String? = null,
    @SerialName("IssuedBy") val issuedBy: String? = null,
    @SerialName("TimeIssued") val timeIssued: String? = null,
    @SerialName("TicketTotal") val ticketTotal: Int? = null,
    @SerialName("TotalPrice") val totalPrice: AmountDto? = null,
    @SerialName("FlightFare") val flightFare: FlightFareDto? = null,
    @SerialName("ListPassenger") val passengers: List<BmPassengerDto> = emptyList(),
    @SerialName("ContactInfo") val contact: BmContactDto? = null,
    @SerialName("StatusList") val statusList: List<BmStatusDto> = emptyList(),
    /** Mã đại lý — khối "Đối tác" của web (`AgentContactCard`). */
    @SerialName("Agency") val agency: String? = null,
)

@Serializable
data class AmountDto(@SerialName("Amount") val amount: Double = 0.0, @SerialName("Currency") val currency: String? = null)

@Serializable
data class FlightFareDto(@SerialName("FareInfo") val fareInfo: FareInfoDto? = null)

@Serializable
data class FareInfoDto(
    @SerialName("ListFarePax") val farePax: List<FarePaxDto> = emptyList(),
    @SerialName("ListFlight") val flights: List<BmFlightDto> = emptyList(),
    @SerialName("TotalBasePrice") val totalBasePrice: Double = 0.0,
    @SerialName("TotalTaxAndFee") val totalTaxAndFee: Double = 0.0,
    @SerialName("TotalPrice") val totalPrice: Double = 0.0,
)

@Serializable
data class FarePaxDto(
    @SerialName("PaxType") val paxType: String? = null,
    @SerialName("Number") val number: Int = 0,
    @SerialName("TotalPrice") val totalPrice: Double = 0.0,
    @SerialName("BasePrice") val basePrice: Double = 0.0,
    @SerialName("TaxAndFee") val taxAndFee: Double = 0.0,
    @SerialName("ListFareInfo") val fareInfo: List<FareSegmentDto> = emptyList(),
)

/** Hạng chỗ từng chặng — ô "Hạng chỗ" của web (`FlightInfoCard`). */
@Serializable
data class FareSegmentDto(@SerialName("Cabin") val cabin: String? = null)

@Serializable
data class BmFlightDto(
    @SerialName("Leg") val leg: Int = 0,
    @SerialName("Airline") val airline: String? = null,
    @SerialName("DepAirport") val depAirport: String? = null,
    @SerialName("ArrAirport") val arrAirport: String? = null,
    @SerialName("DepDateTime") val depDateTime: String? = null,
    @SerialName("ArrDateTime") val arrDateTime: String? = null,
    @SerialName("StopNumber") val stopNumber: Int = 0,
    @SerialName("ElapsedTime") val elapsedTime: Int = 0,
    @SerialName("FlightNumber") val flightNumber: String? = null,
)

@Serializable
data class BmPassengerDto(
    @SerialName("Index") val index: Int = 0,
    @SerialName("Type") val type: String? = null,
    @SerialName("Gender") val gender: String? = null,
    @SerialName("FirstName") val firstName: String? = null,
    @SerialName("LastName") val lastName: String? = null,
    @SerialName("Birthday") val birthday: String? = null,
    @SerialName("DocumentInfo") val document: BmDocumentDto? = null,
    @SerialName("ListBaggage") val baggage: List<BmBaggageDto> = emptyList(),
)

/** "Căn cước / giấy tờ", "Quốc tịch", "Ngày hết hạn" của web (`PassengerCard`). */
@Serializable
data class BmDocumentDto(
    @SerialName("DocumentType") val type: String? = null,
    @SerialName("DocumentNumber") val number: String? = null,
    @SerialName("DocumentExpired") val expired: String? = null,
    @SerialName("DocumentCountry") val country: String? = null,
    @SerialName("Nationality") val nationality: String? = null,
)

@Serializable
data class BmBaggageDto(@SerialName("Type") val type: String? = null, @SerialName("Value") val value: String? = null)

@Serializable
data class BmContactDto(
    @SerialName("FullName") val fullName: String? = null,
    @SerialName("Phone") val phone: String? = null,
    @SerialName("Email") val email: String? = null,
)

@Serializable
data class BmStatusDto(@SerialName("Status") val status: String? = null, @SerialName("StatusText") val statusText: String? = null)

@Serializable
data class TransactionDto(
    @SerialName("Type") val type: String? = null,
    @SerialName("Id") val id: Long = 0,
    @SerialName("MethodName") val methodName: String? = null,
    @SerialName("AmountOrigin") val amountOrigin: Double = 0.0,
    @SerialName("CurrencyOrigin") val currencyOrigin: String? = null,
    @SerialName("UserName") val userName: String? = null,
    @SerialName("TimeUpdate") val timeUpdate: String? = null,
)

@Serializable
data class HistoryDto(
    @SerialName("LogId") val logId: Long = 0,
    @SerialName("Status") val status: String? = null,
    @SerialName("NewStatus") val newStatus: String? = null,
    @SerialName("CreatedAt") val createdAt: String? = null,
    @SerialName("ChangedBy") val changedBy: String? = null,
)

/** `reservations` — **camelCase** (`ARCHITECTURE.md §5`). */
@Serializable
data class ReservationsDto(
    val items: List<ReservationDto> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    val pageSize: Int = 50,
)

@Serializable
data class ReservationDto(
    val orderId: Long = 0,
    val airline: String? = null,
    val flightNumber: String? = null,
    val depAirport: String? = null,
    val arrAirport: String? = null,
    val depDateTime: String? = null,
    val arrDateTime: String? = null,
    val totalPrice: Double = 0.0,
    val currency: String? = null,
)

@Serializable
data class IssueBody(@SerialName("OrderId") val orderId: Long)

@Serializable
data class IssueResultDto(@SerialName("Status") val status: String? = null, @SerialName("Message") val message: String? = null)

@Serializable
data class RetrieveBody(@SerialName("OrderId") val orderId: Long, @SerialName("OrderContentId") val orderContentId: Long)

@Serializable
data class RetrievePnrDto(
    @SerialName("PNRNumber") val pnrNumber: String? = null,
    @SerialName("HasScheduleChange") val hasScheduleChange: Boolean = false,
    @SerialName("Old") val old: PnrSnapshotDto? = null,
    @SerialName("New") val new: PnrSnapshotDto? = null,
)

@Serializable
data class PnrSnapshotDto(@SerialName("TimeLimit") val timeLimit: String? = null, @SerialName("Booking") val booking: String? = null)
