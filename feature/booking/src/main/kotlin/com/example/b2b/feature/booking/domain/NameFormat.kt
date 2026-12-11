package com.example.b2b.feature.booking.domain

import java.text.Normalizer

/** Họ tên hành khách: tự bỏ dấu + viết hoa như web (`AC-1`) — "Nguyễn Văn An" → "NGUYEN VAN AN". */
object NameFormat {
    private val marks = Regex("\\p{M}+")

    fun passengerName(input: String): String {
        val noMarks = Normalizer.normalize(input.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD).replace(marks, "")
        // Chỉ giữ chữ cái Latin + dấu cách; gộp nhiều dấu cách. Không trim đuôi để người dùng gõ tiếp được từ sau.
        return noMarks.uppercase().filter { it in 'A'..'Z' || it == ' ' }.replace(Regex(" {2,}"), " ").trimStart()
    }

    /** Số giấy tờ: chữ + số, viết hoa, bỏ dấu cách. */
    fun document(input: String): String = input.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(20)

    /** SĐT sau `+84`: chỉ chữ số, bỏ số 0 đầu (thói quen gõ `0912…` từng lưu thành `+84 0912…` — dogfood newbie vòng 3). */
    fun phone(input: String): String = input.filter { it.isDigit() }.trimStart('0').take(15)
}
