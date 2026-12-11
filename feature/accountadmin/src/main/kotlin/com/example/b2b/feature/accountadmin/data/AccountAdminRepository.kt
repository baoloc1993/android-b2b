package com.example.b2b.feature.accountadmin.data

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
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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
import com.example.b2b.feature.accountadmin.domain.AccountDraft
import com.example.b2b.feature.accountadmin.domain.AccountRules
import com.example.b2b.feature.accountadmin.domain.Cell
import com.example.b2b.feature.accountadmin.domain.GroupDraft
import com.example.b2b.feature.accountadmin.domain.MatrixRules

data class AccountPage(val rows: List<AccountDto>, val total: Int)

data class CreatedAccount(val id: Int, val userName: String, val generatedPassword: String?)

/** Chỉ nơi này gọi Retrofit của `feature/accountadmin`. Không cache (`ARCHITECTURE.md §6`). */
class AccountAdminRepository @Inject constructor(
    private val api: AccountAdminApi,
    private val retrofit: Retrofit,
    private val client: OkHttpClient,
) {
    suspend fun list(keyword: String, page: Int): Loadable<AccountPage> = loadable {
        val r = api.list(keyword.trim().ifBlank { null }, page, AccountRules.PAGE_SIZE)
        AccountPage(r.accounts, r.totalAccounts)
    }

    /** `GET {id}` 404 rỗng → [Loadable.NotFound] (safeApiCall đổi 404 thành Business status 404). */
    suspend fun detail(id: Int): Loadable<AccountDetailDto> = loadable {
        val r = api.detail(id)
        if (r.account == null) throw ApiException.Business("Không tìm thấy tài khoản.", status = 404)
        r
    }

    suspend fun roles(): Loadable<List<RoleDto>> = loadable { api.roles() }

    /** Trùng tên đăng nhập: BE 200 `{success:false}` → [WriteResult.Rejected] câu đã dịch. */
    suspend fun create(d: AccountDraft): WriteResult<CreatedAccount> = write {
        val r = api.create(AccountRules.createBody(d))
        if (r.success != true || r.id == null) throw ApiException.Business(AccountRules.message(r.message ?: "Không tạo được tài khoản."))
        CreatedAccount(r.id, r.userName ?: d.userName.trim(), r.generatedPassword)
    }

    suspend fun update(id: Int, d: AccountDraft): WriteResult<Unit> = write {
        val r = api.update(id, AccountRules.updateBody(d))
        if (r.success == false) throw ApiException.Business(AccountRules.message(r.message ?: "Không lưu được tài khoản."))
    }

    suspend fun setLocked(id: Int, lock: Boolean): WriteResult<Unit> = write {
        val r = if (lock) api.lock(id, LockBody("")) else api.unlock(id)
        if (r.success == false) throw ApiException.Business(r.message ?: "Không đổi được trạng thái tài khoản.")
    }

    suspend fun changePassword(id: Int, password: String): WriteResult<Unit> = write {
        val r = api.changePassword(id, ChangePasswordBody(password))
        if (r.success == false) throw ApiException.Business(AccountRules.message(r.message))
    }

    suspend fun delete(id: Int): WriteResult<Unit> = write {
        val r = api.delete(id)
        if (r.success == false) throw ApiException.Business(r.message ?: "Không xóa được tài khoản.")
    }

    suspend fun history(id: Int): Loadable<List<AccessDto>> = loadable { api.history(id) }

    suspend fun roleGroups(): Loadable<List<RoleGroupDto>> = loadable { api.roleGroups() }

    suspend fun saveGroup(d: GroupDraft, isEdit: Boolean): WriteResult<Unit> = write {
        val r = if (isEdit) {
            api.updateGroup(d.code, UpdateGroupBody(d.name.trim(), d.description.trim(), d.isActive))
        } else {
            api.createGroup(CreateGroupBody(d.code.trim(), d.name.trim(), d.description.trim(), d.isActive))
        }
        if (r.success == false) throw ApiException.Business(AccountRules.message(r.message ?: "Không lưu được nhóm quyền."))
    }

    suspend fun functions(): Loadable<List<FunctionDto>> = loadable { api.functions() }

    suspend fun matrix(roleCode: String): Loadable<RoleMatrixDto> = loadable { api.matrix(roleCode) }

    suspend fun saveMatrix(roleCode: String, cells: Map<String, Cell>): WriteResult<Unit> = write {
        val r = api.saveMatrix(roleCode, SaveMatrixBody(MatrixRules.body(cells)))
        if (r.success == false) throw ApiException.Business(r.message ?: "Không lưu được phân quyền. Vui lòng thử lại.")
    }

    /** JPEG đã nén → `email-template-config/upload-logo-image` (field `image`) → URL tương đối `/Uploads/…`. */
    suspend fun uploadImage(bytes: ByteArray): WriteResult<String> = write {
        val part = MultipartBody.Part.createFormData("image", "avatar.jpg", bytes.toRequestBody("image/jpeg".toMediaType()))
        api.uploadImage(part).url?.takeIf { it.isNotBlank() } ?: throw ApiException.Server()
    }

    /** URL tương đối của BE (`/Uploads/…`) ghép host API (`ARCHITECTURE.md §6` "Mẫu vé / email: ảnh"); URL tuyệt đối giữ nguyên. */
    fun absoluteUrl(url: String): String? = retrofit.baseUrl().resolve(url)?.toString() ?: url.toHttpUrlOrNull()?.toString()

    /** Tải ảnh (cùng cookie phiên); lỗi → null — chỗ hiện dùng chữ cái đầu / ô "đã có ảnh" (`ARCHITECTURE.md §9`). */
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
object AccountAdminModule {
    @Provides
    @Singleton
    fun accountAdminApi(retrofit: Retrofit): AccountAdminApi = retrofit.create(AccountAdminApi::class.java)
}
