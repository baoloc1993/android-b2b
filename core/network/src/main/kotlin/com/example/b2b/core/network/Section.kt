package com.example.b2b.core.network

/**
 * Kết quả tải của một màn / một mục (vòng 5, DECISIONS pha I vòng 5): lỗi một mục không chặn mục khác
 * (`ARCHITECTURE.md §6`). Bản dùng chung cho `feature/customer` · `finance` · `paymentconfig` — `feature/order`
 * giữ bản riêng của vòng 4 (không sửa legacy cho gọn).
 */
sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>

    data class Ready<T>(val value: T) : Loadable<T>

    data class Forbidden(val code: String?) : Loadable<Nothing>

    data object NotFound : Loadable<Nothing>

    /** [message] = câu cho người dùng (mạng / máy chủ / nghiệp vụ); [network] = lỗi mạng (khuôn "kiểm tra mạng"). */
    data class Failed(val message: String, val network: Boolean) : Loadable<Nothing>
}

/** Gọi [block] → [Loadable]. 401 thành Failed — interceptor đã tự đưa về đăng nhập (ném tiếp trong `launch` là sập app). */
suspend fun <T> loadable(block: suspend () -> T): Loadable<T> = try {
    Loadable.Ready(safeApiCall { block() })
} catch (e: ApiException.Forbidden) {
    Loadable.Forbidden(e.functionCode)
} catch (e: ApiException.Business) {
    if (e.status == 404) Loadable.NotFound else Loadable.Failed(e.message.orEmpty(), network = false)
} catch (e: ApiException.Network) {
    Loadable.Failed(e.message.orEmpty(), network = true)
} catch (e: ApiException) {
    Loadable.Failed(e.message.orEmpty(), network = false)
}

/** Kết quả một lệnh ghi (lưu / xoá / duyệt): UI hiện câu dưới nút, **không tự gửi lại**. */
sealed interface WriteResult<out T> {
    data class Ok<T>(val value: T) : WriteResult<T>

    /** 403 — câu "không có quyền" kèm mã. */
    data class Forbidden(val code: String?) : WriteResult<Nothing>

    /** 400 / `success:false` — câu BE nguyên văn (đã dịch nếu biết). */
    data class Rejected(val message: String, val status: Int) : WriteResult<Nothing>

    /** Mất mạng / timeout **sau** khi có thể đã gửi — chưa rõ lệnh đã tới BE hay chưa. */
    data object Unknown : WriteResult<Nothing>

    /** Chưa có byte nào rời máy (không mạng / không phân giải được tên máy chủ) — gửi lại không nhân đôi lệnh. */
    data object NotSent : WriteResult<Nothing>

    /** 5xx. [detail] = `error` / `detail` thô của BE nếu có. */
    data class ServerError(val detail: String?) : WriteResult<Nothing>
}

suspend fun <T> write(block: suspend () -> T): WriteResult<T> = try {
    WriteResult.Ok(safeApiCall { block() })
} catch (e: ApiException.Forbidden) {
    WriteResult.Forbidden(e.functionCode)
} catch (e: ApiException.Business) {
    WriteResult.Rejected(e.message.orEmpty(), e.status)
} catch (e: ApiException.Network) {
    if (e.sent) WriteResult.Unknown else WriteResult.NotSent
} catch (e: ApiException.Server) {
    WriteResult.ServerError(e.detail)
} catch (e: ApiException) {
    WriteResult.ServerError(null)
}

/** Câu không có quyền kèm mã (`DESIGN-SYSTEM.md §5`, vòng 5: "Bạn không có quyền dùng chức năng này (SUPPLIER)"). */
fun forbiddenMessage(code: String?): String =
    "Bạn không có quyền dùng chức năng này" + (code?.let { " ($it)" } ?: "") + "."

/**
 * Lệnh ghi bị timeout / mất mạng: BE có thể đã ghi (dogfood edge vòng 5 — lưu khách timeout rồi bấm lại ra khách trùng).
 * Không nói "kiểm tra mạng rồi thử lại" — câu đó mời gửi lại mù.
 */
const val NOT_SENT_WRITE_MESSAGE = "Không có kết nối mạng. Kiểm tra mạng và thử lại."

const val UNKNOWN_WRITE_MESSAGE = "Chưa rõ thao tác đã được ghi nhận hay chưa. Tải lại để kiểm tra trước khi thử lại."
