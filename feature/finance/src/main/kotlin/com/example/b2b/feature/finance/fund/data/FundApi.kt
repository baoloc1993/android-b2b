package com.example.b2b.feature.finance.fund.data

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.loadable
import com.example.b2b.core.network.write

/** Vòng 5 — `fund` (`ARCHITECTURE.md §5`): S44 danh sách (không phân trang, lọc trên máy), S45 thêm / sửa / xoá. */
interface FundApi {
    @GET("agent-topup/fund/list")
    suspend fun list(): FundListDto

    @POST("agent-topup/fund/upsert")
    suspend fun upsert(@Body body: FundUpsertBody): FundUpsertDto

    @DELETE("agent-topup/fund/delete/{id}")
    suspend fun delete(@Path("id") id: Long): FundSuccessDto
}

@Serializable
data class FundListDto(@SerialName("Accounts") val accounts: List<FundAccountDto>? = null)

@Serializable
data class FundAccountDto(
    @SerialName("Id") val id: Long = 0,
    @SerialName("AccountType") val accountType: String? = null,
    @SerialName("Currency") val currency: String? = null,
    @SerialName("AccountCode") val accountCode: String? = null,
    @SerialName("AccountName") val accountName: String? = null,
    @SerialName("BankName") val bankName: String? = null,
    @SerialName("BankBranch") val bankBranch: String? = null,
    @SerialName("AccountNumber") val accountNumber: String? = null,
    @SerialName("Note") val note: String? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("CreatedDate") val createdDate: String? = null,
)

/** Mọi field không có mặc định → luôn gửi đủ (BE ghi đè field thiếu). Chuỗi rỗng thay cho null. */
@Serializable
data class FundUpsertBody(
    @SerialName("Id") val id: Long,
    @SerialName("AccountType") val accountType: String,
    @SerialName("Currency") val currency: String,
    @SerialName("AccountCode") val accountCode: String,
    @SerialName("AccountName") val accountName: String,
    @SerialName("BankName") val bankName: String,
    @SerialName("BankBranch") val bankBranch: String,
    @SerialName("AccountNumber") val accountNumber: String,
    @SerialName("Note") val note: String,
    @SerialName("Status") val status: String,
)

@Serializable
data class FundUpsertDto(@SerialName("Success") val success: Boolean? = null, @SerialName("Id") val id: JsonElement? = null)

@Serializable
data class FundSuccessDto(@SerialName("Success") val success: Boolean? = null)

@Singleton
class FundRepository @Inject constructor(private val api: FundApi) {
    suspend fun list(): Loadable<List<FundAccountDto>> = loadable { api.list().accounts.orEmpty() }

    suspend fun upsert(body: FundUpsertBody): WriteResult<Unit> = write {
        if (api.upsert(body).success != true) throw ApiException.Business(SAVE_FAILED, status = 200)
    }.let { r ->
        // 400 tiếng Anh của BE → câu tiếng Việt.
        if (r is WriteResult.Rejected && r.message.trim().lowercase() == "accountcode and accountname are required") {
            r.copy(message = "Vui lòng nhập mã tài khoản và tên tài khoản.")
        } else {
            r
        }
    }

    suspend fun delete(id: Long): WriteResult<Unit> = write {
        if (api.delete(id).success != true) throw ApiException.Business(DELETE_FAILED, status = 200)
    }

    companion object {
        const val SAVE_FAILED = "Không lưu được tài khoản. Vui lòng thử lại."
        const val DELETE_FAILED = "Không xóa được tài khoản. Vui lòng thử lại."
    }
}
