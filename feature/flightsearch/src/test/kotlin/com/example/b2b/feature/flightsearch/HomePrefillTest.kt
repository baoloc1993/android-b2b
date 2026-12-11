package com.example.b2b.feature.flightsearch

import androidx.lifecycle.SavedStateHandle
import java.lang.reflect.Proxy
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.b2b.core.model.AirportChoice
import com.example.b2b.feature.flightsearch.data.FlightSearchApi
import com.example.b2b.feature.flightsearch.data.FlightSearchRepository
import com.example.b2b.feature.flightsearch.domain.StaticAirports
import com.example.b2b.feature.flightsearch.form.SearchFormViewModel

/** Vòng 14 — "Mua ngay" ở trang chủ điền sẵn form S71: sai chặng / ngày là khách đặt nhầm vé. */
class HomePrefillTest {
    private fun vm(): SearchFormViewModel {
        val api = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(FlightSearchApi::class.java)) { _, _, _ ->
            error("không gọi mạng khi điền sẵn")
        } as FlightSearchApi
        return SearchFormViewModel(FlightSearchRepository(api), SavedStateHandle())
    }

    private val han = AirportChoice("HAN", "Hà Nội")
    private val ngo = AirportChoice("NGO", "Nagoya")
    private val depart = LocalDate.now().plusDays(30)

    @Test
    fun `mã sân bay có, không có và chữ thường`() {
        assertEquals("Hà Nội", StaticAirports.byCode("HAN").name)
        assertEquals("Hà Nội", StaticAirports.byCode("han").name)
        assertEquals(AirportChoice("ZZZ", "ZZZ"), StaticAirports.byCode("zzz"))
    }

    @Test
    fun `điền sẵn một chiều thì bỏ ngày về`() {
        val m = vm()
        m.prefill(han, ngo, depart, null)
        val q = m.ui.value.query
        assertFalse(q.roundTrip)
        assertNull(q.returnDate)
        assertEquals(depart.toString(), q.departDate)
        assertEquals("HAN", q.fromCode)
        assertEquals("NGO", q.toCode)
    }

    @Test
    fun `điền sẵn khứ hồi giữ đúng ngày đi và ngày về`() {
        val m = vm()
        val ret = depart.plusDays(10)
        m.prefill(han, ngo, depart, ret)
        val q = m.ui.value.query
        assertTrue(q.roundTrip)
        assertEquals(depart.toString(), q.departDate)
        assertEquals(ret.toString(), q.returnDate)
        assertEquals("Nagoya", q.toName)
    }
}
