@file:Suppress("ktlint:standard:max-line-length")

package com.example.b2b.core.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Một mục "Thuật ngữ thường gặp" (vòng 7 AC-6): [term] là chữ hiện trên app, [meaning] là lời giải nghĩa. */
data class GlossaryEntry(val term: String, val meaning: String, val aliases: List<String> = emptyList())

/**
 * Chú giải thuật ngữ chuyên ngành hiện trên app — nội dung **tĩnh** (không có API). Nguồn duy nhất cho mục
 * "Thuật ngữ thường gặp" ở S68 và tấm giải nghĩa mở từ [InfoHint] (không mã màn mới — `DECISIONS.md` pha V vòng 7).
 */
object Glossary {
    val entries: List<GlossaryEntry> = listOf(
        GlossaryEntry(
            "PNR",
            "Mã đặt chỗ do hãng bay hoặc hệ thống đặt chỗ cấp cho một chuyến đi (thường 6 ký tự). Dùng để tra cứu và xuất vé."
        ),
        GlossaryEntry(
            "ET (vé điện tử)",
            "Vé điện tử: vé đã xuất, lưu trên hệ thống của hãng, không có vé giấy. Mã vé thường bắt đầu bằng ET.",
            listOf("ET", "E-ticket", "Vé điện tử")
        ),
        GlossaryEntry(
            "Void vé",
            "Huỷ vé đã xuất trong thời hạn cho phép (thường trong ngày xuất vé, tuỳ hãng) để không mất phí hoàn.",
            listOf("Void", "Đã void")
        ),
        GlossaryEntry(
            "F1 · F2 · F3",
            "Cấp đại lý: F1 làm việc trực tiếp với DemoTravel, F2 là đại lý con do F1 quản lý, F3 là khách của đại lý.",
            listOf("F1", "F2", "F3")
        ),
        GlossaryEntry("NCC", "Nhà cung cấp — bên bán vé và nhận tiền nạp quỹ của đại lý (ở đây là DemoTravel).", listOf("Nhà cung cấp")),
        GlossaryEntry("Topup", "Nạp tiền vào số dư (quỹ) để dùng thanh toán vé.", listOf("Nạp tiền")),
        GlossaryEntry("Duyệt CT", "Duyệt chứng từ: xác nhận phiếu nạp tiền đã nhận đủ để số dư được cộng.", listOf("Duyệt chứng từ")),
        GlossaryEntry(
            "TK Nợ · TK Có",
            "Tài khoản ghi nợ (tiền ra) và tài khoản ghi có (tiền vào) của một bút toán.",
            listOf("TK Nợ", "TK Có")
        ),
        GlossaryEntry(
            "ADT · CHD · INF",
            "Loại hành khách: ADT người lớn (từ 12 tuổi) · CHD trẻ em (2–11 tuổi) · INF em bé (dưới 2 tuổi, ngồi cùng người lớn).",
            listOf("ADT", "CHD", "INF")
        ),
        GlossaryEntry(
            "1A",
            "Mã của hệ thống đặt chỗ Amadeus (một GDS). \"Mặt booking 1A\" là nội dung đặt chỗ lấy từ Amadeus.",
            listOf("1A")
        ),
        GlossaryEntry(
            "GDS",
            "Hệ thống phân phối toàn cầu (như Amadeus, Sabre) — nơi các hãng bay và đại lý giữ chỗ và xuất vé.",
            listOf("GDS")
        ),
        GlossaryEntry(
            "Mặt booking",
            "Nội dung đặt chỗ ở dạng văn bản của hệ thống GDS: hành khách, chuyến bay, tình trạng chỗ, hạn xuất vé.",
            listOf("Mặt booking GDS")
        ),
        GlossaryEntry(
            "Block · Charter",
            "Block: ghế hãng bán sẵn theo lô với giá và điều kiện riêng. Charter: chuyến bay thuê riêng, không phải chuyến thường lệ.",
            listOf("Block", "Charter")
        ),
        GlossaryEntry(
            "Lao động · Du học",
            "Loại vé dành cho người đi làm việc hoặc du học, có điều kiện hành lý và giá riêng.",
            listOf("Lao động", "Du học")
        ),
        GlossaryEntry(
            "Hãng bay",
            "Mã hãng bay (2 ký tự IATA), ví dụ VJ là Vietjet, VN là Vietnam Airlines, QH là Bamboo Airways, VU là Vietravel Airlines, BL là Pacific Airlines.",
            listOf("VJ", "VN", "QH", "VU", "BL", "Hãng")
        ),
        GlossaryEntry(
            "Xách tay · Ký gửi",
            "Hành lý xách tay mang lên khoang cabin · hành lý ký gửi làm thủ tục và đưa xuống hầm máy bay. Mỗi loại có mức cân nặng riêng theo hạng vé.",
            listOf("Xách tay", "Ký gửi", "Hành lý")
        ),
        GlossaryEntry(
            "Hạng vé / hạng đặt chỗ",
            "Khoang (phổ thông, thương gia…) và mã hạng đặt chỗ của hãng (ví dụ L1DLX, E). Mã hạng quyết định giá, hành lý và điều kiện đổi / hoàn.",
            listOf("Hạng vé", "Hạng đặt chỗ", "Hạng")
        ),
        GlossaryEntry("Chưa giao", "Đơn chưa được giao cho nhân viên nào xử lý.", listOf("Chưa giao đơn")),
        GlossaryEntry("23K", "Hành lý ký gửi 23 kg (K = kilôgam) được tính trong giá vé.", listOf("23KG")),
        GlossaryEntry(
            "Được phép xuất",
            "Đại lý được phép xuất vé cho đơn: đơn đã đủ điều kiện thanh toán / hạn mức.",
            listOf("Được phép xuất vé")
        ),
        GlossaryEntry("Đã TT", "Đã thanh toán.", listOf("Đã thanh toán")),
        GlossaryEntry(
            "Trạng thái TT",
            "Trạng thái thanh toán của đơn: đã trả, chưa trả hay trả một phần.",
            listOf("Trạng thái thanh toán")
        ),
        GlossaryEntry(
            "Mã nhóm quyền (SL, MG…)",
            "Mã ngắn (tối đa 6 ký tự) do đại lý đặt cho một nhóm quyền, ví dụ SL, MG. Người trong cùng nhóm có cùng quyền.",
            listOf("SL", "MG", "Nhóm quyền")
        ),
        GlossaryEntry(
            "Ghi đè quyền",
            "Chín ô tick riêng của một tài khoản; khi có, quyền này thắng quyền của nhóm. Đổi ở \"Sửa thông tin\" của tài khoản.",
            listOf("Ghi đè")
        ),
    )

