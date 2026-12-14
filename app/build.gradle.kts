import java.util.Properties
import java.net.NetworkInterface
import java.net.Inet4Address
import java.net.HttpURLConnection
import java.net.URI
import java.util.concurrent.TimeUnit
import org.gradle.api.GradleException

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.gms.google.services)
    alias(libs.plugins.google.firebase.crashlytics)
}

val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use { load(it) }
    }
}

fun detectActiveWifiIp(): String {
    try {
        val interfaces = NetworkInterface.getNetworkInterfaces()
        while (interfaces.hasMoreElements()) {
            val ni = interfaces.nextElement()
            if (!ni.isUp || ni.isLoopback || ni.isPointToPoint) continue
            val name = ni.name.lowercase()
            val displayName = ni.displayName.lowercase()

            if (name.contains("docker") || displayName.contains("docker") ||
                name.contains("wsl") || displayName.contains("wsl") ||
                name.contains("vbox") || displayName.contains("virtualbox") ||
                name.contains("vmnet") || displayName.contains("vmware") ||
                name.contains("veth") || displayName.contains("vethernet") ||
                name.contains("hyper-v") || displayName.contains("hyper-v") ||
                name.contains("pdanet") || displayName.contains("pdanet") ||
                name.contains("bluetooth") || displayName.contains("bluetooth")
            ) {
                continue
            }

            val addresses = ni.inetAddresses
            while (addresses.hasMoreElements()) {
                val addr = addresses.nextElement()
                if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                    val ip = addr.hostAddress
                    if (ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172.")) {
                        return ip
                    }
                }
            }
        }
    } catch (_: Exception) {}
    return ""
}

val autoDetectedWifiIp = detectActiveWifiIp()
val backendUrlEmulator = localProperties.getProperty("backend.url.emulator")?.trim().orEmpty().ifBlank { "http://10.0.2.2:3000/" }
val explicitDeviceUrl = localProperties.getProperty("backend.url.device")?.trim().orEmpty()
val explicitDeviceHost = if (explicitDeviceUrl.isNotBlank()) try { URI(explicitDeviceUrl).host.orEmpty() } catch (_: Exception) { "" } else ""
val deviceHost = when {
    explicitDeviceHost.isNotBlank() -> explicitDeviceHost
    autoDetectedWifiIp.isNotBlank() -> autoDetectedWifiIp
    else -> localProperties.getProperty("DEV_SERVER_HOST")?.trim().orEmpty()
}
val backendUrlDevice = when {
    explicitDeviceUrl.isNotBlank() -> explicitDeviceUrl
    deviceHost.isNotBlank() -> "http://$deviceHost:3000/"
    else -> ""
}

gradle.taskGraph.whenReady {
    val deviceTaskRequested = allTasks.any { it.project.path == ":app" && it.name.contains("Device", ignoreCase = true) }
    if (deviceTaskRequested && deviceHost.isBlank()) {
        throw GradleException("Alamat server untuk flavor device belum diketahui. Isi backend.url.device (contoh: http://192.168.1.10:3000/) atau DEV_SERVER_HOST di local.properties, lalu build ulang.")
    }
}

if (autoDetectedWifiIp.isBlank()) {
    logger.warn("⚠️ WARNING: IP Wi-Fi aktif tidak terdeteksi pada adapter jaringan.")
} else {
    logger.lifecycle("🌐 IP Wi-Fi Otomatis Terdeteksi: $autoDetectedWifiIp")
}

