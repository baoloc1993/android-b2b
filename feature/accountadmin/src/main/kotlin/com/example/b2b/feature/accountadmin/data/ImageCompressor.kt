package com.example.b2b.feature.accountadmin.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.b2b.feature.accountadmin.domain.ImageRules

/** Ảnh đã nén để tải lên + bản xem trước (giữ trong ViewModel — xoay màn không mất). */
class CompressedImage(val bytes: ByteArray, val preview: Bitmap)

/**
 * C25: đọc ảnh Photo Picker qua `ContentResolver` → cạnh dài ≤ 1600px → JPEG giảm chất lượng dần tới ≤ 2 MB
 * (`ARCHITECTURE.md §6` "Cổng thanh toán: ảnh"; bản của vòng 6 — feature không import nhau). Chạy ở `Dispatchers.IO`, không phải composable.
 */
@Singleton
class ImageCompressor @Inject constructor(@ApplicationContext private val context: Context) {
    /** null khi không đọc / giải mã được ảnh. */
    suspend fun compress(uri: Uri): CompressedImage? = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            // inJustDecodeBounds → decodeStream luôn trả null (chỉ điền outWidth/outHeight): không dùng `?: return` ở đây
            // (dogfood picky vòng 5 — mọi ảnh đều báo "Không tải được ảnh lên").
            val stream = context.contentResolver.openInputStream(uri) ?: return@withContext null
            stream.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
            val opts = BitmapFactory.Options().apply { inSampleSize = ImageRules.sampleSize(bounds.outWidth, bounds.outHeight) }
            val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return@withContext null
            var bitmap = scale(decoded, ImageRules.MAX_EDGE)
            var bytes = encode(bitmap)
            // Vẫn quá 2 MB ở chất lượng thấp nhất → thu nhỏ thêm 25% rồi thử lại.
            while (bytes == null && maxOf(bitmap.width, bitmap.height) > 400) {
                bitmap = scale(bitmap, (maxOf(bitmap.width, bitmap.height) * 0.75).toInt())
                bytes = encode(bitmap)
            }
            bytes?.let { CompressedImage(it, bitmap) }
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    private fun scale(src: Bitmap, maxEdge: Int): Bitmap {
        val (w, h) = ImageRules.targetSize(src.width, src.height, maxEdge)
        return if (w == src.width && h == src.height) src else Bitmap.createScaledBitmap(src, w, h, true)
    }

    /** JPEG ở chất lượng giảm dần; null khi mọi mức vẫn > 2 MB. */
    private fun encode(bitmap: Bitmap): ByteArray? {
        for (q in ImageRules.QUALITY_STEPS) {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, q, out)
            if (out.size() <= ImageRules.MAX_BYTES) return out.toByteArray()
        }
        return null
    }
}
