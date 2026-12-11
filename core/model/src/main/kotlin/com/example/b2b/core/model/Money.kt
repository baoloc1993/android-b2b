package com.example.b2b.core.model

import kotlin.math.roundToLong

/**
 * Tiền VND hiển thị kiểu web `toLocaleString('vi-VN') + ' đ'`: `1.234.000 đ`.
 * `vnd` / `format` chỉ nhận số. Field tiền dạng **chuỗi** của BE (`N0` theo culture server) đi qua `parse` /
 * `vndFromText` — không `toDouble` trực tiếp trong các module feature (DECISIONS 2026-10-04 vòng 11).
 */
object Money {
    /** Dấu cách không ngắt: "1.250.000 đ" luôn một dòng, "đ" không bị tách khỏi số (vòng 7 AC-4). */
    const val NBSP = " "

    fun vnd(amount: Double): String = vnd(amount.roundToLong())

    fun vnd(amount: Long): String {
        val digits = kotlin.math.abs(amount).toString()
        val grouped = digits.reversed().chunked(3).joinToString(".").reversed()
        return (if (amount < 0) "-" else "") + grouped + NBSP + "đ"
    }

    /**
     * Tiền theo tiền tệ của đơn (vòng 3 — đơn có thể đổi sang JPY/USD…): VND → `1.234.000 đ`;
     * khác → kiểu web `toLocaleString('vi-VN') + ' ' + currency`: `1.234.567 JPY`, `123,45 USD`.
     */
    fun format(amount: Double, currency: String?): String {
        val cur = currency?.trim()?.uppercase().orEmpty()
        if (cur.isEmpty() || cur == "VND") return vnd(amount)
        val cents = kotlin.math.abs(amount * 100).roundToLong()
        val whole = vnd(cents / 100).removeSuffix(NBSP + "đ")
        val frac = cents % 100
        val body = if (frac == 0L) whole else whole + "," + frac.toString().padStart(2, '0').trimEnd('0')
        return (if (amount < 0) "-" else "") + body + NBSP + cur
    }

    /**
     * Đọc số từ **chuỗi** tiền / điểm do BE (hoặc web) trả — vòng 11 AC-1 (N-01 "Tổng nạp 33 đ"):
     * BE `ToString("N0").Replace(",", ".")` ra `"33.000"`, culture khác ra `"33,000"`; đọc bằng `toDouble` thì 33.
     *
     * Quy tắc dấu phân cách:
     * - có cả `.` và `,` → dấu **đứng sau cùng** là thập phân, dấu kia là nhóm nghìn (`33.000,50` / `33,000.50` → 33000,5);
     * - một loại dấu, xuất hiện ≥ 2 lần → nhóm nghìn (`1.234.567`);
     * - một loại dấu, một lần: là nhóm nghìn khi phần trước là 1–3 chữ số không bắt đầu bằng 0 và phần sau đúng 3 chữ số
     *   (`33.000`, `1,234`); còn lại là thập phân (`33000.00`, `12,5`, `0.500`).
     * Có đuôi `đ` / `VND` / khoảng trắng (kể cả NBSP) / dấu `-` đầu đều được bỏ qua. Không phải số → null.
     */
    fun parse(raw: String?): Double? {
        val t = raw?.replace(NBSP, " ")?.replace(" ", " ")?.trim().orEmpty()
            .removeSuffix("đ").removeSuffix("VND").removeSuffix("vnd").trim()
            .replace(" ", "")
        if (t.isEmpty()) return null
        val negative = t.startsWith("-")
        val body = t.removePrefix("-").removePrefix("+")
        if (body.isEmpty() || !body.all { it.isDigit() || it == '.' || it == ',' } || !body.first().isDigit()) return null
        val lastDot = body.lastIndexOf('.')
        val lastComma = body.lastIndexOf(',')
        val plain = when {
            lastDot >= 0 && lastComma >= 0 -> {
                val dec = if (lastDot > lastComma) '.' else ','
                val group = if (dec == '.') ',' else '.'
                // Dấu thập phân chỉ được xuất hiện một lần, nhóm nghìn không đứng sau nó.
                if (body.count { it == dec } != 1 || body.substringAfter(dec).contains(group)) return null
                body.replace(group.toString(), "").replace(dec, '.')
            }
            lastDot >= 0 || lastComma >= 0 -> {
                val sep = if (lastDot >= 0) '.' else ','
                val parts = body.split(sep)
                val groupedThousands = parts.drop(1).all { it.length == 3 } &&
                    (parts.size > 2 || parts[0].matches(Regex("[1-9]\\d{0,2}")))
                when {
                    groupedThousands -> parts.joinToString("")
                    parts.size == 2 && parts[0].isNotEmpty() && parts[1].isNotEmpty() -> parts[0] + "." + parts[1]
                    else -> return null
                }
            }
            else -> body
        }
        val v = plain.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
        return if (negative) -v else v
    }

    /** Chuỗi tiền BE → `33.000 đ`; không đọc được → giữ nguyên chuỗi BE; rỗng → "—". */
    fun vndFromText(raw: String?): String {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty()) return "—"
        return parse(t)?.let(::vnd) ?: t
    }

    /**
     * Vòng 5: `Currency` của quỹ / lịch sử nạp là tên nước ("Vietnam" / "Japan" / "France") → nhãn VND / JPY / EUR;
     * mã ISO giữ nguyên; lạ → hiện nguyên chuỗi BE (DECISIONS pha V vòng 5).
     */
    fun currencyLabel(raw: String?): String = when (raw?.trim()?.lowercase()) {
        null, "" -> ""
        "vietnam", "việt nam", "vnd" -> "VND"
        "japan", "nhật bản", "jpy" -> "JPY"
        "france", "pháp", "eur" -> "EUR"
        else -> raw.trim()
    }
}
