package com.example.kawansekolah.ui.admin

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.data.repository.AuthRepository
import com.example.kawansekolah.ui.theme.PrimaryBlue
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDaftarAkunScreen(
    onBackClick: () -> Unit = {},
    onNavigateToImporCsv: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var fullNameInput by remember { mutableStateOf("") }
    var emailInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }

    var peran by remember { mutableStateOf("Siswa") }
    var expanded by remember { mutableStateOf(false) }

    var searchQueryChild by remember { mutableStateOf("") }

    var statusMessage by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    val roleOptions = listOf("Guru", "Wali kelas", "Siswa", "Orang tua")

    Scaffold(
        topBar = {
            AdminTopBar(
                title = "Daftarkan akun",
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
                value = fullNameInput,
                onValueChange = { fullNameInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Nama lengkap") },
                placeholder = { Text("Contoh: Nama lengkap") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = emailInput,
                onValueChange = { emailInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Email / username") },
                placeholder = { Text("Contoh: nama@sekolah.sch.id") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = passwordInput,
                onValueChange = { passwordInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Kata sandi awal") },
                placeholder = { Text("Buat kata sandi sementara") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = it }
            ) {
                OutlinedTextField(
                    value = peran,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Peran pengguna") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    roleOptions.forEach { selectionOption ->
                        DropdownMenuItem(
                            text = { Text(selectionOption) },
                            onClick = {
                                peran = selectionOption
                                expanded = false
                            }
                        )
                    }
                }
            }

            if (peran == "Orang tua") {
                Text(
                    text = "Hubungkan ke anak",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )

                OutlinedTextField(
                    value = searchQueryChild,
                    onValueChange = { searchQueryChild = it },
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
                    shape = RoundedCornerShape(12.dp)
                )

                if (searchQueryChild.isNotBlank()) {
                    AdminEmptyState(
                        title = "Siswa tidak ditemukan",
                        subtitle = "Tidak ada data siswa yang cocok dengan '$searchQueryChild'."
                    )
                }
            }

            AdminNoteCard(
                text = "Pengguna wajib mengubah kata sandi saat pertama kali masuk."
            )

            // Link Impor banyak akun lewat CSV
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateToImporCsv() }
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Impor banyak akun lewat CSV",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue
                )
            }

            if (statusMessage.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusMessage,
                        color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    if (fullNameInput.isBlank() || emailInput.isBlank() || passwordInput.isBlank()) {
                        statusMessage = "❌ Mohon isi nama, email, dan kata sandi."
                        isError = true
                        return@Button
                    }

                    statusMessage = "⏳ Memproses pendaftaran akun $peran..."
                    isError = false

                    val selectedRole = when (peran) {
                        "Guru" -> UserRole.GURU
                        "Wali kelas" -> UserRole.WALI_KELAS
                        "Siswa" -> UserRole.SISWA
                        "Orang tua" -> UserRole.ORANG_TUA
                        else -> UserRole.SISWA
                    }

                    coroutineScope.launch {
                        val res = AuthRepository.createAccountSecondary(
                            context = context,
                            email = emailInput.trim(),
                            pass = passwordInput.trim(),
                            nama = fullNameInput.trim(),
                            role = selectedRole
                        )
                        res.onSuccess {
                            statusMessage = "✅ Akun $peran '$fullNameInput' ($emailInput) berhasil didaftarkan!"
                            Toast.makeText(context, "Akun $peran berhasil dibuat!", Toast.LENGTH_SHORT).show()
                            fullNameInput = ""
                            emailInput = ""
                            passwordInput = ""
                        }.onFailure { err ->
                            isError = true
                            statusMessage = "❌ Gagal mendaftarkan akun: ${err.message}"
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text(
                    text = "Daftarkan akun",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}
