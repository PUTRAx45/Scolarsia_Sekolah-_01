package com.example.kawansekolah.ui

import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kawansekolah.BuildConfig
import com.example.kawansekolah.FirebaseEmulatorHelper
import com.example.kawansekolah.HostSelectionResult
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.data.repository.AuthRepository
import com.example.kawansekolah.data.repository.ProfileResult
import com.example.kawansekolah.domain.SessionRestorePolicy
import com.example.kawansekolah.ui.login.LoginScreen
import com.example.kawansekolah.ui.login.RoleSelectionScreen
import com.example.kawansekolah.ui.login.restartAppProcess
import com.example.kawansekolah.ui.splash.SplashScreen
import com.example.kawansekolah.ui.theme.ThemeMode
import com.example.kawansekolah.utils.DeviceSessionManager
import com.example.kawansekolah.utils.NetworkObserver
import com.example.kawansekolah.utils.NotificationHelper
import com.example.kawansekolah.utils.UserSessionManager
import com.example.kawansekolah.utils.resolveActiveRole
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

fun parseRoleFromProfile(roleStr: String): UserRole? {
    val clean = roleStr.trim().uppercase()
    return when (clean) {
        "ADMIN", "ADMINISTRATOR" -> UserRole.ADMIN
        "GURU", "TEACHER", "GURU_MAPEL" -> UserRole.GURU
        "WALI_KELAS", "HOMEROOM_TEACHER" -> UserRole.WALI_KELAS
        "ORANG_TUA", "PARENT" -> UserRole.ORANG_TUA
        "SISWA", "STUDENT" -> UserRole.SISWA
        else -> {
            try { UserRole.valueOf(clean) } catch (_: Exception) { null }
        }
    }
}

