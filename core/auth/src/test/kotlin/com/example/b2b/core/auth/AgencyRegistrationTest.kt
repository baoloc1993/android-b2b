package com.example.b2b.core.auth

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.example.b2b.core.auth.data.AuthApi
import com.example.b2b.core.auth.data.LastLoginStore
import com.example.b2b.core.model.LastLogin
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.ApiJson

/** CAP-AUTH-03: đăng ký đại lý qua `POST auth/create-account`. */
class AgencyRegistrationTest {
    private class FakeLastLogin : LastLoginStore {
        var value: LastLogin? = null

        override suspend fun get() = value

        override suspend fun save(value: LastLogin) {
            this.value = value
        }
    }

    private lateinit var server: MockWebServer
    private lateinit var registration: AgencyRegistration
    private val last = FakeLastLogin()

    private val valid = RegisterForm(
        agencyName = "  DemoTravel HN ",
        phone = "0988888888",
        fullName = " Nguyễn Văn An ",
        email = " an@example.com ",
        address = "  ",
        password = "Abcdef1!",
        confirm = "Abcdef1!",
    )

    @Before
    fun setUp() {
        server = MockWebServer().also { it.start() }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/api/"))
            .client(OkHttpClient())
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(AuthApi::class.java)
        registration = AgencyRegistration(api, last)
    }

    @After
    fun tearDown() = server.shutdown()

    private fun reply(body: String) = server.enqueue(MockResponse().setResponseCode(200).setBody(body))

    @Test
    fun successSendsTrimmedFormAndKeepsAgencyCodeForLogin() = runTest {
        reply("""{"success":true,"pendingApproval":true,"userName":"an@example.com","agencyCode":"DL2612010001"}""")

        val result = registration.register(valid)

        assertEquals(RegisterResult("an@example.com", "DL2612010001"), result)
        assertEquals(LastLogin("an@example.com", "DL2612010001"), last.value)
        val req = server.takeRequest()
        assertEquals("/api/auth/create-account", req.path)
        val body = req.body.readUtf8()
        assertTrue(body, body.contains("\"AgencyName\":\"DemoTravel HN\""))
        assertTrue(body, body.contains("\"FullName\":\"Nguyễn Văn An\""))
        assertTrue(body, body.contains("\"Email\":\"an@example.com\""))
        assertTrue(body, body.contains("\"Password\":\"Abcdef1!\""))
        // Địa chỉ trống không gửi đi.
        assertFalse(body, body.contains("Address"))
    }

    @Test
    fun businessRefusalsBecomeVietnamese() = runTest {
        reply("""{"success":false,"message":"Email already registered."}""")
        try {
            registration.register(valid)
            fail("phải ném lỗi")
        } catch (e: ApiException.Business) {
            assertEquals("Email này đã được đăng ký.", e.message)
        }
        reply("""{"success":false,"message":"Phone number already registered."}""")
        try {
            registration.register(valid)
            fail("phải ném lỗi")
        } catch (e: ApiException.Business) {
            assertEquals("Số điện thoại này đã được đăng ký.", e.message)
        }
        assertNull(last.value)
    }

    @Test
    fun tooManyAttemptsMessageIsShownAsIs() = runTest {
        reply("""{"success":false,"message":"Bạn đã đăng ký quá nhiều lần. Vui lòng thử lại sau."}""")
        try {
            registration.register(valid)
            fail("phải ném lỗi")
        } catch (e: ApiException.Business) {
            assertEquals("Bạn đã đăng ký quá nhiều lần. Vui lòng thử lại sau.", e.message)
        }
    }

    @Test
    fun validFormHasNoErrors() {
        assertFalse(RegisterRules.validate(valid).any)
    }

    @Test
    fun emptyFormFlagsEveryRequiredField() {
        val e = RegisterRules.validate(RegisterForm())
        assertEquals("Vui lòng nhập tên đại lý.", e.agencyName)
        assertEquals("Vui lòng nhập số điện thoại.", e.phone)
        assertEquals("Vui lòng nhập họ tên.", e.fullName)
        assertEquals("Vui lòng nhập email.", e.email)
        assertEquals("Vui lòng nhập mật khẩu.", e.password)
        assertNull(e.address)
        assertNull(e.confirm) // hai ô trống thì khớp nhau; ô mật khẩu đã báo
    }

    @Test
    fun fieldRulesFollowTheBackend() {
        fun errors(f: RegisterForm) = RegisterRules.validate(f)
        assertEquals("Số điện thoại không hợp lệ.", errors(valid.copy(phone = "12345")).phone)
        assertNull(errors(valid.copy(phone = "+84988888888")).phone)
        assertEquals("Email không hợp lệ.", errors(valid.copy(email = "an@demo")).email)
        // Email là tên đăng nhập, BE giới hạn 50 ký tự.
        assertEquals("Email tối đa 50 ký tự.", errors(valid.copy(email = "a".repeat(45) + "@example.com")).email)
        assertEquals("Tên đại lý tối đa 100 ký tự.", errors(valid.copy(agencyName = "x".repeat(101))).agencyName)
        assertEquals("Địa chỉ tối đa 200 ký tự.", errors(valid.copy(address = "x".repeat(201))).address)
        assertEquals("Mật khẩu tối thiểu 8 ký tự.", errors(valid.copy(password = "Ab1!", confirm = "Ab1!")).password)
        assertEquals("Mật khẩu nhập lại không khớp.", errors(valid.copy(confirm = "Abcdef1?")).confirm)
    }
}
