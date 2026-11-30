package com.example.kawansekolah.ui.orangtua

import androidx.compose.runtime.Composable
import com.example.kawansekolah.data.model.NotificationItem
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.ui.ai.AiScreen

@Composable
fun OrangTuaAiChatAnalyticsScreen(
    userName: String,
    unreadCount: Int = 0,
    onNotificationClick: () -> Unit = {},
    onNewNotification: (NotificationItem) -> Unit = {},
    onUpdateGrade: (String, Double, Int, String, String, Int, Int, Int, Int) -> Unit = { _, _, _, _, _, _, _, _, _ -> }
) {
    AiScreen(
        userName = userName,
        userRole = UserRole.ORANG_TUA,
        unreadCount = unreadCount,
        onNotificationClick = onNotificationClick,
        onNewNotification = onNewNotification,
        onUpdateGrade = onUpdateGrade
    )
}
