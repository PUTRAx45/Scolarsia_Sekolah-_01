package com.example.kawansekolah

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.memoryCacheSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean

enum class HostSource {
    EMULATOR,
    ADB_REVERSE,
    UDP_DISCOVERY,
    LAST_SAVED_IP
}

sealed class HostSelectionResult {
    data class Selected(val host: String, val source: HostSource) : HostSelectionResult()
    data object Failed : HostSelectionResult()
}

interface HostConnectionProbe {
    fun isPortReachable(host: String, port: Int, timeoutMs: Int): Boolean
    fun discoverLaptopHosts(port: Int, timeoutMs: Int): List<String>
}

interface LastHostStore {
    fun getLastSuccessfulHost(): String?
    fun saveLastSuccessfulHost(host: String)
}

object FirebaseEmulatorHelper {
    const val TAG = "ScolarsiaNet"
    const val AUTH_PORT = 9099
    const val FIRESTORE_PORT = 8081
    const val BACKEND_PORT = 3000
    const val UDP_DISCOVERY_PORT = 41234
    const val ADB_PROBE_TIMEOUT_MS = 700
    const val UDP_DISCOVERY_TIMEOUT_MS = 2000
    const val LOCAL_SERVER_UNREACHABLE_MESSAGE =
        "Server lokal tidak terhubung. Pastikan laptop menyala dan HP tersambung USB atau Wi-Fi yang sama."

    private const val PREF_NAME = "scolarsia_dev_host_prefs"
    private const val KEY_LAST_GOOD_HOST = "last_good_host"

    private val helperScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initMutex = Mutex()
    private val emulatorLock = Any()
    private val useEmulatorApplied = AtomicBoolean(false)

    @Volatile
    private var pendingInitJob: Deferred<HostSelectionResult>? = null

    @Volatile
    var isEmulatorConfigured = false
        private set

    @Volatile
    var configuredHost = ""
        private set

    @Volatile
    var lastSelectionResult: HostSelectionResult? = null
        private set

    val backendBaseUrl: String
        get() {
            if (!BuildConfig.USE_EMULATOR) {
                return BuildConfig.BASE_URL
            }
            val host = configuredHost.trim().ifBlank {
                if (isPhysicalDevice()) "127.0.0.1" else "10.0.2.2"
            }
            return "http://$host:$BACKEND_PORT/"
        }

    fun wasUseEmulatorCalled(): Boolean = useEmulatorApplied.get()

    fun isEmulatorBuildInfo(
        fingerprint: String = Build.FINGERPRINT,
        model: String = Build.MODEL,
        manufacturer: String = Build.MANUFACTURER,
        brand: String = Build.BRAND,
        product: String = Build.PRODUCT,
        hardware: String = Build.HARDWARE,
        board: String = Build.BOARD
    ): Boolean {
        return fingerprint.startsWith("generic") ||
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
    }

    fun isPhysicalDevice(): Boolean = !isEmulatorBuildInfo()