@Composable
fun MainApp(
    currentThemeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {},
    initialNavigateTo: String? = null,
    onNavigateHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val sessionManager = remember(context) { UserSessionManager(context) }

    val networkObserver = remember(context) { NetworkObserver(context) }
    val isOnline by networkObserver.isOnline.collectAsState(initial = true)

    var splashTimedOut by remember { mutableStateOf(false) }
    var isHostResolving by remember { mutableStateOf(BuildConfig.DEBUG && BuildConfig.USE_EMULATOR) }
    var isHostReady by remember { mutableStateOf(!BuildConfig.DEBUG || !BuildConfig.USE_EMULATOR) }
    var hostConnectionError by remember { mutableStateOf<String?>(null) }

    var selectedRoleForLogin by remember { mutableStateOf<UserRole?>(null) }
    var adminAuthMode by remember { mutableStateOf("login") }

    var isLoggedIn by remember { mutableStateOf(false) }
    var userDisplayName by remember { mutableStateOf(sessionManager.getUserName()) }
    var userRole by remember { mutableStateOf(sessionManager.getUserRole()) }

    var isRestoringSession by remember { mutableStateOf(false) }
    var sessionRestoreError by remember { mutableStateOf<String?>(null) }

    val restoreSession: () -> Unit = {
        val currentUser = Firebase.auth.currentUser
        if (currentUser != null && !sessionManager.isManualLoggedOut()) {
            val storedUid = sessionManager.getStoredUid()
            if (storedUid != null && storedUid != currentUser.uid) {
                Firebase.auth.signOut()
                sessionManager.clearSession()
                AuthRepository.clearCache()
                isLoggedIn = false
            } else {
                isRestoringSession = true
                sessionRestoreError = null
                coroutineScope.launch(Dispatchers.IO) {
                    val result = withTimeoutOrNull(4000L) {
                        AuthRepository.fetchUserProfile(currentUser.uid)
                    } ?: ProfileResult.Failed(java.net.SocketTimeoutException("Timeout verifikasi profil 4s"))

                    when (result) {
                        is ProfileResult.Found -> {
                            val profile = result.user
                            val storedRole = sessionManager.getLoginRole().name
                            val activeRoleStr = resolveActiveRole(storedRole, storedUid, currentUser.uid, profile.roles)
                            if (activeRoleStr == null) {
                                Firebase.auth.signOut()
                                sessionManager.clearSession()
                                AuthRepository.clearCache()
                                withContext(Dispatchers.Main) {
                                    isLoggedIn = false
                                }
                                return@launch
                            }

                            val primaryRole = parseRoleFromProfile(activeRoleStr)
                            if (primaryRole == null) {
                                Firebase.auth.signOut()
                                sessionManager.clearSession()
                                AuthRepository.clearCache()
                                withContext(Dispatchers.Main) {
                                    isLoggedIn = false
                                }
                                return@launch
                            }

                            val name = profile.name.ifBlank { "Pengguna" }

                            val allowedRoles = profile.roles.mapNotNull { parseRoleFromProfile(it) }

                            sessionManager.saveAllowedRoles(allowedRoles)

                            val savedViewRole = sessionManager.getUserRole()
                            val viewRole = if (savedViewRole in allowedRoles) savedViewRole else primaryRole

                            sessionManager.saveSession(name, primaryRole, isSuperAdmin = profile.isSuperAdmin, uid = profile.uid)
                            sessionManager.setViewAsRole(viewRole)

                            withContext(Dispatchers.Main) {
                                userDisplayName = name
                                userRole = viewRole
                                isLoggedIn = true
                            }
                        }
                        ProfileResult.NotFound -> {
                            Firebase.auth.signOut()
                            sessionManager.clearSession()
                            AuthRepository.clearCache()
                            withContext(Dispatchers.Main) {
                                isLoggedIn = false
                                userDisplayName = "Pengguna"
                                userRole = UserRole.SISWA
                            }
                        }
                        is ProfileResult.Failed -> {
                            val canKeep = SessionRestorePolicy.canKeepSessionOnFailure(
                                isLoggedInPrefs = sessionManager.isLoggedIn(),
                                storedUid = sessionManager.getStoredUid(),
                                currentUid = currentUser.uid,
                                storedViewRole = sessionManager.getUserRole(),
                                allowedRoles = sessionManager.getAllowedRoles()
                            )
                            withContext(Dispatchers.Main) {
                                if (canKeep) {
                                    userDisplayName = sessionManager.getUserName()
                                    userRole = sessionManager.getUserRole()
                                    isLoggedIn = true
                                } else {
                                    sessionRestoreError = "Gagal memuat profil pengguna dari server. Periksa koneksi internet."
                                }
                            }
                        }
                    }
                    withContext(Dispatchers.Main) {
                        isRestoringSession = false
                    }
                }
            }
        } else {
            isLoggedIn = false
        }
    }

    val runHostInitialization: (Boolean) -> Unit = { isRetry ->
        if (!BuildConfig.DEBUG || !BuildConfig.USE_EMULATOR) {
            isHostResolving = false
            isHostReady = true
            hostConnectionError = null
            restoreSession()
        } else {
            if (isRetry && FirebaseEmulatorHelper.wasUseEmulatorCalled()) {
                restartAppProcess(context)
            } else {
                isHostResolving = true
                hostConnectionError = null
                coroutineScope.launch(Dispatchers.IO) {
                    val result = try {
                        if (isRetry) {
                            FirebaseEmulatorHelper.retryHostResolution(context)
                        } else {
                            FirebaseEmulatorHelper.awaitHostResolution(context)
                        }
                    } catch (e: Exception) {
                        Log.w("ScolarsiaNet", "Inisialisasi host gagal: ${e.message}")
                        HostSelectionResult.Failed
                    }

                    withContext(Dispatchers.Main) {
                        isHostResolving = false
                        if (result is HostSelectionResult.Selected) {
                            isHostReady = true
                            hostConnectionError = null
                            restoreSession()
                        } else {
                            isHostReady = false
                            hostConnectionError = FirebaseEmulatorHelper.LOCAL_SERVER_UNREACHABLE_MESSAGE
                        }
                    }
                }
            }
        }
    }

    var pendingUpdateInfo by remember { mutableStateOf<com.example.kawansekolah.utils.AppUpdateInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        launch {
            delay(1200L)
            splashTimedOut = true
        }

        runHostInitialization(false)
    }

    LaunchedEffect(splashTimedOut, isOnline) {
        if (splashTimedOut && isOnline) {
            val update = com.example.kawansekolah.utils.GitHubUpdater.checkForUpdate(context)
            if (update != null) {
                pendingUpdateInfo = update
                showUpdateDialog = true
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (!isOnline) {
            Surface(
                color = Color(0xFFDC2626),
                contentColor = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.WifiOff,
                        contentDescription = "Offline",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Tidak ada koneksi internet. Periksa Wi-Fi atau data seluler Anda.",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        if (sessionRestoreError != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = sessionRestoreError ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { restoreSession() },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Coba Lagi", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            if (!splashTimedOut || (isHostResolving && hostConnectionError == null)) {
                SplashScreen(
                    onTimeout = {
                        splashTimedOut = true
                    }
                )
            } else if (!isHostReady && hostConnectionError != null) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudOff,
                            contentDescription = "Server lokal tidak terhubung",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Koneksi Server Lokal Gagal",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = hostConnectionError ?: FirebaseEmulatorHelper.LOCAL_SERVER_UNREACHABLE_MESSAGE,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(
                            onClick = { runHostInitialization(true) },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Coba lagi", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else if (!isLoggedIn) {
                Log.d("ScolarsiaNav", "MainApp: selectedRoleForLogin=$selectedRoleForLogin, adminAuthMode=$adminAuthMode")
                if (selectedRoleForLogin == null) {
                    RoleSelectionScreen(
                        onRoleSelected = { role ->
                            Log.d("ScolarsiaNav", "Role selected: $role")
                            selectedRoleForLogin = role
                        },
                        onAdminRegisterClick = {
                            Log.d("ScolarsiaNav", "onAdminRegisterClick clicked!")
                            adminAuthMode = "register"
                            selectedRoleForLogin = UserRole.ADMIN
                        }
                    )
                } else if (selectedRoleForLogin == UserRole.ADMIN) {
                    com.example.kawansekolah.ui.login.AdminAuthScreen(
                        initialMode = adminAuthMode,
                        onBackToRoleSelection = {
                            selectedRoleForLogin = null
                        },
                        onLoginSuccessUser = { user ->
                            val finalName = user.name.ifBlank { "Admin Sekolah" }
                            val role = user.userRole

                            val allowedRoles = user.roles.mapNotNull { parseRoleFromProfile(it) }

                            sessionManager.saveAllowedRoles(allowedRoles)
                            sessionManager.saveSession(finalName, role, isSuperAdmin = user.isSuperAdmin, uid = user.uid)

                            userDisplayName = finalName
                            userRole = role
                            isLoggedIn = true

                            NotificationHelper.showSystemNotification(
                                context = context,
                                title = "Login Admin Berhasil 🔔",
                                message = "Selamat datang kembali, $finalName!"
                            )
                        }
                    )
                } else {
                    LoginScreen(
                        initialRole = selectedRoleForLogin ?: UserRole.SISWA,
                        onBackToRoleSelection = {
                            selectedRoleForLogin = null
                        },
                        onLoginSuccessUser = { user ->
                            val finalName = user.name.ifBlank { "Pengguna" }
                            val role = user.userRole

                            val allowedRoles = user.roles.mapNotNull { parseRoleFromProfile(it) }

                            sessionManager.saveAllowedRoles(allowedRoles)
                            sessionManager.saveSession(finalName, role, isSuperAdmin = user.isSuperAdmin, uid = user.uid)

                            userDisplayName = finalName
                            userRole = role
                            isLoggedIn = true

                            NotificationHelper.showSystemNotification(
                                context = context,
                                title = "Login Berhasil 🔔",
                                message = "Selamat datang kembali, $finalName! Akun ${role.label} Anda terhubung."
                            )
                        }
                    )
                }
            } else {
                MainScreen(
                    userName = userDisplayName,
                    userRole = userRole,
                    currentThemeMode = currentThemeMode,
                    onThemeModeChange = onThemeModeChange,
                    onRoleChange = { newRole ->
                        userRole = newRole
                    },
                    onLogout = {
                        val uid = Firebase.auth.currentUser?.uid
                        selectedRoleForLogin = null
                        userDisplayName = "Pengguna"
                        userRole = UserRole.SISWA
                        isLoggedIn = false

                        sessionManager.setManualLoggedOut(true)
                        sessionManager.clearSession()
                        AuthRepository.clearCache()
                        com.example.kawansekolah.data.repository.ScoreRepository.clearLocalScores()

                        if (uid != null) {
                            coroutineScope.launch(Dispatchers.IO) {
                                withTimeoutOrNull(2000L) {
                                    suspendCancellableCoroutine<Unit> { cont ->
                                        DeviceSessionManager.markCurrentSessionInactive(context, uid) {
                                            if (cont.isActive) cont.resume(Unit)
                                        }
                                    }
                                }
                                Firebase.auth.signOut()
                            }
                        } else {
                            Firebase.auth.signOut()
                        }
                    },
                    initialNavigateTo = initialNavigateTo,
                    onNavigateHandled = onNavigateHandled
                )
            }
        }
    }

    if (showUpdateDialog && pendingUpdateInfo != null) {
        AppUpdateDialog(
            updateInfo = pendingUpdateInfo!!,
            onConfirmUpdate = {
                val updateToDownload = pendingUpdateInfo!!
                showUpdateDialog = false
                com.example.kawansekolah.utils.GitHubUpdater.startDownloadAndInstall(context, updateToDownload)
            },
            onDismiss = {
                showUpdateDialog = false
            }
        )
    }
}

@Composable
fun AppUpdateDialog(
    updateInfo: com.example.kawansekolah.utils.AppUpdateInfo,
    onConfirmUpdate: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "Pembaruan Tersedia 🚀",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Versi Baru: v${updateInfo.versionName}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Catatan Rilis:",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = updateInfo.releaseNotes.ifBlank { "Peningkatan performa dan perbaikan bug." },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmUpdate,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Perbarui", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Nanti")
            }
        }
    )
}
