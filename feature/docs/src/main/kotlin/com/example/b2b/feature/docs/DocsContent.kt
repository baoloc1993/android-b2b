package com.example.b2b.feature.docs

import com.example.b2b.core.designsystem.Glossary
import com.example.b2b.core.designsystem.GlossaryEntry

/**
 * Nội dung tĩnh S68 / S69 (AC-12, AC-13) — chép web `cb639f0`:
 * `src/pages/docs/DocsGuidePage.tsx` (`guidesData`), `src/shared/constants/offices.ts`,
 * `src/pages/docs/DocsContactPage.tsx` (giờ làm việc). BE không có API (ARCHITECTURE §5 `static-docs`).
 * Đừng "chuẩn hoá" chữ / số điện thoại: người dùng đối chiếu với web, khác một ký tự là nghi ngờ.
 * Ngoại lệ vòng 7 (AC-6, `DECISIONS.md` pha I vòng 7): các dòng **chỉ đường** theo menu CỦA APP (không phải menu web), bỏ
 * bước ngôn ngữ / in thử mà app không có; thêm mục 7 "Thuật ngữ thường gặp".
 */
data class GuideItem(
    /** `id` của web — khoá ổn định cho mục đang mở (sống qua xoay màn). */
    val id: Int,
    val title: String,
    val description: String,
    val tags: List<String>,
    val steps: List<String>,
    /** Mục "Thuật ngữ thường gặp": thay "Các bước thực hiện" bằng danh sách thuật ngữ + lời giải. */
    val glossary: List<GlossaryEntry> = emptyList(),
)

/** Văn phòng: [name] = `shortName` của web (tiêu đề thẻ ở trang liên hệ); [phones] giữ nguyên tiền tố "Tel". */
data class Office(val name: String, val address: String, val phones: List<String>)

/** Một khung giờ ở khối "Giờ làm việc & Hỗ trợ". */
data class WorkingHours(val day: String, val time: String)