    fun selectBestHost(
        isEmulator: Boolean,
        probe: HostConnectionProbe,
        store: LastHostStore,
        logger: (String) -> Unit = { msg -> runCatching { Log.i(TAG, msg) } }
    ): HostSelectionResult {
        // a. Emulator Android -> 10.0.2.2
        if (isEmulator) {
            logger("Jalur a (Emulator Android): mencoba 10.0.2.2:$AUTH_PORT (timeout=${ADB_PROBE_TIMEOUT_MS}ms)...")
            val ok = probe.isPortReachable("10.0.2.2", AUTH_PORT, ADB_PROBE_TIMEOUT_MS)
            logger("Hasil jalur a (10.0.2.2:$AUTH_PORT): ${if (ok) "BERHASIL" else "GAGAL"}")
            return if (ok) {
                logger("Host terpilih: 10.0.2.2 (sumber=EMULATOR)")
                HostSelectionResult.Selected("10.0.2.2", HostSource.EMULATOR)
            } else {
                logger("Host terpilih: tidak ada (jalur emulator gagal)")
                HostSelectionResult.Failed
            }
        }

        // b. HP fisik: coba 127.0.0.1:9099 (adb reverse) dengan timeout pendek (maks 700 ms)
        logger("Jalur b (HP fisik ADB reverse): mencoba 127.0.0.1:$AUTH_PORT (timeout=${ADB_PROBE_TIMEOUT_MS}ms)...")
        if (probe.isPortReachable("127.0.0.1", AUTH_PORT, ADB_PROBE_TIMEOUT_MS)) {
            logger("Hasil jalur b (127.0.0.1:$AUTH_PORT): BERHASIL")
            logger("Host terpilih: 127.0.0.1 (sumber=ADB_REVERSE)")
            return HostSelectionResult.Selected("127.0.0.1", HostSource.ADB_REVERSE)
        }
        logger("Hasil jalur b (127.0.0.1:$AUTH_PORT): GAGAL")

        // c. Jika gagal: kirim UDP discovery ke port 41234 (timeout maks 2 detik)
        logger("Jalur c (UDP discovery): broadcast ke port $UDP_DISCOVERY_PORT (timeout=${UDP_DISCOVERY_TIMEOUT_MS}ms)...")
        val discovered = probe.discoverLaptopHosts(UDP_DISCOVERY_PORT, UDP_DISCOVERY_TIMEOUT_MS)
        logger(
            "Hasil jalur c (UDP discovery): " +
                if (discovered.isEmpty()) "tidak ada respons" else "merespons=${discovered.joinToString()}"
        )
        for (rawIp in discovered) {
            val ip = rawIp.trim()
            if (ip.isBlank()) continue
            logger("Jalur c (verifikasi Auth): mencoba $ip:$AUTH_PORT (timeout=${ADB_PROBE_TIMEOUT_MS}ms)...")
            if (probe.isPortReachable(ip, AUTH_PORT, ADB_PROBE_TIMEOUT_MS)) {
                logger("Hasil jalur c ($ip:$AUTH_PORT): BERHASIL")
                store.saveLastSuccessfulHost(ip)
                logger("Host terpilih: $ip (sumber=UDP_DISCOVERY, IP disimpan)")
                return HostSelectionResult.Selected(ip, HostSource.UDP_DISCOVERY)
            }
            logger("Hasil jalur c ($ip:$AUTH_PORT): GAGAL")
        }

        // d. Jika gagal: coba IP terakhir yang berhasil tersimpan lokal
        val lastSavedIp = store.getLastSuccessfulHost()?.trim().orEmpty()
        if (lastSavedIp.isNotBlank() && lastSavedIp != "127.0.0.1" && lastSavedIp != "10.0.2.2") {
            logger("Jalur d (IP terakhir berhasil): mencoba $lastSavedIp:$AUTH_PORT (timeout=${ADB_PROBE_TIMEOUT_MS}ms)...")
            if (probe.isPortReachable(lastSavedIp, AUTH_PORT, ADB_PROBE_TIMEOUT_MS)) {
                logger("Hasil jalur d ($lastSavedIp:$AUTH_PORT): BERHASIL")
                logger("Host terpilih: $lastSavedIp (sumber=LAST_SAVED_IP)")
                return HostSelectionResult.Selected(lastSavedIp, HostSource.LAST_SAVED_IP)
            }
            logger("Hasil jalur d ($lastSavedIp:$AUTH_PORT): GAGAL")
        } else {
            logger("Jalur d (IP terakhir berhasil): dilewati (tidak ada IP LAN tersimpan)")
        }

        // e. Semua gagal
        logger("Semua jalur pemilihan host GAGAL.")
        return HostSelectionResult.Failed
    }

    fun startHostResolutionAsync(context: Context): Deferred<HostSelectionResult> {
        val appContext = context.applicationContext
        pendingInitJob?.let { existing ->
            if (!existing.isCancelled) return existing
        }
        synchronized(this) {
            pendingInitJob?.let { existing ->
                if (!existing.isCancelled) return existing
            }
            val job = helperScope.async(Dispatchers.IO) {
                resolveAndSetupInternal(appContext)
            }
            pendingInitJob = job
            return job
        }
    }

    suspend fun awaitHostResolution(context: Context): HostSelectionResult {
        return startHostResolutionAsync(context).await()
    }

    suspend fun retryHostResolution(context: Context): HostSelectionResult {
        val appContext = context.applicationContext
        synchronized(this) {
            pendingInitJob = null
        }
        return awaitHostResolution(appContext)
    }

    private suspend fun resolveAndSetupInternal(appContext: Context): HostSelectionResult = initMutex.withLock {
        if (!BuildConfig.DEBUG || !BuildConfig.USE_EMULATOR) {
            return@withLock HostSelectionResult.Selected(BuildConfig.BASE_URL, HostSource.EMULATOR)
        }

        if (useEmulatorApplied.get() && configuredHost.isNotBlank()) {
            val prev = lastSelectionResult
            return@withLock if (prev is HostSelectionResult.Selected) {
                prev
            } else {
                HostSelectionResult.Selected(configuredHost, HostSource.ADB_REVERSE)
            }
        }

        val probe = SocketHostConnectionProbe()
        val store = SharedPrefsLastHostStore(appContext)
        val result = selectBestHost(
            isEmulator = !isPhysicalDevice(),
            probe = probe,
            store = store
        )
        lastSelectionResult = result

        if (result is HostSelectionResult.Selected) {
            val applied = applyEmulatorsOnce(result.host)
            if (!applied) {
                return@withLock HostSelectionResult.Failed
            }
        }
        result
    }

