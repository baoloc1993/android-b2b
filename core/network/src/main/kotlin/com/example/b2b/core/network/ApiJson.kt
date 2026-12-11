package com.example.b2b.core.network

import kotlinx.serialization.json.Json

/** Cấu hình JSON dùng chung — BE trả shape lệch nhau (`ARCHITECTURE.md §5` mixed-shape). */
val ApiJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
    encodeDefaults = false
}
