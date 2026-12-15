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
import com.example.kawansekolah.ui.theme.PrimaryBlue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminSubMateriScreen(
    onBackClick: () -> Unit = {},
    onTambahSubMateriClick: () -> Unit = {}
) {
    var selectedSubject by remember { mutableStateOf("Matematika") }
    var expandedSubject by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            AdminTopBar(
                title = "Sub-Materi",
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
            ExposedDropdownMenuBox(
                expanded = expandedSubject,
                onExpandedChange = { expandedSubject = it }
            ) {
                OutlinedTextField(
                    value = selectedSubject,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Pilih mata pelajaran") },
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

            AdminEmptyState(
                title = "Belum ada sub-materi",
                subtitle = "Tambahkan topik atau sub-materi untuk $selectedSubject."
            )

            Spacer(modifier = Modifier.weight(1f))

            Button(
                onClick = onTambahSubMateriClick,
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
                    text = "Tambah sub-materi",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminTambahSubMateriScreen(
    onBackClick: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedSubject by remember { mutableStateOf("Matematika") }
    var expandedSubject by remember { mutableStateOf(false) }

    var subTopicNameInput by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            AdminTopBar(
                title = "Tambah Sub-Materi",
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

            OutlinedTextField(
                value = subTopicNameInput,
                onValueChange = { subTopicNameInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Nama sub-materi") },
                placeholder = { Text("Contoh: Teorema Pythagoras") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            AdminNoteCard(
                text = "Sub-materi dipakai sebagai topik dan analisis AI."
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
                    text = "Simpan sub-materi",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}
