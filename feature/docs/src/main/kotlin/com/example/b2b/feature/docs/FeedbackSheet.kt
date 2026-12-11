package com.example.b2b.feature.docs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.b2b.core.designsystem.PrimaryButton
import com.example.b2b.core.designsystem.AppBottomSheet
import com.example.b2b.core.designsystem.AppChip
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppType

/** Ngữ cảnh điền sẵn vào thân email S70 — app cung cấp khi mở tấm. */
data class FeedbackContext(val userName: String, val agencyLabel: String, val appVersion: String, val screen: String)

/** Loại phản hồi S70: nhãn chip + tiền tố tiêu đề email. */
enum class FeedbackKind(val label: String, val subjectPrefix: String) {
    SUGGESTION("Góp ý", "[Góp ý] "),
    BUG("Báo lỗi", "[Báo lỗi] "),
}

/**
 * S70 Góp ý & Báo lỗi (tấm C12, AC-13): chip loại → "Soạn email" → intent `mailto:airticket@example.com`
 * với tiêu đề + thân điền sẵn. **Không** gọi Google Apps Script của web (DECISIONS vòng 6 "Tài liệu (S68–S70)").
 * Mở được app email → đóng tấm; không có app email → [onMessage] "Không tìm thấy ứng dụng email trên máy." rồi
 * cũng đóng tấm (để snackbar của app không bị tấm che).
 */
@Composable
fun FeedbackSheet(context: FeedbackContext, onDismiss: () -> Unit, onMessage: (String) -> Unit) {
    val android = LocalContext.current
    var kind by rememberSaveable { mutableStateOf(FeedbackKind.SUGGESTION) }
    AppBottomSheet(
        // Web `FeedbackModal`: tiêu đề đổi theo loại ("Báo lỗi hệ thống" / "Góp ý cho DemoTravel").
        title = if (kind == FeedbackKind.BUG) "Báo lỗi hệ thống" else "Góp ý cho DemoTravel",
        onDismiss = onDismiss,
        footer = {
            PrimaryButton("Soạn email", onClick = {
                val ok = android.composeEmail(
                    to = DocsContent.COMPANY_EMAIL,
                    subject = DocsRules.feedbackSubject(kind),
                    body = DocsRules.feedbackBody(context),
                )
                if (!ok) onMessage(NO_EMAIL_APP)
                onDismiss()
            })
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
            FeedbackKind.entries.forEach { k -> AppChip(k.label, kind == k, { kind = k }) }
        }
        Text(
            "Phản hồi được gửi qua email tới ${DocsContent.COMPANY_EMAIL}. Với lỗi, hãy đính kèm ảnh chụp màn hình.",
            Modifier.padding(bottom = AppSpace.Sm),
            fontSize = AppType.Base,
            color = AppColors.TextMuted,
        )
    }
}
