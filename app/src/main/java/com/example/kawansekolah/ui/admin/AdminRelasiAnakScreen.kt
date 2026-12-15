package com.example.kawansekolah.ui.admin

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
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
fun AdminRelasiAnakScreen(
    userId: String = "",
    onBackClick: () -> Unit = {}
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var parentData by remember { mutableStateOf<Pengguna?>(null) }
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
                    val role = doc.getString("role")?.uppercase() ?: "ORANG_TUA"
                    parentData = Pengguna(
                        uid = userId,
                        nama = nama.ifBlank { "Pengguna $userId" },
                        email = email,
                        role = role,
                        aktif = true
                    )
                }
            } catch (_: Exception) {}
        }
        isLoading = false
    }

    val displayParent = parentData ?: Pengguna(
        uid = userId,
        nama = "Orang Tua",
        email = "orangtua@scolarsia.sch.id",
        role = "ORANG_TUA",
        aktif = true
    )

    val initial = displayParent.nama.trim().take(1).uppercase().ifBlank { "O" }

    Scaffold(
        topBar = {
            AdminTopBar(
                title = "Relasi Anak",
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
            // Parent Card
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
                            text = displayParent.nama,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = displayParent.email.ifBlank { "Akun orang tua" },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PrimaryBlue.copy(alpha = 0.1f)
                    ) {
                        Text(
                            text = "Orang tua",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Section "Anak yang terhubung"
            Text(
                text = "Anak yang terhubung",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onBackground
            )

            AdminEmptyState(
                title = "Belum ada anak terhubung",
                subtitle = "Gunakan kolom pencarian di bawah untuk menemukan dan menghubungkan akun siswa."
            )

            // Section "Tambah anak"
            Text(
                text = "Tambah anak",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onBackground
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Cari nama atau NIS siswa", fontSize = 14.sp) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedContainerColor = MaterialTheme.colorScheme.surface
                )
            )

            if (searchQuery.isNotBlank()) {
                AdminEmptyState(
                    title = "Siswa tidak ditemukan",
                    subtitle = "Tidak ada data siswa yang cocok dengan '$searchQuery'."
                )
            }

            AdminNoteCard(
                text = "Satu orang tua bisa punya beberapa anak, dan satu siswa bisa dihubungkan ke lebih dari satu orang tua. Orang tua hanya melihat nilai anak yang terhubung."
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
                    text = "Simpan relasi",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}
