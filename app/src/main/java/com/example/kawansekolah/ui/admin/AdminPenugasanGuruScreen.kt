package com.example.kawansekolah.ui.admin

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
fun AdminPenugasanGuruScreen(
    onBackClick: () -> Unit = {},
    onTambahPenugasanClick: () -> Unit = {}
) {
    Scaffold(
        topBar = {
            AdminTopBar(
                title = "Penugasan Guru",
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
            AdminEmptyState(
                title = "Belum ada penugasan guru",
                subtitle = "Tugaskan guru ke kelas dan mata pelajaran yang diajar."
            )

            AdminNoteCard(
                text = "Wali kelas diatur dari Jenjang & kelas."
            )

            Spacer(modifier = Modifier.weight(1f))

            Button(
                onClick = onTambahPenugasanClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Tambah penugasan",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminTambahPenugasanScreen(
    onBackClick: () -> Unit = {}
) {
    val context = LocalContext.current

    var selectedTeacher by remember { mutableStateOf("") }
    var expandedTeacher by remember { mutableStateOf(false) }
    var teacherUsers by remember { mutableStateOf<List<Pengguna>>(emptyList()) }

    var selectedSubject by remember { mutableStateOf("Matematika") }
    var expandedSubject by remember { mutableStateOf(false) }

    var selectedClass by remember { mutableStateOf("X-A") }
    var expandedClass by remember { mutableStateOf(false) }

    var selectedPeriod by remember { mutableStateOf("Ganjil 2024/2025") }
    var expandedPeriod by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            val db = Firebase.firestore
            val snapshot = withTimeoutOrNull(3000L) {
                db.collection("pengguna").get().await()
            }
            if (snapshot != null) {
                val fetched = snapshot.documents.mapNotNull { doc ->
                    val role = doc.getString("role")?.uppercase() ?: ""
                    if (role == "GURU" || role == "WALI_KELAS" || role == "TEACHER") {
                        val nama = doc.getString("nama") ?: doc.getString("namaLengkap").orEmpty()
                        Pengguna(
                            uid = doc.id,
                            nama = nama.ifBlank { "Guru ${doc.id}" },
                            email = doc.getString("email").orEmpty(),
                            role = role
                        )
                    } else null
                }
                teacherUsers = fetched
                if (fetched.isNotEmpty()) {
                    selectedTeacher = fetched.first().nama
                }
            }
        } catch (_: Exception) {}
    }

    Scaffold(
        topBar = {
            AdminTopBar(
                title = "Tambah Penugasan",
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
            // Dropdown Guru (populated with real teacher accounts)
            ExposedDropdownMenuBox(
                expanded = expandedTeacher,
                onExpandedChange = { expandedTeacher = it }
            ) {
                OutlinedTextField(
                    value = selectedTeacher.ifBlank { "Pilih guru" },
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Pilih guru") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedTeacher) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = expandedTeacher,
                    onDismissRequest = { expandedTeacher = false }
                ) {
                    if (teacherUsers.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Belum ada akun guru") },
                            onClick = { expandedTeacher = false }
                        )
                    } else {
                        teacherUsers.forEach { teacher ->
                            DropdownMenuItem(
                                text = { Text(teacher.nama) },
                                onClick = {
                                    selectedTeacher = teacher.nama
                                    expandedTeacher = false
                                }
                            )
                        }
                    }
                }
            }

            // Dropdown Mata pelajaran
            ExposedDropdownMenuBox(
                expanded = expandedSubject,
                onExpandedChange = { expandedSubject = it }
            ) {
                OutlinedTextField(
                    value = selectedSubject,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Mata pelajaran") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedSubject) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = expandedSubject,
                    onDismissRequest = { expandedSubject = false }
                ) {
                    listOf("Matematika", "Bahasa Indonesia", "Bahasa Inggris", "IPA", "IPS").forEach { mapel ->
                        DropdownMenuItem(
                            text = { Text(mapel) },
                            onClick = {
                                selectedSubject = mapel
                                expandedSubject = false
                            }
                        )
                    }
                }
            }

            // Dropdown Kelas
            ExposedDropdownMenuBox(
                expanded = expandedClass,
                onExpandedChange = { expandedClass = it }
            ) {
                OutlinedTextField(
                    value = selectedClass,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Kelas") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedClass) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = expandedClass,
                    onDismissRequest = { expandedClass = false }
                ) {
                    listOf("X-A", "X-B", "XI-IPA-1", "XII-IPA-1").forEach { kelas ->
                        DropdownMenuItem(
                            text = { Text(kelas) },
                            onClick = {
                                selectedClass = kelas
                                expandedClass = false
                            }
                        )
                    }
                }
            }

            // Dropdown Periode
            ExposedDropdownMenuBox(
                expanded = expandedPeriod,
                onExpandedChange = { expandedPeriod = it }
            ) {
                OutlinedTextField(
                    value = selectedPeriod,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Periode / Tahun Ajaran") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedPeriod) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = expandedPeriod,
                    onDismissRequest = { expandedPeriod = false }
                ) {
                    listOf("Ganjil 2024/2025", "Genap 2024/2025").forEach { periode ->
                        DropdownMenuItem(
                            text = { Text(periode) },
                            onClick = {
                                selectedPeriod = periode
                                expandedPeriod = false
                            }
                        )
                    }
                }
            }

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
                    text = "Simpan penugasan",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}