    private fun applyEmulatorsOnce(host: String): Boolean {
        synchronized(emulatorLock) {
            if (useEmulatorApplied.get()) {
                Log.d(TAG, "useEmulator sudah dipanggil sebelumnya pada proses ini (host=$configuredHost)")
                return true
            }
            return try {
                Firebase.auth.useEmulator(host, AUTH_PORT)
                Firebase.firestore.firestoreSettings = firestoreSettings {
                    setLocalCacheSettings(memoryCacheSettings { })
                }
                Firebase.firestore.useEmulator(host, FIRESTORE_PORT)
                useEmulatorApplied.set(true)
                isEmulatorConfigured = true
                configuredHost = host
                Log.i(TAG, "✅ Auth -> $host:$AUTH_PORT, Firestore -> $host:$FIRESTORE_PORT, Backend -> $backendBaseUrl")
                true
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Firebase sudah diinisialisasi sebelum useEmulator($host): ${e.message}")
                false
            } catch (e: Exception) {
                Log.w(TAG, "Emulator setup exception ($host): ${e.message}")
                false
            }
        }
    }

    fun setupEmulators(
        context: Context? = null,
        useEmulator: Boolean = BuildConfig.USE_EMULATOR,
        overrideHost: String? = null
    ) {
        if (!BuildConfig.DEBUG || !BuildConfig.USE_EMULATOR || !useEmulator || useEmulatorApplied.get()) return
        val host = (overrideHost ?: BuildConfig.DEV_SERVER_HOST).trim().ifBlank {
            if (isPhysicalDevice()) "127.0.0.1" else "10.0.2.2"
        }
        applyEmulatorsOnce(host)
    }

    private class SocketHostConnectionProbe : HostConnectionProbe {
        override fun isPortReachable(host: String, port: Int, timeoutMs: Int): Boolean {
            return runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), timeoutMs)
                    true
                }
            }.getOrDefault(false)
        }

        override fun discoverLaptopHosts(port: Int, timeoutMs: Int): List<String> {
            val found = linkedSetOf<String>()
            runCatching {
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    socket.soTimeout = minOf(300, timeoutMs)
                    val payload = "SCOLARSIA_DISCOVER".toByteArray()
                    val targets = mutableListOf(InetAddress.getByName("255.255.255.255"))
                    try {
                        val interfaces = NetworkInterface.getNetworkInterfaces()
                        while (interfaces.hasMoreElements()) {
                            val ni = interfaces.nextElement()
                            if (!ni.isLoopback && ni.isUp) {
                                for (addr in ni.interfaceAddresses) {
                                    addr.broadcast?.let { targets.add(it) }
                                }
                            }
                        }
                    } catch (_: Exception) {
                    }

                    targets.distinct().forEach { target ->
                        try {
                            socket.send(DatagramPacket(payload, payload.size, target, port))
                        } catch (_: Exception) {
                        }
                    }

                    val deadline = System.currentTimeMillis() + timeoutMs
                    val buffer = ByteArray(64)
                    while (System.currentTimeMillis() < deadline) {
                        try {
                            val packet = DatagramPacket(buffer, buffer.size)
                            socket.receive(packet)
                            if (String(packet.data, 0, packet.length).trim() == "SCOLARSIA_OK") {
                                val ip = packet.address?.hostAddress?.trim().orEmpty()
                                if (ip.isNotBlank()) {
                                    found += ip
                                    break
                                }
                            }
                        } catch (_: SocketTimeoutException) {
                        }
                    }
                }
            }
            return found.toList()
        }
    }

    private class SharedPrefsLastHostStore(context: Context) : LastHostStore {
        private val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

        override fun getLastSuccessfulHost(): String? {
            return prefs.getString(KEY_LAST_GOOD_HOST, null)?.trim()?.takeIf { it.isNotBlank() }
        }

        override fun saveLastSuccessfulHost(host: String) {
            val clean = host.trim()
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore(":")
            if (clean.isNotBlank() && clean != "127.0.0.1" && clean != "10.0.2.2") {
                prefs.edit().putString(KEY_LAST_GOOD_HOST, clean).commit()
            }
        }
    }
}
