package com.example.b2b.core.designsystem

/** Năm biến thể huy hiệu C16 (`DESIGN-SYSTEM.md §4`, vòng 7). */
enum class TagKind { Info, Success, Pending, Failed, Neutral }

/**
 * Chữ trạng thái → biến thể huy hiệu, theo bảng chữ của `StatusCell.getStatusColor` ở web (`WEB-PARITY.md §4`).
 * Không khớp bảng nào → [TagKind.Info] (web: xanh dương). Web tự lệch giữa trang danh sách và chi tiết ở ba chữ
 * "Không hoạt động / Dừng / Khoá" (đỏ ở chi tiết, xám ở danh sách) — app chọn đỏ (`DECISIONS.md` pha I vòng 7).
 */
fun statusKind(text: String?): TagKind {
    val t = text?.trim()?.lowercase().orEmpty()
    if (t.isEmpty()) return TagKind.Neutral
    return when {
        t in NEUTRAL -> TagKind.Neutral
        t in FAILED || t.startsWith("hủy") || t.startsWith("huỷ") || t.startsWith("đã hủy") || t.startsWith("đã huỷ") -> TagKind.Failed
        t in PENDING || t.startsWith("chờ duyệt") || t.startsWith("chờ thanh toán") -> TagKind.Pending
        t in SUCCESS -> TagKind.Success
        else -> TagKind.Info
    }
}

private val SUCCESS = setOf(
    "đã duyệt", "hoạt động", "áp dụng", "thành công", "đã thanh toán", "hoàn thành", "đã xuất vé", "đã xác nhận",
    "kích hoạt", "đúng lịch", "đã hạ cánh",
)
private val PENDING = setOf(
    "chờ duyệt", "chờ thanh toán", "chưa thanh toán", "chưa duyệt", "thanh toán 1 phần", "thanh toán một phần",
    "giữ chỗ", "đang giữ chỗ", "đang thực hiện", "chờ hoàn", "chờ xử lý", "đổi giờ",
)
private val FAILED = setOf(
    "từ chối", "thất bại", "khóa", "khoá", "bị khóa", "bị khoá", "tạm dừng", "dừng hoạt động", "ngưng hoạt động",
    "không hoạt động", "hủy chuyến", "huỷ chuyến", "quá hạn",
)
private val NEUTRAL = setOf("không áp dụng", "đã void", "void", "hết hạn", "đã đóng", "chưa giữ chỗ", "đã hoàn", "đã hoàn tiền")
