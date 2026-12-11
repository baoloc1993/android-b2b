package com.example.b2b.core.network

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET

class SafeApiCallTest {
    private interface Api {
        @GET("x")
        suspend fun get(): JsonObject
    }

    private lateinit var server: MockWebServer
    private lateinit var api: Api
    private val events = SessionEvents()
    private var unauthorizedCount = 0

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val client = OkHttpClient.Builder()
            .readTimeout(1, TimeUnit.SECONDS)
            .addInterceptor(UnauthorizedInterceptor(events))
            .addInterceptor { chain ->
                chain.proceed(chain.request()).also { if (it.code == 401) unauthorizedCount++ }
            }
            .build()
        api = Retrofit.Builder()
            .baseUrl(server.url("/api/"))
            .client(client)
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(Api::class.java)
    }

    @After
    fun tearDown() = server.shutdown()

    private suspend fun expect(block: suspend () -> Unit): ApiException {
        try {
            block()
        } catch (e: ApiException) {
            return e
        }
        fail("không ném ApiException")
        throw AssertionError()
    }

    @Test
    fun badRequestWithWebApiMessageIsTranslated() = runTest {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"Message":"Phone is invalid."}"""))
        val e = expect { safeApiCall { api.get() } }
        assertTrue(e is ApiException.Business)
        assertEquals("Số điện thoại không hợp lệ.", e.message)
    }

    @Test
    fun invalidCurrentPasswordKeepsCode() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(400)
                .setBody("""{"success":false,"code":"INVALID_CURRENT_PASSWORD","message":"Current password is incorrect."}"""),
        )
        val e = expect { safeApiCall { api.get() } } as ApiException.Business
        assertEquals("INVALID_CURRENT_PASSWORD", e.code)
        assertEquals("Mật khẩu hiện tại không đúng.", e.message)
    }

    @Test
    fun forbiddenParsesFunctionCode() = runTest {
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"Message":"Permission denied: FINANCE_F2_DEPOSIT.View"}"""))
        val e = expect { safeApiCall { api.get() } } as ApiException.Forbidden
        assertEquals("FINANCE_F2_DEPOSIT", e.functionCode)
    }

    @Test
    fun unauthorizedIsMapped() = runTest {
        server.enqueue(MockResponse().setResponseCode(401))
        val e = expect { safeApiCall { api.get() } }
        assertTrue(e is ApiException.Unauthorized)
    }

    @Test
    fun serverErrorAndTimeout() = runTest {
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"Message":"An error has occurred."}"""))
        assertTrue(expect { safeApiCall { api.get() } } is ApiException.Server)
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        assertTrue(expect { safeApiCall { api.get() } } is ApiException.Network)
    }

    @Test
    fun unknownMessageShownVerbatimEmptyGetsGeneric() {
        assertEquals("Mật khẩu phải chứa ít nhất một số.", BackendMessages.toVietnamese("Mật khẩu phải chứa ít nhất một số"))
        assertEquals("Lỗi lạ từ máy chủ", BackendMessages.toVietnamese("Lỗi lạ từ máy chủ"))
        assertEquals(BackendMessages.GENERIC, BackendMessages.toVietnamese(null))
    }

    @Test
    fun requireSuccessThrowsBusiness() {
        try {
            requireSuccess(false, "Invalid username or password.")
            fail()
        } catch (e: ApiException.Business) {
            assertEquals("Tên đăng nhập, mật khẩu hoặc mã đại lý không đúng.", e.message)
        }
    }

    @Test
    fun backendPasswordRulesSplitIntoLines() {
        val raw = "Mật khẩu phải chứa ít nhất một chữ cái viết hoa Mật khẩu phải chứa ít nhất một số"
        assertEquals(
            "Mật khẩu phải chứa ít nhất một chữ cái viết hoa.\nMật khẩu phải chứa ít nhất một số.",
            BackendMessages.toVietnamese(raw),
        )
    }
}
