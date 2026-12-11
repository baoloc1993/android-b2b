package com.example.b2b.feature.booking.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.serialization.Serializable
import com.example.b2b.core.model.Money
import com.example.b2b.core.model.OrderLabels
import com.example.b2b.core.model.Validation
import com.example.b2b.feature.booking.data.BagRequest
import com.example.b2b.feature.booking.data.BaggageItemDto
import com.example.b2b.feature.booking.data.BaggageRouteDto
import com.example.b2b.feature.booking.data.ContactRequest
import com.example.b2b.feature.booking.data.CreateOrderRequest
import com.example.b2b.feature.booking.data.PaxRequest
import com.example.b2b.feature.booking.data.SessionInfoDto
import com.example.b2b.feature.booking.data.VoucherDto
import com.example.b2b.feature.booking.data.VoucherRequest

/**
 * Một khách trong form S15. [index] là số thứ tự **chạy 1..N qua mọi loại khách** — BE đánh `Index` lại
 * từ 1 theo từng loại, gửi nguyên sẽ trùng khoá (người lớn 1 = trẻ em 1) và `create-order` ném lỗi
 * (DECISIONS pha I vòng 3). Ngày gõ dạng `dd/MM/yyyy`.
 */
@Serializable
data class PaxDraft(
    val index: Int,
    val type: String,
    val typeIndex: Int,
    val gender: String = "M",
    val lastName: String = "",
    val firstName: String = "",
    val birthday: String = "",
    val documentType: String = "CCCD",
    val documentNumber: String = "",
    val nationality: String = "VNM",
    val documentCountry: String = "VNM",
    val documentExpired: String = "",
    val minDate: String? = null,
    val maxDate: String? = null,
) {
    val fullName: String get() = listOf(lastName.trim(), firstName.trim()).filter { it.isNotEmpty() }.joinToString(" ")
}

@Serializable
data class ContactDraft(
    val sameAsPax1: Boolean = true,
    val fullName: String = "",
    val phone: String = "",
    val email: String = "",
)

/** Khách + liên hệ + hành lý + tick điều khoản (`ARCHITECTURE.md §6` `BookingDraft`); voucher giữ riêng. */
@Serializable
data class BookingDraft(
    val passengers: List<PaxDraft> = emptyList(),
    val contact: ContactDraft = ContactDraft(),
    /** Khoá `"{paxIndex}|{DEP}-{ARR}"` → `Type|Unit` của gói đã chọn (không có = 0 KG mặc định). */
    val baggages: Map<String, String> = emptyMap(),
    val acceptTerms: Boolean = false,
) {
    /** Số khách từng loại — bản nháp mang qua "Tìm lại" chỉ điền lại khi khớp. */
    fun counts(): Map<String, Int> = passengers.groupingBy { it.type }.eachCount()

    /** Bản mang qua "Tìm lại": chỉ khách + liên hệ. */
    fun carry(): BookingDraft = copy(baggages = emptyMap(), acceptTerms = false)

    /** Đã gõ gì chưa (khác form mới tinh) — chỉ nháp có chữ mới đáng lưu đĩa / hỏi "Tiếp tục nháp?". */
    fun hasContent(): Boolean = passengers.any {
        it.lastName.isNotBlank() || it.firstName.isNotBlank() || it.birthday.isNotBlank() ||
            it.documentNumber.isNotBlank() || it.documentExpired.isNotBlank()
    } || (!contact.sameAsPax1 && contact.fullName.isNotBlank()) || contact.phone.isNotBlank() || contact.email.isNotBlank()
}

