package com.example.kawansekolah.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPenggunaScreen(
    isAdminOnlyTab: Boolean = true,
    userList: List<Pengguna> = emptyList(),
    onBackClick: () -> Unit = {},
    onKelolaAkunClick: () -> Unit = {},
    onDaftarkanAkunClick: () -> Unit = {},
    onUserClick: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var selectedChip by remember { mutableStateOf<String?>(null) } // "GURU", "SISWA", "ORANG_TUA" or null
    var dbUsers by remember { mutableStateOf<List<Pengguna>>(emptyList()) }
    var isLoadingData by remember { mutableStateOf(true) }

    fun refreshAllData() {
        coroutineScope.launch {
            isLoadingData = true
            try {
                val db = Firebase.firestore
                val snapshot = withTimeoutOrNull(3000L) {
                    db.collection("pengguna").get().await()
                }
                if (snapshot != null) {
                    val fetched = snapshot.documents.mapNotNull { doc ->
                        val uid = doc.id
                        val nama = doc.getString("nama") ?: doc.getString("namaLengkap").orEmpty()
                        val email = doc.getString("email").orEmpty()
                        val role = doc.getString("role")?.uppercase() ?: "SISWA"
                        val nis = doc.getString("nis").orEmpty()
                        val kelas = doc.getString("kelas").orEmpty()
                        val childCount = doc.getLong("childCount")?.toInt() ?: 0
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
                    dbUsers = fetched
                } else if (userList.isNotEmpty()) {
                    dbUsers = userList
                }
            } catch (_: Exception) {
                if (userList.isNotEmpty()) dbUsers = userList
            }
            isLoadingData = false
        }
    }

    LaunchedEffect(Unit) {
        refreshAllData()
    }

    val filteredUsers = remember(dbUsers, searchQuery, selectedChip) {
        dbUsers.filter { user ->
            val matchesSearch = searchQuery.isBlank() ||
                    user.nama.contains(searchQuery, ignoreCase = true) ||
                    user.email.contains(searchQuery, ignoreCase = true)

            val roleUpper = user.role.uppercase()
            val matchesChip = when (selectedChip) {
                "GURU" -> roleUpper == "GURU" || roleUpper == "TEACHER" || roleUpper == "WALI_KELAS"
                "SISWA" -> roleUpper == "SISWA" || roleUpper == "STUDENT"
                "ORANG_TUA" -> roleUpper == "ORANG_TUA" || roleUpper == "PARENT"
                else -> true
            }

            matchesSearch && matchesChip
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Pengguna",
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onKelolaAkunClick,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = PrimaryBlue
                        ),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, PrimaryBlue)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ManageAccounts,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Kelola & relasi",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }

                    Button(
                        onClick = onDaftarkanAkunClick,
                        modifier = Modifier.weight(1f),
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
                            text = "+ Daftarkan",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            // Search field
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Cari nama atau username", fontSize = 14.sp) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Cari",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedContainerColor = MaterialTheme.colorScheme.surface
                )
            )

            // 3 Chips: Guru, Siswa, Orang tua (No "Semua" chip)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val chipItems = listOf(
                    "GURU" to "Guru",
                    "SISWA" to "Siswa",
                    "ORANG_TUA" to "Orang tua"
                )

                chipItems.forEach { (code, label) ->
                    val isSelected = selectedChip == code
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedChip = if (isSelected) null else code
                        },
                        label = {
                            Text(
                                text = label,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        shape = RoundedCornerShape(20.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryBlue,
                            selectedLabelColor = Color.White,
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Label "Akun terdaftar" + count badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 6.dp)
            ) {
                Text(
                    text = "Akun terdaftar",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PrimaryBlue.copy(alpha = 0.1f)
                ) {
                    Text(
                        text = "${filteredUsers.size}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlue,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (isLoadingData) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = PrimaryBlue)
                }
            } else if (filteredUsers.isEmpty()) {
                AdminEmptyState(
                    title = "Belum ada akun",
                    subtitle = if (searchQuery.isNotBlank()) "Tidak ada akun yang sesuai dengan kata kunci '$searchQuery'" else "Daftarkan akun baru menggunakan tombol di bawah",
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filteredUsers, key = { it.uid }) { user ->
                        val roleUpper = user.role.uppercase()
                        val (roleDisplay, isBadgeAdmin) = when (roleUpper) {
                            "ADMIN" -> Pair("Admin", true)
                            "WALI_KELAS" -> Pair("Guru • Wali kelas", false)
                            "GURU", "TEACHER" -> Pair("Guru", false)
                            "SISWA", "STUDENT" -> Pair("Siswa", false)
                            "ORANG_TUA", "PARENT" -> Pair("Orang tua", false)
                            else -> Pair(user.role, false)
                        }

                        val initial = user.nama.trim().take(1).uppercase().ifBlank { "P" }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUserClick(user.uid) },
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
                                        text = user.nama,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = roleDisplay,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (isBadgeAdmin) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = AdminDarkBlue
                                    ) {
                                        Text(
                                            text = "Admin",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = AdminBadgeGreenBg
                                    ) {
                                        Text(
                                            text = "Aktif",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AdminBadgeGreen,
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