object DocsContent {
    val guides: List<GuideItem> = listOf(
        GuideItem(
            id = 1,
            title = "Hướng dẫn quản lý đơn hàng vé máy bay",
            description = "Hướng dẫn đầy đủ về quy trình tạo, xử lý và hoàn thành đơn hàng vé máy bay trong hệ thống DemoTravel Agency.",
            tags = listOf("Vé máy bay", "Đơn hàng"),
            steps = listOf(
                "Truy cập menu Quản lý đơn hàng",
                "Sử dụng bộ lọc tìm kiếm để tra cứu đơn theo mã, trạng thái hoặc khách hàng",
                "Nhấn vào mã đơn hàng để xem chi tiết toàn bộ thông tin",
                "Cập nhật trạng thái đơn hàng và thực hiện xuất vé điện tử",
                "Xuất hóa đơn GTGT nếu khách hàng yêu cầu",
            ),
        ),
        GuideItem(
            id = 2,
            title = "Hướng dẫn quản lý đặt chỗ (PNR)",
            description = "Giải thích quy trình quản lý mã đặt chỗ PNR, theo dõi trạng thái và xử lý các tình huống đặt chỗ.",
            tags = listOf("Vé máy bay", "PNR", "Booking"),
            steps = listOf(
                "Truy cập menu Dịch vụ → Quản lý đặt chỗ (hoặc Vé máy bay → Danh sách đặt chỗ)",
                "Tìm kiếm theo mã PNR, hãng bay hoặc khách hàng",
                "Theo dõi đếm ngược thời gian giữ chỗ để xuất vé đúng hạn",
                "Sử dụng chức năng Tách code để phân chia số chỗ khi cần",
                "Xử lý hoàn vé và hủy chỗ theo quy trình hãng bay",
            ),
        ),
        GuideItem(
            id = 3,
            title = "Hướng dẫn quản lý tài chính — Nhà cung cấp",
            description = "Hướng dẫn nạp quỹ xuất vé, theo dõi lịch sử giao dịch với các nhà cung cấp GDS.",
            tags = listOf("Tài chính", "Nhà cung cấp", "GDS"),
            steps = listOf(
                "Truy cập menu Nhà cung cấp → Topup quỹ (nạp quỹ xuất vé)",
                "Nhập thông tin nhà cung cấp, số tiền và mã tham chiếu chuyển khoản",
                "Theo dõi số dư tài khoản GDS theo thời gian thực",
                "Kiểm tra lịch sử thanh toán để đối soát với nhà cung cấp",
            ),
        ),
        GuideItem(
            id = 4,
            title = "Hướng dẫn quản lý đại lý F2",
            description = "Quy trình quản lý mạng lưới đại lý F2, nạp tiền và theo dõi quỹ tiền.",
            tags = listOf("Tài chính", "Đại lý F2"),
            steps = listOf(
                "Truy cập menu Đại lý F2 → Danh mục đại lý",
                "Kiểm tra số dư quỹ và cảnh báo số dư thấp",
                "Thực hiện nạp tiền F2 khi đại lý yêu cầu",
                "Xem lịch sử giao dịch và đối soát thanh toán",
            ),
        ),
        GuideItem(
            id = 5,
            title = "Hướng dẫn cài đặt chính sách giá",
            description = "Thiết lập bảng giá, phí service và chiết khấu đại lý cho từng loại dịch vụ.",
            tags = listOf("Cài đặt", "Giá"),
            steps = listOf(
                "Truy cập menu Cài đặt → Chính sách giá",
                "Cấu hình giá base cho từng hãng bay và loại vé",
                "Thiết lập phí service theo đại lý và nhóm khách hàng",
                "Áp dụng chiết khấu đặc biệt cho đại lý F2",
            ),
        ),
        GuideItem(
            id = 6,
            title = "Hướng dẫn cấu hình mặt vé (E-ticket)",
            description = "Hướng dẫn thiết lập mẫu vé điện tử, logo và định dạng xuất vé.",
            tags = listOf("Cài đặt", "E-ticket"),
            steps = listOf(
                "Truy cập menu E-ticket → Mặt vé",
                "Chọn mẫu vé điện tử cần dùng",
                "Upload logo và tùy chỉnh thông tin hiển thị",
                "Nhấn Xem trước để kiểm tra, rồi nhấn Cập nhật để lưu",
            ),
        ),
        // Vòng 7 AC-6: mục thứ 7 — chú giải thuật ngữ, nội dung từ `Glossary` (nguồn duy nhất, dùng chung với nút ⓘ).
        GuideItem(
            id = 7,
            title = "Thuật ngữ thường gặp",
            description = "Giải nghĩa các chữ viết tắt và thuật ngữ chuyên ngành hiện trên app " +
                "(PNR, ET, F2, NCC, Topup, ADT / CHD / INF…).",
            tags = listOf("Thuật ngữ"),
            steps = emptyList(),
            glossary = Glossary.entries,
        ),
    )

    val offices: List<Office> = listOf(
        Office(
            name = "Hà Nội, Việt Nam",
            address = "Tầng 5, số 1 Phố Demo, Hà Nội",
            phones = listOf("Tel (+84) 900 000 001"),
        ),
        Office(
            name = "Hồ Chí Minh, Việt Nam",
            address = "số 2 Đường Demo, TP.HCM",
            phones = listOf("Tel 0700-000-004"),
        ),
        Office(
            name = "Osaka, Nhật Bản",
            address = "〒000-0000 Osaka (địa chỉ demo)",
            phones = listOf("Tel 06-0000-0005"),
        ),
        Office(
            name = "Paris, Pháp",
            address = "1 Rue Demo, 75000 Paris",
            phones = listOf("Tel (+33) 100 000 007"),
        ),
    )

    const val COMPANY_LEGAL_NAME = "CÔNG TY TNHH DEMOTRAVEL"
    const val COMPANY_EMAIL = "airticket@example.com"
    val companyPhones: List<String> = listOf("(+84) 900 000 001", "(+84) 24 0000 0002", "(+84) 24 0000 0003")
    const val COMPANY_ZALO_OA = "0900 000 001"
    const val ACCOUNTING_EMAIL = "ketoan@example.com"

    const val HOURS_INTRO = "Chúng tôi luôn sẵn sàng hỗ trợ bạn trong các khung giờ sau:"
    val workingHours: List<WorkingHours> = listOf(
        WorkingHours("Thứ 2 — Thứ 6", "08:00 — 22:00"),
        WorkingHours("Thứ 7", "08:00 — 18:00"),
        WorkingHours("Chủ nhật", "09:00 — 17:00"),
    )
}