/** Ô nào hiện theo hãng / tuyến / loại khách — chép `getPassengerFieldConfig` của web. */
data class PaxFields(
    val birthday: Boolean,
    val documentType: Boolean,
    val documentNumber: Boolean,
    val documentLabel: String,
    val passportExtras: Boolean,
) {
    val requiredCount: Int get() = listOf(birthday, documentNumber, passportExtras).count { it }

    companion object {
        fun of(isVJ: Boolean, flightType: String?, paxType: String): PaxFields = when {
            isVJ && flightType.equals("DOMVN", ignoreCase = true) ->
                PaxFields(
                    birthday = true,
                    documentType = true,
                    documentNumber = true,
                    documentLabel = "Số CCCD/Hộ chiếu",
                    passportExtras = false
                )
            isVJ -> PaxFields(
                birthday = true,
                documentType = false,
                documentNumber = true,
                documentLabel = "Số hộ chiếu",
                passportExtras = true
            )
            paxType == "ADT" -> PaxFields(
                birthday = false,
                documentType = false,
                documentNumber = false,
                documentLabel = "",
                passportExtras = false
            )
            else -> PaxFields(birthday = true, documentType = false, documentNumber = false, documentLabel = "", passportExtras = false)
        }
    }
}

/** Gói hành lý bấm chọn được của một chặng. */
data class BaggageOption(val key: String, val label: String, val priceLabel: String, val item: BaggageItemDto)

object Booking {
    /** STRICT: `31/02` là lỗi, không tự lùi về 28/02 rồi gửi lên (dogfood breaker vòng 3). */
    val DMY: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(java.time.format.ResolverStyle.STRICT)

    /** Khách theo `Passengers[]` của BE, đánh số chạy 1..N; [carried] điền lại nếu cùng số khách từng loại. */
    fun newDraft(info: SessionInfoDto, carried: BookingDraft?): BookingDraft {
        val slots = info.passengers.sortedWith(compareBy({ TYPE_ORDER.indexOf(it.type).let { i -> if (i < 0) 9 else i } }, { it.index }))
        val fresh = slots.mapIndexed { i, s ->
            PaxDraft(
                index = i + 1,
                type = s.type,
                typeIndex = s.index,
                minDate = s.minDate,
                maxDate = s.maxDate
            )
        }
        val base = BookingDraft(passengers = fresh)
        if (carried == null || carried.counts() != base.counts()) return base
        val merged = fresh.map { f ->
            val old = carried.passengers.firstOrNull { it.type == f.type && it.typeIndex == f.typeIndex } ?: return@map f
            old.copy(index = f.index, minDate = f.minDate, maxDate = f.maxDate)
        }
        return base.copy(passengers = merged, contact = carried.contact)
    }

    /** Khoá nháp theo chuyến: hãng + số hiệu + giờ đi từng chặng + tiền tệ (mã phiên tìm đổi mỗi lần tìm lại nên không dùng). */
    fun flightKey(info: SessionInfoDto, currency: String): String? {
        val legs = info.items.filter { it.depDateTime.isNotBlank() }
        if (legs.isEmpty()) return null
        val parts = legs.joinToString(">") {
            "${it.marketingAirline.orEmpty()}${it.flightNumber.orEmpty()}@${it.depDateTime}${it.depAirport}${it.arrAirport}"
        }
        return "$parts#$currency"
    }

    fun paxTitle(p: PaxDraft): String = "%02d %s".format(p.index, OrderLabels.paxType(p.type))

    /** Ô ngày lưu **chỉ chữ số** `ddMMyyyy` (tối đa 8); màn hiện ngày chọn từ lịch `dd/MM/yyyy` (`WbDateField`). */
    fun formatDateInput(raw: String): String = raw.filter { it.isDigit() }.take(8)

    /** Nhận `ddMMyyyy` (ô nhập) hoặc `dd/MM/yyyy` (bản nháp cũ). */
    fun parseDmy(text: String): LocalDate? {
        val t = text.trim()
        val norm = if (t.length == 8 && t.all { it.isDigit() }) "${t.take(2)}/${t.substring(2, 4)}/${t.takeLast(4)}" else t
        return runCatching { LocalDate.parse(norm, DMY) }.getOrNull()
    }

    // ── validate ──────────────────────────────────────────────────────────────

