package com.example.b2b.core.network

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import okhttp3.Interceptor
import okhttp3.Response

/** Kênh báo "phiên hết" từ tầng mạng lên `core/auth`. */
@Singleton
class SessionEvents @Inject constructor() {
    private val _unauthorized = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val unauthorized: SharedFlow<Unit> = _unauthorized

    fun emitUnauthorized() {
        _unauthorized.tryEmit(Unit)
    }
}

/** 401 ở bất kỳ request nào (trừ chính `auth/login`) → phát sự kiện, `core/auth` xoá phiên và về S1. */
class UnauthorizedInterceptor(private val events: SessionEvents) : Interceptor {
    private companion object {
        val PUBLIC_PATHS = listOf("home-page/deal-flights", "home-page/landing-links", "tour/popular", "voucher/active-promotions")
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val path = chain.request().url.encodedPath
        // Endpoint công khai của trang chủ (vòng 14): 401 từ cổng / proxy không được văng người dùng đang đăng nhập.
        val public = PUBLIC_PATHS.any { path.endsWith(it) || path.contains("/$it") }
        if (response.code == 401 && !path.endsWith("/auth/login") && !public) {
            events.emitUnauthorized()
        }
        return response
    }
}
