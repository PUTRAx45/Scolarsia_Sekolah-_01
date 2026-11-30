package com.example.kawansekolah.ui.walikelas

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import com.example.kawansekolah.data.model.Subject
import com.example.kawansekolah.data.model.Task
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.ui.beranda.BerandaScreen

@Composable
fun WaliKelasBerandaScreen(
    navController: NavHostController,
    userName: String,
    subjects: List<Subject> = emptyList(),
    tasks: List<Task> = emptyList(),
    unreadCount: Int = 0,
    isViewAsMode: Boolean = false,
    viewAsRoleName: String = "",
    onBackToAdminClick: () -> Unit = {},
    onNotificationClick: () -> Unit = {},
    onToggleTask: (Int) -> Unit = {},
    onSelectSubject: (Subject) -> Unit = {}
) {
    BerandaScreen(
        navController = navController,
        userName = userName,
        userRole = UserRole.WALI_KELAS,
        subjects = subjects,
        tasks = tasks,
        unreadCount = unreadCount,
        isViewAsMode = isViewAsMode,
        viewAsRoleName = viewAsRoleName,
        onBackToAdminClick = onBackToAdminClick,
        onNotificationClick = onNotificationClick,
        onToggleTask = onToggleTask,
        onSelectSubject = onSelectSubject
    )
}
