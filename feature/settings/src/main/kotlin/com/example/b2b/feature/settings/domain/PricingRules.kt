package com.example.b2b.feature.settings.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import kotlin.math.roundToLong
import kotlinx.serialization.Serializable
import com.example.b2b.feature.settings.data.PolicyBody
import com.example.b2b.feature.settings.data.PolicyDto
import com.example.b2b.feature.settings.data.RuleBody
import com.example.b2b.feature.settings.data.RuleDto

/** Một lựa chọn (mã gửi BE + nhãn web). */
data class Option(val value: String, val label: String)

/** Khối phí Quốc nội / Quốc tế — ô phí giữ dạng chữ người gõ. */
@Serializable
data class FeeBlock(
    val formulaType: String = "",
    val formula: String = "",
    val adt: String = "0",
    val chd: String = "0",
    val inf: String = "0",
)

@Serializable
data class RuleDraft(
    val id: Int = 0,
    val priority: String = "1",
    val airline: String = "*",
    val ticketClass: String = "*",
    val bookingClass: String = "*",
    val tripKind: String = "DOM",
    val paxType: String = "*",
    val flightType: String = "*",
    val departType: String = "*",
    val depart: String = "*",
    val arrivalType: String = "*",
    val arrival: String = "*",
    /** Chữ số `ddMMyyyy` (ô `AppDateField` mở lịch). */
    val fromDigits: String = "",
    val toDigits: String = "",
    val adt: String = "0",
    val chd: String = "0",
    val inf: String = "0",
)

/** Nháp S61 — `SavedStateHandle` (JSON). */
@Serializable
data class PolicyDraft(
    val id: Int = 0,
    val kind: String = PricingRules.SERVICE,
    val name: String = "",
    val systemCode: String = "",
    val effectiveDigits: String = "",
    val expiryDigits: String = "",
    val status: Boolean = true,
    val partnerScope: String = "ALL",
    val partnerGroup: String? = null,
    val partnerCode: String? = null,
    val dom: FeeBlock = FeeBlock(),
    val intl: FeeBlock = FeeBlock(),
    val rules: List<RuleDraft> = emptyList(),
)

data class PolicyErrors(
    val name: String? = null,
    val system: String? = null,
    val effective: String? = null,
    val expiry: String? = null,
    val partner: String? = null,
    val dom: FeeErrors = FeeErrors(),
    val intl: FeeErrors = FeeErrors(),
) {
    val isEmpty: Boolean get() = listOf(name, system, effective, expiry, partner).all { it == null } && dom.isEmpty && intl.isEmpty
}

data class FeeErrors(
    val formulaType: String? = null,
    val formula: String? = null,
    val adt: String? = null,
    val chd: String? = null,
    val inf: String? = null,
) {
    val isEmpty: Boolean get() = listOf(formulaType, formula, adt, chd, inf).all { it == null }
}

data class RuleErrors(
    val priority: String? = null,
    val from: String? = null,
    val to: String? = null,
    val adt: String? = null,
    val chd: String? = null,
    val inf: String? = null,
) {
    val isEmpty: Boolean get() = listOf(priority, from, to, adt, chd, inf).all { it == null }
}

/** Chính sách giá S60–S62 (AC-7, AC-8) — nhãn / mã chép `pricing.enums.ts` của web. */
object PricingRules {
    const val SERVICE = "SERVICE"
    const val NCC = "NCC"
    const val PAGE_SIZE = 20
    const val SEARCH_DEBOUNCE_MS = 300L
    const val REQUIRED = "Bắt buộc"

    /** BE (`PricePolicy_Setup.sql`) trả câu này khi tên trùng — app đặt tại ô "Tên chính sách" (vòng 7 AC-6). */
    const val DUPLICATE_NAME = "Tên chính sách đã tồn tại."
    const val PERCENT_RANGE = "Phí theo % phải trong khoảng 0–100"
    const val FILL_REQUIRED = "Vui lòng điền đầy đủ các trường bắt buộc."
    const val EXPIRY_AFTER = "Ngày hết hạn phải sau ngày hiệu lực."
    const val CONFIGURE_FIRST = "Vui lòng cấu hình xong Phí NCC trước khi thêm rule."
    const val DELETE_ONLY_INACTIVE = "Chỉ được xóa chính sách ở trạng thái Không áp dụng."
    const val ALL = "*"

