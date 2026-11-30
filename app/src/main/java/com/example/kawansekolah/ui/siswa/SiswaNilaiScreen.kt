package com.example.kawansekolah.ui.siswa

import androidx.compose.runtime.Composable
import com.example.kawansekolah.data.model.GradeItem
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.ui.nilai.NilaiScreen

@Composable
fun SiswaNilaiScreen(
    userName: String,
    grades: List<GradeItem> = emptyList(),
    unreadCount: Int = 0,
    onNotificationClick: () -> Unit = {}
) {
    NilaiScreen(
        userName = userName,
        userRole = UserRole.SISWA,
        grades = grades,
        unreadCount = unreadCount,
        onNotificationClick = onNotificationClick
    )
}
