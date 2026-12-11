package com.example.b2b.feature.flightsearch

import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.Base64
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.ApiJson
import com.example.b2b.feature.flightsearch.data.AirportSuggestDto
import com.example.b2b.feature.flightsearch.data.FareRuleDto
import com.example.b2b.feature.flightsearch.data.FlightSearchRepository
import com.example.b2b.feature.flightsearch.data.PollResult
import com.example.b2b.feature.flightsearch.domain.FareRules
import com.example.b2b.feature.flightsearch.domain.FilterBounds
import com.example.b2b.feature.flightsearch.domain.Filters
import com.example.b2b.feature.flightsearch.domain.FloatRange
import com.example.b2b.feature.flightsearch.domain.PaxRules
import com.example.b2b.feature.flightsearch.domain.PollStop
import com.example.b2b.feature.flightsearch.domain.ResultSnapshot
import com.example.b2b.feature.flightsearch.domain.RoundTrip
import com.example.b2b.feature.flightsearch.domain.RuleKind
import com.example.b2b.feature.flightsearch.domain.RuleState
import com.example.b2b.feature.flightsearch.domain.SearchQuery
import com.example.b2b.feature.flightsearch.domain.SearchValidation
import com.example.b2b.feature.flightsearch.domain.SessionPoller
import com.example.b2b.feature.flightsearch.domain.SortKey
import com.example.b2b.feature.flightsearch.domain.Sorting
import com.example.b2b.feature.flightsearch.domain.TicketType

class FlightSearchLogicTest {
    private val snapshotJson = """
        {"Status":"done","IsPastDate":false,"IsNotFound":false,"TimeOut":600,
         "BlockItems":{
          "1":[
            {"Id":"1A-1","MarketingAirline":"VN","MarketingAirlineName":"Vietnam Airlines","FlightNumber":"VN213","DepAirport":"HAN","ArrAirport":"SGN",
             "DepTime":"06:00","ArrTime":"08:10","DepDate":"2026-10-03","ElapsedTimeValue":130,"NumberStop":0,"PriceType":"NORMAL",
             "Prices":[{"PriceId":7,"PricePerPaxValue":1500000.0,"TotalPrice":1500000.0,"Cabin":"Y","IsValidBook":true,"SeatsAvailable":"4","IsShowSeatsAvailable":true}]},
            {"Id":"VJ-2","MarketingAirline":"VJ","MarketingAirlineName":"Vietjet","FlightNumber":"VJ121","DepAirport":"HAN","ArrAirport":"SGN",
             "DepTime":"09:00","ArrTime":"13:00","DepDate":"2026-10-03","ElapsedTimeValue":240,"NumberStop":1,"PriceType":"LBR","IsLBR":true,
             "Prices":[{"PriceId":3,"PricePerPaxValue":900000,"TotalPrice":900000,"Cabin":"ECO","IsValidBook":false}]}
          ],
          "2":[
            {"Id":"1A-1","MarketingAirline":"VN","FlightNumber":"VN220","DepAirport":"SGN","ArrAirport":"HAN","DepTime":"18:00","ArrTime":"20:10","ElapsedTimeValue":130,
             "Prices":[{"PriceId":1,"PricePerPaxValue":1400000,"Cabin":"Y"},{"PriceId":2,"PricePerPaxValue":2000000,"Cabin":"C"}]},
            {"Id":"1A-9","MarketingAirline":"VN","FlightNumber":"VN230","DepAirport":"SGN","ArrAirport":"HAN","DepTime":"20:00","ArrTime":"22:10","ElapsedTimeValue":130,
             "Prices":[{"PriceId":1,"PricePerPaxValue":1300000,"Cabin":"Y"}]}
          ]},
         "Prices":[{"Id":"1A-1","IdRelates":[{"Id":"1A-1","Price":{"PriceId":2,"PricePerPaxValue":1800000,"TotalPrice":1800000}}]}]}
    """.trimIndent()