    /**
     * Lỗi theo khoá ô (`p{index}.{field}`, `c.{field}`, `terms`), theo thứ tự hiện trên màn — khoá đầu là
     * chỗ cuộn tới. [lastFlightDate] để kiểm hạn hộ chiếu.
     */
    fun validate(draft: BookingDraft, isVJ: Boolean, flightType: String?, lastFlightDate: LocalDate?): LinkedHashMap<String, String> {
        val e = LinkedHashMap<String, String>()
        draft.passengers.forEach { p ->
            val k = "p${p.index}"
            val f = PaxFields.of(isVJ, flightType, p.type)
            if (p.lastName.isBlank()) e["$k.lastName"] = REQUIRED
            if (p.firstName.isBlank()) e["$k.firstName"] = REQUIRED
            if (f.birthday) {
                val d = parseDmy(p.birthday)
                when {
                    p.birthday.isBlank() -> e["$k.birthday"] = REQUIRED
                    d == null -> e["$k.birthday"] = "Ngày không hợp lệ (dd/mm/yyyy)"
                    !inRange(d, p.minDate, p.maxDate) -> e["$k.birthday"] = birthdayRangeError(p)
                }
            }
            if (f.documentNumber && p.documentNumber.isBlank()) e["$k.documentNumber"] = REQUIRED
            if (f.passportExtras) {
                if (p.nationality.isBlank()) e["$k.nationality"] = REQUIRED
                if (p.documentExpired.isNotBlank()) {
                    val exp = parseDmy(p.documentExpired)
                    when {
                        exp == null -> e["$k.documentExpired"] = "Ngày không hợp lệ (dd/mm/yyyy)"
                        lastFlightDate != null && !exp.isAfter(lastFlightDate) ->
                            e["$k.documentExpired"] = "Hộ chiếu phải còn hạn sau ngày bay"
                    }
                }
            }
        }
        val c = draft.contact
        if (!c.sameAsPax1 && c.fullName.isBlank()) e["c.fullName"] = REQUIRED
        when {
            c.phone.isBlank() -> e["c.phone"] = REQUIRED
            // Sau +84 (đã bỏ số 0 đầu): di động 9 số, cố định 9–10 số (dogfood breaker vòng 3 — 15 số từng lọt).
            c.phone.length !in 9..10 -> e["c.phone"] = "Số điện thoại không hợp lệ"
        }
        when {
            c.email.isBlank() -> e["c.email"] = REQUIRED
            !Validation.isValidEmail(c.email) -> e["c.email"] = "Email không hợp lệ"
        }
        if (!draft.acceptTerms) e["terms"] = "Bạn cần đồng ý với điều khoản trước khi đặt vé"
        return e
    }

    /** Nói rõ khoảng hợp lệ thay vì một câu chung (dogfood breaker vòng 3). */
    private fun birthdayRangeError(p: PaxDraft): String {
        val lo = p.minDate?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
        val hi = p.maxDate?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
        if (lo == null || hi == null) return "Ngày sinh không hợp với loại hành khách"
        return "Ngày sinh không hợp với loại hành khách (từ ${lo.format(DMY)} đến ${hi.format(DMY)})"
    }

    private fun inRange(d: LocalDate, min: String?, max: String?): Boolean {
        val lo = min?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
        val hi = max?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
        return (lo == null || !d.isBefore(lo)) && (hi == null || !d.isAfter(hi))
    }

    // ── hành lý ───────────────────────────────────────────────────────────────

    fun routeKey(r: BaggageRouteDto) = "${r.depAirport}-${r.arrAirport}"

    fun optionKey(i: BaggageItemDto) = "${i.type.orEmpty()}|${i.unit.orEmpty()}"

    fun options(r: BaggageRouteDto, currency: String): List<BaggageOption> = r.items.map { i ->
        val unit = i.unit.orEmpty()
        val label = if (unit.isNotEmpty() && unit.all { it.isDigit() }) "$unit KG" else unit.ifEmpty { i.type.orEmpty() }
        BaggageOption(optionKey(i), label, "+" + Money.format(i.total, i.currency ?: currency), i)
    }