    val AIRLINES = listOf(
        Option("VJ", "VJ - Vietjet Air"),
        Option("VN", "VN - Vietnam Airlines"),
        Option("QH", "QH - Bamboo Airways"),
        Option("VU", "VU - Vietravel Airlines"),
        Option("BL", "BL - Pacific Airlines"),
        Option("VZ", "VZ - Thai VietJet Air"),
        Option("FD", "FD - Thai AirAsia"),
        Option("AK", "AK - AirAsia"),
        Option("TG", "TG - Thai Airways"),
        Option("MH", "MH - Malaysia Airlines"),
    )
    val SYSTEMS = AIRLINES.take(5)
    val SCOPES = listOf(Option("ALL", "Tất cả"), Option("GROUP", "Nhóm đối tác"), Option("PARTNER", "Đối tác"))
    val GROUPS = listOf(Option("LCC", "Nhóm LCC"), Option("FSC", "Nhóm FSC"), Option("TOUR", "Nhóm Tour"))
    val CLASSES = listOf("Y", "M", "K", "H", "B", "V", "A", "P", "C", "J").map { Option(it, it) }
    val TRIP_KINDS = listOf(Option("DOM", "Quốc nội"), Option("INT", "Quốc tế"))
    val PAX_TYPES = listOf(Option("ADT", "Người lớn"), Option("CHD", "Trẻ em"), Option("INF", "Trẻ sơ sinh"))
    val FLIGHT_TYPES = listOf(Option("OW", "Một chiều"), Option("RT", "Khứ hồi"), Option("MC", "Đa chặng"))
    val GEO_TYPES = listOf(Option("REGION", "Khu vực"), Option("COUNTRY", "Quốc gia"), Option("AIRPORT", "Sân bay"))
    val AIRPORTS = listOf(Option("HAN", "HAN - Nội Bài"), Option("SGN", "SGN - Tân Sơn Nhất"), Option("DAD", "DAD - Đà Nẵng"))
    val FORMULA_TYPES = listOf(Option("PER_TICKET", "Tính theo vé"), Option("PER_TRIP", "Tính theo chuyến"))
    val FORMULAS = listOf(
        Option("FB", "% giá cơ bản"),
        Option("FT", "% tổng giá vé hãng"),
        Option("DIRECT_TICKET", "Phí trực tiếp theo vé"),
        Option("DIRECT_TRIP", "Phí trực tiếp theo chuyến"),
    )

    /** Phí dịch vụ: công thức khoá cứng như web (quốc nội theo chuyến, quốc tế theo vé). */
    val SERVICE_DOM = FeeBlock("PER_TRIP", "DIRECT_TRIP", "50000", "50000", "25000")
    val SERVICE_INTL = FeeBlock("PER_TICKET", "DIRECT_TICKET", "100000", "100000", "50000")

    fun label(options: List<Option>, value: String?): String = when {
        value.isNullOrBlank() -> "—"
        value == ALL -> "Tất cả"
        else -> options.firstOrNull { it.value == value }?.label ?: value
    }

    fun formulasFor(type: String): List<Option> = when (type) {
        "PER_TICKET" -> FORMULAS.filter { it.value != "DIRECT_TRIP" }
        "PER_TRIP" -> FORMULAS.filter { it.value == "DIRECT_TRIP" }
        else -> emptyList()
    }

    fun isPercent(formula: String?): Boolean = formula == "FB" || formula == "FT"

    fun newDraft(kind: String): PolicyDraft = if (kind == SERVICE) {
        PolicyDraft(kind = SERVICE, dom = SERVICE_DOM, intl = SERVICE_INTL)
    } else {
        PolicyDraft(kind = NCC)
    }

    /** NCC: đổi loại công thức → công thức + phí về rỗng / 0; đổi công thức → phí về 0 (đơn vị đổi). */
    fun setFormulaType(b: FeeBlock, type: String): FeeBlock =
        if (b.formulaType == type) b else FeeBlock(formulaType = type, formula = formulasFor(type).singleOrNull()?.value.orEmpty())

    fun setFormula(b: FeeBlock, formula: String): FeeBlock = if (b.formula == formula) {
        b
    } else {
        b.copy(
            formula = formula,
            adt = "0",
            chd = "0",
            inf = "0"
        )
    }

    /** Khối phí của một loại hành trình. */
    fun block(d: PolicyDraft, tripKind: String): FeeBlock = if (tripKind == "INT") d.intl else d.dom

    /** NCC chỉ thêm rule khi cả hai khối đã chọn công thức. */
    fun canAddRule(d: PolicyDraft): Boolean = d.kind == SERVICE || (d.dom.formula.isNotBlank() && d.intl.formula.isNotBlank())

