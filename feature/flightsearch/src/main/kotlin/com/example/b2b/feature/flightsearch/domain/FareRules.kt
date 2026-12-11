package com.example.b2b.feature.flightsearch.domain

import kotlin.math.roundToLong
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import com.example.b2b.core.model.Money
import com.example.b2b.feature.flightsearch.data.FareRuleDto
import com.example.b2b.feature.flightsearch.data.FareRuleRowDto

enum class RuleKind { REFUND, CHANGE }

enum class RuleState { PAID, FREE, UNAVAILABLE, AIRLINE_POLICY, RETAINED, NO_DATA }

/** Một tab điều kiện vé đã dựng sẵn chữ (`fareRuleView.ts` của web, DECISIONS 2026-09-30 pha I). */
data class RuleView(val state: RuleState, val headline: String, val lines: List<String>, val serviceFee: String?)

object FareRules {
    const val NO_DATA = "Chưa có thông tin điều kiện vé cho chuyến này."

    private val windows = mapOf(
        "BEFORE_DEPARTURE" to "Trước giờ khởi hành",
        "AFTER_DEPARTURE" to "Vào và sau giờ khởi hành",
        "24H_DEPARTURE" to "Trước 24 giờ so với giờ khởi hành",
        "ON24H_DEPARTURE" to "Trong vòng 24 giờ trước khởi hành",
    )

    /** `dto == null` → 204 / 404: chưa có dữ liệu. */
    fun view(dto: FareRuleDto?, kind: RuleKind): RuleView {
        val type = if (kind == RuleKind.CHANGE) "CHANGES" else "CANCELLATIONS"
        val rows = dto?.rules.orEmpty().filter { (if (it.type == "CHANGES") "CHANGES" else "CANCELLATIONS") == type }
        if (dto == null || rows.isEmpty()) return RuleView(RuleState.NO_DATA, NO_DATA, emptyList(), null)
        val state = state(rows)
        val lines = rows.map { "${windows[it.window] ?: "Mọi thời điểm"}: ${value(it)}" }.distinct()
        val fee = if (kind == RuleKind.CHANGE) dto.serviceFeeChange else dto.serviceFeeCancel
        val feeLine = if (fee > 0) {
            (if (kind == RuleKind.CHANGE) "Phụ phí đổi lịch DemoTravel: " else "Phụ phí hoàn vé DemoTravel: ") + Money.vnd(fee) + " / khách"
        } else {
            null
        }
        return RuleView(
            state,
            headline(state, kind),
            if (state == RuleState.AIRLINE_POLICY && kind == RuleKind.CHANGE) emptyList() else lines,
            feeLine
        )
    }

    private fun fee(row: FareRuleRowDto): Double? {
        val p = row.fee as? JsonPrimitive ?: return null
        val v = p.doubleOrNull ?: Money.parse(p.content) ?: return null
        return if (v.isFinite() && !row.currency.equals("NIL", ignoreCase = true)) v else null
    }

    private fun value(row: FareRuleRowDto): String = when (row.isAllow) {
        0 -> "Không được phép"
        3 -> "Bảo lưu tên hành khách"
        1 -> {
            val f = fee(row)
            when {
                f == null -> "Vui lòng liên hệ"
                f == 0.0 -> "Miễn phí"
                row.currency.equals("PERCENT", ignoreCase = true) -> "${trimNumber(f)}% / hành khách"
                else -> "${Money.vnd(f)} / hành khách"
            }
        }
        else -> "Vui lòng liên hệ"
    }

    private fun trimNumber(v: Double): String = if (v == v.roundToLong().toDouble()) v.roundToLong().toString() else v.toString()

    private fun state(rows: List<FareRuleRowDto>): RuleState {
        val allowed = rows.filter { it.isAllow == 1 || it.isAllow == 3 }
        return when {
            allowed.isEmpty() && rows.any { it.isAllow !in 0..3 || it.isAllow == 2 } -> RuleState.AIRLINE_POLICY
            allowed.isEmpty() -> RuleState.UNAVAILABLE
            allowed.all { it.isAllow == 3 } -> RuleState.RETAINED
            allowed.all { fee(it) == 0.0 } -> RuleState.FREE
            else -> RuleState.PAID
        }
    }

    private fun headline(s: RuleState, kind: RuleKind): String = when (kind) {
        RuleKind.REFUND -> when (s) {
            RuleState.PAID -> "Hoàn vé có phí"
            RuleState.FREE -> "Hoàn vé miễn phí"
            RuleState.UNAVAILABLE -> "Không hoàn vé"
            RuleState.AIRLINE_POLICY -> "Hoàn vé theo chính sách của hãng hàng không"
            RuleState.RETAINED -> "Không hoàn tiền — chỉ bảo lưu tên hành khách"
            RuleState.NO_DATA -> NO_DATA
        }
        RuleKind.CHANGE -> when (s) {
            RuleState.PAID -> "Đổi lịch có phí"
            RuleState.FREE -> "Đổi lịch miễn phí"
            RuleState.UNAVAILABLE -> "Không thể đổi lịch"
            RuleState.AIRLINE_POLICY -> "Đổi lịch theo chính sách của hãng hàng không"
            RuleState.RETAINED -> "Không đổi lịch — chỉ bảo lưu tên hành khách"
            RuleState.NO_DATA -> NO_DATA
        }
    }
}
