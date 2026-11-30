package com.example.kawansekolah.ui.guru

import androidx.compose.runtime.Composable
import com.example.kawansekolah.data.model.GradeItem

@Composable
fun GuruNilaiScreen(
    userName: String,
    grades: List<GradeItem> = emptyList(),
    unreadCount: Int = 0,
    onNotificationClick: () -> Unit = {},
    onUpdateGrade: (String, Double, Int, String, String, Int, Int, Int, Int) -> Unit = { _, _, _, _, _, _, _, _, _ -> }
) {
    GuruScreen(
        userName = userName,
        grades = grades,
        unreadCount = unreadCount,
        onNotificationClick = onNotificationClick,
        onUpdateGrade = onUpdateGrade
    )
}
