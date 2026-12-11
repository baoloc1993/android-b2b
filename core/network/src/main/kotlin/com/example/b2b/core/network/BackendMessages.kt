package com.example.b2b.core.network

/**
 * BE trả message tiếng Anh; AC-1 + luật #7 đòi tiếng Việt. Bảng tra các câu đã biết,
 * câu lạ hiện nguyên văn (DECISIONS 2026-09-29 pha I). Câu luật mật khẩu của BE đã là tiếng Việt.
 */
object BackendMessages {
    const val GENERIC = "Có lỗi xảy ra. Vui lòng thử lại."

    private val vi = mapOf(
        "invalid username or password." to "Tên đăng nhập, mật khẩu hoặc mã đại lý không đúng.",
        "username and password are required." to "Vui lòng nhập tên đăng nhập và mật khẩu.",
        "invalid otp." to "Mã OTP không đúng hoặc đã hết hạn.",
        "phone number not found." to "Số điện thoại chưa gắn với tài khoản nào.",
        "phone is required." to "Vui lòng nhập số điện thoại.",
        "phone is invalid." to "Số điện thoại không hợp lệ.",
        "email is invalid." to "Email không hợp lệ.",
        "current password is incorrect." to "Mật khẩu hiện tại không đúng.",
        "no fields to update." to "Chưa có thông tin nào thay đổi.",
        "user not found." to "Không tìm thấy tài khoản.",
        "agent not found." to "Không tìm thấy đại lý.",
        "phone, otp and newpassword are required." to "Vui lòng nhập đủ số điện thoại, mã OTP và mật khẩu mới.",
        "currentpassword and newpassword are required." to "Vui lòng nhập mật khẩu hiện tại và mật khẩu mới.",
        "account not found or inactive." to "Tài khoản không tồn tại hoặc đã bị khoá.",
        "email already registered." to "Email này đã được đăng ký.",
        "phone number already registered." to "Số điện thoại này đã được đăng ký.",
        "request body is required." to GENERIC,
        "an error has occurred." to GENERIC,
    )

    fun toVietnamese(message: String?): String {
        val m = message?.trim().orEmpty()
        if (m.isEmpty()) return GENERIC
        vi[m.lowercase()]?.let { return it }
        // Luật mật khẩu BE nối nhiều câu bằng dấu cách, không dấu chấm → tách mỗi câu một dòng.
        if (m.startsWith("Mật khẩu")) {
            return m.split(Regex("\\s+(?=Mật khẩu)")).joinToString("\n") { it.trimEnd('.') + "." }
        }
        return m
    }
}
