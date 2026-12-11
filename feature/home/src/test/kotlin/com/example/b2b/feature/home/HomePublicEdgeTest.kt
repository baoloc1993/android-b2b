package com.example.b2b.feature.home

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.Loadable
import com.example.b2b.feature.home.data.HomePublicApi
import com.example.b2b.feature.home.data.HomePublicRepository

/** Vòng 14 — dữ liệu BE thiếu / rỗng / lỗi HTTP: mục trang chủ phải ẩn êm, không ném làm sập app. */
class HomePublicEdgeTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: HomePublicRepository

    @Before
    fun setUp() {
        server = MockWebServer().also { it.start() }
        val api = Retrofit.Builder().baseUrl(server.url("/api/"))
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
            .build().create(HomePublicApi::class.java)
        repo = HomePublicRepository(api)
    }

    @After
    fun tearDown() = server.shutdown()

    private fun body(s: String) = server.enqueue(MockResponse().setBody(s))

    @Test
    fun `chuyến bay khi tab đầu rỗng, dealsByTab null, tabs null đều ra danh sách rỗng`() = runTest {
        body("""{"tabs":[{"id":"A"}],"dealsByTab":{"A":[]}}""")
        assertEquals(emptyList<Any>(), (repo.deals() as Loadable.Ready).value)
        body("""{"tabs":[{"id":"A"}]}""")
        assertEquals(emptyList<Any>(), (repo.deals() as Loadable.Ready).value)
        body("""{"dealsByTab":{"A":[{"departText":"X"}]}}""")
        assertEquals(emptyList<Any>(), (repo.deals() as Loadable.Ready).value)
    }

    @Test
    fun `ảnh thiếu scheme được thêm https, host lạ bị bỏ`() = runTest {
        body(
            """{"tabs":[{"id":"A"}],"dealsByTab":{"A":[{"departText":"X","arrivalText":"Y","thumb":"//files.example.com/x.webp"},""" +
                """{"departText":"X","arrivalText":"Y","thumb":"//evil.example/x.webp","priorityOrder":1}]}}"""
        )
        val v = (repo.deals() as Loadable.Ready).value
        assertEquals("https://files.example.com/x.webp", v[0].imageUrl)
        assertEquals("", v[1].imageUrl)
    }

    @Test
    fun `điểm đến bỏ mục thiếu tên hoặc đường dẫn`() = runTest {
        body("""{"items":[{"pageName":"A","pageUrl":"/a"},{"pageName":"","pageUrl":"/b"},{"pageName":"C"},{"pageUrl":"/d"}]}""")
        assertEquals(listOf("A"), (repo.landing() as Loadable.Ready).value.map { it.name })
    }

    @Test
    fun `hoạt động giá 0 và tiền tệ null thì in VND`() = runTest {
        body("""[{"Id":1,"TourName":"T","Price":0.0}]""")
        val a = (repo.activities() as Loadable.Ready).value.single()
        assertTrue(a.price, a.price.startsWith("0") && a.price.endsWith("VND"))
    }

    @Test
    fun `HTTP 403 404 500 thành Forbidden NotFound Failed và không ném`() = runTest {
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"functionCode":"F"}"""))
        assertTrue(repo.vouchers() is Loadable.Forbidden)
        server.enqueue(MockResponse().setResponseCode(404).setBody("{}"))
        assertTrue(repo.activities() is Loadable.NotFound)
        server.enqueue(MockResponse().setResponseCode(500).setBody("{}"))
        assertTrue(repo.deals() is Loadable.Failed)
    }
}
