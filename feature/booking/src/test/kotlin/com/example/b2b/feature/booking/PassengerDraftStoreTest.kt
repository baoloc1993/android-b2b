package com.example.b2b.feature.booking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.b2b.feature.booking.data.MemoryDraftBackend
import com.example.b2b.feature.booking.data.PassengerDraftStore
import com.example.b2b.feature.booking.data.SessionInfoDto
import com.example.b2b.feature.booking.data.SessionLegDto
import com.example.b2b.feature.booking.domain.Booking
import com.example.b2b.feature.booking.domain.BookingDraft
import com.example.b2b.feature.booking.domain.ContactDraft
import com.example.b2b.feature.booking.domain.PaxDraft

/** Nháp hành khách S15 lưu đĩa (vòng 8 AC-2): sống qua force-stop, khoá theo chuyến, xoá khi xong / đăng xuất / quá 24 giờ. */
class PassengerDraftStoreTest {
    private var now = 1_000_000L
    private val store = PassengerDraftStore(MemoryDraftBackend()) { now }

    private val typed = BookingDraft(
        passengers = listOf(PaxDraft(index = 1, type = "ADT", typeIndex = 1, lastName = "NGUYEN", firstName = "AN")),
        contact = ContactDraft(phone = "0900000000"),
        baggages = mapOf("1|HAN-SGN" to "x"),
        acceptTerms = true,
    )

    @Test
    fun `nhap luu roi doc lai - chi khach va lien he, bo hanh ly va tick dieu khoan`() {
        store.save("VJ123@2026-10-05T06:00", typed)
        val back = store.load("VJ123@2026-10-05T06:00")!!
        assertEquals("NGUYEN", back.passengers.single().lastName)
        assertEquals("0900000000", back.contact.phone)
        assertTrue(back.baggages.isEmpty())
        assertFalse(back.acceptTerms)
    }

    @Test
    fun `khoa theo chuyen - chuyen khac khong thay nhap`() {
        store.save("A", typed)
        assertNull(store.load("B"))
        assertNotNull(store.load("A"))
    }

    @Test
    fun `xoa khi tao don xong, xoa het khi dang xuat, qua 24 gio thi bo`() {
        store.save("A", typed)
        store.save("B", typed)
        store.clear("A")
        assertNull(store.load("A"))
        assertNotNull(store.load("B"))
        now += PassengerDraftStore.MAX_AGE_MS + 1
        assertNull(store.load("B"))
        store.save("C", typed)
        store.clearAll()
        assertNull(store.load("C"))
    }

    @Test
    fun `form moi tinh khong co noi dung nen khong luu`() {
        assertFalse(BookingDraft(passengers = listOf(PaxDraft(1, "ADT", 1))).hasContent())
        assertTrue(typed.hasContent())
    }

    @Test
    fun `khoa chuyen ghep hang so hieu gio di va tien te, khong dung ma phien`() {
        val leg = SessionLegDto(
            depAirport = "HAN",
            arrAirport = "SGN",
            depDateTime = "2026-10-05T06:00:00",
            marketingAirline = "VJ",
            flightNumber = "123"
        )
        val k1 = Booking.flightKey(SessionInfoDto(items = listOf(leg)), "VND")
        val k2 = Booking.flightKey(SessionInfoDto(items = listOf(leg.copy(flightNumber = "125"))), "VND")
        assertEquals("VJ123@2026-10-05T06:00:00HANSGN#VND", k1)
        assertTrue(k1 != k2)
        assertNull(Booking.flightKey(SessionInfoDto(), "VND"))
    }
}
