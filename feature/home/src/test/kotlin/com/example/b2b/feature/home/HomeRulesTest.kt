package com.example.b2b.feature.home

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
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
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.Loadable
import com.example.b2b.feature.home.data.HomePublicApi
import com.example.b2b.feature.home.data.HomePublicRepository
import com.example.b2b.feature.home.domain.ActivityTag
import com.example.b2b.feature.home.domain.HomeRules

/** Vòng 14 — quy tắc thuần của trang chủ + đọc 4 endpoint công khai (shape chép từ production 2026-10-15). */
class HomeRulesTest {
    private val today = java.time.LocalDate.of(2026, 10, 15)

    @Test
    fun `dataSearch một chiều và khứ hồi`() {
        val rt = HomeRules.parseDataSearch("NGO-HAN-12/11/2026-22/11/2026", today)!!
        assertEquals("NGO", rt.from)
        assertEquals("HAN", rt.to)
        assertEquals("2026-11-12", rt.departIso)
        assertEquals("2026-11-22", rt.returnIso)
        val ow = HomeRules.parseDataSearch("han-pqc-5/12/2026", today)!!
        assertEquals("2026-12-05", ow.departIso)
        assertNull(ow.returnIso)
    }

    @Test
    fun `dataSearch sai khuôn hoặc dữ liệu lạ thì null`() {
        assertNull(HomeRules.parseDataSearch(null, today))
        assertNull(HomeRules.parseDataSearch("HAN-SGN", today))
        assertNull(HomeRules.parseDataSearch("HAN-SGN-32/13/2026", today))
        assertNull(HomeRules.parseDataSearch("HAN-SGN-01/12/2026-xx", today))
        assertNull(HomeRules.parseDataSearch("<b>-😀-05/12/2026", today))
        assertNull(HomeRules.parseDataSearch("HANX-SGN-05/12/2026", today))
        assertNull(HomeRules.parseDataSearch("HAN-SGN-05/10/2026", today)) // ngày đi đã qua
        assertNull(HomeRules.parseDataSearch("HAN-SGN-20/12/2026-10/12/2026", today)) // về trước đi
        assertNull(HomeRules.parseDataSearch("HAN-SGN-30/02/2027", today)) // ngày không có thật
    }

    @Test
    fun `liên kết điểm đến chỉ nhận đường dẫn tuyệt đối thuần`() {
        assertEquals("https://example.com/flight/to-korea/ha-noi-busan.htm", HomeRules.landingUrl("/flight/to-korea/ha-noi-busan.htm"))
        assertNull(HomeRules.landingUrl("@evil.example/x"))
        assertNull(HomeRules.landingUrl(".evil.com"))
        assertNull(HomeRules.landingUrl("evil.com/x"))
        assertNull(HomeRules.landingUrl("//evil.com"))
        assertNull(HomeRules.landingUrl("/" + '\\' + "evil.com"))
        assertNull(HomeRules.landingUrl("javascript:alert(1)"))
        assertNull(HomeRules.landingUrl("/a b"))
    }

    @Test
    fun `giá chuỗi BE in kiểu vi-VN kèm tiền tệ`() {
        assertEquals("19.435.000 VND", HomeRules.price("19,435,000", "VND"))
        assertEquals("3.887.000 VND", HomeRules.price("3,887,000", null))
        assertEquals("7.000 JPY", HomeRules.price(7000.0, "JPY"))
        assertEquals("abc VND", HomeRules.price("abc", "VND"))
    }

    @Test
    fun `ảnh thiếu scheme và đường dẫn tương đối`() {
        assertEquals("https://files.example.com/deal-flight/a.webp", HomeRules.imageUrl("//files.example.com/deal-flight/a.webp"))
        assertEquals("https://files.example.com/tour/2026/x.webp", HomeRules.imageUrl("/tour/2026/x.webp"))
        assertEquals("https://example.com/c.png", HomeRules.imageUrl("https://example.com/c.png"))
        assertEquals("", HomeRules.imageUrl("https://a.b/c.png")) // host lạ lộ IP người dùng
        assertEquals("", HomeRules.imageUrl("http://files.example.com/c.png"))
        assertEquals("", HomeRules.imageUrl("  "))
    }

    @Test
    fun `tag hoạt động và số liệu mặc định như web`() {
        assertEquals(ActivityTag.HOT, HomeRules.tag(true, 20))
        assertEquals(ActivityTag.SALE, HomeRules.tag(false, 5))
        assertEquals(ActivityTag.TRAVEL, HomeRules.tag(false, 0))
        assertEquals("4.9", HomeRules.rating(0.0))
        assertEquals("4.5", HomeRules.rating(4.5))
        assertEquals("50K+ Đã được đặt", HomeRules.booked(0))
        assertEquals("1.234 Đã được đặt", HomeRules.booked(1234))
    }
}

class HomePublicRepositoryTest {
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

    @Test
    fun `chuyến bay lấy tab đầu sắp theo ưu tiên tối đa 5`() = runTest {
        val deals = (1..7).joinToString(",") {
            val head = """{"departText":"A$it","arrivalText":"B","routeDate":"1/1 - 2/1","price":"1,000,000","currency":"VND","""
            head + """"thumb":"//files.example.com/$it.webp","dataSearch":"HAN-SGN-01/01/2026","priorityOrder":${8 - it}}"""
        }
        val tabs = """"tabs":[{"id":"Hà Nội","label":"Hà Nội"},{"id":"Osaka"}]"""
        server.enqueue(MockResponse().setBody("""{$tabs,"dealsByTab":{"Hà Nội":[$deals],"Osaka":[]}}"""))
        val r = repo.deals() as Loadable.Ready
        assertEquals(5, r.value.size)
        assertEquals("A7 → B", r.value.first().title)
        assertEquals("https://files.example.com/7.webp", r.value.first().imageUrl)
        assertEquals("1.000.000 VND", r.value.first().price)
        assertEquals("1/1 – 2/1", r.value.first().dates)
    }

    @Test
    fun `phiếu bỏ best deal và tour map tag + giá`() = runTest {
        val a = """{"Name":"A","Voucher":"X1","Description":"d","IsBestDeal":false}"""
        val b = """{"Name":"B","Voucher":"X2","IsBestDeal":true}"""
        server.enqueue(MockResponse().setBody("[$a,$b]"))
        val v = (repo.vouchers() as Loadable.Ready).value
        assertEquals(listOf("A"), v.map { it.name })
        val tour = """{"Id":1,"TourName":"T","ImageUrl":"/t.webp","Price":37990000.0,"Currency":"VND","IsHot":false,"""
        server.enqueue(MockResponse().setBody("[" + tour + """"Rate":0.0,"ReviewCount":0,"BookCount":0,"DiscountPercent":10}]"""))
        val act = (repo.activities() as Loadable.Ready).value.single()
        assertEquals(ActivityTag.SALE, act.tag)
        assertEquals("37.990.000 VND", act.price)
        assertEquals("4.9", act.rating)
        assertEquals("T", act.location)
    }

    @Test
    fun `lỗi 500 một mục là Failed không ném`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"error":"x"}"""))
        assertTrue(repo.landing() is Loadable.Failed)
    }
}
