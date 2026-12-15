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
import androidx.compose.ui.Alignment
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminJenjangKelasScreen(
    onBackClick: () -> Unit = {},
    onTambahKelasClick: () -> Unit = {}
) {
    var selectedSegment by remember { mutableIntStateOf(2) } // 0: SD, 1: SMP, 2: SMA (default SMA)
    val segmentLabels = listOf("SD", "SMP", "SMA")
    val selectedLabel = segmentLabels[selectedSegment]

    Scaffold(
        topBar = {
            AdminTopBar(
                title = "Jenjang & Kelas",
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
            // Segmented Control SD | SMP | SMA
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                segmentLabels.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = selectedSegment == index,
                        onClick = { selectedSegment = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = segmentLabels.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = PrimaryBlue,
                            activeContentColor = androidx.compose.ui.graphics.Color.White,
                            inactiveContainerColor = MaterialTheme.colorScheme.surface,
                            inactiveContentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Text(label, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Text(
                text = "Kelas $selectedLabel",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Empty state
            AdminEmptyState(
                title = "Belum ada kelas",
                subtitle = "Tambahkan kelas baru untuk jenjang $selectedLabel."
            )

            Spacer(modifier = Modifier.weight(1f))

            Button(
                onClick = onTambahKelasClick,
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
                    text = "Tambah kelas",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminTambahKelasScreen(
    onBackClick: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedJenjang by remember { mutableStateOf("SMA") }
    var expandedJenjang by remember { mutableStateOf(false) }

    var classNameInput by remember { mutableStateOf("") }

    var selectedTeacher by remember { mutableStateOf("") }
    var expandedTeacher by remember { mutableStateOf(false) }

    var teacherUsers by remember { mutableStateOf<List<Pengguna>>(emptyList()) }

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
            }
        } catch (_: Exception) {}
    }

    Scaffold(
        topBar = {
            AdminTopBar(
                title = "Tambah Kelas",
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
            // Dropdown Jenjang
            ExposedDropdownMenuBox(
                expanded = expandedJenjang,
                onExpandedChange = { expandedJenjang = it }
            ) {
                OutlinedTextField(
                    value = selectedJenjang,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Jenjang sekolah") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedJenjang) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = expandedJenjang,
                    onDismissRequest = { expandedJenjang = false }
                ) {
                    listOf("SD", "SMP", "SMA").forEach { jenjang ->
                        DropdownMenuItem(
                            text = { Text(jenjang) },
                            onClick = {
                                selectedJenjang = jenjang
                                expandedJenjang = false
                            }
                        )
                    }
                }
            }

            // Text field Nama Kelas
            OutlinedTextField(
                value = classNameInput,
                onValueChange = { classNameInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Nama kelas") },
                placeholder = { Text("Contoh: X-C") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            // Dropdown Wali Kelas (populated from real teacher accounts)
            ExposedDropdownMenuBox(
                expanded = expandedTeacher,
                onExpandedChange = { expandedTeacher = it }
            ) {
                OutlinedTextField(
                    value = selectedTeacher.ifBlank { "Belum ditentukan" },
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Wali kelas") },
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
                    DropdownMenuItem(
                        text = { Text("Belum ditentukan") },
                        onClick = {
                            selectedTeacher = "Belum ditentukan"
                            expandedTeacher = false
                        }
                    )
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

            AdminNoteCard(
                text = "Wali kelas bisa melihat semua mapel di kelasnya, hanya untuk dilihat."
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
                    text = "Simpan kelas",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
fun AdminDetailKelasScreen(
    className: String = "X-C",
    onBackClick: () -> Unit = {}
) {
    val context = LocalContext.current

    Scaffold(
        topBar = {
            AdminTopBar(
                title = "Detail Kelas",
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
            // Header card
            AdminDarkHeaderCard(
                title = "Kelas $className",
                subtitle = "0 siswa",
                badgeText = "SMA"
            )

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
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Wali kelas", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Belum ditentukan", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }

            Text(
                text = "Siswa di kelas ini",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onBackground
            )

            AdminEmptyState(
                title = "Belum ada siswa di kelas ini",
                subtitle = "Siswa dapat dihubungkan ke kelas melalui data siswa."
            )

            Spacer(modifier = Modifier.height(16.dp))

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
                Text("Ubah wali kelas", fontWeight = FontWeight.Bold)
            }
        }
    }
}
