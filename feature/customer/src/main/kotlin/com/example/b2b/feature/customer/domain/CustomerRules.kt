package com.example.b2b.feature.customer.domain

import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.example.b2b.core.designsystem.DmyDate
import com.example.b2b.core.model.Money
import com.example.b2b.core.model.Validation
import com.example.b2b.feature.customer.data.CustomerDto

/** Hai loại khách — chữ BE nguyên văn (`CustomerType`). */
enum class CustomerType(val label: String) {
    PERSONAL("Cá nhân"),
    BUSINESS("Doanh nghiệp"),
    ;

    companion object {
        /** BE trả "Doanh nghiệp" → BUSINESS; còn lại (kể cả rỗng) → Cá nhân như web. */
        fun of(raw: String?): CustomerType = if (raw?.trim() == BUSINESS.label) BUSINESS else PERSONAL
    }
}

/** Bộ lọc S27 (`ARCHITECTURE.md §6` `CustomerFilter`): `type` / `status` null = Tất cả; `status` "1" / "0" như web. */
data class CustomerFilter(
    val keyword: String = "",
    val type: CustomerType? = null,
    val status: String? = null,
    val groupId: Int? = null,
    val groupName: String? = null,
) {
    val isFiltered: Boolean get() = keyword.isNotBlank() || type != null || status != null || groupId != null
}

/** Nháp S29 (`CustomerDraft`). Ngày sinh lưu chữ số `ddMMyyyy` (ô `AppDateField` mở lịch). */
@Serializable
data class CustomerDraft(
    val id: Int = 0,
    val type: CustomerType = CustomerType.PERSONAL,
    val fullName: String = "",
    val phone: String = "",
    val email: String = "",
    val dobDigits: String = "",
    val taxCode: String = "",
    val contactPerson: String = "",
    val groupId: Int? = null,
    val groupName: String? = null,
    val address: String = "",
    val note: String = "",
)

/** Lỗi tại ô của S29 — null = hợp lệ. */
data class CustomerErrors(
    val fullName: String? = null,
    val phone: String? = null,
    val email: String? = null,
    val dob: String? = null,
) {
    val isEmpty: Boolean get() = fullName == null && phone == null && email == null && dob == null
}

/** Nháp S32 (`GroupDraft`): chiết khấu giữ chuỗi người gõ, [color] là một trong [GroupColors.ALL]. */
@Serializable
data class GroupDraft(
    val id: Int = 0,
    val groupCode: String? = null,
    val name: String = "",
    val criteria: String = "",
    val discount: String = "0",
    val color: GroupColor = GroupColors.DEFAULT,
    val description: String = "",
)

data class GroupErrors(val name: String? = null, val criteria: String? = null, val discount: String? = null) {
    val isEmpty: Boolean get() = name == null && criteria == null && discount == null
}

@Serializable
data class GroupColor(val name: String, val hex: String)

/** 6 màu nhóm của web (`UpsertCustomerGroupModal.tsx`) — BE lưu hex. Dữ liệu, không phải token. */
object GroupColors {
    val ALL = listOf(
        GroupColor("Vàng", "#D97706"),
        GroupColor("Tím", "#7C3AED"),
        GroupColor("Xanh", "#1D4ED8"),
        GroupColor("Lá", "#059669"),
        GroupColor("Đỏ", "#DC2626"),
        GroupColor("Xám", "#64748B"),
    )
    val DEFAULT = ALL[2]

    /** Hex (không phân biệt hoa thường) hoặc tên preset → màu; lạ / rỗng → Xanh (như `normalizeGroupColor` của web). */
    fun of(raw: String?): GroupColor {
        val t = raw?.trim().orEmpty()
        return ALL.firstOrNull { it.hex.equals(t, ignoreCase = true) || it.name.equals(t, ignoreCase = true) } ?: DEFAULT
    }

    /** `#RRGGBB` → ARGB (cho `Color(...)`); hex hỏng → null (UI dùng màu mặc định). */
    fun argb(raw: String?): Long? {
        val t = raw?.trim()?.removePrefix("#") ?: return null
        if (t.length != 6) return null
        val rgb = t.toLongOrNull(16) ?: return null
        return 0xFF000000L or rgb
    }
}