    private fun gzipBase64(text: String): String {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(text.toByteArray()) }
        return Base64.getEncoder().encodeToString(out.toByteArray())
    }

    private fun snapshot(): ResultSnapshot {
        val body = "\"" + gzipBase64(snapshotJson) + "\""
        return (FlightSearchRepository.decode(body) as PollResult.Ready).snapshot
    }

    @Test fun decodesWaitingAndGzipBase64() {
        assertEquals(PollResult.Waiting, FlightSearchRepository.decode("\"waiting\""))
        val s = snapshot()
        assertTrue(s.isDone)
        assertEquals(2, s.outbound.size)
        assertEquals(1_500_000.0, s.outbound[0].pricePerPax, 0.0)
        // SeatsAvailable dạng chuỗi vẫn đọc được.
        assertEquals(4, s.outbound[0].price?.seats)
    }

    @Test(expected = ApiException.Server::class)
    fun garbageBodyIsServerError() {
        FlightSearchRepository.decode("\"not-base64-@@\"")
    }

    @Test fun expiredOnlyWhenDone() {
        val searching = snapshot().copy(status = com.example.b2b.feature.flightsearch.domain.SessionStatus.SEARCHING, timeOut = 0)
        assertFalse(searching.isExpired)
        assertTrue(snapshot().copy(timeOut = 0).isExpired)
    }

    @Test fun roundTripPairsAndPricesInboundFromSelectedOutbound() {
        val s = snapshot()
        // Chuyến đi VJ-2 không ghép được chuyến về nào → bị loại khi done.
        assertEquals(listOf("1A-1"), RoundTrip.outboundList(s).map { it.id })
        val inbound = RoundTrip.inboundList(s, s.outbound[0])
        assertEquals(listOf("1A-1"), inbound.map { it.id })
        // Thẻ hiện giá IdRelates, hạng vé vẫn là của chặng về.
        assertEquals(1_800_000.0, inbound[0].pricePerPax, 0.0)
        assertEquals(1, inbound[0].price?.priceId)
        assertFalse(inbound[0].pairPriced)
    }

    @Test fun sortingAndMinPrice() {
        val list = snapshot().outbound
        assertEquals(listOf("1A-1", "VJ-2"), Sorting.sort(list, SortKey.RECOMMENDED).map { it.id })
        assertEquals(listOf("VJ-2", "1A-1"), Sorting.sort(list, SortKey.CHEAPEST).map { it.id })
        assertEquals(1_500_000.0, Sorting.minPrice(list, SortKey.DIRECT), 0.0)
        assertEquals(900_000.0, Sorting.minPrice(list, SortKey.CHEAPEST), 0.0)
    }

    @Test fun filtersStopsAndTicketType() {
        val list = snapshot().outbound
        assertEquals(listOf("1A-1"), Filters(stops = setOf(0)).apply(list).map { it.id })
        assertEquals(listOf("VJ-2"), Filters(ticketTypes = setOf("Vé lao động")).apply(list).map { it.id })
        assertEquals(1, Filters(stops = setOf(0), airlines = setOf("VN")).activeCount - 1)
    }

    /** Báo cáo test 2026-10-01 A-02: poll xong khi đang ở S12 → quay lại S10 vẫn giữ hãng đã tick. */
    @Test fun filtersSurviveBoundsRefresh() {
        val list = snapshot().outbound
        val b = FilterBounds.of(list)
        val f = Filters(airlines = setOf("VJ", "QH"), stops = setOf(0, 9), price = FloatRange(b.price.start, b.price.end))
        val kept = f.clampTo(b)
        assertEquals(setOf("VJ"), kept.airlines)
        assertEquals(setOf(0), kept.stops)
        assertEquals(f.price, kept.price)
        // Khoảng giá lệch ra ngoài giới hạn mới → bỏ (trọn giới hạn), không giữ số cũ.
        assertEquals(null, f.copy(price = FloatRange(b.price.start - 1f, b.price.end)).clampTo(b).price)
    }

    @Test fun paxLimits() {
        var q = SearchQuery.default(LocalDate.of(2026, 9, 30)).copy(adult = 2, infant = 2)
        q = PaxRules.removeAdult(q)
        assertEquals(1, q.adult)
        assertEquals(1, q.infant)
        assertFalse(PaxRules.canAddInfant(q))
        q = q.copy(adult = 5, child = 4)
        assertFalse(PaxRules.canAddAdult(q))
        assertFalse(PaxRules.canAddChild(q))
        // Hạng cuối không bỏ được.
        assertEquals(q.cabins, PaxRules.toggleCabin(q, q.cabins.single()).cabins)
    }

    @Test fun validationAndRequest() {
        val today = LocalDate.of(2026, 9, 30)
        val q = SearchQuery.default(today)
        assertNull(SearchValidation.validate(q, today))
        assertEquals(SearchValidation.SAME_PLACE, SearchValidation.validate(q.copy(toCode = "HAN"), today))
        assertEquals(SearchValidation.MISSING_PLACE, SearchValidation.validate(q.copy(fromCode = null), today))
        val req = q.copy(ticketTypes = listOf(TicketType.BLOCK, TicketType.LABOR)).toRequest()
        assertEquals("RT", req.tripType)
        assertEquals("LBR;BLOCK", req.priceTypes)
        assertEquals("Y", req.cabin)
        assertEquals("TYO", req.items[1].depAirport)
        assertEquals("2026-10-03", req.items[0].date)
        assertEquals("1 người lớn, Phổ thông", q.paxSummary)
    }

    @Test fun departChangeKeepsTripLength() {
        val q = SearchQuery.default(LocalDate.of(2026, 9, 30)) // đi 03/10, về 07/10
        assertEquals("2026-10-07", q.withDepart(LocalDate.of(2026, 10, 5)).returnDate)
        assertEquals("2026-10-12", q.withDepart(LocalDate.of(2026, 10, 8)).returnDate)
    }

    @Test fun pollerStopsAfterDonePlusTwo() = runTest {
        var calls = 0
        val done = snapshot()
        val p =
            SessionPoller(fetch = {
                calls++
                if (calls < 2) PollResult.Waiting else PollResult.Ready(done)
            }, now = { testScheduler.currentTime })
        assertEquals(PollStop.DONE, p.run { })
        assertEquals(4, calls)
    }

    @Test fun pollerNetworkAndTimeout() = runTest {
        val net = SessionPoller(fetch = { throw ApiException.Network() }, now = { testScheduler.currentTime })
        assertEquals(PollStop.NETWORK, net.run { })
        val slow = SessionPoller(fetch = { PollResult.Waiting }, now = { testScheduler.currentTime })
        assertEquals(PollStop.TIMEOUT, slow.run { })
        assertTrue(testScheduler.currentTime >= 90_000)
        val gone = SessionPoller(fetch = { throw ApiException.Server() }, now = { testScheduler.currentTime })
        assertEquals(PollStop.EXPIRED, gone.run { })
    }

    @Test fun fareRuleLines() {
        val dto = ApiJson.decodeFromString(
            FareRuleDto.serializer(),
            """{"ServiceFeeCancel":100000,"Currency":"VND","Rules":[
              {"Type":"CANCELLATIONS","Window":"BEFORE_DEPARTURE","IsAllow":1,"Fee":500000,"Currency":"VND"},
              {"Type":"CANCELLATIONS","Window":"AFTER_DEPARTURE","IsAllow":1,"Fee":"NaN","Currency":"NIL"},
              {"Type":"CHANGES","Window":"BEFORE_DEPARTURE","IsAllow":1,"Fee":10,"Currency":"PERCENT"}]}""",
        )
        val refund = FareRules.view(dto, RuleKind.REFUND)
        assertEquals(RuleState.PAID, refund.state)
        assertEquals("Hoàn vé có phí", refund.headline)
        assertEquals(
            listOf("Trước giờ khởi hành: 500.000 đ / hành khách", "Vào và sau giờ khởi hành: Vui lòng liên hệ"),
            refund.lines,
        )
        assertEquals("Phụ phí hoàn vé DemoTravel: 100.000 đ / khách", refund.serviceFee)
        assertEquals(listOf("Trước giờ khởi hành: 10% / hành khách"), FareRules.view(dto, RuleKind.CHANGE).lines)
        assertEquals(RuleState.NO_DATA, FareRules.view(null, RuleKind.CHANGE).state)
    }

    @Test fun airportGroupingDropsCountryAndSendsCityCode() {
        val groups = FlightSearchRepository.group(
            listOf(
                AirportSuggestDto("country", "Nhật Bản", null, null),
                AirportSuggestDto("city", "Tokyo", "Tokyo, Nhật Bản", "TYO"),
                AirportSuggestDto("sub-airport", "Narita (NRT)", null, "TYO"),
                AirportSuggestDto("airport", "Osaka", null, "OSA"),
            ),
        )
        assertEquals(2, groups.size)
        assertEquals("TYO", groups[0].children.single().choice.code)
        assertEquals("Tokyo (TYO)", groups[0].children.single().choice.label)
        assertEquals("Osaka (OSA)", groups[1].title)
    }

    /** Báo cáo test 2026-10-01 A-04: BE trả Tân Sơn Nhất hai lần (dòng con của thành phố + dòng `airport`) → một dòng. */
    @Test fun airportGroupingDropsDuplicateRows() {
        val groups = FlightSearchRepository.group(
            listOf(
                AirportSuggestDto("city", "Ho Chi Minh City", "Ho Chi Minh City, Việt Nam", "SGN"),
                AirportSuggestDto("sub-airport", "Tan Son Nhat International Airport (SGN)", null, "SGN"),
                AirportSuggestDto("airport", "Tan Son Nhat International Airport (SGN)", null, "SGN"),
                AirportSuggestDto("airport", "Tan Son Nhat International Airport (SGN)", null, "SGN"),
            ),
        )
        assertEquals(1, groups.size)
        assertEquals(1, groups[0].children.size)
    }

    @Test fun baggageZeroVariants() {
        listOf("0N", "0kg", "0 KG", "", "Not included").forEach {
            assertFalse(it, com.example.b2b.feature.flightsearch.domain.baggageIncluded(it))
        }
        listOf("1N", "10 kg", "20kg").forEach { assertTrue(it, com.example.b2b.feature.flightsearch.domain.baggageIncluded(it)) }
    }
}
