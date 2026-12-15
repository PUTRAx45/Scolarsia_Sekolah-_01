package com.example.kawansekolah.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kawansekolah.data.model.Pengguna
import com.example.kawansekolah.ui.theme.PrimaryBlue
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun AdminKelolaAkunScreen(
    onBackClick: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    var dbUsers by remember { mutableStateOf<List<Pengguna>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        coroutineScope.launch {
            try {
                val db = Firebase.firestore
                val snapshot = withTimeoutOrNull(3000L) {
                    db.collection("pengguna").get().await()
                }
                if (snapshot != null) {
                    dbUsers = snapshot.documents.mapNotNull { doc ->
                        val uid = doc.id
                        val nama = doc.getString("nama") ?: doc.getString("namaLengkap").orEmpty()
                        val email = doc.getString("email").orEmpty()
                        val role = doc.getString("role")?.uppercase() ?: "SISWA"
                        val nis = doc.getString("nis").orEmpty()
                        val aktif = doc.getBoolean("aktif") ?: true
                        Pengguna(
                            uid = uid,
                            nama = nama.ifBlank { "Pengguna $uid" },
                            email = email,
                            role = role,
                            nis = nis,
                            aktif = aktif
                        )
                    }
                }
            } catch (_: Exception) {}
            isLoading = false
        }
    }

    val totalAkun = dbUsers.size
    val totalGuru = dbUsers.count { it.role.equals("GURU", ignoreCase = true) || it.role.equals("TEACHER", ignoreCase = true) || it.role.equals("WALI_KELAS", ignoreCase = true) }
    val totalSiswa = dbUsers.count { it.role.equals("SISWA", ignoreCase = true) || it.role.equals("STUDENT", ignoreCase = true) }

    Scaffold(
        topBar = {
            AdminTopBar(
                title = "Kelola akun",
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
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = PrimaryBlue)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp)
            ) {
                // Header Summary Card
                AdminDarkHeaderCard(
                    title = "Ringkasan Akun",
                    subtitle = "$totalAkun akun • $totalGuru guru • $totalSiswa siswa"
                )

                Spacer(modifier = Modifier.height(14.dp))

                AdminNoteCard(
                    text = "Relasi orang tua dan siswa diatur oleh administrator sekolah."
                )

                Spacer(modifier = Modifier.height(14.dp))

                if (dbUsers.isEmpty()) {
                    AdminEmptyState(
                        title = "Belum ada akun terdaftar",
                        subtitle = "Tambahkan akun guru, siswa, atau orang tua dari menu Daftarkan Akun.",
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(dbUsers, key = { it.uid }) { user ->
                            val roleUpper = user.role.uppercase()
                            val isRelasi = roleUpper == "ORANG_TUA" || roleUpper == "PARENT"
                            val (badgeLabel, badgeColor, badgeText) = when {
                                roleUpper == "ADMIN" -> Triple("Admin", AdminDarkBlue, Color.White)
                                isRelasi -> Triple("Relasi", PrimaryBlue.copy(alpha = 0.15f), PrimaryBlue)
                                else -> Triple("Peran", PrimaryBlue.copy(alpha = 0.15f), PrimaryBlue)
                            }

                            val roleDisplay = when (roleUpper) {
                                "ADMIN" -> "Admin Sekolah"
                                "WALI_KELAS" -> "Guru • Wali kelas"
                                "GURU", "TEACHER" -> "Guru"
                                "SISWA", "STUDENT" -> "Siswa"
                                "ORANG_TUA", "PARENT" -> "Orang tua"
                                else -> user.role
                            }

                            val initial = user.nama.trim().take(1).uppercase().ifBlank { "P" }

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(PrimaryBlue.copy(alpha = 0.1f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = initial,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryBlue
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = user.nama,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            text = roleDisplay,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = badgeColor
                                    ) {
                                        Text(
                                            text = badgeLabel,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeText,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
