package com.example.b2b.core.network

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.UnknownHostException
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Máy không có mạng nào (tắt Wi-Fi + dữ liệu, chế độ máy bay) → báo lỗi ngay thay vì chờ hết thời gian kết nối
 * (vòng 8 AC-2: S15 "Tiếp tục" mất mạng phải báo ≤ 3 giây). Ném [UnknownHostException] — nhánh "chưa rời máy"
 * ([neverLeftDevice]) nên lệnh ghi vẫn gửi lại được. Chỉ kiểm có mạng hay không, không kiểm "có internet thật".
 */
class OfflineInterceptor(private val online: () -> Boolean) : Interceptor {
    constructor(context: Context) : this(connectivityCheck(context))

    override fun intercept(chain: Interceptor.Chain): Response {
        if (!online()) throw UnknownHostException("Không có kết nối mạng")
        return chain.proceed(chain.request())
    }

    private companion object {
        // Quyền ACCESS_NETWORK_STATE khai ở manifest của :app; thiếu quyền thì runCatching bên dưới trả true.
        @SuppressLint("MissingPermission")
        fun connectivityCheck(context: Context): () -> Boolean {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            return {
                // Không đọc được trạng thái (thiếu quyền / dịch vụ) → cứ thử gửi như trước.
                runCatching {
                    cm == null ||
                        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
                }.getOrDefault(true)
            }
        }
    }
}
