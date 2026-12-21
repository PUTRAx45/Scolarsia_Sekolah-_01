package com.example.kawansekolah.utils

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.example.kawansekolah.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val versionName: String,
    val releaseNotes: String,
    val downloadUrl: String
)

object GitHubUpdater {

    private const val TAG = "GitHubUpdater"
    private const val RELEASE_API_URL = "https://api.github.com/repos/PUTRAx45/Scolarsia_Sekolah-_01/releases/latest"

    suspend fun checkForUpdate(context: Context): AppUpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val url = URL(RELEASE_API_URL)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "ScolarsiaApp-Android")
                setRequestProperty("Accept", "application/vnd.github+json")
            }

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "Gagal memeriksa pembaruan GitHub Release: HTTP ${connection.responseCode}")
                return@withContext null
            }

            val responseText = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(responseText)

            val tagName = json.optString("tag_name", "").trim()
            val body = json.optString("body", "Catatan rilis tidak tersedia.")
            val assetsArray = json.optJSONArray("assets")

            var apkDownloadUrl = ""
            if (assetsArray != null) {
                for (i in 0 until assetsArray.length()) {
                    val assetObj = assetsArray.optJSONObject(i) ?: continue
                    val name = assetObj.optString("name", "")
                    val downloadUrl = assetObj.optString("browser_download_url", "")
                    if (name.endsWith(".apk", ignoreCase = true) || downloadUrl.endsWith(".apk", ignoreCase = true)) {
                        apkDownloadUrl = downloadUrl
                        break
                    }
                }
            }

            if (tagName.isBlank() || apkDownloadUrl.isBlank()) {
                Log.i(TAG, "Tidak ditemukan rilis atau berkas APK pada GitHub Release.")
                return@withContext null
            }

            val currentVersion = BuildConfig.VERSION_NAME
            if (isVersionNewer(currentVersion, tagName)) {
                Log.i(TAG, "Pembaruan ditemukan! Versi lokal: $currentVersion, Versi baru: $tagName")
                AppUpdateInfo(
                    versionName = tagName.removePrefix("v").removePrefix("V"),
                    releaseNotes = body,
                    downloadUrl = apkDownloadUrl
                )
            } else {
                Log.i(TAG, "Aplikasi sudah menggunakan versi terbaru ($currentVersion).")
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Pemeriksaan pembaruan otomatis gagal (silent fail): ${e.message}")
            null
        }
    }

    fun isVersionNewer(currentVersion: String, remoteVersion: String): Boolean {
        val cleanCurrent = currentVersion.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        val cleanRemote = remoteVersion.trim().removePrefix("v").removePrefix("V").substringBefore("-")

        val currentParts = cleanCurrent.split(".").mapNotNull { it.toIntOrNull() }
        val remoteParts = cleanRemote.split(".").mapNotNull { it.toIntOrNull() }

        val maxLength = maxOf(currentParts.size, remoteParts.size)
        for (i in 0 until maxLength) {
            val curr = currentParts.getOrElse(i) { 0 }
            val rem = remoteParts.getOrElse(i) { 0 }
            if (rem > curr) return true
            if (rem < curr) return false
        }
        return false
    }

    fun startDownloadAndInstall(context: Context, updateInfo: AppUpdateInfo) {
        try {
            val apkFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "scolarsia_update.apk")
            if (apkFile.exists()) {
                apkFile.delete()
            }

            val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                ?: run {
                    Log.e(TAG, "DownloadManager tidak tersedia pada perangkat.")
                    return
                }

            val request = DownloadManager.Request(Uri.parse(updateInfo.downloadUrl)).apply {
                setTitle("Mengunduh Scolarsia v${updateInfo.versionName}")
                setDescription("Mengunduh berkas APK pembaruan...")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationUri(Uri.fromFile(apkFile))
            }

            val downloadId = downloadManager.enqueue(request)

            val onCompleteReceiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) ?: -1L
                    if (id == downloadId) {
                        try {
                            c?.unregisterReceiver(this)
                        } catch (_: Exception) {}
                        installApk(context, apkFile)
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(
                    onCompleteReceiver,
                    IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                    Context.RECEIVER_EXPORTED
                )
            } else {
                context.registerReceiver(
                    onCompleteReceiver,
                    IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Gagal mengunduh pembaruan APK: ${e.message}", e)
        }
    }

    fun installApk(context: Context, apkFile: File) {
        if (!apkFile.exists()) {
            Log.e(TAG, "Berkas APK tidak ditemukan di: ${apkFile.absolutePath}")
            return
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(settingsIntent)
                    return
                }
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            context.startActivity(installIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal memicu instalasi APK: ${e.message}", e)
        }
    }
}
