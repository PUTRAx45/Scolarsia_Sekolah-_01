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
import com.example.kawansekolah.ui.admin.AdminBerandaScreen
import com.example.kawansekolah.ui.beranda.BerandaScreen
import com.example.kawansekolah.ui.components.BottomNavigationBar
import com.example.kawansekolah.ui.feature_insight.InsightScreen
import com.example.kawansekolah.ui.feature_nilai.InputNilaiScreen
import com.example.kawansekolah.ui.feature_nilai.UnggahCsvScreen
import com.example.kawansekolah.ui.feature_notifikasi.NotificationBottomSheet
import com.example.kawansekolah.ui.feature_statistik.StatistikScreen
import com.example.kawansekolah.ui.feature_wali.RekapNilaiScreen
import com.example.kawansekolah.ui.guru.GuruScreen
import com.example.kawansekolah.ui.nilai.NilaiScreen
import com.example.kawansekolah.ui.pelajaran.PelajaranScreen
import com.example.kawansekolah.ui.profil.ProfilScreen
import com.example.kawansekolah.ui.theme.ThemeMode
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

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

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            onLogout()
        }
    }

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

    var notifications by remember(userRole) {
        mutableStateOf(emptyList<NotificationItem>())
    }

    val completedTaskIds = remember(tasks) { tasks.filter { it.isChecked }.map { it.id }.toSet() }

    val activeNotifications = remember(notifications, completedTaskIds) {
        val currentNow = System.currentTimeMillis()
        notifications.filter { item ->
            if (item.type == NotificationType.LOGIN && (currentNow - item.timestampMillis) >= 3_600_000L) {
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

    val activeUserId = Firebase.auth.currentUser?.uid.orEmpty()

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
            composable("guru_input") {
                InputNilaiScreen(
                    userRole = roleString,
                    userId = activeUserId,
                    onNavigateToCsvUpload = { navController.navigate("unggah_csv") },
                    onBack = { navController.popBackStack() }
                )
            }

            composable("unggah_csv") {
                UnggahCsvScreen(
                    userRole = roleString,
                    userId = activeUserId,
                    onBack = { navController.popBackStack() }
                )
            }

            composable("guru_dashboard") {
                GuruScreen(
                    userName = userName,
                    grades = grades,
                    unreadCount = unreadCount,
                    onNotificationClick = handleNotificationClick,
                    onUpdateGrade = updateGrade
                )
            }

            composable("rekap_wali") {
                RekapNilaiScreen(
                    userRole = roleString,
                    userId = activeUserId,
                    onNavigateToStatistik = { navController.navigate("statistik") },
                    onBack = { navController.popBackStack() }
                )
            }

            composable("statistik") {
                StatistikScreen(
                    userRole = roleString,
                    userId = activeUserId
                )
            }

            composable("insight_page") {
                InsightScreen(
                    userRole = roleString,
                    userId = activeUserId
                )
            }

            composable("beranda") {
                val isViewAsMode = sessionManager.getLoginRole() == UserRole.ADMIN && userRole != UserRole.ADMIN
                val viewAsRoleName = userRole.label

                BerandaScreen(
                    navController = navController,
                    userName = userName,
                    userRole = userRole,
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

            composable("pelajaran") {
                PelajaranScreen(
                    userName = userName,
                    subjects = subjects,
                    unreadCount = unreadCount,
                    onNotificationClick = handleNotificationClick,
                    onSelectSubject = { selectedSubjectForDetail = it }
                )
            }

            composable("ai") {
                com.example.kawansekolah.ui.ai.AiScreen(
                    userName = userName,
                    userRole = userRole,
                    unreadCount = unreadCount,
                    onNotificationClick = handleNotificationClick,
                    onNewNotification = { newNotification ->
                        notifications = notifications.filterNot { it.id == newNotification.id } + newNotification
                    },
                    onUpdateGrade = updateGrade
                )
            }

            composable("nilai") {
                NilaiScreen(
                    userName = userName,
                    userRole = userRole,
                    grades = grades,
                    unreadCount = unreadCount,
                    onNotificationClick = handleNotificationClick
                )
            }

            composable("profil") {
                ProfilScreen(
                    userName = userName,
                    userRole = userRole.name,
                    userEmail = Firebase.auth.currentUser?.email.orEmpty(),
                    isViewAsMode = sessionManager.getLoginRole() == UserRole.ADMIN && userRole != UserRole.ADMIN,
                    viewAsRoleName = userRole.label,
                    onBackToAdminClick = handleBackToAdmin,
                    onLogoutClick = onLogout,
                    onUbahKataSandiClick = { navController.navigate("ubah_kata_sandi") },
                    onPrivasiNotifikasiClick = { navController.navigate("privasi_notifikasi") },
                    onPerangkatSesiClick = { navController.navigate("perangkat_sesi") }
                )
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

            composable("admin_beranda") {
                var totalSiswaState by remember { mutableIntStateOf(0) }
                var totalGuruState by remember { mutableIntStateOf(0) }
                var totalKelasState by remember { mutableIntStateOf(0) }
                var totalMapelState by remember { mutableIntStateOf(0) }

                LaunchedEffect(Unit) {
                    try {
                        val uploads = com.example.kawansekolah.data.repository.ScoreRepository.getAllUploads()
                        val uniqueSiswa = uploads.flatMap { upl ->
                            upl.students.mapNotNull { it["nis"]?.toString()?.ifBlank { null } }
                        }.toSet()
                        val uniqueKelas = uploads.map { it.classId }.filter { it.isNotBlank() }.toSet()
                        val uniqueMapel = uploads.map { it.subjectId }.filter { it.isNotBlank() }.toSet()

                        totalSiswaState = uniqueSiswa.size
                        totalKelasState = uniqueKelas.size
                        totalMapelState = uniqueMapel.size

                        val db = Firebase.firestore
                        val snapshot = withTimeoutOrNull(2000L) {
                            db.collection("pengguna").get().await()
                        }
                        if (snapshot != null) {
                            val teacherCount = snapshot.documents.count { doc ->
                                val role = doc.getString("role")?.uppercase() ?: ""
                                @Suppress("UNCHECKED_CAST")
                                val roles = (doc.get("roles") as? List<String>)?.map { it.uppercase() } ?: emptyList()
                                role == "GURU" || role == "WALI_KELAS" || "GURU" in roles || "WALI_KELAS" in roles
                            }
                            totalGuruState = teacherCount
                        }
                    } catch (_: Exception) {}
                }

                AdminBerandaScreen(
                    userName = userName,
                    unreadCount = unreadCount,
                    totalSiswa = totalSiswaState,
                    totalGuru = totalGuruState,
                    totalKelas = totalKelasState,
                    totalMapel = totalMapelState,
                    onNotificationClick = handleNotificationClick,
                    onNavigateToPengguna = { navController.navigate("admin_pengguna") },
                    onNavigateToAkademik = { navController.navigate("admin_akademik") }
                )
            }

            composable("admin_pengguna") {
                com.example.kawansekolah.ui.admin.AdminPenggunaScreen(
                    isAdminOnlyTab = true,
                    onBackClick = { navController.popBackStack() },
                    onKelolaAkunClick = { navController.navigate("admin_kelola_akun") },
                    onDaftarkanAkunClick = { navController.navigate("admin_daftar_akun") },
                    onUserClick = { userId -> navController.navigate("admin_detail_akun/$userId") }
                )
            }

            composable("admin_kelola_akun") {
                com.example.kawansekolah.ui.admin.AdminKelolaAkunScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable("admin_akademik") {
                com.example.kawansekolah.ui.admin.AdminAkademikScreen(
                    onNavigateToJenjangKelas = { navController.navigate("admin_jenjang_kelas") },
                    onNavigateToMataPelajaran = { navController.navigate("admin_mata_pelajaran") },
                    onNavigateToSubMateri = { navController.navigate("admin_sub_materi") },
                    onNavigateToPenugasanGuru = { navController.navigate("admin_penugasan_guru") },
                    onNavigateToKonfigurasiBobot = { navController.navigate("admin_konfigurasi_bobot") }
                )
            }

            composable("admin_jenjang_kelas") {
                com.example.kawansekolah.ui.admin.AdminJenjangKelasScreen(
                    onBackClick = { navController.popBackStack() },
                    onTambahKelasClick = { navController.navigate("admin_tambah_kelas") }
                )
            }

            composable("admin_tambah_kelas") {
                com.example.kawansekolah.ui.admin.AdminTambahKelasScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable("admin_detail_kelas/{className}") { backStackEntry ->
                val clsName = backStackEntry.arguments?.getString("className") ?: "X-C"
                com.example.kawansekolah.ui.admin.AdminDetailKelasScreen(
                    className = clsName,
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable("admin_mata_pelajaran") {
                com.example.kawansekolah.ui.admin.AdminMataPelajaranScreen(
                    onBackClick = { navController.popBackStack() },
                    onTambahMapelClick = { navController.navigate("admin_tambah_mapel") }
                )
            }

            composable("admin_tambah_mapel") {
                com.example.kawansekolah.ui.admin.AdminTambahMapelScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable("admin_sub_materi") {
                com.example.kawansekolah.ui.admin.AdminSubMateriScreen(
                    onBackClick = { navController.popBackStack() },
                    onTambahSubMateriClick = { navController.navigate("admin_tambah_sub_materi") }
                )
            }

            composable("admin_tambah_sub_materi") {
                com.example.kawansekolah.ui.admin.AdminTambahSubMateriScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable("admin_penugasan_guru") {
                com.example.kawansekolah.ui.admin.AdminPenugasanGuruScreen(
                    onBackClick = { navController.popBackStack() },
                    onTambahPenugasanClick = { navController.navigate("admin_tambah_penugasan") }
                )
            }

            composable("admin_tambah_penugasan") {
                com.example.kawansekolah.ui.admin.AdminTambahPenugasanScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable("admin_konfigurasi_bobot") {
                com.example.kawansekolah.ui.admin.AdminKonfigurasiBobotScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable("admin_profil") {
                com.example.kawansekolah.ui.admin.AdminProfilScreen(
                    adminName = userName,
                    adminEmail = Firebase.auth.currentUser?.email.orEmpty(),
                    onLogoutClick = onLogout,
                    onUbahKataSandiClick = { navController.navigate("ubah_kata_sandi") },
                    onPrivasiNotifikasiClick = { navController.navigate("privasi_notifikasi") },
                    onPerangkatSesiClick = { navController.navigate("perangkat_sesi") }
                )
            }

            composable("admin_detail_akun") {
                com.example.kawansekolah.ui.admin.AdminDetailAkunScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable("admin_detail_akun/{userName}") { backStackEntry ->
                val uId = backStackEntry.arguments?.getString("userName").orEmpty()
                com.example.kawansekolah.ui.admin.AdminDetailAkunScreen(
                    userId = uId,
                    onBackClick = { navController.popBackStack() },
                    onNavigateToUbahPeran = { targetId -> navController.navigate("admin_ubah_peran/$targetId") },
                    onNavigateToRelasiAnak = { targetId -> navController.navigate("admin_relasi_anak/$targetId") }
                )
            }

            composable("admin_ubah_peran/{userName}") { backStackEntry ->
                val uId = backStackEntry.arguments?.getString("userName").orEmpty()
                com.example.kawansekolah.ui.admin.AdminKelolaPeranScreen(
                    userId = uId,
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable("admin_relasi_anak/{userName}") { backStackEntry ->
                val uId = backStackEntry.arguments?.getString("userName").orEmpty()
                com.example.kawansekolah.ui.admin.AdminRelasiAnakScreen(
                    userId = uId,
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable("admin_daftar_akun") {
                com.example.kawansekolah.ui.admin.AdminDaftarAkunScreen(
                    onBackClick = { navController.popBackStack() },
                    onNavigateToImporCsv = { navController.navigate("admin_impor_csv") }
                )
            }

            composable("admin_impor_csv") {
                com.example.kawansekolah.ui.admin.AdminImporCsvScreen(
                    onBackClick = { navController.popBackStack() }
                )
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

    if (selectedSubjectForDetail != null) {
        com.example.kawansekolah.ui.pelajaran.components.SubjectDetailBottomSheet(
            subject = selectedSubjectForDetail!!,
            onDismiss = { selectedSubjectForDetail = null },
            onToggleModule = { }
        )
    }
}