object CustomerRules {
    const val PAGE_SIZE = 20
    const val TAB_PAGE_SIZE = 10
    const val SEARCH_DEBOUNCE_MS = 300L
    const val MAX_PHONE = Validation.MAX_PHONE

    /** `Status` "1" = Hoạt động (BE `StatusEnum`). */
    fun isActive(status: String?): Boolean = status?.trim() == "1"

    /** Nháp từ chi tiết khi sửa — field BE nhận đều có trên form; ngày sinh ISO → chữ số `ddMMyyyy`. */
    fun draftOf(d: CustomerDto): CustomerDraft = CustomerDraft(
        id = d.id,
        type = CustomerType.of(d.customerType),
        fullName = d.fullName.orEmpty(),
        phone = d.phone.orEmpty(),
        email = d.email.orEmpty(),
        dobDigits = DmyDate.digits(isoDate(d.dateOfBirth)),
        taxCode = d.taxCode.orEmpty(),
        contactPerson = d.contactPerson.orEmpty(),
        groupId = d.customerGroupId,
        groupName = d.customerGroupName?.takeIf { it.isNotBlank() },
        address = d.address.orEmpty(),
        note = d.note.orEmpty(),
    )

    /** Chỉ giữ chữ số (ô "Số điện thoại *" chỉ số), tối đa 15. */
    fun phoneInput(raw: String): String = raw.filter(Char::isDigit).take(MAX_PHONE)

    fun validate(d: CustomerDraft, today: LocalDate = LocalDate.now()): CustomerErrors {
        val name = if (d.fullName.isBlank()) {
            if (d.type == CustomerType.BUSINESS) "Vui lòng nhập tên công ty" else "Vui lòng nhập họ và tên"
        } else if (d.fullName.length > MAX_NAME) {
            "Tối đa $MAX_NAME ký tự"
        } else {
            null
        }
        val phone = if (d.phone.isBlank()) "Vui lòng nhập số điện thoại" else null
        val email = if (d.email.isNotBlank() && !Validation.isValidEmail(d.email)) "Email không hợp lệ" else null
        val dob = if (d.type == CustomerType.PERSONAL && d.dobDigits.isNotBlank()) {
            val date = DmyDate.parseDigits(d.dobDigits)
            when {
                d.dobDigits.length < 8 || date == null -> "Ngày sinh không hợp lệ (dd/mm/yyyy)"
                date.isAfter(today) -> "Ngày sinh không được sau hôm nay"
                else -> null
            }
        } else {
            null
        }
        return CustomerErrors(name, phone, email, dob)
    }

    /**
     * Body `POST customer/upsert` — đúng 11 field BE nhận, **không** `F2UserId` (DECISIONS pha V vòng 5 "Khách hàng").
     * Ô không áp dụng theo loại gửi `null` (ca biên "đổi loại Doanh nghiệp ↔ Cá nhân"): cá nhân → MST / người liên hệ null;
     * doanh nghiệp → ngày sinh null. `DateOfBirth` = `yyyy-MM-dd` hoặc null.
     */
    fun upsertBody(d: CustomerDraft): JsonObject = buildJsonObject {
        val business = d.type == CustomerType.BUSINESS
        put("Id", d.id)
        put("FullName", d.fullName.trim())
        put("Phone", d.phone.trim())
        put("Email", d.email.trim())
        put("CustomerType", d.type.label)
        put("TaxCode", if (business) JsonPrimitive(d.taxCode.trim()) else JsonNull)
        put("ContactPerson", if (business) JsonPrimitive(d.contactPerson.trim()) else JsonNull)
        val dob = if (business) null else DmyDate.parseDigits(d.dobDigits)
        put("DateOfBirth", dob?.toString()?.let(::JsonPrimitive) ?: JsonNull)
        put("Address", d.address.trim())
        put("Note", d.note.trim())
        put("CustomerGroupId", d.groupId?.let(::JsonPrimitive) ?: JsonNull)
    }

