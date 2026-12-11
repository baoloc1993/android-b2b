package com.example.b2b.feature.flightsearch.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Snapshot `GetSessionResult` sau khi giải nén (theo phản hồi của BE). Tiền **chỉ** đọc
 * field số; field tiền dạng chuỗi (N0 theo culture server) cố tình không khai (DECISIONS 2026-09-30).
 */
@Serializable
data class SessionResultDto(
    @SerialName("Status") val status: String? = null,
    @SerialName("IsPastDate") val isPastDate: Boolean = false,
    @SerialName("IsNotFound") val isNotFound: Boolean = false,
    @SerialName("TimeOut") val timeOut: Int = 0,
    @SerialName("BlockItems") val blockItems: Map<String, List<FlightItemDto>>? = null,
    @SerialName("Prices") val prices: List<FareOptionDto>? = null,
)

@Serializable
data class FlightItemDto(
    @SerialName("Service") val service: String? = null,
    @SerialName("Id") val id: String? = null,
    @SerialName("IsLBR") val isLbr: Boolean = false,
    @SerialName("IsYTH") val isYth: Boolean = false,
    @SerialName("IsVFR") val isVfr: Boolean = false,
    @SerialName("IsBlock") val isBlock: Boolean = false,
    @SerialName("PriceType") val priceType: String? = null,
    @SerialName("TicketTag") val ticketTag: String? = null,
    @SerialName("DepAirport") val depAirport: String? = null,
    @SerialName("ArrAirport") val arrAirport: String? = null,
    @SerialName("NextDay") val nextDay: String? = null,
    @SerialName("ElapsedTimeValue") val elapsedTimeValue: Int = 0,
    @SerialName("DepCityName") val depCityName: String? = null,
    @SerialName("ArrCityName") val arrCityName: String? = null,
    @SerialName("DepTime") val depTime: String? = null,
    @SerialName("DepDate") val depDate: String? = null,
    @SerialName("ArrTime") val arrTime: String? = null,
    @SerialName("ArrDate") val arrDate: String? = null,
    @SerialName("MarketingAirline") val marketingAirline: String? = null,
    @SerialName("MarketingAirlineName") val marketingAirlineName: String? = null,
    @SerialName("OperatingAirlineName") val operatingAirlineName: String? = null,
    @SerialName("IsOperatedBy") val isOperatedBy: Boolean = false,
    @SerialName("FlightNumber") val flightNumber: String? = null,
    @SerialName("CarryOnBaggage") val carryOnBaggage: String? = null,
    @SerialName("FreeBaggage") val freeBaggage: String? = null,
    @SerialName("NumberStop") val numberStop: Int = 0,
    @SerialName("Segments") val segments: List<SegmentDto>? = null,
    /** Mảng mức giá đầy đủ — DTO web khai `string` là sai (spec §3.3). */
    @SerialName("Prices") val prices: List<FareQuoteDto>? = null,
)

@Serializable
data class SegmentDto(
    @SerialName("DepAirport") val depAirport: String? = null,
    @SerialName("ArrAirport") val arrAirport: String? = null,
    @SerialName("DepCityName") val depCityName: String? = null,
    @SerialName("ArrCityName") val arrCityName: String? = null,
    @SerialName("DepAirportName") val depAirportName: String? = null,
    @SerialName("ArrAirportName") val arrAirportName: String? = null,
    @SerialName("DepTime") val depTime: String? = null,
    @SerialName("ArrTime") val arrTime: String? = null,
    @SerialName("DepTerminal") val depTerminal: String? = null,
    @SerialName("ArrTerminal") val arrTerminal: String? = null,
    @SerialName("FlightNumber") val flightNumber: String? = null,
    @SerialName("MarketingAirlineName") val marketingAirlineName: String? = null,
    @SerialName("OperatingAirlineName") val operatingAirlineName: String? = null,
    @SerialName("AirEquipType") val airEquipType: String? = null,
    @SerialName("ElapsedTime") val elapsedTime: Int = 0,
    @SerialName("TimeChange") val timeChange: Int = 0,
)

@Serializable
data class FareQuoteDto(
    @SerialName("PriceId") val priceId: Int = 1,
    @SerialName("IsValidBook") val isValidBook: Boolean = true,
    @SerialName("IsBestPrice") val isBestPrice: Boolean = false,
    @SerialName("TotalPrice") val totalPrice: Double = 0.0,
    @SerialName("TotalBasePrice") val totalBasePrice: Double = 0.0,
    @SerialName("PricePerPaxValue") val pricePerPaxValue: Double = 0.0,
    @SerialName("SeatsAvailable") val seatsAvailable: JsonElement? = null,
    @SerialName("IsShowSeatsAvailable") val isShowSeatsAvailable: Boolean = false,
    @SerialName("CarryOnBaggages") val carryOnBaggages: String? = null,
    @SerialName("FreeBaggages") val freeBaggages: String? = null,
    @SerialName("FareBasis") val fareBasis: String? = null,
    @SerialName("TicketClass") val ticketClass: String? = null,
    @SerialName("TicketClassName") val ticketClassName: String? = null,
    @SerialName("Cabin") val cabin: String? = null,
)

@Serializable
data class RelatePriceDto(
    @SerialName("PriceId") val priceId: Int = 1,
    @SerialName("PricePerPaxValue") val pricePerPaxValue: Double = 0.0,
    @SerialName("TotalPrice") val totalPrice: Double = 0.0,
    @SerialName("IsBestPrice") val isBestPrice: Boolean = false,
    @SerialName("IsValidBook") val isValidBook: Boolean = true,
)

@Serializable
data class IdRelateDto(@SerialName("Id") val id: String? = null, @SerialName("Price") val price: RelatePriceDto? = null)

@Serializable
data class FareOptionDto(
    @SerialName("Id") val id: String? = null,
    @SerialName("IdRelates") val idRelates: List<IdRelateDto>? = null,
    @SerialName("Price") val price: FareQuoteDto? = null,
    @SerialName("Prices") val prices: List<FareQuoteDto>? = null,
)

@Serializable
data class FareRuleRowDto(
    @SerialName("Type") val type: String? = null,
    @SerialName("Window") val window: String? = null,
    @SerialName("IsAllow") val isAllow: Int = 2,
    /** Số, hoặc chuỗi `"NaN"` khi phí chưa xác định. */
    @SerialName("Fee") val fee: JsonElement? = null,
    @SerialName("Currency") val currency: String? = null,
)

@Serializable
data class FareRuleDto(
    @SerialName("ServiceFeeChange") val serviceFeeChange: Double = 0.0,
    @SerialName("ServiceFeeCancel") val serviceFeeCancel: Double = 0.0,
    @SerialName("Currency") val currency: String? = null,
    @SerialName("Rules") val rules: List<FareRuleRowDto>? = null,
)
