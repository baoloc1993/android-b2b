package com.example.b2b.feature.docs

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

internal const val NO_DIALER = "Không tìm thấy ứng dụng gọi điện trên máy."
internal const val NO_EMAIL_APP = "Không tìm thấy ứng dụng email trên máy."

/** Mở bàn phím gọi (ACTION_DIAL — không cần quyền CALL_PHONE). `false` khi máy không có app gọi. */
internal fun Context.dial(phone: String): Boolean = launch(Intent(Intent.ACTION_DIAL, DocsRules.telUri(phone).toUri()))

/**
 * Soạn email (ACTION_SENDTO `mailto:` — chỉ app email nhận). Tiêu đề / thân vừa nằm trong URI vừa ở extra:
 * mỗi app email đọc một chỗ khác nhau. `false` khi máy không có app email.
 */
internal fun Context.composeEmail(to: String, subject: String? = null, body: String? = null): Boolean {
    val intent = Intent(Intent.ACTION_SENDTO, DocsRules.mailtoUri(to, subject, body).toUri()).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
        if (subject != null) putExtra(Intent.EXTRA_SUBJECT, subject)
        if (body != null) putExtra(Intent.EXTRA_TEXT, body)
    }
    return launch(intent)
}

private fun Context.launch(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
}