    fun selectedBaggage(draft: BookingDraft, routes: List<BaggageRouteDto>): List<Pair<Int, Pair<BaggageRouteDto, BaggageItemDto>>> =
        draft.baggages.mapNotNull { (key, opt) ->
            val parts = key.split("|", limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
            val (pax, route) = parts[0].toIntOrNull() to parts[1]
            val r = routes.firstOrNull { routeKey(it) == route } ?: return@mapNotNull null
            val item = r.items.firstOrNull { optionKey(it) == opt } ?: return@mapNotNull null
            (pax ?: return@mapNotNull null) to (r to item)
        }

    fun baggageTotal(draft: BookingDraft, routes: List<BaggageRouteDto>): Double = selectedBaggage(draft, routes).sumOf {
        it.second.second.total
    }

    // ── giá ───────────────────────────────────────────────────────────────────

    data class Pricing(val lines: List<Triple<String, Double, Boolean>>, val total: Double)

    /** DECISIONS 2026-09-30 "Chi tiết giá thống nhất": dòng khách = (base+tax+svc−disc)×n; tổng = TotalPrice + hành lý − giảm. */
    fun pricing(info: SessionInfoDto, bag: Double, voucher: VoucherDto?): Pricing {
        val p = info.price
        val lines = mutableListOf<Triple<String, Double, Boolean>>()
        p?.items?.filter { it.number > 0 }?.forEach {
            val amount = (it.basePrice + it.taxAndFee + it.serviceFee - it.discount) * it.number
            lines += Triple("${OrderLabels.paxType(it.paxType)} x${it.number}", amount, false)
        }
        if (bag > 0) lines += Triple("Hành lý mua thêm", bag, false)
        val discount = voucher?.takeIf { it.isValid }?.totalDiscount ?: 0.0
        if (discount > 0) lines += Triple("Giảm giá (${voucher?.voucher.orEmpty()})", -discount, true)
        return Pricing(lines, (p?.totalPrice ?: 0.0) + bag - discount)
    }

    // ── request ───────────────────────────────────────────────────────────────

    fun request(
        sessionId: Long,
        currency: String,
        item: String,
        draft: BookingDraft,
        info: SessionInfoDto,
        routes: List<BaggageRouteDto>,
        voucher: VoucherDto?,
    ): CreateOrderRequest {
        val pax1 = draft.passengers.firstOrNull()
        val c = draft.contact
        return CreateOrderRequest(
            sessionId = sessionId,
            currency = currency,
            item = item,
            contact = ContactRequest(
                // Web gán cứng MR; app theo giới tính khách 1 (DECISIONS 2026-09-30).
                title = if (pax1?.gender == "F") "MS" else "MR",
                fullName = NameFormat.passengerName(if (c.sameAsPax1) pax1?.fullName.orEmpty() else c.fullName).trim(),
                dialCode = "+84",
                phone = c.phone,
                email = c.email.trim(),
            ),
            passengers = draft.passengers.map { p ->
                val f = PaxFields.of(info.isVJ, info.flightType, p.type)
                PaxRequest(
                    index = p.index,
                    type = p.type,
                    gender = p.gender,
                    firstName = p.firstName.trim(),
                    lastName = p.lastName.trim(),
                    birthday = if (f.birthday) parseDmy(p.birthday)?.toString().orEmpty() else "",
                    documentType = if (f.passportExtras) "Passport" else p.documentType,
                    documentNumber = if (f.documentNumber) p.documentNumber else "",
                    documentCountry = if (f.passportExtras) p.documentCountry else null,
                    documentExpired = if (f.passportExtras) parseDmy(p.documentExpired)?.toString() else null,
                )
            },
            baggages = selectedBaggage(draft, routes).map { (pax, pair) ->
                val (r, i) = pair
                BagRequest(pax, r.depAirport, r.arrAirport, i.unit, i.type, i.addonType, i.totalOrigin, i.currencyOrigin, i.total)
            },
            voucher = voucher?.takeIf { it.isValid && !it.voucher.isNullOrBlank() }?.let {
                VoucherRequest(it.voucher.orEmpty(), it.promoId, it.totalDiscount, it.currency ?: currency)
            },
        )
    }

    const val REQUIRED = "Bắt buộc"
    private val TYPE_ORDER = listOf("ADT", "CHD", "INF")
}
