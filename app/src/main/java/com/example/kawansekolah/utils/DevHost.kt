package com.example.kawansekolah.utils

import android.content.Context
import android.util.Log
import com.example.kawansekolah.BuildConfig
import com.example.kawansekolah.FirebaseEmulatorHelper
import com.example.kawansekolah.domain.HostCandidate
import com.example.kawansekolah.domain.HostCandidates
import com.example.kawansekolah.domain.discoverHosts
import com.example.kawansekolah.domain.resolveHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object DevHost {

    private const val PREF_NAME = "scolarsia_dev_host_prefs"
    private const val KEY_DYNAMIC_HOST = "dynamic_server_host"
    private const val KEY_LAST_GOOD_HOST = "last_good_host"
    private const val KEY_BUILD_HOST_MARKER = "last_build_host_marker"

    @Volatile
    private var cachedDynamicHost: String? = null

    @Volatile
    private var activeResolvedHost: String? = null

    fun syncBuildHostMarker(context: Context?) {
        if (context == null) return
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val lastBuildHost = prefs.getString(KEY_BUILD_HOST_MARKER, null)
        val currentBuildHost = BuildConfig.DEV_SERVER_HOST.trim()

        if (currentBuildHost.isNotBlank()) {
            if (lastBuildHost != null && lastBuildHost != currentBuildHost) {
                Log.i("ScolarsiaNet", "IP Build Berubah: '$lastBuildHost' -> '$currentBuildHost'.")
                prefs.edit()
                    .remove(KEY_DYNAMIC_HOST)
                    .remove(KEY_LAST_GOOD_HOST)
                    .putString(KEY_BUILD_HOST_MARKER, currentBuildHost)
                    .commit()
                cachedDynamicHost = ""
                activeResolvedHost = null
            } else if (lastBuildHost == null) {
                prefs.edit().putString(KEY_BUILD_HOST_MARKER, currentBuildHost).commit()
            }
        }
    }

    fun getSavedDynamicHost(context: Context?): String {
        if (cachedDynamicHost != null && cachedDynamicHost!!.isNotBlank()) return cachedDynamicHost!!
        if (context == null) return ""
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val host = prefs.getString(KEY_DYNAMIC_HOST, "") ?: ""
        cachedDynamicHost = host
        return host
    }

    fun getLastGoodHost(context: Context?): String {
        if (context == null) return ""
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LAST_GOOD_HOST, "") ?: ""
    }

    fun saveLastGoodHost(context: Context, host: String) {
        val clean = host.trim().removePrefix("http://").removePrefix("https://").substringBefore(":")
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LAST_GOOD_HOST, clean).commit()
        activeResolvedHost = clean
    }

    fun saveDynamicHost(context: Context, host: String) {
        val cleanHost = host.trim().removePrefix("http://").removePrefix("https://").substringBefore(":")
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_DYNAMIC_HOST, cleanHost).commit()
        cachedDynamicHost = cleanHost
        saveLastGoodHost(context, cleanHost)
    }

    fun isAdbMode(): Boolean {
        return BuildConfig.DEV_MODE.lowercase() == "adb"
    }

    fun isPhysicalDevice(): Boolean {
        return FirebaseEmulatorHelper.isPhysicalDevice()
    }

    fun isPlaceholderBaseUrl(): Boolean {
        return BuildConfig.BASE_URL.contains("GANTI-DENGAN-URL-BACKEND")
    }

    suspend fun autoResolveHost(context: Context): HostCandidate? = withContext(Dispatchers.IO) {
        if (!BuildConfig.DEBUG || !BuildConfig.USE_EMULATOR) return@withContext null

        syncBuildHostMarker(context)
        val isEmulator = !isPhysicalDevice()
        val lastGood = getLastGoodHost(context)
        val saved = getSavedDynamicHost(context)
        val buildConfigHost = try { BuildConfig.DEV_SERVER_HOST.trim().ifBlank { BuildConfig.DEV_HOST.trim() } } catch (_: Throwable) { "" }

        val initialCandidates = HostCandidates.build(isEmulator, lastGood, saved, buildConfigHost, emptyList())
        var winner = resolveHost(initialCandidates)

        if (winner == null) {
            val discovered = discoverHosts(1200)
            if (discovered.isNotEmpty()) {
                val discoveryCandidates = HostCandidates.build(isEmulator, lastGood, saved, buildConfigHost, discovered)
                winner = resolveHost(discoveryCandidates)
            }
        }

        if (winner != null) {
            saveLastGoodHost(context, winner.host)
        }
        winner
    }

    fun getHostWithSource(context: Context? = null): Pair<String, String> {
        if (!BuildConfig.USE_EMULATOR) {
            return Pair("", "Production Online")
        }

        if (!activeResolvedHost.isNullOrBlank()) {
            return Pair(activeResolvedHost!!, "Resolver Otomatis")
        }

        syncBuildHostMarker(context)

        val lastGood = getLastGoodHost(context)
        if (lastGood.isNotBlank()) {
            return Pair(lastGood, "Terakhir Berhasil")
        }

        val dynamicHost = getSavedDynamicHost(context)
        if (dynamicHost.isNotBlank()) {
            return Pair(dynamicHost, "SharedPreferences (Dialog)")
        }

        val buildConfigHost = try {
            val h = BuildConfig.DEV_SERVER_HOST.trim()
            if (h.isNotBlank()) h else BuildConfig.DEV_HOST.trim()
        } catch (_: Throwable) {
            BuildConfig.DEV_HOST.trim()
        }

        if (buildConfigHost.isNotBlank()) {
            return Pair(buildConfigHost, "BuildConfig / Wi-Fi IP Otomatis")
        }

        if (isAdbMode()) {
            return Pair("127.0.0.1", "ADB Mode")
        }

        if (isPhysicalDevice()) {
            return Pair("127.0.0.1", "USB / ADB Default")
        }

        return Pair("10.0.2.2", "Android Emulator Default (10.0.2.2)")
    }

    fun getHost(context: Context? = null): String {
        return getHostWithSource(context).first
    }

    fun getBackendBaseUrl(context: Context? = null): String {
        if (!BuildConfig.USE_EMULATOR) {
            return BuildConfig.BASE_URL
        }
        if (FirebaseEmulatorHelper.isEmulatorConfigured && FirebaseEmulatorHelper.configuredHost.isNotBlank()) {
            return FirebaseEmulatorHelper.backendBaseUrl
        }
        val host = getHost(context)
        if (host.isBlank()) {
            return "http://10.0.2.2:3000/"
        }
        return "http://$host:3000/"
    }

    fun getDiagnosticsWarningMessage(context: Context? = null): String {
        if (!BuildConfig.USE_EMULATOR) {
            return if (isPlaceholderBaseUrl()) {
                "⚠️ BASE_URL MASIH PLACEHOLDER!\nURL backend belum diisi di 'app/build.gradle.kts'."
            } else {
                "🌐 MODE PRODUKSI ONLINE:\nAplikasi terhubung langsung ke Firebase Cloud dan Backend AI Online."
            }
        }

        val (currentHost, source) = getHostWithSource(context)

        return if (isPhysicalDevice() && currentHost.isBlank()) {
            "⚠️ ALAMAT SERVER BELUM DIATUR!\n" +
            "Silakan isi IP Wi-Fi laptop Anda (misal: 192.168.1.xxx) pada dialog Alamat Server (ikon ⚙️ di layar login)."
        } else if (isAdbMode()) {
            "📱 MODE ADB REVERSE ($currentHost):\n" +
            "Pastikan port forwarding ADB sudah diaktifkan di komputer:\n" +
            "• adb reverse tcp:3000 tcp:3000 (Backend API)\n" +
            "• adb reverse tcp:8081 tcp:8081 (Firestore Emulator)\n" +
            "• adb reverse tcp:9099 tcp:9099 (Auth Emulator)"
        } else if (isPhysicalDevice()) {
            "🌐 MODE LAN WI-FI ($currentHost) [Sumber: $source]:\n" +
            "Aplikasi terhubung ke laptop via IP '$currentHost'. Pastikan HP dan laptop berada dalam satu jaringan Wi-Fi."
        } else {
            "💻 ANDROID EMULATOR ($currentHost) [Sumber: $source]:\n" +
            "Terhubung ke localhost via alias '10.0.2.2'."
        }
    }
}
