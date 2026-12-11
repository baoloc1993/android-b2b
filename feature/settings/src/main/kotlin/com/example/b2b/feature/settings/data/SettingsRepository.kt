package com.example.b2b.feature.settings.data

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.loadable
import com.example.b2b.core.network.write
import com.example.b2b.feature.settings.domain.EmailDraft
import com.example.b2b.feature.settings.domain.MailDraft
import com.example.b2b.feature.settings.domain.PolicyDraft
import com.example.b2b.feature.settings.domain.PricingRules
import com.example.b2b.feature.settings.domain.TemplateRules
import com.example.b2b.feature.settings.domain.TicketDraft

data class PolicyPage(val rows: List<PolicyDto>, val total: Int)

/** Chỗ ảnh tải lên: logo (vé / email) hay ảnh header email. */
enum class UploadKind { LOGO, HEADER }

/** Chỉ nơi này gọi Retrofit của `feature/settings`. Không cache (`ARCHITECTURE.md §6`). */
class SettingsRepository @Inject constructor(
    private val api: SettingsApi,
    private val retrofit: Retrofit,
    private val client: OkHttpClient,
) {
    suspend fun policies(kind: String, keyword: String, page: Int): Loadable<PolicyPage> = loadable {
        val r = api.policies(kind, keyword.trim().ifBlank { null }, page, PricingRules.PAGE_SIZE)
        PolicyPage(r.items, r.totalCount)
    }

    suspend fun policy(id: Int): Loadable<PolicyDto> = loadable { api.policy(id) }

    suspend fun savePolicy(d: PolicyDraft): WriteResult<Unit> = write {
        val r = api.savePolicy(PricingRules.body(d))
        if (!r.ok) throw ApiException.Business(r.message ?: "Không lưu được chính sách.")
    }

    suspend fun deletePolicy(id: Int): WriteResult<Unit> = write {
        val r = api.deletePolicy(id)
        if (!r.ok) throw ApiException.Business(r.message ?: "Không xóa được chính sách.")
    }

    suspend fun ticketTemplates(): Loadable<List<TicketTemplateDto>> = loadable { api.ticketTemplates() }

    suspend fun ticketConfig(): Loadable<TicketConfigDto> = loadable { api.ticketConfig() }

    /** BE trả `{"Success":true}` viết hoa — [SaveResultDto.ok] đọc cả hai. */
    suspend fun saveTicket(d: TicketDraft): WriteResult<Unit> = write {
        val r = api.saveTicketConfig(TemplateRules.ticketBody(d))
        if (!r.ok) throw ApiException.Business(r.message ?: "Không lưu được cấu hình mẫu vé.")
    }

    suspend fun ticketHistory(): Loadable<List<HistoryDto>> = loadable { api.ticketHistory() }

    /** 404 = chưa cấu hình → null (UI dùng mặc định, không phải lỗi). */
    suspend fun emailConfig(): Loadable<EmailConfigDto?> = when (val r = loadable { api.emailConfig() }) {
        Loadable.NotFound -> Loadable.Ready(null)
        else -> r
    }

    suspend fun saveEmail(d: EmailDraft): WriteResult<Unit> = write {
        val r = api.saveEmailConfig(TemplateRules.emailBody(d))
        if (!r.ok) throw ApiException.Business(r.message ?: "Không lưu được cấu hình email.")
    }

    suspend fun emailPreview(emailType: String, format: String): Loadable<String> = loadable {
        api.emailPreview(emailType, "vi", format).html ?: throw ApiException.Server()
    }

    /** 404 → null (mặc định Gmail). */
    suspend fun mailServer(): Loadable<MailServerDto?> = when (val r = loadable { api.mailServer() }) {
        Loadable.NotFound -> Loadable.Ready(null)
        else -> r
    }

    suspend fun saveMail(d: MailDraft): WriteResult<Unit> = write {
        val r = api.saveMailServer(TemplateRules.mailBody(d))
        if (!r.ok) throw ApiException.Business(r.message ?: "Không lưu được thông số mail server.")
    }

    suspend fun mailHistory(): Loadable<List<HistoryDto>> = loadable { api.mailHistory() }

    /** JPEG đã nén → `email-template-config/upload-logo-image` / `upload-header-image` (field `image`) → URL tương đối. */
    suspend fun upload(kind: UploadKind, bytes: ByteArray): WriteResult<String> = write {
        val name = if (kind == UploadKind.HEADER) "header.jpg" else "logo.jpg"
        val part = MultipartBody.Part.createFormData("image", name, bytes.toRequestBody("image/jpeg".toMediaType()))
        val r = if (kind == UploadKind.HEADER) api.uploadHeader(part) else api.uploadLogo(part)
        r.url?.takeIf { it.isNotBlank() } ?: throw ApiException.Server()
    }

    /** URL tương đối `/Uploads/…` ghép host API; tuyệt đối giữ nguyên. */
    fun absoluteUrl(url: String): String? = retrofit.baseUrl().resolve(url)?.toString()

    suspend fun image(url: String?): ImageBitmap? {
        val abs = url?.takeIf { it.isNotBlank() }?.let(::absoluteUrl) ?: return null
        return withContext(Dispatchers.IO) {
            try {
                client.newCall(Request.Builder().url(abs).build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bytes = resp.body?.bytes() ?: return@use null
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }
            } catch (e: IOException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            } catch (e: OutOfMemoryError) {
                null
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object SettingsModule {
    @Provides
    @Singleton
    fun settingsApi(retrofit: Retrofit): SettingsApi = retrofit.create(SettingsApi::class.java)
}
