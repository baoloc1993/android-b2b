package com.example.b2b.feature.flightinfo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.feature.flightinfo.data.ScheduleItemDto
import com.example.b2b.feature.flightinfo.schedule.ScheduleSort

class FlightInfoFormatTest {
    @Test fun flightNumberValidation() {
        assertEquals("VN1234", FlightInfoFormat.normalizeFlightNumber(" vn 1234"))
        assertNull(FlightInfoFormat.normalizeFlightNumber("9G123"))
        assertNull(FlightInfoFormat.normalizeFlightNumber("VN12345"))
        assertNull(FlightInfoFormat.normalizeFlightNumber("HAN→SGN"))
    }

    @Test fun formats() {
        assertEquals("VN311", FlightInfoFormat.flightNumber("VN", "311"))
        assertEquals("2g 5p", FlightInfoFormat.duration("2h5m"))
        assertEquals("", FlightInfoFormat.duration(""))
        assertEquals("Nhà ga 1", FlightInfoFormat.terminal("T1"))
        assertEquals("Hủy chuyến" to TagKind.Failed, FlightInfoFormat.statusBadge("cancelled"))
        assertEquals("Đổi giờ" to TagKind.Pending, FlightInfoFormat.statusBadge("rescheduled"))
        assertEquals("Đúng lịch" to TagKind.Success, FlightInfoFormat.statusBadge(""))
    }

    @Test fun sortByDurationEmptyFirst() {
        val items =
            listOf(
                ScheduleItemDto(flightNumber = "1", duration = "2h5m"),
                ScheduleItemDto(flightNumber = "2", duration = ""),
                ScheduleItemDto(flightNumber = "3", duration = "1h30m")
            )
        assertEquals(listOf("2", "3", "1"), FlightInfoFormat.sortSchedule(items, ScheduleSort.DURATION).map { it.flightNumber })
    }

    @Test fun inputSanitizing() {
        assertEquals("VN1234", FlightInfoFormat.sanitizeInput("v n 1 2 3 4"))
        assertEquals("VN1234", FlightInfoFormat.sanitizeInput("VN1234😀✈"))
        org.junit.Assert.assertTrue(FlightInfoFormat.isDigitAirline("9G123"))
        org.junit.Assert.assertFalse(FlightInfoFormat.isDigitAirline("VN123"))
    }
}
