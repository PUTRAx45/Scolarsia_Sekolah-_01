package com.example.kawansekolah.ui.siswa

import androidx.compose.runtime.Composable
import com.example.kawansekolah.data.model.NotificationItem
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.ui.ai.AiScreen

@Composable
fun SiswaAiChatAnalyticsScreen(
    userName: String,
    unreadCount: Int = 0,
    onNotificationClick: () -> Unit = {},
    onNewNotification: (NotificationItem) -> Unit = {},
    onUpdateGrade: (String, Double, Int, String, String, Int, Int, Int, Int) -> Unit = { _, _, _, _, _, _, _, _, _ -> }
) {
    AiScreen(
        userName = userName,
        userRole = UserRole.SISWA,
        unreadCount = unreadCount,
        onNotificationClick = onNotificationClick,
        onNewNotification = onNewNotification,
        onUpdateGrade = onUpdateGrade
    )
}
