package com.example.kawansekolah

import android.app.Application
import android.util.Log
import com.example.kawansekolah.utils.NotificationHelper

class ScolarsiaApp : Application() {
    override fun onCreate() {
        super.onCreate()

        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            Log.e("ScolarsiaApp", "Uncaught Exception: ${throwable.message}", throwable)
        }

        try {
            NotificationHelper.createNotificationChannel(this)
        } catch (e: Exception) {
            Log.e("ScolarsiaApp", "Gagal membuat NotificationChannel: ${e.message}")
        }

        if (BuildConfig.DEBUG && BuildConfig.USE_EMULATOR) {
            FirebaseEmulatorHelper.startHostResolutionAsync(this)
        }
    }
}