android {
    namespace = "com.example.kawansekolah"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.example.kawansekolah"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "2.0.3"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val storeFilePath = localProperties.getProperty("KEYSTORE_FILE") ?: System.getenv("KEYSTORE_FILE")
            if (storeFilePath != null && File(storeFilePath).exists()) {
                storeFile = File(storeFilePath)
                storePassword = localProperties.getProperty("KEYSTORE_PASSWORD") ?: System.getenv("KEYSTORE_PASSWORD") ?: ""
                keyAlias = localProperties.getProperty("KEY_ALIAS") ?: System.getenv("KEY_ALIAS") ?: ""
                keyPassword = localProperties.getProperty("KEY_PASSWORD") ?: System.getenv("KEY_PASSWORD") ?: ""
            } else {
                storeFile = signingConfigs.getByName("debug").storeFile
                storePassword = signingConfigs.getByName("debug").storePassword
                keyAlias = signingConfigs.getByName("debug").keyAlias
                keyPassword = signingConfigs.getByName("debug").keyPassword
            }
        }
    }

    flavorDimensions += "environment"
    productFlavors {
        create("emulator") {
            dimension = "environment"
            buildConfigField("boolean", "EMULATOR_MODE", "true")
            buildConfigField("boolean", "USE_EMULATOR", "true")
            buildConfigField("boolean", "DEMO_MODE", "true")
            buildConfigField("String", "DEV_HOST", "\"10.0.2.2\"")
            buildConfigField("String", "DEV_SERVER_HOST", "\"10.0.2.2\"")
            buildConfigField("String", "DEV_MODE", "\"emulator\"")
            buildConfigField("String", "BASE_URL_BACKEND", "\"$backendUrlEmulator\"")
            buildConfigField("String", "BASE_URL", "\"$backendUrlEmulator\"")
        }

        create("device") {
            dimension = "environment"
            buildConfigField("boolean", "EMULATOR_MODE", "true")
            buildConfigField("boolean", "USE_EMULATOR", "true")
            buildConfigField("boolean", "DEMO_MODE", "true")
            buildConfigField("String", "DEV_HOST", "\"$deviceHost\"")
            buildConfigField("String", "DEV_SERVER_HOST", "\"$deviceHost\"")
            buildConfigField("String", "DEV_MODE", "\"device\"")
            buildConfigField("String", "BASE_URL_BACKEND", "\"$backendUrlDevice\"")
            buildConfigField("String", "BASE_URL", "\"$backendUrlDevice\"")
        }

        create("cloud") {
            dimension = "environment"
            applicationIdSuffix = ".cloud"
            buildConfigField("boolean", "EMULATOR_MODE", "false")
            buildConfigField("boolean", "USE_EMULATOR", "false")
            buildConfigField("boolean", "DEMO_MODE", "false")
            buildConfigField("String", "DEV_HOST", "\"\"")
            buildConfigField("String", "DEV_SERVER_HOST", "\"\"")
            buildConfigField("String", "DEV_MODE", "\"cloud\"")
            buildConfigField("String", "BASE_URL_BACKEND", "\"https://kawansekolahai.web.app/\"")
            buildConfigField("String", "BASE_URL", "\"https://kawansekolahai.web.app/\"")
        }
    }

    buildTypes {
        debug {
            versionNameSuffix = "-debug"
        }

        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Gradle Task Hook untuk Otomasi Layanan Lokal
val isWindowsOS = org.gradle.internal.os.OperatingSystem.current().isWindows
val isAutoStartEnabled = localProperties.getProperty("scolarsia.autostart")?.trim()?.lowercase() == "true"
val projectRootDir = rootProject.projectDir.absolutePath
val scriptFile = File(projectRootDir, "siapkan-lokal.bat").absolutePath

val requestedTasksList = gradle.startParameter.taskNames.map { it.lowercase() }
val isExcludedTask = requestedTasksList.any { name ->
    name.contains("test") || name.contains("release") || name.contains("bundle") || name.contains("sync")
}
val shouldRunAutoStart = isWindowsOS && isAutoStartEnabled && !isExcludedTask

abstract class StartLocalServicesTask : DefaultTask() {
    @get:Input
    abstract val projectDir: Property<String>

    @get:Input
    abstract val autoStartEnabled: Property<Boolean>

    @TaskAction
    fun run() {
        if (!autoStartEnabled.get()) {
            logger.lifecycle("⏭️ startLocalServices dilewati (autostart disabled / test / release / sync / non-Windows).")
            return
        }
        val script = File(projectDir.get(), "siapkan-lokal.bat").absolutePath
        val process = ProcessBuilder("cmd.exe", "/c", script)
            .directory(File(projectDir.get()))
            .inheritIO()
            .start()
        val exitCode = process.waitFor()
        if (exitCode != 0) {
            logger.warn("⚠️ WARNING: Beberapa layanan lokal GAGAL disiapkan (Exit code: $exitCode). Build tetap dilanjutkan.")
        }
    }
}

val startLocalServices = tasks.register<StartLocalServicesTask>("startLocalServices") {
    group = "scolarsia"
    description = "Menyiapkan layanan lokal (Docker, Firebase Emulator, Seed Data, Backend API) sebelum installDebug."
    projectDir.set(rootProject.projectDir.absolutePath)
    autoStartEnabled.set(shouldRunAutoStart)
}

tasks.matching { it.name.startsWith("install") && it.name.contains("Debug") }.configureEach {
    dependsOn(startLocalServices)
}

val dockerDirPath = localProperties.getProperty("scolarsia.dockerDir")?.trim().orEmpty().ifBlank { "C:\\firebase-docker" }
val isReleaseOrSyncRequested = requestedTasksList.any { name ->
    name.contains("release") || name.contains("bundle") || name.contains("sync")
}
val isCloudRequested = requestedTasksList.any { name ->
    name.contains("cloud")
}
val hasDebugBuildRequested = requestedTasksList.any { name ->
    name.contains("debug") && !name.contains("test")
} || requestedTasksList.isEmpty()
val shouldRunSetupLocalDev = isWindowsOS && !isReleaseOrSyncRequested && hasDebugBuildRequested && !isCloudRequested

abstract class SetupLocalDevTask : DefaultTask() {
    @get:Input
    abstract val projectDirPath: Property<String>

    @get:Input
    abstract val adbExecutablePath: Property<String>

    @get:Input
    abstract val dockerDir: Property<String>

    @get:Input
    abstract val shouldRun: Property<Boolean>

    private fun isHttpResponding(urlString: String, timeoutMs: Int = 1500): Boolean {
        return try {
            val conn = URI.create(urlString).toURL().openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            val code = conn.responseCode
            conn.disconnect()
            code in 100..599
        } catch (_: Exception) {
            false
        }
    }

    private fun isBackendHealthUp(timeoutMs: Int = 1500): Boolean {
        return try {
            val conn = URI.create("http://127.0.0.1:3000/health").toURL().openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            val code = conn.responseCode
            val body = try {
                conn.inputStream.bufferedReader().use { it.readText() }
            } catch (_: Exception) {
                ""
            }
            conn.disconnect()
            code == 200 && body.contains("UP", ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    @TaskAction
    fun run() {
        if (!shouldRun.get()) {
            logger.lifecycle("⏭️ [setupLocalDev] Dilewati (bukan build debug di Windows).")
            return
        }

        // 1. ADB reverse untuk setiap HP fisik (bukan emulator)
        try {
            val adbFile = File(adbExecutablePath.get())
            if (!adbFile.exists()) {
                logger.warn("⚠️ [setupLocalDev] adb tidak ditemukan di '${adbFile.absolutePath}'. Melewati adb reverse.")
            } else {
                val proc = ProcessBuilder(adbFile.absolutePath, "devices")
                    .redirectErrorStream(true)
                    .start()
                val output = proc.inputStream.bufferedReader().use { it.readText() }
                proc.waitFor(10, TimeUnit.SECONDS)

                val physicalSerials = output.lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotBlank() && !it.startsWith("List of devices") }
                    .mapNotNull { line ->
                        val parts = line.split(Regex("\\s+"))
                        if (parts.size >= 2 && parts[1] == "device" && !parts[0].startsWith("emulator-")) parts[0] else null
                    }
                    .toList()

                if (physicalSerials.isEmpty()) {
                    logger.lifecycle("ℹ️ [setupLocalDev] Tidak ada HP fisik berstatus 'device' yang terhubung via ADB.")
                } else {
                    val ports = listOf(9099, 8081, 3000)
                    physicalSerials.forEach { serial ->
                        ports.forEach { port ->
                            try {
                                val revProc = ProcessBuilder(
                                    adbFile.absolutePath, "-s", serial, "reverse", "tcp:$port", "tcp:$port"
                                ).redirectErrorStream(true).start()
                                val revOut = revProc.inputStream.bufferedReader().use { it.readText() }.trim()
                                val finished = revProc.waitFor(10, TimeUnit.SECONDS)
                                val exitCode = if (finished) revProc.exitValue() else -1
                                if (exitCode == 0) {
                                    logger.lifecycle("🔌 [setupLocalDev] adb -s $serial reverse tcp:$port tcp:$port -> OK")
                                } else {
                                    logger.warn("⚠️ [setupLocalDev] adb -s $serial reverse tcp:$port gagal (exit=$exitCode): $revOut")
                                }
                            } catch (e: Exception) {
                                logger.warn("⚠️ [setupLocalDev] Gagal menjalankan adb reverse tcp:$port untuk $serial: ${e.message}")
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            logger.warn("⚠️ [setupLocalDev] Langkah adb reverse gagal: ${e.message}")
        }

        // 2. Cek Auth (9099) & Firestore (8081); jika mati, jalankan docker compose up -d
        try {
            val authUp = isHttpResponding("http://127.0.0.1:9099")
            val firestoreUp = isHttpResponding("http://127.0.0.1:8081")
            if (!authUp || !firestoreUp) {
                val composeFile = File(dockerDir.get(), "docker-compose.yml")
                if (!composeFile.exists()) {
                    logger.warn("⚠️ [setupLocalDev] File docker-compose.yml tidak ditemukan di '${composeFile.absolutePath}'.")
                } else {
                    logger.lifecycle("🐳 [setupLocalDev] Emulator Firebase belum menjawab (auth=$authUp, firestore=$firestoreUp). Menjalankan docker compose -f ${composeFile.absolutePath} up -d...")
                    val dockerProc = ProcessBuilder("docker", "compose", "-f", composeFile.absolutePath, "up", "-d")
                        .directory(composeFile.parentFile)
                        .redirectErrorStream(true)
                        .start()
                    val dockerOut = dockerProc.inputStream.bufferedReader().use { it.readText() }.trim()
                    val finished = dockerProc.waitFor(60, TimeUnit.SECONDS)
                    val exitCode = if (finished) dockerProc.exitValue() else -1
                    if (exitCode != 0) {
                        logger.warn("⚠️ [setupLocalDev] docker compose up -d gagal (exit=$exitCode): $dockerOut")
                    } else {
                        val deadline = System.currentTimeMillis() + 15_000L
                        var ready = false
                        while (System.currentTimeMillis() < deadline) {
                            if (isHttpResponding("http://127.0.0.1:9099") && isHttpResponding("http://127.0.0.1:8081")) {
                                ready = true
                                break
                            }
                            Thread.sleep(500L)
                        }
                        if (ready) {
                            logger.lifecycle("✅ [setupLocalDev] Firebase Auth (9099) & Firestore (8081) aktif.")
                        } else {
                            logger.warn("⚠️ [setupLocalDev] Docker dijalankan tetapi port 9099/8081 belum menjawab dalam 15 detik.")
                        }
                    }
                }
            } else {
                logger.lifecycle("✅ [setupLocalDev] Firebase Auth (9099) & Firestore (8081) sudah aktif.")
            }
        } catch (e: Exception) {
            logger.warn("⚠️ [setupLocalDev] Pengecekan/start Docker Firebase gagal: ${e.message}")
        }

        // 3. Cek Backend /health (3000); jika mati, jalankan di jendela terpisah terminimalkan dan tunggu max 15 detik
        try {
            if (!isBackendHealthUp()) {
                val backendDir = File(projectDirPath.get(), "backend")
                if (!backendDir.exists()) {
                    logger.warn("⚠️ [setupLocalDev] Folder backend tidak ditemukan di '${backendDir.absolutePath}'.")
                } else {
                    logger.lifecycle("🚀 [setupLocalDev] Backend http://127.0.0.1:3000/health tidak menjawab. Menjalankan npm start di jendela terminimalkan...")
                    val pb = ProcessBuilder("cmd", "/c", "start", "Scolarsia Backend", "/min", "npm", "start")
                        .directory(backendDir)
                    pb.environment().putIfAbsent("FIREBASE_AUTH_EMULATOR_HOST", "127.0.0.1:9099")
                    pb.environment().putIfAbsent("FIRESTORE_EMULATOR_HOST", "127.0.0.1:8081")
                    pb.start()

                    val deadline = System.currentTimeMillis() + 15_000L
                    var up = false
                    while (System.currentTimeMillis() < deadline) {
                        if (isBackendHealthUp(timeoutMs = 1000)) {
                            up = true
                            break
                        }
                        Thread.sleep(500L)
                    }
                    if (up) {
                        logger.lifecycle("✅ [setupLocalDev] Backend /health UP (http://127.0.0.1:3000/health).")
                    } else {
                        logger.warn("⚠️ [setupLocalDev] Backend dijalankan tetapi /health belum UP setelah 15 detik. Build tetap dilanjutkan.")
                    }
                }
            } else {
                logger.lifecycle("✅ [setupLocalDev] Backend /health sudah UP (http://127.0.0.1:3000/health).")
            }
        } catch (e: Exception) {
            logger.warn("⚠️ [setupLocalDev] Gagal memeriksa/menjalankan backend: ${e.message}")
        }
    }
}

val setupLocalDev = tasks.register<SetupLocalDevTask>("setupLocalDev") {
    group = "scolarsia"
    description = "Menyiapkan adb reverse, Firebase Emulator Docker, dan Backend Node.js sebelum build debug di Windows."
    outputs.upToDateWhen(org.gradle.api.specs.Specs.satisfyNone())
    projectDirPath.set(rootProject.projectDir.absolutePath)
    adbExecutablePath.set(androidComponents.sdkComponents.adb.map { it.asFile.absolutePath })
    dockerDir.set(dockerDirPath)
    shouldRun.set(shouldRunSetupLocalDev)
    onlyIf { (it as SetupLocalDevTask).shouldRun.get() }
}

tasks.matching { it.name == "preDebugBuild" || (it.name.startsWith("pre") && it.name.endsWith("DebugBuild")) }.configureEach {
    dependsOn(setupLocalDev)
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.crashlytics)
    implementation("com.google.firebase:firebase-ai:18.3.0")
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
