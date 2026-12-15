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

@Composable
fun AdminMataPelajaranScreen(
    onBackClick: () -> Unit = {},
    onTambahMapelClick: () -> Unit = {}
) {
    Scaffold(
        topBar = {
            AdminTopBar(
                title = "Mata Pelajaran",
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
                title = "Belum ada mata pelajaran",
                subtitle = "Tambahkan mata pelajaran baru untuk mulai menyusun kurikulum."
            )

            Spacer(modifier = Modifier.weight(1f))

            Button(
                onClick = onTambahMapelClick,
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
                    text = "Tambah mapel",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminTambahMapelScreen(
    onBackClick: () -> Unit = {}
) {
    val context = LocalContext.current
    var subjectNameInput by remember { mutableStateOf("") }
    var selectedJenjang by remember { mutableStateOf("SMA") }
    var expandedJenjang by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            AdminTopBar(
                title = "Tambah Mata Pelajaran",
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
            OutlinedTextField(
                value = subjectNameInput,
                onValueChange = { subjectNameInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Nama mata pelajaran") },
                placeholder = { Text("Contoh: Seni Budaya") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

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

            AdminNoteCard(
                text = "Setelah mapel dibuat, tambahkan sub-materi dan tugaskan ke guru."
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
                    text = "Simpan mapel",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}
