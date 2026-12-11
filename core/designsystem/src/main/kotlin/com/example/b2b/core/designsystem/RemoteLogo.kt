package com.example.b2b.core.designsystem

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageRequest
import coil3.svg.SvgDecoder
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import com.example.b2b.core.model.LogoUrls

/** Loại logo → nguồn ảnh theo mã (`LogoUrls`). */
enum class LogoKind { Bank, Airline }

/**
 * C37 — ô logo từ xa (vòng 11 AC-2): ảnh `object-contain` theo mã; **đang tải / lỗi / mất mạng / mã lạ → ô
 * `--color-primary` + mã chữ** (như web `BankLogo` / `AirlineLogo`). Kích thước do chỗ dùng đặt qua [modifier] nên
 * ảnh về sau không làm giật bố cục. Ảnh tải bằng client riêng **không cookie** ([LogoImageLoader]).
 */
@Composable
fun RemoteLogo(
    kind: LogoKind,
    code: String?,
    modifier: Modifier = Modifier,
    fallbackSize: TextUnit = 10.sp,
    description: String? = null,
) {
    val label = code?.trim().orEmpty().ifEmpty { "—" }.take(4).uppercase()
    val url = remember(kind, code) {
        when (kind) {
            LogoKind.Bank -> LogoUrls.bank(code)
            LogoKind.Airline -> LogoUrls.airline(code)
        }
    }
    Box(modifier.semantics { contentDescription = description ?: label }) {
        if (url == null) {
            LogoFallback(label, fallbackSize)
        } else {
            val context = LocalContext.current
            val painter = rememberAsyncImagePainter(
                model = remember(url) { ImageRequest.Builder(context).data(url).build() },
                imageLoader = LogoImageLoader.get(context),
                contentScale = ContentScale.Fit,
            )
            val state by painter.state.collectAsState()
            if (state is AsyncImagePainter.State.Success) {
                Image(painter, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            } else {
                // Đang tải, lỗi, mất mạng, 404 — cùng một dự phòng, không chặn thao tác, không báo lỗi.
                LogoFallback(label, fallbackSize)
            }
        }
    }
}

@Composable
private fun LogoFallback(label: String, size: TextUnit) {
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(AppShape.Radius)).background(AppColors.Primary),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = AppColors.OnPrimary,
            fontSize = size,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Clip
        )
    }
}

/**
 * Bộ tải ảnh riêng cho logo: **OkHttpClient mới, không `CookieJar`, không interceptor của app** — host ngoài
 * (`api.vietqr.io`, `files.example.com`) không bao giờ nhận cookie phiên / header đăng nhập (DECISIONS 2026-10-04).
 * Đệm đĩa 20 MB ở `cacheDir/logo_cache`; logo tĩnh nên ép `max-age` 7 ngày để mở lại màn không tải lại.
 */
internal object LogoImageLoader {
    @Volatile private var instance: ImageLoader? = null

    fun get(context: Context): ImageLoader = instance ?: synchronized(this) {
        instance ?: build(context.applicationContext).also { instance = it }
    }

    private fun build(app: Context): ImageLoader {
        val client = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .addNetworkInterceptor { chain ->
                val res = chain.proceed(chain.request())
                // Chỉ đệm 7 ngày khi phản hồi THẬT SỰ là ảnh; vietqr trả HTTP 200 + JSON "Image not found" cho mã lạ — không đệm
                // (logo ngân hàng thêm sau hiện được ngay). Bỏ Set-Cookie khỏi tệp đệm (dogfood edge #9).
                val isImage = res.header("Content-Type").orEmpty().let { it.startsWith("image/") }
                res.newBuilder()
                    .removeHeader("Set-Cookie")
                    .removeHeader("Pragma")
                    .removeHeader("Expires")
                    .header("Cache-Control", if (isImage) "public, max-age=604800" else "no-store")
                    .build()
            }
            .build()
        return ImageLoader.Builder(app)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { client }))
                add(SvgDecoder.Factory())
            }
            .memoryCache { MemoryCache.Builder().maxSizePercent(app, 0.05).build() }
            .diskCache {
                DiskCache.Builder().directory(
                    app.cacheDir.resolve("logo_cache").toOkioPath()
                ).maxSizeBytes(20L * 1024 * 1024).build()
            }
            .build()
    }
}
