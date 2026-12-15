package com.example.kawansekolah.ui.admin

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kawansekolah.data.model.Pengguna
import com.example.kawansekolah.ui.theme.PrimaryBlue
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun AdminDetailAkunScreen(
    userId: String = "",
    onBackClick: () -> Unit = {},
    onNavigateToUbahPeran: (String) -> Unit = {},
    onNavigateToRelasiAnak: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var userData by remember { mutableStateOf<Pengguna?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(userId) {
        if (userId.isNotBlank()) {
            try {
                val db = Firebase.firestore
                val doc = withTimeoutOrNull(3000L) {
                    db.collection("pengguna").document(userId).get().await()
                }
                if (doc != null && doc.exists()) {
                    val nama = doc.getString("nama") ?: doc.getString("namaLengkap").orEmpty()
                    val email = doc.getString("email").orEmpty()
                    val role = doc.getString("role")?.uppercase() ?: "SISWA"
                    val nis = doc.getString("nis").orEmpty()
                    val aktif = doc.getBoolean("aktif") ?: true
                    userData = Pengguna(
                        uid = userId,
                        nama = nama.ifBlank { "Pengguna $userId" },
                        email = email,
                        role = role,
                        nis = nis,
                        aktif = aktif
                    )
                }
            } catch (_: Exception) {}
        }
        isLoading = false
    }

    val displayUser = userData ?: Pengguna(
        uid = userId,
        nama = "Pengguna",
        email = "pengguna@scolarsia.sch.id",
        role = "SISWA",
        aktif = true
    )

    val roleUpper = displayUser.role.uppercase()
    val isParent = roleUpper == "ORANG_TUA" || roleUpper == "PARENT"
    val (roleDisplay, subtitleDisplay) = when (roleUpper) {
        "ADMIN" -> Pair("Admin Sekolah", "Admin • Pengelola Sistem")
        "WALI_KELAS" -> Pair("Wali Kelas", "Guru • Wali kelas")
        "GURU", "TEACHER" -> Pair("Guru", "Guru • Tenaga Pengajar")
        "SISWA", "STUDENT" -> Pair("Siswa", "Siswa • Pelajar")
        "ORANG_TUA", "PARENT" -> Pair("Orang tua", "Orang tua • Wali Siswa")
        else -> Pair(displayUser.role, displayUser.role)
    }

    val initial = displayUser.nama.trim().take(1).uppercase().ifBlank { "P" }

    Scaffold(
        topBar = {
            AdminTopBar(
                title = "Detail akun",
                onBackClick = onBackClick
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                CircularProgressIndicator(color = PrimaryBlue)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header Profile Card
                AdminDarkHeaderCard(
                    title = displayUser.nama,
                    subtitle = subtitleDisplay,
                    avatarInitial = initial,
                    badgeText = "Aktif",
                    badgeColor = AdminBadgeGreenBg,
                    badgeTextColor = AdminBadgeGreen
                )

                // Info Detail Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Email", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = displayUser.email.ifBlank { "Tidak ada email" },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 12.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Peran", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(roleDisplay, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = PrimaryBlue.copy(alpha = 0.1f)
                            ) {
                                Text(
                                    text = roleDisplay,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlue,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 12.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Status", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Aktif", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = AdminBadgeGreenBg
                            ) {
                                Text(
                                    text = "Aktif",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AdminBadgeGreen,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                AdminNoteCard(
                    text = "Relasi orang tua dan siswa diatur oleh administrator sekolah."
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Action Buttons
                OutlinedButton(
                    onClick = { onNavigateToUbahPeran(displayUser.uid) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, PrimaryBlue),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlue)
                ) {
                    Text("Ubah peran", fontWeight = FontWeight.Bold)
                }

                if (isParent) {
                    OutlinedButton(
                        onClick = { onNavigateToRelasiAnak(displayUser.uid) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, PrimaryBlue),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlue)
                    ) {
                        Text("Relasi anak", fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = {
                        Toast.makeText(context, "Fitur ini akan diaktifkan pada tahap berikutnya.", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, PrimaryBlue),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlue)
                ) {
                    Text("Reset kata sandi", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        Toast.makeText(context, "Fitur ini akan diaktifkan pada tahap berikutnya.", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, AdminRedOutline),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AdminRedOutline)
                ) {
                    Text("Nonaktifkan akun", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