    // ── số ──────────────────────────────────────────────────────────────────────

    /** Ô tiền: chỉ chữ số (≤ 12); ô %: số + một dấu thập phân, 1 chữ số lẻ. */
    fun feeInput(raw: String, percent: Boolean): String {
        if (!percent) return raw.filter(Char::isDigit).take(12).trimStart('0').ifEmpty { if (raw.any(Char::isDigit)) "0" else "" }
        val t = raw.replace(',', '.').filter { it.isDigit() || it == '.' }
        val dot = t.indexOf('.')
        return if (dot < 0) t.take(3) else t.substring(0, dot).take(3) + "." + t.substring(dot + 1).replace(".", "").take(1)
    }

    fun parseFee(s: String): Double? = s.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()

    fun feeError(s: String, percent: Boolean): String? {
        val v = parseFee(s) ?: return REQUIRED
        return if (v < 0 || (percent && v > 100)) PERCENT_RANGE.takeIf { percent } ?: REQUIRED else null
    }

    /** "50.000" (tiền) / "2.5%" (phần trăm). */
    fun feeText(v: Double?, percent: Boolean): String {
        val x = v ?: 0.0
        if (percent) return (if (x == x.roundToLong().toDouble()) x.roundToLong().toString() else x.toString()) + "%"
        val digits = kotlin.math.abs(x.roundToLong()).toString()
        return digits.reversed().chunked(3).joinToString(".").reversed()
    }

    private fun num(d: Double?): String = when {
        d == null -> "0"
        d == d.roundToLong().toDouble() -> d.roundToLong().toString()
        else -> d.toString()
    }

    // ── ngày ────────────────────────────────────────────────────────────────────

