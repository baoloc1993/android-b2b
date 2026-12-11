package com.example.b2b.feature.finance.ncc.topup

import android.content.Context

/**
 * QR nạp quỹ đang chờ, lưu **xuống đĩa** (dogfood edge vòng 5): `SavedStateHandle` không sống qua kill app / vuốt tắt —
 * người vừa chuyển khoản rồi tắt app mở lại phải thấy lại QR + đếm ngược (AC-5 "xoay / kill app giữ QR + đếm ngược").
 * Chỉ giữ `requestId` / mã / số tài khoản / `Idempotency-Key` (không bí mật — như `IssueGuard` vòng 4).
 */
interface PendingQrStore {
    /** (JSON của `QrRequest`, tên `QrPhase`) hoặc null. */
    fun load(): Pair<String, String>?

    fun save(qrJson: String, phase: String)

    fun clear()
}

class MemoryPendingQrStore : PendingQrStore {
    private var data: Pair<String, String>? = null

    override fun load() = data

    override fun save(qrJson: String, phase: String) {
        data = qrJson to phase
    }

    override fun clear() {
        data = null
    }
}

/** SharedPreferences, ghi **đồng bộ** (`commit`) — kill ngay sau khi tạo QR vẫn còn. */
class PrefsPendingQrStore(context: Context) : PendingQrStore {
    private val prefs = context.getSharedPreferences("pending_self_topup", Context.MODE_PRIVATE)

    override fun load(): Pair<String, String>? {
        val qr = prefs.getString(K_QR, null) ?: return null
        return qr to prefs.getString(K_PHASE, null).orEmpty()
    }

    override fun save(qrJson: String, phase: String) {
        prefs.edit().putString(K_QR, qrJson).putString(K_PHASE, phase).commit()
    }

    override fun clear() {
        prefs.edit().clear().commit()
    }

    private companion object {
        const val K_QR = "qr"
        const val K_PHASE = "phase"
    }
}
