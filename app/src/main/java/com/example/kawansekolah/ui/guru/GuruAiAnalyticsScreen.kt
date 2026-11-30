package com.example.kawansekolah.ui.guru

import androidx.compose.runtime.Composable
import com.example.kawansekolah.ui.feature_insight.InsightScreen

@Composable
fun GuruAiAnalyticsScreen(
    userId: String
) {
    InsightScreen(
        userRole = "GURU",
        userId = userId
    )
}
