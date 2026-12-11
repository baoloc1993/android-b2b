package com.example.b2b.feature.ticket

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.ApiJson

class TicketTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: TicketRepository

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        repo = TicketRepository(
            Retrofit.Builder()
                .baseUrl(server.url("/api/"))
                .client(OkHttpClient())
                .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(TicketApi::class.java),
        )
    }

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun `vé - có HTML, 404 chưa xuất, 403 không có quyền`() = runTest {
        server.enqueue(MockResponse().setBody("""{"EticketCode":"ET1","Html":"<html>vé</html>","UpdatedDate":"2026-10-01T10:00:00"}"""))
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"error":"Vé điện tử chưa được xuất cho đơn hàng này"}"""))
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"error":"Không có quyền truy cập đơn hàng này"}"""))
        assertEquals("ET1", (repo.load(1) as TicketLoad.Ready).ticket.eticketCode)
        assertEquals(TicketLoad.NotIssued, repo.load(1))
        assertTrue(repo.load(1) is TicketLoad.Forbidden)
    }

    @Test
    fun `gửi email đặt chỗ - lỗi 400 hiện nguyên câu BE`() = runTest {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":"Đại lý chưa cấu hình mail server"}"""))
        try {
            repo.sendBookingEmail(1, listOf("a@b.vn"))
        } catch (e: ApiException.Business) {
            assertEquals("Đại lý chưa cấu hình mail server", e.message)
        }
        assertTrue(server.takeRequest().body.readUtf8().contains("\"Recipients\":[\"a@b.vn\"]"))
    }

    @Test
    fun `tách nhiều email`() {
        assertEquals(listOf("a@b.vn", "c@d.vn"), TicketRules.parseEmails("a@b.vn, c@d.vn;a@b.vn"))
        assertEquals(emptyList<String>(), TicketRules.parseEmails("  "))
        assertNull(TicketRules.parseEmails("a@b.vn, sai"))
    }
}
