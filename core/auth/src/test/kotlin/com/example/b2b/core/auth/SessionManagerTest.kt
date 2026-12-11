package com.example.b2b.core.auth

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import com.example.b2b.core.network.SessionCookies
import com.example.b2b.core.network.SessionEvents
import com.example.b2b.core.network.UnauthorizedInterceptor

@OptIn(ExperimentalCoroutinesApi::class)
class SessionManagerTest {
    private class FakeCookies(var session: Boolean = false) : SessionCookies {
        var cleared = 0

        override fun hasSession() = session

        override fun clear() {
            cleared++
            session = false
        }
    }

    private class FakeLastLogin(var value: LastLogin? = null) : LastLoginStore {
        override suspend fun get() = value

        override suspend fun save(value: LastLogin) {
            this.value = value
        }
    }

    private lateinit var server: MockWebServer
    private val routes = mutableMapOf<String, MockResponse>()
    private val events = SessionEvents()
    private lateinit var api: AuthApi

    private val permissionsJson = """
        {"role":{"code":"STAFF","name":"Nhân viên"},"permissions":[
          {"functionCode":"FLIGHT","isLeaf":false,"canView":false},
          {"functionCode":"FLIGHT_BOOKING","isLeaf":true,"canView":true,"canAdd":true},
          {"functionCode":"ORDER_MGMT","isLeaf":true,"canView":true}
        ]}
    """.trimIndent()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                routes[request.path!!.substringAfter("/api/").substringBefore("?")] ?: MockResponse().setResponseCode(404)
        }
        server.start()
        val client = OkHttpClient.Builder().addInterceptor(UnauthorizedInterceptor(events)).build()
        api = Retrofit.Builder()
            .baseUrl(server.url("/api/"))
            .client(client)
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(AuthApi::class.java)
    }

    @After
    fun tearDown() = server.shutdown()

    private fun json(body: String, code: Int = 200) = MockResponse().setResponseCode(code).setBody(body)

    private suspend fun SessionManager.awaitState(pred: (SessionState) -> Boolean): SessionState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { state.first(pred) } }

    private fun kotlinx.coroutines.test.TestScope.manager(cookies: FakeCookies, last: FakeLastLogin) =
        SessionManager(api, cookies, last, events, CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler)))

    @Test
    fun loginSuccessBuildsMenuFromPermissions() = runTest {
        routes["auth/login"] = json("""{"success":true,"userId":7,"userName":"an.nguyen","agentId":3,"mustChangePassword":false}""")
        routes["agent-account/me/permissions"] = json(permissionsJson)
        routes["auth/account"] = json("""{"success":true,"userName":"an.nguyen","fullName":"Nguyễn Văn An"}""")
        routes["agent/info"] = json("""{"success":true,"agentCode":"SMHN01","businessName":"DemoTravel HN"}""")
        val last = FakeLastLogin()
        val m = manager(FakeCookies(), last)

        m.login(" an.nguyen ", "secret", "SMHN01 ")
        val ready = m.awaitState { it is SessionState.Ready } as SessionState.Ready

        assertEquals("Nguyễn Văn An", ready.user.displayName)
        assertEquals("DemoTravel HN", ready.user.agencyLabel)
        assertEquals("Nhân viên", ready.user.role.name)
        assertTrue(ready.permissions.can("FLIGHT_BOOKING"))
        assertFalse(ready.permissions.can("FLIGHT"))
        assertEquals(LastLogin("an.nguyen", "SMHN01"), last.value)
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"UserName\":\"an.nguyen\"") && body.contains("\"AgencyCode\":\"SMHN01\""))
    }

    @Test
    fun wrongPasswordIsVietnameseAndKeepsSignedOut() = runTest {
        routes["auth/login"] = json("""{"success":false,"message":"Invalid username or password."}""")
        val m = manager(FakeCookies(), FakeLastLogin())
        try {
            m.login("a", "b", "c")
            fail()
        } catch (e: ApiException.Business) {
            assertEquals("Tên đăng nhập, mật khẩu hoặc mã đại lý không đúng.", e.message)
        }
        assertTrue(m.state.value is SessionState.Checking)
    }

    @Test
    fun agentInfoForbiddenFallsBackToAgencyCode() = runTest {
        routes["agent-account/me/permissions"] = json(permissionsJson)
        routes["auth/account"] = json("""{"success":true,"userName":"nv01","fullName":""}""")
        routes["agent/info"] = json("""{"Message":"Permission denied: AGENT_INFO.View"}""", 403)
        val m = manager(FakeCookies(session = true), FakeLastLogin(LastLogin("nv01", "SMHN01")))
        m.start()
        val ready = m.awaitState { it is SessionState.Ready } as SessionState.Ready
        assertEquals("SMHN01", ready.user.agencyLabel)
        assertEquals("nv01", ready.user.displayName)
    }

    @Test
    fun permissionsFailureDoesNotBuildBlindMenu() = runTest {
        routes["agent-account/me/permissions"] = json("""{"Message":"An error has occurred."}""", 500)
        val m = manager(FakeCookies(session = true), FakeLastLogin())
        m.start()
        val s = m.awaitState { it is SessionState.LoadFailed } as SessionState.LoadFailed
        assertTrue(s.error is ApiException.Server)
    }

    @Test
    fun noCookieGoesToLoginPrefilled() = runTest {
        val m = manager(FakeCookies(session = false), FakeLastLogin(LastLogin("an", "SMHN01")))
        m.start()
        val s = m.awaitState { it is SessionState.SignedOut } as SessionState.SignedOut
        assertEquals(LastLogin("an", "SMHN01"), s.lastLogin)
        assertFalse(s.expired)
    }

    @Test
    fun expiredCookieOn401ClearsSessionAndMarksExpired() = runTest {
        routes["agent-account/me/permissions"] = MockResponse().setResponseCode(401)
        val cookies = FakeCookies(session = true)
        val m = manager(cookies, FakeLastLogin(LastLogin("an", "SMHN01")))
        m.start()
        val s = m.awaitState { it is SessionState.SignedOut } as SessionState.SignedOut
        assertTrue(s.expired)
        assertTrue(cookies.cleared > 0)
        assertFalse(cookies.session)
    }

    @Test
    fun logoutClearsEvenWhenOffline() = runTest {
        routes["agent-account/me/permissions"] = json(permissionsJson)
        val cookies = FakeCookies(session = true)
        val m = manager(cookies, FakeLastLogin(LastLogin("an", "SMHN01")))
        m.start()
        m.awaitState { it is SessionState.Ready }
        server.shutdown()
        m.logout()
        val s = m.awaitState { it is SessionState.SignedOut } as SessionState.SignedOut
        assertFalse(s.expired)
        assertFalse(cookies.session)
    }
}