    private val DMY = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)
    private val SHOW = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    fun parseDigits(digits: String): LocalDate? {
        if (digits.length != 8) return null
        return runCatching { LocalDate.parse("${digits.take(2)}/${digits.substring(2, 4)}/${digits.drop(4)}", DMY) }.getOrNull()
    }

    fun digitsOf(iso: String?): String =
        isoDate(iso)?.let { "%02d%02d%04d".format(it.dayOfMonth, it.monthValue, it.year) }.orEmpty()

    fun isoDate(iso: String?): LocalDate? = iso?.takeIf { it.length >= 10 }?.let {
        runCatching {
            LocalDate.parse(
                it.take(10)
            )
        }.getOrNull()
    }

    fun showDate(iso: String?): String = isoDate(iso)?.format(SHOW) ?: "—"

    private fun bodyDate(d: LocalDate) = "${d}T00:00:00"

    // ── danh sách S60 ───────────────────────────────────────────────────────────

    fun systemLine(code: String?): String =
        "Hệ thống: " + if (code.isNullOrBlank() || code == ALL) "Tất cả" else label(SYSTEMS + AIRLINES, code)

    /** Tên cột theo web: "Ngày hiệu lực" · "Ngày hết hạn" (web `ServiceFeeList`). */
    fun validityLine(p: PolicyDto): String =
        "Ngày hiệu lực: ${showDate(p.effectiveDate)} · Ngày hết hạn: " +
            (p.expiryDate?.let(::showDate)?.takeIf { it != "—" } ?: "Không hạn")

    fun partnerLine(p: PolicyDto): String = "Đối tác: " + when (p.partnerScope) {
        "GROUP" -> label(GROUPS, p.partnerGroupCode)
        "PARTNER" -> p.partnerCode?.takeIf { it.isNotBlank() } ?: "—"
        else -> "Tất cả"
    }

    fun scopeBadge(scope: String?): String = label(SCOPES, scope ?: "ALL")

    /** Web: cột "Ngày tạo" · "Người tạo" · "Ngày sửa" · "Người sửa". */
    fun createdLine(p: PolicyDto): String =
        "Ngày tạo: ${showDate(p.createdDate)} · Người tạo: ${p.createdByName.orEmpty().ifBlank { "—" }}"

    fun updatedLine(p: PolicyDto): String? =
        if (p.updatedDate.isNullOrBlank() && p.updatedByName.isNullOrBlank()) {
            null
        } else {
            "Ngày sửa: ${showDate(p.updatedDate)} · Người sửa: ${p.updatedByName.orEmpty().ifBlank { "—" }}"
        }

    // ── nạp / validate / body ──────────────────────────────────────────────────

    fun draftOf(p: PolicyDto): PolicyDraft = PolicyDraft(
        id = p.id,
        kind = p.policyKind ?: SERVICE,
        name = p.name.orEmpty(),
        systemCode = p.systemCode.orEmpty(),
        effectiveDigits = digitsOf(p.effectiveDate),
        expiryDigits = digitsOf(p.expiryDate),
        status = p.status,
        partnerScope = p.partnerScope ?: "ALL",
        partnerGroup = p.partnerGroupCode,
        partnerCode = p.partnerCode,
        dom = FeeBlock(p.domFormulaType.orEmpty(), p.domFormula.orEmpty(), num(p.domFeeAdt), num(p.domFeeChd), num(p.domFeeInf)),
        intl = FeeBlock(p.intlFormulaType.orEmpty(), p.intlFormula.orEmpty(), num(p.intlFeeAdt), num(p.intlFeeChd), num(p.intlFeeInf)),
        rules = p.rules.sortedBy { it.priority }.map(::ruleDraftOf),
    )

    fun ruleDraftOf(r: RuleDto) = RuleDraft(
        id = r.id,
        priority = r.priority.toString(),
        airline = r.airline ?: ALL,
        ticketClass = r.ticketClass ?: ALL,
        bookingClass = r.bookingClass ?: ALL,
        tripKind = r.tripKind ?: "DOM",
        paxType = r.paxType ?: ALL,
        flightType = r.flightType ?: ALL,
        departType = r.departType ?: ALL,
        depart = r.depart ?: ALL,
        arrivalType = r.arrivalType ?: ALL,
        arrival = r.arrival ?: ALL,
        fromDigits = digitsOf(r.departureFrom),
        toDigits = digitsOf(r.departureTo),
        adt = num(r.feeAdt),
        chd = num(r.feeChd),
        inf = num(r.feeInf),
    )

    private fun feeErrors(b: FeeBlock, ncc: Boolean): FeeErrors {
        val pct = isPercent(b.formula)
        return FeeErrors(
            formulaType = REQUIRED.takeIf { ncc && b.formulaType.isBlank() },
            formula = REQUIRED.takeIf { ncc && b.formula.isBlank() },
            adt = feeError(b.adt, pct),
            chd = feeError(b.chd, pct),
            inf = feeError(b.inf, pct),
        )
    }

    fun validate(d: PolicyDraft): PolicyErrors {
        val eff = parseDigits(d.effectiveDigits)
        val exp = d.expiryDigits.takeIf { it.isNotEmpty() }?.let(::parseDigits)
        val ncc = d.kind == NCC
        return PolicyErrors(
            name = REQUIRED.takeIf { d.name.isBlank() },
            system = REQUIRED.takeIf { d.systemCode.isBlank() },
            effective = when {
                d.effectiveDigits.isEmpty() -> REQUIRED
                eff == null -> "Ngày không hợp lệ (dd/mm/yyyy)"
                else -> null
            },
            expiry = when {
                d.expiryDigits.isEmpty() -> null
                exp == null -> "Ngày không hợp lệ (dd/mm/yyyy)"
                eff != null && !exp.isAfter(eff) -> EXPIRY_AFTER
                else -> null
            },
            partner = when {
                !ncc -> null
                d.partnerScope == "GROUP" && d.partnerGroup.isNullOrBlank() -> REQUIRED
                d.partnerScope == "PARTNER" && d.partnerCode.isNullOrBlank() -> REQUIRED
                else -> null
            },
            dom = feeErrors(d.dom, ncc),
            intl = feeErrors(d.intl, ncc),
        )
    }

    fun validateRule(r: RuleDraft, block: FeeBlock): RuleErrors {
        val pct = isPercent(block.formula)
        val from = r.fromDigits.takeIf { it.isNotEmpty() }?.let(::parseDigits)
        val to = r.toDigits.takeIf { it.isNotEmpty() }?.let(::parseDigits)
        return RuleErrors(
            priority = "Mức ưu tiên là số nguyên ≥ 1".takeIf { (r.priority.toIntOrNull() ?: 0) < 1 },
            from = "Ngày không hợp lệ (dd/mm/yyyy)".takeIf { r.fromDigits.isNotEmpty() && from == null },
            to = when {
                r.toDigits.isNotEmpty() && to == null -> "Ngày không hợp lệ (dd/mm/yyyy)"
                from != null && to != null && to.isBefore(from) -> "Ngày đến phải sau hoặc bằng ngày từ"
                else -> null
            },
            adt = feeError(r.adt, pct),
            chd = feeError(r.chd, pct),
            inf = feeError(r.inf, pct),
        )
    }

    /** Đổi loại hành trình của rule → đơn vị có thể đổi (tiền ↔ %) → phí về 0. */
    fun setTripKind(
        r: RuleDraft,
        kind: String
    ): RuleDraft = if (r.tripKind == kind) r else r.copy(tripKind = kind, adt = "0", chd = "0", inf = "0")

    /** Đổi loại điểm đi / đến: không phải Sân bay → điểm về "*". */
    fun setGeoType(type: String, current: String): String = if (type == "AIRPORT") current else ALL

    fun ruleLine(index: Int, r: RuleDraft, d: PolicyDraft): String {
        val pct = isPercent(block(d, r.tripKind).formula)
        fun f(s: String) = feeText(parseFee(s), pct)
        return "#${index + 1} · Ưu tiên ${r.priority} · ${if (r.airline == ALL) "Tất cả hãng" else r.airline} · " +
            "${if (r.bookingClass == ALL) "Mọi hạng" else r.bookingClass} · ${label(TRIP_KINDS, r.tripKind)} · " +
            "ADT ${f(r.adt)} / CHD ${f(r.chd)} / INF ${f(r.inf)}"
    }

    private fun fee(s: String) = parseFee(s) ?: 0.0

    /** Body `POST price-policy/save` — đủ như web; `Id` 0 khi tạo; rules gửi cả danh sách (BE thay toàn bộ). */
    fun body(d: PolicyDraft): PolicyBody {
        val ncc = d.kind == NCC
        val dom = if (ncc) d.dom else d.dom.copy(formulaType = SERVICE_DOM.formulaType, formula = SERVICE_DOM.formula)
        val intl = if (ncc) d.intl else d.intl.copy(formulaType = SERVICE_INTL.formulaType, formula = SERVICE_INTL.formula)
        return PolicyBody(
            id = d.id,
            policyKind = d.kind,
            name = d.name.trim(),
            systemCode = d.systemCode.ifBlank { ALL },
            effectiveDate = parseDigits(d.effectiveDigits)?.let(::bodyDate).orEmpty(),
            expiryDate = d.expiryDigits.takeIf { it.isNotEmpty() }?.let(::parseDigits)?.let(::bodyDate),
            status = d.status,
            partnerScope = if (ncc) d.partnerScope else "ALL",
            partnerGroupCode = d.partnerGroup.takeIf { ncc && d.partnerScope == "GROUP" },
            partnerCode = d.partnerCode.takeIf { ncc && d.partnerScope == "PARTNER" },
            domFormulaType = dom.formulaType,
            domFormula = dom.formula,
            domFeeAdt = fee(dom.adt),
            domFeeChd = fee(dom.chd),
            domFeeInf = fee(dom.inf),
            intlFormulaType = intl.formulaType,
            intlFormula = intl.formula,
            intlFeeAdt = fee(intl.adt),
            intlFeeChd = fee(intl.chd),
            intlFeeInf = fee(intl.inf),
            rules = d.rules.map { r ->
                RuleBody(
                    id = r.id,
                    priority = r.priority.toIntOrNull() ?: 1,
                    airline = r.airline,
                    ticketClass = r.ticketClass,
                    bookingClass = r.bookingClass,
                    tripKind = r.tripKind,
                    paxType = r.paxType,
                    flightType = r.flightType,
                    departType = r.departType,
                    depart = r.depart,
                    arrivalType = r.arrivalType,
                    arrival = r.arrival,
                    departureFrom = r.fromDigits.takeIf { it.isNotEmpty() }?.let(::parseDigits)?.let(::bodyDate),
                    departureTo = r.toDigits.takeIf { it.isNotEmpty() }?.let(::parseDigits)?.let(::bodyDate),
                    feeAdt = fee(r.adt),
                    feeChd = fee(r.chd),
                    feeInf = fee(r.inf),
                )
            },
        )
    }

    fun title(kind: String, isEdit: Boolean): String =
        (if (isEdit) "Chỉnh sửa " else "Thêm mới ") + (if (kind == NCC) "phí NCC" else "phí dịch vụ")

    fun viewTitle(kind: String) = "Chi tiết " + (if (kind == NCC) "phí NCC" else "phí dịch vụ")

    fun emptyText(kind: String) = "Chưa có chính sách ${if (kind == NCC) "phí NCC" else "phí dịch vụ"} nào."
}
