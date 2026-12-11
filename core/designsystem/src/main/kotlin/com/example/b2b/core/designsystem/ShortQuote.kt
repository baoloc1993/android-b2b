package com.example.b2b.core.designsystem

/** Số ký tự tối đa của chuỗi người dùng gõ khi trích lại trong câu rỗng (vòng 13 AC-5e). */
private const val QUOTE_MAX = 30

/** Chuỗi tìm kiếm trích lại trong câu "Không tìm thấy … khớp với “…”": cắt dài ≈ 30 ký tự + "…" để câu không thành 5 dòng. */
fun String.shortQuote(max: Int = QUOTE_MAX): String {
    val t = trim()
    return if (t.length <= max) t else t.take(max).trimEnd() + "…"
}
