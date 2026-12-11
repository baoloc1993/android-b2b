package com.example.b2b.feature.flightinfo

import com.example.b2b.core.designsystem.TagKind
import com.example.b2b.core.network.ApiException
import com.example.b2b.feature.flightinfo.data.ScheduleItemDto
import com.example.b2b.feature.flightinfo.schedule.ScheduleSort

/** Định dạng lịch bay / trạng thái chuyến như web (`scheduleFormatters.ts`, `FlightStatusDetailModal.tsx`). */
object FlightInfoFormat {
    const val SOURCE_NOTE = "Dữ liệu lấy từ các chuyến bay đã đặt trong hệ thống DemoTravel, không phải lịch bay đầy đủ của hãng."
    const val STATUS_NOTE = "*Thông tin trạng thái chuyến bay sẽ chỉ có sẵn trong vòng 48 giờ trước khi chuyến bay cất cánh hoặc hạ cánh."
    const val NOT_UPDATED = "Chưa cập nhật"
    const val OFFLINE = "Không có kết nối mạng. Kiểm tra mạng và thử lại."
    const val LOAD_FAILED = "Không thể tải dữ liệu. Vui lòng thử lại."
    const val SERVER_ERROR = "Máy chủ đang gặp lỗi. Vui lòng thử lại sau."

    /** Câu lỗi theo loại: mất mạng / máy chủ lỗi nói khác nhau, không bao giờ bảo "kiểm tra mạng" khi máy chủ lỗi (AC-6). */
    fun errorMessage(e: ApiException): String = when (e) {
        is ApiException.Network -> OFFLINE
        is ApiException.Server -> SERVER_ERROR
        else -> LOAD_FAILED
    }

    private val flightNo = Regex("^[A-Z]{2}\\d{1,4}$")

    /** Viết hoa + bỏ dấu cách; null nếu sai dạng `VN1234`. */
    fun normalizeFlightNumber(input: String): String? = input.uppercase().replace(" ", "").takeIf { flightNo.matches(it) }

    /** Mã hãng có chữ số (9G, 0V, 5J…) — BE chỉ nhận `^[A-Z]{2}\d{1,4}$` nên báo rõ thay vì để BE trả 400. */
    fun isDigitAirline(input: String): Boolean = Regex("""^[A-Z0-9]{2}\d{1,4}$""").matches(input) && input.take(2).any { it.isDigit() }

    /** Lọc khi gõ: chỉ chữ + số, bỏ dấu cách / ký tự lạ rồi mới giới hạn độ dài (không cắt giữa emoji). */
    fun sanitizeInput(text: String): String = text.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(6)

    /** Số hiệu chỉ có chữ số → ghép mã hãng (`VN311`). */
    fun flightNumber(airline: String?, number: String?): String {
        val n = number.orEmpty()
        return if (n.isNotEmpty() && n.all { it.isDigit() }) airline.orEmpty() + n else n
    }

    /** `"2h5m"` → phút; rỗng / sai → 0 (rỗng xếp trước, như web). */
    fun durationMinutes(text: String?): Int {
        val m = Regex("(\\d+)h(\\d+)m").find(text.orEmpty()) ?: return 0
        return m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
    }

    /** `"2h5m"` → "2g 5p"; rỗng → "". */
    fun duration(text: String?): String {
        val total = durationMinutes(text)
        if (total == 0) return ""
        val h = total / 60
        val m = total % 60
        return if (m == 0) "${h}g" else "${h}g ${m}p"
    }

    fun terminal(t: String?): String? {
        val v = t?.trim().orEmpty()
        if (v.isEmpty()) return null
        val digits = Regex("\\d+").find(v)?.value
        return if (digits != null) "Nhà ga $digits" else v
    }

    fun sortSchedule(items: List<ScheduleItemDto>, sort: ScheduleSort): List<ScheduleItemDto> = when (sort) {
        ScheduleSort.DURATION -> items.sortedBy { durationMinutes(it.duration) }
        ScheduleSort.DEPART -> items.sortedBy { it.depTime.orEmpty() }
        ScheduleSort.ARRIVE -> items.sortedBy { it.arrTime.orEmpty() }
    }

    /**
     * Mã trạng thái BE → huy hiệu C16 theo nhóm màu của web (`WEB-PARITY.md §4`, AC-4): đúng giờ / đã bay / đã hạ cánh =
     * thành công (xanh lá) · đổi giờ = chờ (cam) · huỷ = thất bại (đỏ). Lạ / rỗng → Đúng lịch như web.
     */
    fun statusBadge(code: String?): Pair<String, TagKind> = when (code?.lowercase()) {
        "departed" -> "Đã khởi hành" to TagKind.Success
        "landed" -> "Đã hạ cánh" to TagKind.Success
        "rescheduled" -> "Đổi giờ" to TagKind.Pending
        "cancelled" -> "Hủy chuyến" to TagKind.Failed
        else -> "Đúng lịch" to TagKind.Success
    }
}
