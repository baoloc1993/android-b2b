package com.example.b2b.core.model

/** Tên đăng nhập + mã đại lý gần nhất. Không bao giờ có mật khẩu. */
data class LastLogin(val userName: String, val agencyCode: String)

/** Tóm tắt người dùng + đại lý cho trang chủ và drawer. */
data class SessionUser(
    val userName: String,
    val fullName: String?,
    val agencyCode: String,
    val agencyName: String?,
    val role: Role,
) {
    val displayName: String get() = fullName?.takeIf { it.isNotBlank() } ?: userName

    /** Tên đại lý; `agent/info` lỗi / 403 → mã đại lý (DECISIONS 2026-09-29 pha I). */
    val agencyLabel: String get() = agencyName?.takeIf { it.isNotBlank() } ?: agencyCode
}

data class UserProfile(
    val userName: String,
    val fullName: String,
    val email: String,
    val phone: String,
    val roleName: String?,
)
