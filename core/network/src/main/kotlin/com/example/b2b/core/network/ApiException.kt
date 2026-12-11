package com.example.b2b.core.network

/**
 * Lỗi đã phân loại để UI chọn đúng khuôn (`DESIGN-SYSTEM.md §5`):
 * mạng → toàn màn + Thử lại · 403 → "không có quyền" · nghiệp vụ → câu dưới form.
 */
sealed class ApiException(message: String) : Exception(message) {
    /**
     * Mất mạng / timeout / DNS. [sent] = `false` khi chắc chắn **chưa có byte nào rời máy** (`ConnectException`,
     * `UnknownHostException`, `NoRouteToHostException`) — lệnh ghi gửi lại được; `true` (mặc định an toàn) với mọi
     * `IOException` khác, kể cả `SocketTimeoutException` (không phân biệt connect / read) — lệnh ghi có thể đã tới BE
     * (DECISIONS pha I vòng 7). Đọc (GET) bỏ qua cờ này.
     */
    class Network(val sent: Boolean = true) : ApiException("Không có kết nối mạng. Kiểm tra mạng và thử lại.")

    /** 401 — phiên hết; interceptor đã phát sự kiện về màn đăng nhập. */
    class Unauthorized : ApiException("Phiên đăng nhập đã hết. Vui lòng đăng nhập lại.")

    /** 403 — `Permission denied: FN.Action` hoặc tài khoản không hoạt động. */
    class Forbidden(val functionCode: String?) : ApiException("Bạn không có quyền dùng chức năng này.")

    /** Lỗi nghiệp vụ: HTTP 200 `success:false` hoặc 400 — câu đã dịch sang tiếng Việt. */
    class Business(message: String, val code: String? = null, val status: Int = 0) : ApiException(message)

    /** 5xx hoặc response không đọc được. [detail] = `error` / `detail` thô của BE (vòng 3: CREDIT "đã hoàn vào ví"). */
    class Server(val detail: String? = null) : ApiException("Máy chủ đang gặp lỗi. Vui lòng thử lại sau.")
}
