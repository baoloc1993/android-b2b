package com.example.b2b.feature.flightsearch

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.b2b.core.network.ApiJson
import com.example.b2b.feature.flightsearch.data.SessionResultDto
import com.example.b2b.feature.flightsearch.domain.ResultMapper
import com.example.b2b.feature.flightsearch.domain.ResultSnapshot
import com.example.b2b.feature.flightsearch.domain.RoundTrip
import com.example.b2b.feature.flightsearch.domain.SearchQuery
import com.example.b2b.feature.flightsearch.results.Leg
import com.example.b2b.feature.flightsearch.results.Pick
import com.example.b2b.feature.flightsearch.results.ResultsUi

/** Báo cáo lỗi giá khứ hồi 30/11 – 01/12/2026: hai chặng đánh block id giống nhau, như BE. */
class RoundTripPriceTest {
    /** Một hạng vé như `BlockItems[chặng][i].Prices`. */
    private fun fare(id: Int, amount: Long, cabin: String) =
        """{"PriceId":$id,"PricePerPaxValue":$amount,"TotalPrice":$amount,"Cabin":"$cabin"}"""

    /** Giá tóm tắt như `Prices[].Price` và `IdRelates[].Price`. */
    private fun summary(id: Int, amount: Long) = """{"PriceId":$id,"PricePerPaxValue":$amount,"TotalPrice":$amount}"""

    private fun block(id: String, vararg fares: String) =
        """{"Id":"$id","FreeBaggage":"1N","Prices":[${fares.joinToString(",")}]}"""

    private fun option(id: String, price: String, vararg related: Pair<String, String>) =
        """{"Id":"$id","Price":$price,"Prices":null,"IdRelates":[${
            related.joinToString(",") { """{"Id":"${it.first}","Price":${it.second}}""" }
        }]}"""

    private fun search(outbound: List<String>, inbound: List<String>, prices: List<String>): ResultSnapshot {
        val json = """{"Status":"done","TimeOut":600,
            "BlockItems":{"1":[${outbound.joinToString(",")}],"2":[${inbound.joinToString(",")}]},
            "Prices":[${prices.joinToString(",")}]}"""
        return ResultMapper.map(ApiJson.decodeFromString(SessionResultDto.serializer(), json))
    }

    private fun ui(s: ResultSnapshot, out: Pick?, back: Pick? = null) = ResultsUi(
        query = SearchQuery.default(LocalDate.of(2026, 12, 1)),
        sessionId = 1,
        snapshot = s,
        leg = Leg.INBOUND,
        outbound = out,
        inbound = back,
    )

    /** VJ932 (`VJ-1`) + VJ934 (`VJ-2`); chiều về chỉ có VJ933 (`VJ-1`). */
    private val vj = search(
        listOf(
            block("VJ-1", fare(1, 7_290_000, "ECO"), fare(2, 9_000_000, "DLX")),
            block("VJ-2", fare(1, 6_590_000, "ECO")),
        ),
        listOf(block("VJ-1", fare(1, 6_410_000, "ECO"), fare(2, 8_000_000, "SBOSS"))),
        listOf(
            option("VJ-1", summary(1, 13_700_000), "VJ-1" to summary(1, 13_700_000)),
            option("VJ-2", summary(1, 13_000_000), "VJ-1" to summary(1, 13_000_000)),
        ),
    )

    /** GDS: block không có giá; `1A-524` vừa là id chiều đi vừa là id chiều về. */
    private val gds = search(
        listOf(block("1A-514"), block("1A-524")),
        listOf(block("1A-524"), block("1A-700")),
        listOf(
            option("1A-514", summary(2, 24_712_000), "1A-524" to summary(3, 25_344_000), "1A-700" to summary(2, 24_712_000)),
            option("1A-524", summary(9, 23_038_000), "1A-700" to summary(9, 23_038_000)),
        ),
    )

    @Test fun listsOutboundFlightWhoseIdIsNotOnReturnLeg() {
        assertEquals(listOf("VJ-1", "VJ-2"), RoundTrip.outboundList(vj).map { it.id })
        assertEquals(listOf("1A-514", "1A-524"), RoundTrip.outboundList(gds).map { it.id })
    }

    @Test fun outboundShowsTripPriceAndKeepsItsOwnClasses() {
        val f = vj.outbound[0]
        assertEquals(13_700_000.0, f.pricePerPax, 0.0)
        assertEquals("ECO", f.price?.cabin)
        assertEquals(listOf(7_290_000.0, 9_000_000.0), f.quotes.map { it.pricePerPax })
    }

    @Test fun perLegFaresAreAddedUp() {
        val back = RoundTrip.inboundList(vj, vj.outbound[0]).single()
        assertEquals(13_700_000.0, back.pricePerPax, 0.0)
        assertEquals(listOf("ECO", "SBOSS"), back.quotes.map { it.cabin })
        assertEquals(13_700_000.0, ui(vj, Pick("VJ-1", 1)).totalPerPax, 0.0)
        assertEquals(15_410_000.0, ui(vj, Pick("VJ-1", 2)).totalPerPax, 0.0)
        assertEquals(13_700_000.0, ui(vj, Pick("VJ-1", 1), Pick("VJ-1", 1)).totalPerPax, 0.0)
        assertEquals(17_000_000.0, ui(vj, Pick("VJ-1", 2), Pick("VJ-1", 2)).totalGroup, 0.0)
    }

    @Test fun gdsReturnIsPricedBySelectedOutboundNotBySameId() {
        val list = RoundTrip.inboundList(gds, gds.outbound[0])
        assertEquals(listOf(25_344_000.0, 24_712_000.0), list.map { it.pricePerPax })
        assertEquals(listOf(3, 2), list.map { it.price?.priceId })
        assertEquals("1N", list[0].price?.checked)
        assertTrue(list.all { it.pairPriced })
        // Chưa ghép chuyến đi thì chuyến về không mang giá của chuyến đi cùng id.
        assertEquals(0.0, gds.inbound[0].pricePerPax, 0.0)
        assertFalse(gds.inbound[0].pairPriced)
    }

    @Test fun gdsTotalCountsThePairOnce() {
        assertEquals(24_712_000.0, ui(gds, Pick("1A-514", 2)).totalPerPax, 0.0)
        val done = ui(gds, Pick("1A-514", 2), Pick("1A-524", 3))
        assertEquals(25_344_000.0, done.totalPerPax, 0.0)
        assertEquals(25_344_000.0, done.totalGroup, 0.0)
    }

    @Test fun domesticKeepsOnePricePerLeg() {
        val dom = search(
            listOf(block("VN-1", fare(1, 1_000_000, "Y"))),
            listOf(block("VN-1", fare(1, 1_500_000, "Y"))),
            listOf(option("VN-1", summary(1, 1_000_000), "VN-1" to summary(1, 1_500_000))),
        )
        assertEquals(1_000_000.0, dom.outbound[0].pricePerPax, 0.0)
        assertEquals(1_500_000.0, RoundTrip.inboundList(dom, dom.outbound[0]).single().pricePerPax, 0.0)
        assertEquals(2_500_000.0, ui(dom, Pick("VN-1", 1), Pick("VN-1", 1)).totalPerPax, 0.0)
    }
}