    /** Tra theo chữ hiện trên app (không phân biệt hoa thường, khớp tên mục hoặc bí danh). */
    fun find(term: String): GlossaryEntry? {
        val t = term.trim().lowercase()
        return entries.firstOrNull { e -> e.term.lowercase() == t || e.aliases.any { it.lowercase() == t } }
    }
}

/** Nút ⓘ cạnh một nhãn: chạm mở tấm C12 giải nghĩa [term] (không có trong [Glossary] thì không vẽ gì). */
@Composable
fun InfoHint(term: String, modifier: Modifier = Modifier) {
    val entry = Glossary.find(term) ?: return
    var open by rememberSaveable(term) { mutableStateOf(false) }
    Box(
        modifier
            .size(48.dp) // vùng chạm tối thiểu 48dp (vòng 9); icon vẫn 18dp
            .clickable(role = Role.Button, onClickLabel = "Giải nghĩa $term") { open = true }
            .semantics { contentDescription = "Giải nghĩa: $term" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Lucide.Info,
            contentDescription = null,
            tint = if (LocalOnPrimaryBar.current) AppColors.OnPrimary else AppColors.TextMuted,
            modifier = Modifier.size(18.dp),
        )
    }
    if (open) {
        AppBottomSheet(title = entry.term, onDismiss = { open = false }) {
            Text(entry.meaning, fontSize = AppType.Base, color = AppColors.Text)
            Box(Modifier.size(AppSpace.Sm))
        }
    }
}
