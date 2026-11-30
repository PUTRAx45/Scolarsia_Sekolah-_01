package com.example.kawansekolah.ui

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.kawansekolah.data.model.NotificationItem
import com.example.kawansekolah.data.model.NotificationType
import com.example.kawansekolah.data.model.SchoolLevel
import com.example.kawansekolah.data.model.Subject
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.data.repository.SchoolRepository
import com.example.kawansekolah.domain.RouteGuard
import com.example.kawansekolah.ui.components.BottomNavigationBar
import com.example.kawansekolah.ui.feature_notifikasi.NotificationBottomSheet
import com.example.kawansekolah.ui.guru.GuruAiAnalyticsScreen
import com.example.kawansekolah.ui.guru.GuruBerandaScreen
import com.example.kawansekolah.ui.guru.GuruNilaiScreen
import com.example.kawansekolah.ui.guru.GuruProfilScreen
import com.example.kawansekolah.ui.orangtua.OrangTuaAiChatAnalyticsScreen
import com.example.kawansekolah.ui.orangtua.OrangTuaBerandaScreen
import com.example.kawansekolah.ui.orangtua.OrangTuaNilaiAnakScreen
import com.example.kawansekolah.ui.orangtua.OrangTuaProfilScreen
import com.example.kawansekolah.ui.siswa.SiswaAiChatAnalyticsScreen
import com.example.kawansekolah.ui.siswa.SiswaBerandaScreen
import com.example.kawansekolah.ui.siswa.SiswaNilaiScreen
import com.example.kawansekolah.ui.siswa.SiswaProfilScreen
import com.example.kawansekolah.ui.theme.ThemeMode
import com.example.kawansekolah.ui.walikelas.WaliKelasAiAnalyticsScreen
import com.example.kawansekolah.ui.walikelas.WaliKelasBerandaScreen
import com.example.kawansekolah.ui.walikelas.WaliKelasProfilScreen
import com.example.kawansekolah.ui.walikelas.WaliKelasRekapNilaiScreen
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    userName: String = "Pengguna",
    userRole: UserRole = UserRole.SISWA,
    currentThemeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {},
    onRoleChange: (UserRole) -> Unit = {},
    onLogout: () -> Unit = {},
    initialNavigateTo: String? = null,
    onNavigateHandled: () -> Unit = {}
) {
    val navController = rememberNavController()
    val isKeyboardOpen = WindowInsets.isImeVisible
    val context = androidx.compose.ui.platform.LocalContext.current
    val sessionManager = remember(context) { com.example.kawansekolah.utils.UserSessionManager(context) }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val loginRole = sessionManager.getLoginRole()
    val allowedRoles = sessionManager.getAllowedRoles()
    val isSuperAdmin = sessionManager.isSuperAdmin()

    val isBerandaRoute = currentRoute == "beranda" || currentRoute == "admin_beranda"
    BackHandler(enabled = isBerandaRoute) {
        if (sessionManager.getLoginRole() == UserRole.ADMIN && userRole != UserRole.ADMIN) {
            sessionManager.clearViewAsRole()
            onRoleChange(sessionManager.getUserRole())
            navController.navigate("admin_beranda") {
                popUpTo(0) { inclusive = true }
            }
        } else {
            Log.d("ScolarsiaAuth", "BackHandler di Beranda aktif: Menahan tombol Back agar tidak keluar dari akun.")
        }
    }

    LaunchedEffect(currentRoute, userRole) {
        if (currentRoute != null) {
            val isAllowed = RouteGuard.isRouteAllowedForAccount(
                loginRole = loginRole,
                activeViewRole = userRole,
                allowedRoles = allowedRoles,
                isSuperAdmin = isSuperAdmin,
                route = currentRoute
            )
            if (!isAllowed) {
                val homeRoute = RouteGuard.getHomeRouteForRole(userRole)
                Log.w("ScolarsiaAuth", "Navigasi Ditolak: User $loginRole (ViewRole: ${userRole.name}) dilarang mengakses route '$currentRoute'. Mengarahkan kembali ke $homeRoute.")
                navController.navigate(homeRoute) {
                    popUpTo(0) { inclusive = true }
                }
            }
        }
    }

    LaunchedEffect(initialNavigateTo) {
        if (!initialNavigateTo.isNullOrBlank() && RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, initialNavigateTo)) {
            navController.navigate(initialNavigateTo) {
                popUpTo(RouteGuard.getHomeRouteForRole(userRole)) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
            onNavigateHandled()
        }
    }

    val initialSubjects = remember { SchoolRepository.getInitialSubjects() }
    val initialTasks = remember { SchoolRepository.getInitialTasks() }
    val initialGrades = remember { SchoolRepository.getInitialGrades() }

    var subjects by remember { mutableStateOf(initialSubjects) }
    var tasks by remember { mutableStateOf(initialTasks) }
    var grades by remember { mutableStateOf(initialGrades) }
    var selectedSubjectForDetail by remember { mutableStateOf<Subject?>(null) }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    var notifications by remember(userRole) {
        mutableStateOf(emptyList<NotificationItem>())
    }

    val completedTaskIds = remember(tasks) { tasks.filter { it.isChecked }.map { it.id }.toSet() }

    val activeNotifications = remember(notifications, nowMillis, completedTaskIds) {
        notifications.filter { item ->
            if (item.type == NotificationType.LOGIN && (nowMillis - item.timestampMillis) >= 3_600_000L) {
                return@filter false
            }
            if (item.type == NotificationType.TASK && item.relatedTaskId != null && completedTaskIds.contains(item.relatedTaskId)) {
                return@filter false
            }
            true
        }
    }

    val unreadCount = activeNotifications.count { !it.isRead }
    var showNotificationSheet by remember { mutableStateOf(false) }

    val handleNotificationClick = {
        showNotificationSheet = true
    }

    val clearAllNotifications = {
        notifications = notifications.filter { item ->
            item.type == NotificationType.AI_RUNNING
        }
    }

    val toggleTask: (Int) -> Unit = { taskId ->
        tasks = tasks.map { if (it.id == taskId) it.copy(isChecked = !it.isChecked) else it }
    }

    val updateGrade: (String, Double, Int, String, String, Int, Int, Int, Int) -> Unit = { subjectName, score, semester, conduct, notes, hadir, izin, sakit, alpa ->
        grades = grades.map { item ->
            if (item.subjectName.equals(subjectName, ignoreCase = true) && item.semester == semester && item.level == SchoolLevel.SMP) {
                item.copy(
                    score = score,
                    conductStatus = conduct,
                    teacherNotes = notes,
                    hadirCount = hadir,
                    izinCount = izin,
                    sakitCount = sakit,
                    alpaCount = alpa
                )
            } else {
                item
            }
        }
    }

    val startDest = RouteGuard.getHomeRouteForRole(userRole)

    val roleString = when (userRole) {
        UserRole.GURU -> "GURU_MAPEL"
        UserRole.WALI_KELAS -> "WALI_KELAS"
        UserRole.SISWA -> "SISWA"
        UserRole.ORANG_TUA -> "ORANG_TUA"
        UserRole.ADMIN -> "ADMIN"
    }

    val activeUserId = Firebase.auth.currentUser?.uid ?: "user_active"

    val handleBackToAdmin = {
        sessionManager.clearViewAsRole()
        onRoleChange(sessionManager.getUserRole())
        navController.navigate("admin_beranda") {
            popUpTo(0) { inclusive = true }
        }
    }

    Scaffold(
        bottomBar = {
            if (!isKeyboardOpen && selectedSubjectForDetail == null) {
                BottomNavigationBar(navController, userRole)
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDest,
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "guru_input")) {
                composable("guru_input") {
                    com.example.kawansekolah.ui.feature_nilai.InputNilaiScreen(
                        userRole = roleString,
                        userId = activeUserId,
                        onNavigateToCsvUpload = { navController.navigate("unggah_csv") },
                        onBack = { navController.popBackStack() }
                    )
                }
            }
            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "unggah_csv")) {
                composable("unggah_csv") {
                    com.example.kawansekolah.ui.feature_nilai.UnggahCsvScreen(
                        userRole = roleString,
                        userId = activeUserId,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "guru_dashboard")) {
                composable("guru_dashboard") {
                    GuruNilaiScreen(
                        userName = userName,
                        grades = grades,
                        unreadCount = unreadCount,
                        onNotificationClick = handleNotificationClick,
                        onUpdateGrade = updateGrade
                    )
                }
            }

            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "rekap_wali")) {
                composable("rekap_wali") {
                    WaliKelasRekapNilaiScreen(
                        userRole = roleString,
                        userId = activeUserId,
                        onNavigateToStatistik = { navController.navigate("statistik") },
                        onBack = { navController.popBackStack() }
                    )
                }
            }
            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "statistik")) {
                composable("statistik") {
                    com.example.kawansekolah.ui.feature_statistik.StatistikScreen(
                        userRole = roleString,
                        userId = activeUserId
                    )
                }
            }

            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "insight_page")) {
                composable("insight_page") {
                    when (userRole) {
                        UserRole.GURU -> GuruAiAnalyticsScreen(userId = activeUserId)
                        UserRole.WALI_KELAS -> WaliKelasAiAnalyticsScreen(userId = activeUserId)
                        else -> GuruAiAnalyticsScreen(userId = activeUserId)
                    }
                }
            }

            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "beranda")) {
                composable("beranda") {
                    val isViewAsMode = sessionManager.getLoginRole() == UserRole.ADMIN && userRole != UserRole.ADMIN
                    val viewAsRoleName = userRole.label

                    when (userRole) {
                        UserRole.GURU -> GuruBerandaScreen(
                            navController = navController,
                            userName = userName,
                            subjects = subjects,
                            tasks = tasks,
                            unreadCount = unreadCount,
                            isViewAsMode = isViewAsMode,
                            viewAsRoleName = viewAsRoleName,
                            onBackToAdminClick = handleBackToAdmin,
                            onNotificationClick = handleNotificationClick,
                            onToggleTask = toggleTask,
                            onSelectSubject = { selectedSubjectForDetail = it }
                        )
                        UserRole.WALI_KELAS -> WaliKelasBerandaScreen(
                            navController = navController,
                            userName = userName,
                            subjects = subjects,
                            tasks = tasks,
                            unreadCount = unreadCount,
                            isViewAsMode = isViewAsMode,
                            viewAsRoleName = viewAsRoleName,
                            onBackToAdminClick = handleBackToAdmin,
                            onNotificationClick = handleNotificationClick,
                            onToggleTask = toggleTask,
                            onSelectSubject = { selectedSubjectForDetail = it }
                        )
                        UserRole.ORANG_TUA -> OrangTuaBerandaScreen(
                            navController = navController,
                            userName = userName,
                            subjects = subjects,
                            tasks = tasks,
                            unreadCount = unreadCount,
                            isViewAsMode = isViewAsMode,
                            viewAsRoleName = viewAsRoleName,
                            onBackToAdminClick = handleBackToAdmin,
                            onNotificationClick = handleNotificationClick,
                            onToggleTask = toggleTask,
                            onSelectSubject = { selectedSubjectForDetail = it }
                        )
                        else -> SiswaBerandaScreen(
                            navController = navController,
                            userName = userName,
                            subjects = subjects,
                            tasks = tasks,
                            unreadCount = unreadCount,
                            isViewAsMode = isViewAsMode,
                            viewAsRoleName = viewAsRoleName,
                            onBackToAdminClick = handleBackToAdmin,
                            onNotificationClick = handleNotificationClick,
                            onToggleTask = toggleTask,
                            onSelectSubject = { selectedSubjectForDetail = it }
                        )
                    }
                }
            }
            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "pelajaran")) {
                composable("pelajaran") {
                    com.example.kawansekolah.ui.pelajaran.PelajaranScreen(
                        userName = userName,
                        subjects = subjects,
                        unreadCount = unreadCount,
                        onNotificationClick = handleNotificationClick,
                        onSelectSubject = { selectedSubjectForDetail = it }
                    )
                }
            }
            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "ai")) {
                composable("ai") {
                    when (userRole) {
                        UserRole.ORANG_TUA -> OrangTuaAiChatAnalyticsScreen(
                            userName = userName,
                            unreadCount = unreadCount,
                            onNotificationClick = handleNotificationClick,
                            onNewNotification = { newNotification ->
                                notifications = notifications.filterNot { it.id == newNotification.id } + newNotification
                            },
                            onUpdateGrade = updateGrade
                        )
                        else -> SiswaAiChatAnalyticsScreen(
                            userName = userName,
                            unreadCount = unreadCount,
                            onNotificationClick = handleNotificationClick,
                            onNewNotification = { newNotification ->
                                notifications = notifications.filterNot { it.id == newNotification.id } + newNotification
                            },
                            onUpdateGrade = updateGrade
                        )
                    }
                }
            }
            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "nilai")) {
                composable("nilai") {
                    when (userRole) {
                        UserRole.ORANG_TUA -> OrangTuaNilaiAnakScreen(
                            userName = userName,
                            grades = grades,
                            unreadCount = unreadCount,
                            onNotificationClick = handleNotificationClick
                        )
                        else -> SiswaNilaiScreen(
                            userName = userName,
                            grades = grades,
                            unreadCount = unreadCount,
                            onNotificationClick = handleNotificationClick
                        )
                    }
                }
            }

            composable("profil") {
                val isViewAsMode = sessionManager.getLoginRole() == UserRole.ADMIN && userRole != UserRole.ADMIN
                val viewAsRoleName = userRole.label
                val userEmail = Firebase.auth.currentUser?.email ?: "user@scolarsia.sch.id"

                when (userRole) {
                    UserRole.GURU -> GuruProfilScreen(
                        userName = userName,
                        userEmail = userEmail,
                        isViewAsMode = isViewAsMode,
                        viewAsRoleName = viewAsRoleName,
                        onBackToAdminClick = handleBackToAdmin,
                        onLogoutClick = onLogout,
                        onUbahKataSandiClick = { navController.navigate("ubah_kata_sandi") },
                        onPrivasiNotifikasiClick = { navController.navigate("privasi_notifikasi") },
                        onPerangkatSesiClick = { navController.navigate("perangkat_sesi") }
                    )
                    UserRole.WALI_KELAS -> WaliKelasProfilScreen(
                        userName = userName,
                        userEmail = userEmail,
                        isViewAsMode = isViewAsMode,
                        viewAsRoleName = viewAsRoleName,
                        onBackToAdminClick = handleBackToAdmin,
                        onLogoutClick = onLogout,
                        onUbahKataSandiClick = { navController.navigate("ubah_kata_sandi") },
                        onPrivasiNotifikasiClick = { navController.navigate("privasi_notifikasi") },
                        onPerangkatSesiClick = { navController.navigate("perangkat_sesi") }
                    )
                    UserRole.ORANG_TUA -> OrangTuaProfilScreen(
                        userName = userName,
                        userEmail = userEmail,
                        isViewAsMode = isViewAsMode,
                        viewAsRoleName = viewAsRoleName,
                        onBackToAdminClick = handleBackToAdmin,
                        onLogoutClick = onLogout,
                        onUbahKataSandiClick = { navController.navigate("ubah_kata_sandi") },
                        onPrivasiNotifikasiClick = { navController.navigate("privasi_notifikasi") },
                        onPerangkatSesiClick = { navController.navigate("perangkat_sesi") }
                    )
                    else -> SiswaProfilScreen(
                        userName = userName,
                        userEmail = userEmail,
                        isViewAsMode = isViewAsMode,
                        viewAsRoleName = viewAsRoleName,
                        onBackToAdminClick = handleBackToAdmin,
                        onLogoutClick = onLogout,
                        onUbahKataSandiClick = { navController.navigate("ubah_kata_sandi") },
                        onPrivasiNotifikasiClick = { navController.navigate("privasi_notifikasi") },
                        onPerangkatSesiClick = { navController.navigate("perangkat_sesi") }
                    )
                }
            }
            composable("ubah_kata_sandi") {
                com.example.kawansekolah.ui.profil.UbahKataSandiScreen(onBackClick = { navController.popBackStack() })
            }
            composable("privasi_notifikasi") {
                com.example.kawansekolah.ui.profil.PrivasiNotifikasiScreen(
                    currentThemeMode = currentThemeMode,
                    onThemeModeChange = onThemeModeChange,
                    onBackClick = { navController.popBackStack() }
                )
            }
            composable("perangkat_sesi") {
                com.example.kawansekolah.ui.profil.PerangkatSesiScreen(onBackClick = { navController.popBackStack() })
            }

            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "admin_beranda")) {
                composable("admin_beranda") {
                    com.example.kawansekolah.ui.admin.AdminBerandaScreen(
                        userName = userName,
                        unreadCount = unreadCount,
                        onNotificationClick = handleNotificationClick,
                        onNavigateToPengguna = { navController.navigate("admin_pengguna") },
                        onNavigateToAkademik = { navController.navigate("admin_pengguna") }
                    )
                }
            }
            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "admin_pengguna")) {
                composable("admin_pengguna") {
                    com.example.kawansekolah.ui.admin.AdminPenggunaScreen(
                        onBackClick = { navController.popBackStack() },
                        onDaftarkanAkunClick = { navController.navigate("admin_daftar_akun") },
                        onUserClick = { userName -> navController.navigate("admin_detail_akun/$userName") }
                    )
                }
            }
            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "admin_akademik")) {
                composable("admin_akademik") {
                    com.example.kawansekolah.ui.admin.AdminPenggunaScreen(
                        onBackClick = { navController.popBackStack() },
                        onDaftarkanAkunClick = { navController.navigate("admin_daftar_akun") },
                        onUserClick = { userName -> navController.navigate("admin_detail_akun/$userName") }
                    )
                }
            }
            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "admin_penugasan_guru")) {
                composable("admin_penugasan_guru") {
                    com.example.kawansekolah.ui.admin.AdminPenugasanGuruScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }
            }
            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "admin_profil")) {
                composable("admin_profil") {
                    com.example.kawansekolah.ui.admin.AdminProfilScreen(
                        adminName = userName,
                        adminEmail = Firebase.auth.currentUser?.email ?: "admin12@scolarsia.ac.id",
                        isSuperAdmin = isSuperAdmin,
                        onLogoutClick = onLogout,
                        onUbahKataSandiClick = { navController.navigate("ubah_kata_sandi") },
                        onPrivasiNotifikasiClick = { navController.navigate("privasi_notifikasi") },
                        onPerangkatSesiClick = { navController.navigate("perangkat_sesi") },
                        onViewAsRole = { targetRole ->
                            sessionManager.setViewAsRole(targetRole)
                            onRoleChange(sessionManager.getUserRole())
                            navController.navigate("beranda") { popUpTo(0) { inclusive = true } }
                        }
                    )
                }
            }
            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "admin_detail_akun")) {
                composable("admin_detail_akun") {
                    com.example.kawansekolah.ui.admin.AdminDetailAkunScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }
                composable("admin_detail_akun/{userName}") {
                    com.example.kawansekolah.ui.admin.AdminDetailAkunScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }
            }
            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "admin_daftar_akun")) {
                composable("admin_daftar_akun") {
                    com.example.kawansekolah.ui.admin.AdminDaftarAkunScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }
            }
            if (RouteGuard.isRouteAllowedForAccount(loginRole, userRole, allowedRoles, isSuperAdmin, "admin_impor_csv")) {
                composable("admin_impor_csv") {
                    com.example.kawansekolah.ui.admin.AdminImporCsvScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }
            }
        }
    }

    if (showNotificationSheet) {
        NotificationBottomSheet(
            notifications = activeNotifications,
            onDismiss = { showNotificationSheet = false },
            onClearAll = clearAllNotifications
        )
    }
}
