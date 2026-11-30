package com.example.kawansekolah.ui.orangtua

import androidx.compose.runtime.Composable
import com.example.kawansekolah.data.model.GradeItem
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.ui.nilai.NilaiScreen

@Composable
fun OrangTuaNilaiAnakScreen(
    userName: String,
    grades: List<GradeItem> = emptyList(),
    unreadCount: Int = 0,
    onNotificationClick: () -> Unit = {}
) {
    NilaiScreen(
        userName = userName,
        userRole = UserRole.ORANG_TUA,
        grades = grades,
        unreadCount = unreadCount,
        onNotificationClick = onNotificationClick
    )
}
