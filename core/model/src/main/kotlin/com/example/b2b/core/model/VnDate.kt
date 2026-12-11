package com.example.b2b.core.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Ngày hiển thị kiểu web mobile, rút gọn thứ: `T6, 03/10/2026`; gửi BE dạng `yyyy-MM-dd`. */
object VnDate {
    private val dmy = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val dm = DateTimeFormatter.ofPattern("dd/MM")
    private val iso = DateTimeFormatter.ISO_LOCAL_DATE

    fun weekdayShort(date: LocalDate): String = when (date.dayOfWeek) {
        DayOfWeek.SUNDAY -> "CN"
        else -> "T${date.dayOfWeek.value + 1}"
    }

    /** `T6, 03/10/2026` */
    fun display(date: LocalDate): String = "${weekdayShort(date)}, ${date.format(dmy)}"

    /** `T6 03/10` — dải ngày, dòng phụ S10. */
    fun short(date: LocalDate): String = "${weekdayShort(date)} ${date.format(dm)}"

    fun ddMMyyyy(date: LocalDate): String = date.format(dmy)

    fun iso(date: LocalDate): String = date.format(iso)

    fun parseIso(text: String): LocalDate? = runCatching { LocalDate.parse(text, iso) }.getOrNull()
}
