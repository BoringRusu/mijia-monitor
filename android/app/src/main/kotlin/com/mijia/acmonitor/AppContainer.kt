package com.mijia.acmonitor

import android.content.Context
import com.mijia.acmonitor.data.crypto.SecureSessionStore
import com.mijia.acmonitor.data.mijia.MijiaAuthRepository
import com.mijia.acmonitor.data.mijia.MijiaDeviceRepository
import com.mijia.acmonitor.data.mijia.MockMijiaRepository
import okhttp3.OkHttpClient
import java.io.File

/**
 * Lightweight manual dependency container. No background services or persistent daemons.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val okHttpClient = OkHttpClient()

    val sessionStore = SecureSessionStore(appContext)
    val authRepository = MijiaAuthRepository(baseClient = okHttpClient)
    val deviceRepository = MijiaDeviceRepository(
        specCacheDir = File(appContext.filesDir, "spec_cache"),
        baseClient = okHttpClient,
    )
    val mockRepository = MockMijiaRepository()
}
