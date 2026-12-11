package com.example.b2b.core.network

import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersistentCookieJarTest {
    private class MemoryStore : CookieStore {
        var value: String? = null

        override fun load(): String? = value

        override fun save(value: String?) {
            this.value = value
        }
    }

    private val url = "https://api.example.com/api/auth/login".toHttpUrl()
    private var now = 1_800_000_000_000L

    private fun cookie(name: String, value: String, maxAgeSec: Long) =
        Cookie.parse(url, "$name=$value; expires=${java.util.Date(now + maxAgeSec * 1000).toGmt()}; path=/; HttpOnly")!!

    private fun java.util.Date.toGmt(): String {
        val f = java.text.SimpleDateFormat("EEE, dd-MMM-yyyy HH:mm:ss 'GMT'", java.util.Locale.US)
        f.timeZone = java.util.TimeZone.getTimeZone("GMT")
        return f.format(this)
    }

    @Test
    fun cookieSurvivesRestart() {
        val store = MemoryStore()
        val jar = PersistentCookieJar(store) { now }
        jar.saveFromResponse(url, listOf(cookie(".ASPXAUTH", "abc", 86_400), cookie("DemoTravelUserId", "u1", 86_400)))

        val reopened = PersistentCookieJar(store) { now }
        assertTrue(reopened.hasSession())
        assertEquals(setOf(".ASPXAUTH", "DemoTravelUserId"), reopened.loadForRequest(url).map { it.name }.toSet())
    }

    @Test
    fun expiredCookieFromLogoutRemovesSession() {
        val store = MemoryStore()
        val jar = PersistentCookieJar(store) { now }
        jar.saveFromResponse(url, listOf(cookie(".ASPXAUTH", "abc", 86_400)))
        // BE xoá cookie bằng Set-Cookie rỗng + expires quá khứ
        jar.saveFromResponse(url, listOf(cookie(".ASPXAUTH", "", -86_400)))
        assertFalse(jar.hasSession())
        assertNull(store.value)
    }

    @Test
    fun sessionExpiresAfter24h() {
        val store = MemoryStore()
        val jar = PersistentCookieJar(store) { now }
        jar.saveFromResponse(url, listOf(cookie(".ASPXAUTH", "abc", 86_400)))
        now += 86_401_000
        assertFalse(jar.hasSession())
        assertTrue(jar.loadForRequest(url).isEmpty())
    }

    @Test
    fun clearWipesStore() {
        val store = MemoryStore()
        val jar = PersistentCookieJar(store) { now }
        jar.saveFromResponse(url, listOf(cookie(".ASPXAUTH", "abc", 86_400)))
        jar.clear()
        assertNull(store.value)
        assertFalse(PersistentCookieJar(store) { now }.hasSession())
    }

    @Test
    fun corruptStoreStartsEmpty() {
        val store = MemoryStore().apply { value = "{not json" }
        assertFalse(PersistentCookieJar(store) { now }.hasSession())
    }
}
