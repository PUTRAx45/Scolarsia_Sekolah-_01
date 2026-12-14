package com.example.kawansekolah.ui.login

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kawansekolah.BuildConfig
import com.example.kawansekolah.R
import com.example.kawansekolah.data.model.UserRole

@Composable
fun RoleSelectionScreen(
    allowedRoles: List<UserRole> = UserRole.entries,
    onRoleSelected: (UserRole) -> Unit,
    onAdminRegisterClick: () -> Unit = {}
) {
    val context = LocalContext.current

    BackHandler {
        (context as? Activity)?.finish()
    }

    var showServerConfigDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Main Content Column
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            // Scolarsia Blue Badge Logo
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo_scolarsia),
                    contentDescription = "Logo Scolarsia",
                    modifier = Modifier.size(50.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Scolarsia",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = if (BuildConfig.DEBUG && BuildConfig.USE_EMULATOR) Modifier.clickable { showServerConfigDialog = true } else Modifier
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Masuk sebagai",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Text(
                text = "Silakan pilih status akun Anda",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))

            // 4 Role Card Items (Guru, Wali kelas, Siswa, Orang tua)
            if (allowedRoles.contains(UserRole.GURU)) {
                RoleCardItem(
                    role = UserRole.GURU,
                    title = "Guru",
                    subtitle = "Kelola penilaian mata pelajaran",
                    badgeLetter = "G",
                    badgeColor = Color(0xFFE0F2FE),
                    badgeTextColor = Color(0xFF0284C7),
                    onClick = { onRoleSelected(UserRole.GURU) }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (allowedRoles.contains(UserRole.WALI_KELAS)) {
                RoleCardItem(
                    role = UserRole.WALI_KELAS,
                    title = "Wali kelas",
                    subtitle = "Rekapitulasi nilai kelas wali",
                    badgeLetter = "W",
                    badgeColor = Color(0xFFDBEAFE),
                    badgeTextColor = Color(0xFF1D4ED8),
                    onClick = { onRoleSelected(UserRole.WALI_KELAS) }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (allowedRoles.contains(UserRole.SISWA)) {
                RoleCardItem(
                    role = UserRole.SISWA,
                    title = "Siswa",
                    subtitle = "Lihat nilai & rekomendasi belajar",
                    badgeLetter = "S",
                    badgeColor = Color(0xFFDEF7EC),
                    badgeTextColor = Color(0xFF0E9F6E),
                    onClick = { onRoleSelected(UserRole.SISWA) }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (allowedRoles.contains(UserRole.ORANG_TUA)) {
                RoleCardItem(
                    role = UserRole.ORANG_TUA,
                    title = "Orang tua",
                    subtitle = "Pantau hasil belajar anak",
                    badgeLetter = "O",
                    badgeColor = Color(0xFFFAF5FF),
                    badgeTextColor = Color(0xFF9333EA),
                    onClick = { onRoleSelected(UserRole.ORANG_TUA) }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        android.util.Log.d("ScolarsiaNav", "Admin link clicked inside RoleSelectionScreen!")
                        onAdminRegisterClick()
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Admin sekolah? Daftarkan sekolah",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Dialog Konfigurasi & Tes Alamat Server 3 Layanan
    if (showServerConfigDialog) {
        ServerConfigDialog(
            onDismiss = { showServerConfigDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoleCardItem(
    role: UserRole,
    title: String,
    subtitle: String,
    badgeLetter: String,
    badgeColor: Color,
    badgeTextColor: Color,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(badgeColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeLetter,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeTextColor
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
