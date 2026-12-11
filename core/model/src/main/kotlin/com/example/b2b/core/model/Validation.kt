package com.example.b2b.core.model

/**
 * Luật nhập khớp với backend (mật khẩu, số điện thoại) để báo lỗi tại chỗ
 * trước khi gửi — BE vẫn là chốt chặn cuối (dogfood breaker 2026-09-30).
 */
object Validation {
    const val MAX_NAME = 100
    const val MAX_EMAIL = 100
    const val MAX_PHONE = 15

    /** Câu lỗi đầu tiên theo đúng thứ tự BE kiểm, hoặc null nếu hợp lệ. */
    fun passwordError(password: String): String? = when {
        password.length < 8 -> "Mật khẩu tối thiểu 8 ký tự."
        password.none { it.isLowerCase() } -> "Mật khẩu phải có ít nhất một chữ thường."
        password.none { it.isUpperCase() } -> "Mật khẩu phải có ít nhất một chữ hoa."
        password.none { it.isDigit() } -> "Mật khẩu phải có ít nhất một chữ số."
        password.all { it.isLetterOrDigit() } -> "Mật khẩu phải có ít nhất một ký tự đặc biệt."
        password.any { it.isWhitespace() } -> "Mật khẩu không được chứa dấu cách."
        else -> null
    }

    /** SĐT Việt Nam: 9–11 chữ số, cho phép `+84` ở đầu. */
    fun isValidPhone(phone: String): Boolean = Regex("^(\\+84|0)\\d{8,10}$").matches(phone.trim())

    /** Email ASCII đơn giản — BE từ chối ký tự ngoài ASCII. */
    fun isValidEmail(email: String): Boolean = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$").matches(email.trim())
}
