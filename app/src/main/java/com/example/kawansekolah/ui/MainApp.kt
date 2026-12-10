package com.example.kawansekolah.ui

import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kawansekolah.FirebaseEmulatorHelper
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.data.repository.AuthRepository
import com.example.kawansekolah.data.repository.ProfileResult
import com.example.kawansekolah.domain.SessionRestorePolicy
import com.example.kawansekolah.ui.login.LoginScreen
import com.example.kawansekolah.ui.login.RoleSelectionScreen
import com.example.kawansekolah.ui.splash.SplashScreen
import com.example.kawansekolah.ui.theme.ThemeMode
import com.example.kawansekolah.utils.DevHost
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

    var showSplash by remember { mutableStateOf(true) }
    var selectedRoleForLogin by remember { mutableStateOf<UserRole?>(null) }

    var isLoggedIn by remember { mutableStateOf(sessionManager.isLoggedIn()) }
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
                                    selectedRoleForLogin = null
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
                                    selectedRoleForLogin = null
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
                                selectedRoleForLogin = null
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

    LaunchedEffect(Unit) {
        launch {
            try {
                delay(1200L)
            } finally {
                showSplash = false
            }
        }

        launch(Dispatchers.IO) {
            val winner = DevHost.autoResolveHost(context)
            val hostToUse = winner?.host ?: DevHost.getHost(context)
            try {
                FirebaseEmulatorHelper.setupEmulators(context, overrideHost = hostToUse)
            } catch (e: Exception) {
                Log.w("ScolarsiaNet", "Inisialisasi emulator exception: ${e.message}")
            }
            restoreSession()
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
            if (showSplash) {
                SplashScreen(
                    onTimeout = {
                        showSplash = false
                    }
                )
            } else if (!isLoggedIn) {
                if (selectedRoleForLogin == null) {
                    RoleSelectionScreen(
                        onRoleSelected = { role ->
                            selectedRoleForLogin = role
                        },
                        onAdminClick = {
                            selectedRoleForLogin = UserRole.ADMIN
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
}
