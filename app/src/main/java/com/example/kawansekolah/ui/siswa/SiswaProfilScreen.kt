package com.example.kawansekolah.ui.siswa

import androidx.compose.runtime.Composable
import com.example.kawansekolah.ui.profil.ProfilScreen

@Composable
fun SiswaProfilScreen(
    userName: String,
    userEmail: String = "",
    isViewAsMode: Boolean = false,
    viewAsRoleName: String = "",
    onBackToAdminClick: () -> Unit = {},
    onLogoutClick: () -> Unit = {},
    onUbahKataSandiClick: () -> Unit = {},
    onPrivasiNotifikasiClick: () -> Unit = {},
    onPerangkatSesiClick: () -> Unit = {}
) {
    ProfilScreen(
        userName = userName,
        userRole = "SISWA",
        userEmail = userEmail,
        isViewAsMode = isViewAsMode,
        viewAsRoleName = viewAsRoleName,
        onBackToAdminClick = onBackToAdminClick,
        onLogoutClick = onLogoutClick,
        onUbahKataSandiClick = onUbahKataSandiClick,
        onPrivasiNotifikasiClick = onPrivasiNotifikasiClick,
        onPerangkatSesiClick = onPerangkatSesiClick
    )
}
