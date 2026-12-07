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
import com.example.kawansekolah.data.SeedDataHelper
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.data.repository.AuthRepository
import com.example.kawansekolah.ui.login.LoginScreen
import com.example.kawansekolah.ui.login.RoleSelectionScreen
import com.example.kawansekolah.ui.splash.SplashScreen
import com.example.kawansekolah.ui.theme.ThemeMode
import com.example.kawansekolah.utils.DeviceSessionManager
import com.example.kawansekolah.utils.NetworkObserver
import com.example.kawansekolah.utils.NotificationHelper
import com.example.kawansekolah.utils.UserSessionManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

fun parseRoleFromProfile(roleStr: String): UserRole {
    val clean = roleStr.trim().uppercase()
    return when (clean) {
        "ADMIN", "ADMINISTRATOR" -> UserRole.ADMIN
        "GURU", "TEACHER", "GURU_MAPEL" -> UserRole.GURU
        "WALI_KELAS", "HOMEROOM_TEACHER" -> UserRole.WALI_KELAS
        "ORANG_TUA", "PARENT" -> UserRole.ORANG_TUA
        "SISWA", "STUDENT" -> UserRole.SISWA
        else -> {
            try { UserRole.valueOf(clean) } catch (_: Exception) { UserRole.SISWA }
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
        if (currentUser != null) {
            isRestoringSession = true
            sessionRestoreError = null
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    val profile = AuthRepository.getUserProfile(currentUser.uid)
                    if (profile != null) {
                        val name = profile.name.ifBlank { "Pengguna" }
                        val primaryRole = parseRoleFromProfile(profile.role)

                        val allowedRoles = profile.roles.mapNotNull {
                            try { parseRoleFromProfile(it) } catch (_: Exception) { null }
                        }

                        sessionManager.saveAllowedRoles(allowedRoles)

                        val viewRole = if (profile.isSuperAdmin && primaryRole == UserRole.ADMIN) {
                            val savedViewRole = sessionManager.getUserRole()
                            if (savedViewRole != UserRole.ADMIN) savedViewRole else UserRole.ADMIN
                        } else {
                            primaryRole
                        }

                        sessionManager.saveSession(name, primaryRole, isSuperAdmin = profile.isSuperAdmin)
                        sessionManager.setViewAsRole(viewRole)

                        userDisplayName = name
                        userRole = viewRole
                        isLoggedIn = true
                        Log.i("ScolarsiaAuth", "Sesi dipulihkan dari Firestore. UID: ${profile.uid}, LoginRole: ${primaryRole.name}, ViewRole: ${viewRole.name}, Name: $name")
                    } else {
                        Log.w("ScolarsiaAuth", "Dokumen profil tidak ditemukan pada server untuk UID: ${currentUser.uid}. Membersihkan sesi usang.")
                        Firebase.auth.signOut()
                        sessionManager.clearSession()
                        AuthRepository.clearCache()
                        isLoggedIn = false
                        selectedRoleForLogin = null
                        userDisplayName = "Pengguna"
                        userRole = UserRole.SISWA
                    }
                } catch (e: Exception) {
                    Log.e("ScolarsiaAuth", "Gagal membaca profil dari Firestore: ${e.message}")
                    if (sessionManager.isLoggedIn()) {
                        isLoggedIn = true
                        userDisplayName = sessionManager.getUserName()
                        userRole = sessionManager.getUserRole()
                    } else {
                        sessionRestoreError = "Gagal memuat profil pengguna dari server. Periksa koneksi internet."
                    }
                } finally {
                    isRestoringSession = false
                }
            }
        } else {
            isLoggedIn = false
        }
    }

    LaunchedEffect(Unit) {
        launch {
            try {
                delay(2500L)
            } finally {
                showSplash = false
            }
        }

        launch(Dispatchers.IO) {
            try {
                withTimeoutOrNull(3000L) {
                    FirebaseEmulatorHelper.setupEmulators(context)
                    SeedDataHelper.seedDatabase()
                }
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

        if (sessionRestoreError != null && isLoggedIn) {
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

                            val allowedRoles = user.roles.mapNotNull {
                                try { parseRoleFromProfile(it) } catch (_: Exception) { null }
                            }

                            sessionManager.saveAllowedRoles(allowedRoles)
                            sessionManager.saveSession(finalName, role, isSuperAdmin = user.isSuperAdmin)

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
                        try {
                            uid?.let { DeviceSessionManager.markCurrentSessionInactive(context, it) }
                            Firebase.auth.signOut()
                        } catch (e: Exception) {
                            Log.e("ScolarsiaAuth", "Error saat logout: ${e.message}")
                        }

                        sessionManager.clearSession()
                        AuthRepository.clearCache()
                        com.example.kawansekolah.data.repository.ScoreRepository.clearLocalScores()

                        selectedRoleForLogin = null
                        userDisplayName = "Pengguna"
                        userRole = UserRole.SISWA
                        isLoggedIn = false

                        Log.i("ScolarsiaAuth", "Sesi berhasil dibersihkan dan logout tereksekusi secara atomik.")
                    },
                    initialNavigateTo = initialNavigateTo,
                    onNavigateHandled = onNavigateHandled
                )
            }
        }
    }
}
