package com.example.b2b.core.auth.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.example.b2b.core.model.LastLogin

/** Tên đăng nhập + mã đại lý gần nhất (DataStore). Không lưu mật khẩu. */
interface LastLoginStore {
    suspend fun get(): LastLogin?

    suspend fun save(value: LastLogin)
}

private val Context.lastLoginDataStore by preferencesDataStore(name = "last_login")

class DataStoreLastLoginStore(private val context: Context) : LastLoginStore {
    private val userKey = stringPreferencesKey("user_name")
    private val agencyKey = stringPreferencesKey("agency_code")

    override suspend fun get(): LastLogin? = context.lastLoginDataStore.data.map { p ->
        val user = p[userKey] ?: return@map null
        LastLogin(user, p[agencyKey].orEmpty())
    }.first()

    override suspend fun save(value: LastLogin) {
        context.lastLoginDataStore.edit {
            it[userKey] = value.userName
            it[agencyKey] = value.agencyCode
        }
    }
}
