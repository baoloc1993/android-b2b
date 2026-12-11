package com.example.b2b

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import timber.log.Timber
import com.example.b2b.core.auth.SessionManager

@HiltAndroidApp
class DemoTravelApp : Application() {
    @Inject lateinit var session: SessionManager

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) Timber.plant(Timber.DebugTree())
        // Mở app → đọc cookie jar → S1 hoặc tải quyền (ARCHITECTURE §7 bước 1).
        session.start()
    }
}
