package com.example.b2b.core.model

/**
 * Một ô dịch vụ ở slider trang chủ (vòng 14, web `homepageMobileServices.config.tsx`).
 * [path] = đường dẫn web; chỉ `/flights/search` có màn thật (S71), còn lại là khuôn "Màn hình đang phát triển" (S7).
 * Màu là **màu dữ liệu** chép từ cấu hình web (`DECISIONS.md` 2026-10-15), không phải token: nền · viền · icon (ARGB).
 */
data class HomeService(
    val key: String,
    val label: String,
    val path: String,
    val bg: Long,
    val border: Long,
    val tint: Long,
) {
    /** Ô duy nhất có màn thật trên app. */
    val isFlight: Boolean get() = key == "flight"
}

/** 11 ô, 2 trang (6 + 5) đúng thứ tự web. */
object HomeServices {
    val page1: List<HomeService> = listOf(
        HomeService("flight", "Vé máy bay", "/flights/search", 0xFFE8ECFE, 0xFFC5CADE, 0xFF4558B6),
        HomeService("tour", "Tour", "/tour", 0xFFEBFFF9, 0xFFAED7CA, 0xFF3A9D81),
        HomeService("hotel", "Khách sạn", "/hotel", 0xFFFFF2EE, 0xFFF9D1C5, 0xFFDA4E24),
        HomeService("train", "Vé tàu", "/train", 0xFFE8FFFD, 0xFFCEF2EF, 0xFF5D8CE2),
        HomeService("car", "Đưa đón sân bay", "/car-transfer", 0xFFFAF2FF, 0xFFDDC8EA, 0xFFA04CD8),
        HomeService("sim", "sim/eSim", "/sim", 0xFFFFF5EB, 0xFFF3D8BE, 0xFFD76D11),
    )
    val page2: List<HomeService> = listOf(
        HomeService("ticket", "Săn vé", "/ticket-search", 0xFFFFEAEA, 0xFFF2D1D1, 0xFFED3333),
        HomeService("insurance", "Bảo hiểm", "/insurance", 0xFFF7FFE0, 0xFFD9E9AB, 0xFF89B511),
        HomeService("piggy", "Combo tiết kiệm", "/combo", 0xFFF2FFEF, 0xFFCBEBC3, 0xFF69C452),
        HomeService("landmark", "Chính sách đại lý", "/agency-policy", 0xFFEAFDFF, 0xFFC1E9EE, 0xFF29939F),
        HomeService("about", "Về chúng tôi", "/about", 0xFFEDEAFF, 0xFFCECAE4, 0xFF4C38C0),
    )
    val pages: List<List<HomeService>> = listOf(page1, page2)

    fun find(key: String): HomeService? = pages.flatten().firstOrNull { it.key == key }
}
