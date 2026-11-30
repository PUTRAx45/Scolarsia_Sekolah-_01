package com.example.kawansekolah.ui.walikelas

import androidx.compose.runtime.Composable
import com.example.kawansekolah.ui.feature_insight.InsightScreen

@Composable
fun WaliKelasAiAnalyticsScreen(
    userId: String
) {
    InsightScreen(
        userRole = "WALI_KELAS",
        userId = userId
    )
}
