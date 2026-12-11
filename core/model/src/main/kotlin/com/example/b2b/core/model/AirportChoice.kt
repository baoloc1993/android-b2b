package com.example.b2b.core.model

/**
 * Một lựa chọn điểm đi / đến (S8). `code` là giá trị gửi đi (`CityCode` như web), `label` là
 * chữ hiện trong ô "Tên (MÃ)". Dùng chung giữa `feature/flightsearch` và `feature/flightinfo`
 * — hai feature không import nhau nên model nằm ở `core/model` (DECISIONS 2026-09-30 pha I).
 */
data class AirportChoice(val code: String, val name: String) {
    val label: String get() = "$name ($code)"
}
