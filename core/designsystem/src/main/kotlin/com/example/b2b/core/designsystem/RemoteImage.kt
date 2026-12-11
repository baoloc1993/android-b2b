package com.example.b2b.core.designsystem

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest

/**
 * Ảnh từ xa phủ kín khung (vòng 14, ảnh thẻ trang chủ — C41 / C42): tải bằng client **không cookie** ([LogoImageLoader]).
 * Đang tải / lỗi / mất mạng → nền `--color-skeleton`, chữ trên ảnh vẫn hiện; không báo lỗi, không đổi kích thước khung.
 */
@Composable
fun RemoteImage(url: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    Box(modifier.background(AppColors.Skeleton)) {
        if (!url.isNullOrBlank()) {
            val context = LocalContext.current
            val painter = rememberAsyncImagePainter(
                model = remember(url) { ImageRequest.Builder(context).data(url).build() },
                imageLoader = LogoImageLoader.get(context),
                contentScale = contentScale,
            )
            val state by painter.state.collectAsState()
            if (state is AsyncImagePainter.State.Success) {
                Image(painter, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = contentScale)
            }
        }
    }
}
