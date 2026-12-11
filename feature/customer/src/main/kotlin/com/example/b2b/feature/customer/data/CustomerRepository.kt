package com.example.b2b.feature.customer.data

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import retrofit2.Retrofit
import com.example.b2b.core.network.ApiException
import com.example.b2b.core.network.Loadable
import com.example.b2b.core.network.WriteResult
import com.example.b2b.core.network.loadable
import com.example.b2b.core.network.write
import com.example.b2b.feature.customer.domain.CustomerDraft
import com.example.b2b.feature.customer.domain.CustomerFilter
import com.example.b2b.feature.customer.domain.CustomerRules
import com.example.b2b.feature.customer.domain.GroupDraft

data class CustomerPage(val rows: List<CustomerDto>, val total: Int, val summary: CustomerSummaryDto?)

data class TabPage<T>(val rows: List<T>, val total: Int)

/** Câu khi nhóm xoá không được — BE nuốt lý do thành `Success=false` (`ARCHITECTURE.md §6` "Nhóm khách: delete"). */
const val GROUP_DELETE_FAILED = "Không xóa được nhóm. Vui lòng thử lại."

/** Chỉ nơi này gọi Retrofit của `feature/customer`. Không cache (`ARCHITECTURE.md §6`). */
class CustomerRepository @Inject constructor(private val api: CustomerApi) {
    suspend fun list(filter: CustomerFilter, page: Int): Loadable<CustomerPage> = loadable {
        val r = api.list(
            keyword = filter.keyword.trim().ifBlank { null },
            customerType = filter.type?.label,
            status = filter.status,
            groupId = filter.groupId,
            page = page,
            pageSize = CustomerRules.PAGE_SIZE,
        )
        CustomerPage(r.customers, r.totalCount, r.summary)
    }

    suspend fun detail(id: Int): Loadable<CustomerDto> = loadable { api.detail(id) }

    /** Tab Đơn hàng — BE không có `TotalCount`, phân trang theo `TotalOrders`. */
    suspend fun orders(id: Int, page: Int): Loadable<TabPage<CustomerOrderDto>> = loadable {
        val r = api.orders(id, page, CustomerRules.TAB_PAGE_SIZE)
        TabPage(r.orders, r.totalOrders)
    }

    suspend fun payments(id: Int, page: Int): Loadable<TabPage<CustomerPaymentDto>> = loadable {
        val r = api.payments(id, page, CustomerRules.TAB_PAGE_SIZE)
        TabPage(r.items, r.totalCount)
    }

    /** Tạo / sửa — BE không trả Id (ca biên "tạo xong không có Id"). */
    suspend fun upsert(draft: CustomerDraft): WriteResult<Unit> = write {
        val r = api.upsert(CustomerRules.upsertBody(draft))
        if (r.success == false) throw ApiException.Business("Không lưu được khách hàng. Vui lòng thử lại.")
    }

    suspend fun delete(id: Int): WriteResult<Unit> = write {
        val r = api.delete(id)
        if (r.success == false) throw ApiException.Business("Không xóa được khách hàng. Vui lòng thử lại.")
    }

    suspend fun groups(keyword: String): Loadable<GroupListDto> = loadable { api.groups(keyword.trim().ifBlank { null }) }

    suspend fun groupDetail(id: Int): Loadable<GroupDetailDto> = loadable { api.groupDetail(id) }

    suspend fun upsertGroup(draft: GroupDraft): WriteResult<Int> = write { api.upsertGroup(CustomerRules.groupBody(draft)).id }

    /** `Success=false` → [WriteResult.Rejected] với câu cố định (BE không nói lý do). */
    suspend fun deleteGroup(id: Int): WriteResult<Unit> = write {
        val r = api.deleteGroup(id)
        if (r.success != true) throw ApiException.Business(GROUP_DELETE_FAILED)
    }
}

@Module
@InstallIn(SingletonComponent::class)
object CustomerModule {
    @Provides
    @Singleton
    fun customerApi(retrofit: Retrofit): CustomerApi = retrofit.create(CustomerApi::class.java)
}
