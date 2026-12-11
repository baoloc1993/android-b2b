package com.example.b2b

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import java.util.Locale
import javax.inject.Inject
import com.example.b2b.core.auth.SessionManager
import com.example.b2b.core.designsystem.AppTheme
import com.example.b2b.feature.booking.data.PassengerDraftStore
import com.example.b2b.feature.finance.ncc.topup.PrefsPendingQrStore
import com.example.b2b.ui.AppRoot

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var session: SessionManager

    @Inject lateinit var passengerDrafts: PassengerDraftStore

    // Vòng 7 AC-3: app chỉ có tiếng Việt — ép locale vi cho tài nguyên, để nhãn trợ năng của Material 3
    // ("Close sheet", "Drag handle"…) ra tiếng Việt dù máy đặt tiếng Anh.
    override fun attachBaseContext(newBase: Context) {
        val config = Configuration(newBase.resources.configuration).apply { setLocale(Locale("vi", "VN")) }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Nền sáng cố định (không dark mode) → icon thanh trạng thái luôn tối.
        enableEdgeToEdge(
            // Thanh trạng thái nằm trên thanh tiêu đề xanh (như web) → icon sáng.
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            AppTheme {
                AppRoot(
                    session,
                    onSignedOut = {
                        passengerDrafts.clearAll()
                        // QR nạp quỹ đang chờ cũng thuộc người dùng cũ (số tài khoản + số tiền) — không để lộ cho người đăng nhập sau.
                        PrefsPendingQrStore(applicationContext).clear()
                    },
                )
            }
        }
    }
}
