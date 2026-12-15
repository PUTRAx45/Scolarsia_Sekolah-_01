package com.example.kawansekolah.ui.admin

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
fun AdminKelolaPeranScreen(
    userId: String = "",
    onBackClick: () -> Unit = {}
) {
    val context = LocalContext.current
    var userData by remember { mutableStateOf<Pengguna?>(null) }
    var selectedRole by remember { mutableStateOf("GURU") }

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
                    userData = Pengguna(
                        uid = userId,
                        nama = nama.ifBlank { "Pengguna $userId" },
                        email = email,
                        role = role,
                        aktif = true
                    )
                    selectedRole = when (role) {
                        "GURU", "TEACHER", "WALI_KELAS" -> "GURU"
                        "ORANG_TUA", "PARENT" -> "ORANG_TUA"
                        else -> "SISWA"
                    }
                }
            } catch (_: Exception) {}
        }
    }

    val displayUser = userData ?: Pengguna(
        uid = userId,
        nama = "Pengguna",
        email = "pengguna@scolarsia.sch.id",
        role = "SISWA",
        aktif = true
    )

    val initial = displayUser.nama.trim().take(1).uppercase().ifBlank { "P" }

    Scaffold(
        topBar = {
            AdminTopBar(
                title = "Ubah Peran",
                onBackClick = onBackClick
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // User Card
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
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(PrimaryBlue.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initial,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlue
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayUser.nama,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = displayUser.email.ifBlank { displayUser.role },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PrimaryBlue.copy(alpha = 0.1f)
                    ) {
                        Text(
                            text = displayUser.role,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Text(
                text = "Pilih peran",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onBackground
            )

            RoleRadioCard(
                title = "Guru",
                description = "Input nilai dan lihat insight kelas",
                isSelected = selectedRole == "GURU",
                onClick = { selectedRole = "GURU" }
            )

            RoleRadioCard(
                title = "Siswa",
                description = "Lihat nilai dan insight AI",
                isSelected = selectedRole == "SISWA",
                onClick = { selectedRole = "SISWA" }
            )

            RoleRadioCard(
                title = "Orang tua",
                description = "Pantau nilai anak yang terhubung",
                isSelected = selectedRole == "ORANG_TUA",
                onClick = { selectedRole = "ORANG_TUA" }
            )

            AdminNoteCard(
                text = "Wali kelas tidak dipilih di sini. Tetapkan wali kelas lewat Data akademik > Jenjang & kelas."
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    Toast.makeText(context, "Fitur ini akan diaktifkan pada tahap berikutnya.", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text(
                    text = "Simpan peran",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
fun RoleRadioCard(
    title: String,
    description: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) PrimaryBlue.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.5.dp,
            if (isSelected) PrimaryBlue else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = if (isSelected) PrimaryBlue else MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            RadioButton(
                selected = isSelected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(selectedColor = PrimaryBlue)
            )
        }
    }
}
