package com.example.kawansekolah.ui.walikelas

import androidx.compose.runtime.Composable
import com.example.kawansekolah.ui.feature_wali.RekapNilaiScreen

@Composable
fun WaliKelasRekapNilaiScreen(
    userRole: String = "WALI_KELAS",
    userId: String,
    onNavigateToStatistik: () -> Unit = {},
    onBack: () -> Unit = {}
) {
    RekapNilaiScreen(
        userRole = userRole,
        userId = userId,
        onNavigateToStatistik = onNavigateToStatistik,
        onBack = onBack
    )
}
