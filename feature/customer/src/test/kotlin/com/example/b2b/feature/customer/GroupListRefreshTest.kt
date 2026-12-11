package com.example.b2b.feature.customer

import androidx.lifecycle.SavedStateHandle
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.example.b2b.core.network.ApiJson
import com.example.b2b.core.network.Loadable
import com.example.b2b.feature.customer.data.CustomerApi
import com.example.b2b.feature.customer.data.CustomerRepository
import com.example.b2b.feature.customer.group.GroupListViewModel

/** Vòng 13: kéo-làm-mới nhóm khách hàng lỗi thì giữ danh sách cũ + bật dải "Chưa cập nhật được"; tải lại thành công thì tắt dải. */
@OptIn(ExperimentalCoroutinesApi::class)
class GroupListRefreshTest {
    private lateinit var server: MockWebServer
    private lateinit var vm: GroupListViewModel

    private val body = """{"Summary":{"TotalGroups":1},"Groups":[{"Id":3,"GroupCode":"VIP","GroupName":"Khách VIP","TotalCustomers":4}]}"""

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server = MockWebServer().apply { start() }
        val repo = CustomerRepository(
            Retrofit.Builder()
                .baseUrl(server.url("/api/"))
                .client(OkHttpClient.Builder().readTimeout(1, TimeUnit.SECONDS).build())
                .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(CustomerApi::class.java),
        )
        server.enqueue(MockResponse().setBody(body))
        vm = GroupListViewModel(repo, SavedStateHandle())
        vm.ui.await { it.load is Loadable.Ready }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        server.shutdown()
    }

    private fun <T> StateFlow<T>.await(cond: (T) -> Boolean): T = runBlocking { withTimeout(5_000) { first(cond) } }

    private fun groups(ui: com.example.b2b.feature.customer.group.GroupListUi) = (ui.load as Loadable.Ready).value.groups

    @Test
    fun `kéo làm mới lỗi máy chủ thì giữ nhóm cũ và bật dải, tải lại thành công thì tắt dải`() {
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"error":"x"}"""))
        vm.reload(pull = true)
        val failed = vm.ui.await { !it.refreshing }
        assertTrue(failed.refreshError)
        assertEquals("giữ nhóm cũ", listOf(3), groups(failed).map { it.id })

        server.enqueue(MockResponse().setBody(body))
        vm.reload(pull = true)
        val healed = vm.ui.await { !it.refreshing }
        assertFalse(healed.refreshError)
        assertEquals(listOf(3), groups(healed).map { it.id })
    }

    @Test
    fun `kéo làm mới mất mạng cũng giữ nhóm cũ và bật dải`() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START)) // OkHttp thử lại một lần
        vm.reload(pull = true)
        val s = vm.ui.await { !it.refreshing }
        assertTrue(s.refreshError)
        assertEquals(listOf(3), groups(s).map { it.id })
    }

    @Test
    fun `tải lại toàn màn sau lỗi làm mới thì dải tắt, không kéo dải cũ sang kết quả mới`() {
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"error":"x"}"""))
        vm.reload(pull = true)
        vm.ui.await { it.refreshError }

        server.enqueue(MockResponse().setBody(body))
        vm.reload() // không kéo: tải lại toàn màn
        val s = vm.ui.await { it.load is Loadable.Ready }
        assertFalse(s.refreshError)
    }
}