    fun groupDraftOf(id: Int, code: String?, name: String?, criteria: String?, discount: String?, color: String?, description: String?) =
        GroupDraft(
            id = id,
            groupCode = code?.takeIf { it.isNotBlank() },
            name = name.orEmpty(),
            criteria = criteria.orEmpty(),
            discount = discount.orEmpty().replace("%", "").trim().ifBlank { "0" },
            color = GroupColors.of(color),
            description = description.orEmpty(),
        )

    /** "10" · "10,5" · "10.5" → số; rỗng → 0 (mặc định); không phải số → null. */
    fun parseDiscount(raw: String): Double? {
        val t = raw.trim().replace(',', '.')
        if (t.isEmpty()) return 0.0
        return t.toDoubleOrNull()?.takeIf { !it.isNaN() && !it.isInfinite() }
    }

    fun validateGroup(g: GroupDraft): GroupErrors {
        val d = parseDiscount(g.discount)
        return GroupErrors(
            name = if (g.name.isBlank()) "Vui lòng nhập tên nhóm" else null,
            criteria = if (g.criteria.isBlank()) "Vui lòng nhập tiêu chí phân loại" else null,
            discount = if (d == null || d < 0.0 || d > 100.0) "Chiết khấu phải từ 0 đến 100" else null,
        )
    }

    /** Body `POST customer-group/upsert`: `GroupCode` chỉ gửi khi sửa (tạo: BE tự sinh). */
    fun groupBody(g: GroupDraft): JsonObject = buildJsonObject {
        put("Id", g.id)
        if (g.groupCode != null) put("GroupCode", g.groupCode)
        put("GroupName", g.name.trim())
        put("Criteria", g.criteria.trim())
        put("Description", g.description.trim())
        put("GroupColor", g.color.hex)
        val d = parseDiscount(g.discount) ?: 0.0
        if (d == Math.floor(d)) put("Discount", d.toLong()) else put("Discount", d)
    }

    /** ISO `yyyy-MM-ddTHH:mm:ss` (DateTime .NET) → ngày; null / hỏng → null. */
    fun isoDate(raw: String?): LocalDate? = raw?.trim()?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** Ngày ISO → `dd/mm/yyyy`; null → "—". */
    fun date(raw: String?): String = isoDate(raw)?.let(DmyDate::format) ?: "—"

    /** Điểm (decimal) → "1.234" (nhóm nghìn kiểu vi-VN, không đơn vị). */
    fun points(v: Double): String = Money.vnd(v).removeSuffix(Money.NBSP + "đ")

    /**
     * Điểm BE trả dạng chuỗi N0 kiểu en-US ("54,500") hoặc đã vi-VN ("20.125") → một định dạng "54.500" (vòng 7, AC-4).
     * Đọc bằng `Money.parse` (vòng 11 AC-1); không phải số nguyên (thập phân "12,5", chữ lạ) → giữ nguyên chuỗi BE.
     */
    fun pointsText(raw: String?): String {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty()) return "0"
        val v = Money.parse(t) ?: return t
        return if (v == kotlin.math.floor(v)) points(v) else t
    }

    /** Họ tên / tên công ty tối đa 100 ký tự tại ô (vòng 7, AC-6). */
    const val MAX_NAME = 100

    /** Dòng phụ dòng khách: "{TotalOrders} đơn · {TotalRevenue}". */
    fun ordersLine(totalOrders: Int, totalRevenue: Double): String = "$totalOrders đơn · ${Money.vnd(totalRevenue)}"

    /**
     * Mã KH rỗng → "—" như web (`CustomerInfoTab` để trống). Không suy ra "đã xoá hồ sơ": khách thiếu `ExtraInfo` vẫn
     * "Hoạt động" trên web (báo cáo test 2026-10-01 A-03 — tester).
     */
    fun codeLabel(code: String?): String = code?.takeIf { it.isNotBlank() } ?: "—"

    /** Chữ trạng thái BE nguyên văn → huy hiệu cảnh báo (C16) khi là huỷ / thất bại / lỗi (dogfood newbie vòng 5). */
    fun isBadStatus(text: String): Boolean {
        val t = text.lowercase()
        return listOf("hủy", "huỷ", "thất bại", "lỗi", "hết hạn", "hoàn tiền", "chưa thanh toán", "chờ").any { it in t }
    }
}
