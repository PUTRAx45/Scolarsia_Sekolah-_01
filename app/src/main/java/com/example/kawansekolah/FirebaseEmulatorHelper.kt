package com.example.kawansekolah

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.kawansekolah.utils.DevHost
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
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
        if (!useEmulator || isEmulatorConfigured) {
            val hostStr = if (configuredHost.isNotBlank()) configuredHost else DevHost.getHost(context)
            Log.i("ScolarsiaNet", "Auth -> $hostStr:9099, Firestore -> $hostStr:8081, Backend -> $hostStr:3000, emulatorApplied=$isEmulatorConfigured")
            return
        }

        val (host, hostSource) = if (overrideHost != null) Pair(overrideHost, "Override Dialog") else DevHost.getHostWithSource(context)
        val targetHost = host.trim().ifBlank {
            if (isPhysicalDevice()) "127.0.0.1" else "10.0.2.2"
        }

        try {
            val activeProjectId = try { FirebaseApp.getInstance().options.projectId } catch (_: Exception) { "Unknown" }

            try {
                Firebase.auth.useEmulator(targetHost, 9099)
            } catch (e: Exception) {
                Log.w("ScolarsiaNet", "Auth emulator setup exception: ${e.message}")
            }

            try {
                Firebase.firestore.firestoreSettings = firestoreSettings {
                    setLocalCacheSettings(memoryCacheSettings { })
                }
            } catch (e: Exception) {
                Log.w("ScolarsiaNet", "Firestore settings setup exception: ${e.message}")
            }

            try {
                Firebase.firestore.useEmulator(targetHost, 8081)
            } catch (e: Exception) {
                Log.w("ScolarsiaNet", "Firestore emulator setup exception: ${e.message}")
            }

            isEmulatorConfigured = true
            configuredHost = targetHost

            Log.i("ScolarsiaNet", "Auth -> $targetHost:9099, Firestore -> $targetHost:8081, Backend -> $targetHost:3000, emulatorApplied=true (Source: $hostSource)")
            Log.d("ScolarsiaNet", "✅ Firestore & Auth emulator terhubung ke $targetHost (Project: '$activeProjectId', Sumber: $hostSource)")
        } catch (e: Exception) {
            isEmulatorConfigured = true
            Log.e("ScolarsiaNet", "❌ Firestore/Auth emulator setup exception di host '$targetHost': ${e.message}")
        }
    }
}
