package com.example.b2b.feature.docs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.example.b2b.core.designsystem.AdminSectionTitle
import com.example.b2b.core.designsystem.MutedText
import com.example.b2b.core.designsystem.AppCard
import com.example.b2b.core.designsystem.AppColors
import com.example.b2b.core.designsystem.AppShape
import com.example.b2b.core.designsystem.AppSpace
import com.example.b2b.core.designsystem.AppTopBar
import com.example.b2b.core.designsystem.AppType

/**
 * S69 Thông tin liên hệ (AC-13): thẻ công ty → 4 thẻ văn phòng → giờ làm việc. Không gọi API.
 * Chạm số → ACTION_DIAL; chạm email → soạn mail; máy không có app → [onMessage] câu "Không tìm thấy ứng dụng … trên máy.".
 */
@Composable
fun ContactScreen(onOpenMenu: (() -> Unit)?, onBack: (() -> Unit)?, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val call: (String) -> Unit = { if (!context.dial(it)) onMessage(NO_DIALER) }
    val mail: (String) -> Unit = { if (!context.composeEmail(it)) onMessage(NO_EMAIL_APP) }

    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        when {
            onOpenMenu != null -> AppTopBar(TITLE, "☰", "Menu", onOpenMenu)
            onBack != null -> AppTopBar(TITLE, "‹", "Quay lại", onBack)
            else -> AppTopBar(TITLE, null, "", {})
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(AppSpace.Md),
            verticalArrangement = Arrangement.spacedBy(AppSpace.Md),
        ) {
            AppCard {
                AdminSectionTitle(DocsContent.COMPANY_LEGAL_NAME)
                ContactGroup("Email") { ContactValue(DocsContent.COMPANY_EMAIL) { mail(DocsContent.COMPANY_EMAIL) } }
                ContactGroup("Hotline") {
                    DocsContent.companyPhones.forEach { phone -> ContactValue(phone) { call(phone) } }
                }
                // Web để chữ thường (không link) — cùng đầu số với hotline đầu.
                ContactGroup("Zalo OA / Zalo CSKH") { ContactValue(DocsContent.COMPANY_ZALO_OA, null) }
                ContactGroup("Email kế toán") { ContactValue(DocsContent.ACCOUNTING_EMAIL) { mail(DocsContent.ACCOUNTING_EMAIL) } }
            }
            DocsContent.offices.forEach { office ->
                AppCard {
                    AdminSectionTitle(office.name)
                    ContactGroup("Địa chỉ") { ContactValue(office.address, null) }
                    ContactGroup("Điện thoại") {
                        office.phones.forEach { phone -> ContactValue(phone) { call(phone) } }
                    }
                }
            }
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Xs)) {
                    AdminSectionTitle("Giờ làm việc & Hỗ trợ")
                    MutedText(DocsContent.HOURS_INTRO)
                }
                Column(verticalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                    DocsContent.workingHours.forEach { h ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpace.Sm)) {
                            Text(h.day, Modifier.weight(1f), fontSize = AppType.Base, color = AppColors.Text)
                            Text(
                                h.time,
                                fontSize = AppType.Base,
                                fontWeight = FontWeight.SemiBold,
                                color = AppColors.Primary,
                                textAlign = TextAlign.End,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Nhãn nhỏ muted + các giá trị bên dưới. */
@Composable
private fun ContactGroup(label: String, values: @Composable () -> Unit) {
    Column {
        MutedText(label)
        values()
    }
}

/** Giá trị liên hệ: chạm được → chữ primary đậm, vùng chạm ≥ `--control-h`; không → chữ thường. */
@Composable
private fun ContactValue(text: String, onClick: (() -> Unit)?) {
    val base = Modifier.fillMaxWidth()
    Row(
        if (onClick != null) {
            base.heightIn(min = AppShape.ControlHeight).clickable(role = Role.Button, onClick = onClick)
        } else {
            // Một nhịp hàng 44dp cho cả giá trị chạm được và chữ thường (dogfood picky vòng 10 #31).
            base.heightIn(min = AppShape.ControlHeight)
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            fontSize = AppType.Base,
            fontWeight = if (onClick != null) FontWeight.SemiBold else FontWeight.Normal,
            color = if (onClick != null) AppColors.Primary else AppColors.Text,
        )
    }
}

private const val TITLE = "Thông tin liên hệ"
