package com.example.b2b.core.auth.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import retrofit2.Retrofit
import com.example.b2b.core.auth.SessionManager
import com.example.b2b.core.auth.data.AuthApi
import com.example.b2b.core.auth.data.DataStoreLastLoginStore
import com.example.b2b.core.auth.data.LastLoginStore
import com.example.b2b.core.network.SessionCookies
import com.example.b2b.core.network.SessionEvents

@Module
@InstallIn(SingletonComponent::class)
object AuthModule {
    @Provides
    @Singleton
    fun authApi(retrofit: Retrofit): AuthApi = retrofit.create(AuthApi::class.java)

    @Provides
    @Singleton
    fun lastLoginStore(@ApplicationContext context: Context): LastLoginStore = DataStoreLastLoginStore(context)

    @Provides
    @Singleton
    fun sessionManager(api: AuthApi, cookies: SessionCookies, lastLogin: LastLoginStore, events: SessionEvents): SessionManager =
        SessionManager(api, cookies, lastLogin, events, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
}
