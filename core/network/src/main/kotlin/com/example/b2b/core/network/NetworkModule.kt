package com.example.b2b.core.network

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import timber.log.Timber

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    /** Timeout chung 15s (`ARCHITECTURE.md §6`); create-order 60s thêm ở vòng 3. */
    private const val TIMEOUT_SECONDS = 15L

    @Provides
    @Singleton
    fun cookieJar(@ApplicationContext context: Context): PersistentCookieJar = PersistentCookieJar(EncryptedCookieStore(context))

    @Provides
    fun sessionCookies(jar: PersistentCookieJar): SessionCookies = jar

    @Provides
    @Singleton
    fun okHttp(@ApplicationContext context: Context, cookieJar: PersistentCookieJar, events: SessionEvents): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            // KHÔNG tự gửi lại khi kết nối đứt: OkHttp mặc định chạy lại cả POST trên kết nối mới — lệnh ghi tiền (`process`, xuất vé,
            // duyệt, QR) không tự gửi lặp, chỉ người dùng được quyết gửi lại sau khi app đọc lại đơn (PRD §7, vòng 13 bug-hunter #1).
            .retryOnConnectionFailure(false)
            .addInterceptor(OfflineInterceptor(context))
            .addInterceptor(UnauthorizedInterceptor(events))
        if (BuildConfig.DEBUG) {
            // BASIC: chỉ method + URL + mã, không header (cookie) không body (mật khẩu).
            builder.addInterceptor(HttpLoggingInterceptor { Timber.tag("http").d(it) }.setLevel(HttpLoggingInterceptor.Level.BASIC))
        }
        return builder.build()
    }

    @Provides
    @Singleton
    fun retrofit(client: OkHttpClient): Retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL)
        .client(client)
        .addConverterFactory(ApiJson.asConverterFactory("application/json; charset=utf-8".toMediaType()))
        .build()
}
