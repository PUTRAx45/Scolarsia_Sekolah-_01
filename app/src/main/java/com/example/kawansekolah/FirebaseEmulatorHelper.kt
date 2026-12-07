package com.example.kawansekolah

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.memoryCacheSettings

object FirebaseEmulatorHelper {
    @Volatile
    var isEmulatorConfigured = false
        private set

    @Volatile
    var configuredHost = ""
        private set

    fun isPhysicalDevice(): Boolean {
        val fingerprint = Build.FINGERPRINT
        val model = Build.MODEL
        val manufacturer = Build.MANUFACTURER
        val brand = Build.BRAND
        val product = Build.PRODUCT
        val hardware = Build.HARDWARE
        val board = Build.BOARD

        val isEmulator = fingerprint.startsWith("generic") ||
                fingerprint.startsWith("unknown") ||
                fingerprint.contains("emu") ||
                fingerprint.contains("sdk") ||
                model.contains("google_sdk") ||
                model.contains("Emulator") ||
                model.contains("Android SDK built for x86") ||
                model.contains("sdk_gphone") ||
                manufacturer.contains("Genymotion") ||
                hardware.contains("goldfish") ||
                hardware.contains("ranchu") ||
                hardware.contains("vbox86") ||
                product.contains("sdk") ||
                product.contains("google_sdk") ||
                product.contains("emulator") ||
                product.contains("gphone") ||
                brand.startsWith("generic") ||
                board.contains("goldfish")

        return !isEmulator
    }

    fun setupEmulators(
        context: Context? = null,
        useEmulator: Boolean = BuildConfig.USE_EMULATOR,
        overrideHost: String? = null
    ) {
        if (!BuildConfig.DEBUG || !useEmulator || isEmulatorConfigured) return
        val host = (overrideHost ?: BuildConfig.DEV_SERVER_HOST).trim().ifBlank {
            if (isPhysicalDevice()) "127.0.0.1" else "10.0.2.2"
        }

        try {
            Firebase.auth.useEmulator(host, 9099)
            Firebase.firestore.firestoreSettings = firestoreSettings {
                setLocalCacheSettings(memoryCacheSettings { })
            }
            Firebase.firestore.useEmulator(host, 8081)
            isEmulatorConfigured = true
            configuredHost = host
            Log.i("ScolarsiaNet", "✅ Auth -> $host:9099, Firestore -> $host:8081 connected")
        } catch (e: IllegalStateException) {
            isEmulatorConfigured = true
            configuredHost = host
        } catch (e: Exception) {
            isEmulatorConfigured = true
            Log.w("ScolarsiaNet", "Emulator setup exception: ${e.message}")
        }
    }
}
