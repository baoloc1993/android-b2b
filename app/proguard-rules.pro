# R8 cho bản release (DECISIONS 2026-10-18). Retrofit, kotlinx-serialization, Hilt, OkHttp, Coil kèm sẵn consumer rules —
# chỉ thêm keep rule ở đây khi bản release vỡ thật lúc chạy, kèm một dòng ghi lý do.

# Tink (qua androidx.security:security-crypto, EncryptedCookieStore) tham chiếu annotation errorprone chỉ dùng lúc biên dịch,
# không có trong classpath → R8 báo "Missing class" và dừng build. Annotation không được đọc lúc chạy.
-dontwarn com.google.errorprone.annotations.**

# Route điều hướng type-safe: Navigation Compose dựng `NavDestination.route` từ serialName (tên đầy đủ gốc, do plugin
# kotlinx-serialization sinh), còn code so với `XxxRoute::class.qualifiedName` (MainScaffold, *Navigation.kt) — R8 đổi tên
# lớp làm hai bên lệch: mất thanh 4 tab đáy, menu không đánh dấu mục đang chọn (bản release R8 trên emulator API 36).
-keepnames class com.example.b2b.**Route
