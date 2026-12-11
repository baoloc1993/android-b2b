package com.example.b2b.core.network

import java.net.UnknownHostException
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Vòng 8 AC-2: không có mạng → lỗi ngay, request không rời máy, lệnh ghi coi là "chưa gửi". */
class OfflineInterceptorTest {
    @Test
    fun `offline - nem UnknownHost ngay va khong cham may chu`() {
        MockWebServer().use { server ->
            server.start()
            val client = OkHttpClient.Builder().addInterceptor(OfflineInterceptor { false }).build()
            try {
                client.newCall(Request.Builder().url(server.url("/api/x")).build()).execute()
                fail()
            } catch (e: UnknownHostException) {
                assertTrue(e.neverLeftDevice())
            }
            assertEquals(0, server.requestCount)
        }
    }

    @Test
    fun `online - request di binh thuong`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("ok"))
            server.start()
            val client = OkHttpClient.Builder().addInterceptor(OfflineInterceptor { true }).build()
            client.newCall(Request.Builder().url(server.url("/api/x")).build()).execute().use {
                assertEquals("ok", it.body?.string())
            }
            assertEquals(1, server.requestCount)
        }
    }
}
