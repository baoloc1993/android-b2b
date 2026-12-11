package com.example.b2b.feature.payment.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Đếm ngược hạn thanh toán (`TimeLimit`) và hạn QR (`ExpireTime`). */
object Countdown {
    /** `TimeLimit` ISO (có hoặc không múi giờ; không múi → giờ Việt Nam như BE). null = không parse được. */
    fun parseDeadline(text: String?): Instant? {
        val t = text?.trim().orEmpty()
        if (t.isEmpty()) return null
        runCatching { return OffsetDateTime.parse(t).toInstant() }
        runCatching { return Instant.parse(t) }
        runCatching { return LocalDateTime.parse(t.substringBefore('.').take(19)).atZone(VN).toInstant() }
        runCatching { return LocalDateTime.parse(t, DMY_HMS).atZone(VN).toInstant() }
        return null
    }

    /** `HH:MM:SS` (giờ có thể > 24). */
    fun hms(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        return "%02d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60)
    }

    /** `m:ss` cho QR. */
    fun mss(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        return "%d:%02d".format(s / 60, s % 60)
    }

    /** `HH:mm, dd/MM/yyyy` giờ Việt Nam như web (`fmtDateTime`) — cùng kiểu S18; không parse được → chuỗi thô. */
    fun display(text: String?): String {
        val i = parseDeadline(text) ?: return text.orEmpty()
        return DISPLAY.format(i.atZone(VN))
    }

    val VN: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")
    private val DMY_HMS = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")
    private val DISPLAY = DateTimeFormatter.ofPattern("HH:mm, dd/MM/yyyy")
}
