package com.example.b2b.core.network

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** Nơi cất cookie dạng chuỗi — tách ra để test không cần Android Keystore. */
interface CookieStore {
    fun load(): String?

    fun save(value: String?)
}

/** EncryptedSharedPreferences — cookie phiên không bao giờ nằm dạng rõ trên đĩa (`PRD.md §7`). */
class EncryptedCookieStore(context: Context) : CookieStore {
    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "session_cookies",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    override fun load(): String? = prefs.getString(KEY, null)

    override fun save(value: String?) {
        prefs.edit().apply { if (value == null) remove(KEY) else putString(KEY, value) }.apply()
    }

    private companion object {
        const val KEY = "cookies"
    }
}

/** Phần cookie jar mà `core/auth` cần: có phiên không, xoá phiên. */
interface SessionCookies {
    fun hasSession(): Boolean

    fun clear()
}

@Serializable
private data class StoredCookie(val url: String, val header: String)

/**
 * Cookie jar bền cho phiên Forms Auth của BE (`.ASPXAUTH` + `DemoTravelUserId`, HttpOnly, 24h).
 * Không log giá trị cookie.
 */
class PersistentCookieJar(
    private val store: CookieStore,
    private val clock: () -> Long = System::currentTimeMillis,
) : CookieJar, SessionCookies {
    private val lock = Any()
    private var cookies: MutableList<Cookie> = restore()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        synchronized(lock) {
            for (c in cookies) {
                this.cookies.removeAll { it.name == c.name && it.domain == c.domain && it.path == c.path }
                if (c.expiresAt > clock()) this.cookies.add(c)
            }
            persist()
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(lock) {
        pruneExpired()
        cookies.filter { it.matches(url) }
    }

    /** Có cookie phiên (`.ASPXAUTH`) còn hạn không — quyết định mở app vào S1 hay gọi `me/permissions`. */
    override fun hasSession(): Boolean = synchronized(lock) {
        pruneExpired()
        cookies.any { it.name == AUTH_COOKIE && it.value.isNotEmpty() }
    }

    override fun clear() {
        synchronized(lock) {
            cookies.clear()
            store.save(null)
        }
    }

    private fun pruneExpired() {
        if (cookies.removeAll { it.expiresAt <= clock() }) persist()
    }

    private fun persist() {
        val list = cookies.map { StoredCookie(url(it), it.toString()) }
        store.save(if (list.isEmpty()) null else ApiJson.encodeToString(ListSerializer(StoredCookie.serializer()), list))
    }

    private fun restore(): MutableList<Cookie> {
        val raw = runCatching { store.load() }.getOrNull() ?: return mutableListOf()
        return runCatching {
            ApiJson.decodeFromString(ListSerializer(StoredCookie.serializer()), raw)
                .mapNotNull { Cookie.parse(it.url.toHttpUrl(), it.header) }
                .filter { it.expiresAt > clock() }
                .toMutableList()
        }.getOrElse { mutableListOf() }
    }

    private fun url(c: Cookie) = "https://${c.domain}${c.path}"

    companion object {
        const val AUTH_COOKIE = ".ASPXAUTH"
    }
}
