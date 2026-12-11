package com.example.b2b.feature.booking.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import com.example.b2b.core.network.ApiJson
import com.example.b2b.feature.booking.domain.BookingDraft

/** Nơi cất nháp — đĩa ở app, bộ nhớ ở unit test. */
interface DraftBackend {
    fun all(): Map<String, String>

    fun put(key: String, value: String)

    fun remove(key: String)

    fun clear()
}

class MemoryDraftBackend : DraftBackend {
    private val map = linkedMapOf<String, String>()

    override fun all(): Map<String, String> = map.toMap()

    override fun put(key: String, value: String) {
        map[key] = value
    }

    override fun remove(key: String) {
        map.remove(key)
    }

    override fun clear() = map.clear()
}

/**
 * EncryptedSharedPreferences, ghi **đồng bộ** (`commit`) — app bị kill ngay sau khi gõ vẫn còn nháp. Số giấy tờ / ngày sinh / SĐT
 * hành khách không nằm dạng rõ trên đĩa (vòng 13, reviewer TB-2; `SECURITY.md §5`). File rõ của vòng 8–12 (`passenger_draft`) bị xoá.
 */
class PrefsDraftBackend(context: Context) : DraftBackend {
    private val prefs: SharedPreferences = run {
        context.deleteSharedPreferences("passenger_draft")
        fun create() = EncryptedSharedPreferences.create(
            context,
            "passenger_draft_enc",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
        // Keystore hỏng trên một số máy: nháp chỉ là tiện ích — xoá file hỏng, tạo lại, không để app sập lúc khởi động.
        runCatching { create() }.getOrElse {
            context.deleteSharedPreferences("passenger_draft_enc")
            create()
        }
    }

    override fun all(): Map<String, String> = prefs.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()

    override fun put(key: String, value: String) {
        prefs.edit().putString(key, value).commit()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).commit()
    }

    override fun clear() {
        prefs.edit().clear().commit()
    }
}

@Serializable
private data class DraftEntry(val savedAt: Long, val draft: BookingDraft)

/**
 * Nháp hành khách S15 lưu đĩa (vòng 8 AC-2, DECISIONS vòng 8) để sống qua force-stop. Chỉ nháp **form** (khách + liên hệ),
 * khoá theo chuyến (`Booking.flightKey`) vì mã phiên tìm đổi mỗi lần tìm lại. Xoá khi tạo đơn xong, khi đăng xuất, hoặc quá
 * [MAX_AGE_MS] (phiên đăng nhập sống 24 giờ). Không gửi đi đâu.
 */
@Singleton
class PassengerDraftStore internal constructor(private val backend: DraftBackend, private val clock: () -> Long) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(PrefsDraftBackend(context), System::currentTimeMillis)

    @Synchronized
    fun load(key: String): BookingDraft? {
        val raw = backend.all()[key] ?: return null
        val entry = runCatching { ApiJson.decodeFromString(DraftEntry.serializer(), raw) }.getOrNull()
        if (entry == null || clock() - entry.savedAt > MAX_AGE_MS) {
            backend.remove(key)
            return null
        }
        return entry.draft
    }

    @Synchronized
    fun save(key: String, draft: BookingDraft) {
        backend.put(key, ApiJson.encodeToString(DraftEntry.serializer(), DraftEntry(clock(), draft.carry())))
    }

    @Synchronized
    fun clear(key: String) = backend.remove(key)

    /** Đăng xuất: không để dữ liệu hành khách của phiên trước lại cho người đăng nhập sau. */
    @Synchronized
    fun clearAll() = backend.clear()

    companion object {
        const val MAX_AGE_MS = 24 * 60 * 60 * 1000L
    }
}
