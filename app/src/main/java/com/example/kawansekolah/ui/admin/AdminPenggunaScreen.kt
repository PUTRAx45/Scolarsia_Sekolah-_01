package com.example.kawansekolah.ui.admin

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kawansekolah.data.model.Pengguna
import com.example.kawansekolah.data.model.StudentUploadItem
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.data.repository.AuthRepository
import com.example.kawansekolah.data.repository.ScoreRepository
import com.example.kawansekolah.ui.components.EmptyStateView
import com.example.kawansekolah.ui.theme.PrimaryBlue
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

data class GeneratedCreds(
    val type: String,
    val nis: String,
    val name: String,
    val email: String,
    val pass: String
)

@Composable
fun SectionHeader(title: String) {
    Text(
        text = title,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        color = PrimaryBlue,
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
    )
}

@Composable
fun UserCardItem(
    initials: String,
    name: String,
    role: String,
    status: String,
    statusColor: Color = Color(0xFF166534),
    onClick: () -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEFF6FF)),
                contentAlignment = Alignment.Center
            ) {
                Text(initials, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = PrimaryBlue)
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(role, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Badge(containerColor = statusColor.copy(alpha = 0.15f)) {
                Text(
                    status,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = statusColor,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPenggunaScreen(
    isAdminOnlyTab: Boolean = false,
    userList: List<Pengguna> = emptyList(),
    onBackClick: () -> Unit = {},
    onDaftarkanAkunClick: () -> Unit = {},
    onUserClick: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var dbUsers by remember { mutableStateOf<List<Pengguna>>(emptyList()) }
    var uploadStudents by remember { mutableStateOf<List<StudentUploadItem>>(emptyList()) }
    var isLoadingData by remember { mutableStateOf(true) }

    var showBatchDialog by remember { mutableStateOf(false) }
    var generatedCredsList by remember { mutableStateOf<List<GeneratedCreds>>(emptyList()) }
    var showCredsDialog by remember { mutableStateOf(false) }
    var isGeneratingAccount by remember { mutableStateOf(false) }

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

                uploadStudents = ScoreRepository.getStudentsFromUploads()
            } catch (_: Exception) {
                if (userList.isNotEmpty()) dbUsers = userList
            }
            isLoadingData = false
        }
    }

    LaunchedEffect(isAdminOnlyTab) {
        refreshAllData()
    }

    val adminUsers = remember(dbUsers, searchQuery) {
        dbUsers.filter { user ->
            val isRoleAdmin = user.role.equals("ADMIN", ignoreCase = true)
            val matchesSearch = searchQuery.isBlank() || user.nama.contains(searchQuery, ignoreCase = true) || user.email.contains(searchQuery, ignoreCase = true)
            isRoleAdmin && matchesSearch
        }
    }

    val guruUsers = remember(dbUsers, searchQuery) {
        dbUsers.filter { user ->
            val isRoleGuru = user.role.equals("GURU", ignoreCase = true) || user.role.equals("TEACHER", ignoreCase = true)
            val matchesSearch = searchQuery.isBlank() || user.nama.contains(searchQuery, ignoreCase = true) || user.email.contains(searchQuery, ignoreCase = true)
            isRoleGuru && matchesSearch
        }
    }

    val waliUsers = remember(dbUsers, searchQuery) {
        dbUsers.filter { user ->
            val isRoleWali = user.role.equals("WALI_KELAS", ignoreCase = true)
            val matchesSearch = searchQuery.isBlank() || user.nama.contains(searchQuery, ignoreCase = true) || user.email.contains(searchQuery, ignoreCase = true)
            isRoleWali && matchesSearch
        }
    }

    val registeredStudentEmails = remember(dbUsers) {
        dbUsers.filter { it.role.equals("SISWA", ignoreCase = true) }.map { it.email.lowercase() }.toSet()
    }

    val registeredStudentNis = remember(dbUsers) {
        dbUsers.filter { it.role.equals("SISWA", ignoreCase = true) }.map { it.nis.trim() }.filter { it.isNotBlank() }.toSet()
    }

    val studentListGrouped = remember(dbUsers, uploadStudents, searchQuery) {
        val list = mutableListOf<Pair<Pengguna, Boolean>>()
        val seenNis = mutableSetOf<String>()

        dbUsers.filter { it.role.equals("SISWA", ignoreCase = true) }.forEach { user ->
            val matchesSearch = searchQuery.isBlank() || user.nama.contains(searchQuery, ignoreCase = true) || user.email.contains(searchQuery, ignoreCase = true) || user.nis.contains(searchQuery, ignoreCase = true)
            if (matchesSearch) {
                if (user.nis.isNotBlank()) seenNis.add(user.nis)
                list.add(Pair(user, true))
            }
        }

        uploadStudents.forEach { item ->
            if (item.nis.isNotBlank() && item.nis !in seenNis && item.nis !in registeredStudentNis && "${item.nis}@siswa.scolarsia.ac.id" !in registeredStudentEmails) {
                val matchesSearch = searchQuery.isBlank() || item.name.contains(searchQuery, ignoreCase = true) || item.nis.contains(searchQuery, ignoreCase = true)
                if (matchesSearch) {
                    seenNis.add(item.nis)
                    val unregUser = Pengguna(
                        uid = "unreg_${item.nis}",
                        nama = item.name,
                        email = "${item.nis}@siswa.scolarsia.ac.id",
                        role = "SISWA",
                        nis = item.nis,
                        aktif = true
                    )
                    list.add(Pair(unregUser, false))
                }
            }
        }
        list
    }

    val ortuUsers = remember(dbUsers, searchQuery) {
        dbUsers.filter { user ->
            val isRoleOrtu = user.role.equals("ORANG_TUA", ignoreCase = true) || user.role.equals("PARENT", ignoreCase = true)
            val matchesSearch = searchQuery.isBlank() || user.nama.contains(searchQuery, ignoreCase = true) || user.email.contains(searchQuery, ignoreCase = true)
            isRoleOrtu && matchesSearch
        }
    }

    val totalAkunAkademik = guruUsers.size + waliUsers.size + studentListGrouped.size + ortuUsers.size

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPenggunaScreen(
    userList: List<Pengguna> = emptyList(),
    onBackClick: () -> Unit = {},
    onDaftarkanAkunClick: () -> Unit = {},
    onUserClick: (String) -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableIntStateOf(0) }



    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        TopAppBar(
            title = { Text(if (isAdminOnlyTab) "Kelola Akun Admin" else "Data Akademik & Akun Pengguna", fontWeight = FontWeight.Bold) },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                scrolledContainerColor = MaterialTheme.colorScheme.background
            )
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Cari nama, email, atau NIS", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isAdminOnlyTab) "Daftar Akun Admin" else "Daftar Akun Akademik",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFECFDF5)) {
                    Text(
                        text = "${if (isAdminOnlyTab) adminUsers.size else totalAkunAkademik} akun",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF10B981),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (isLoadingData) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = PrimaryBlue)
                }
            } else if (isAdminOnlyTab) {
                if (adminUsers.isEmpty()) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        EmptyStateView(
                            title = "Belum ada akun Admin",
                            description = "Belum ada akun Administrator terdaftar di sistem.",
                            icon = Icons.Default.Group
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(adminUsers.size) { index ->
                            val user = adminUsers[index]
                            val initials = user.nama.take(2).uppercase()
                            UserCardItem(
                                initials = if (initials.isNotBlank()) initials else "AD",
                                name = user.nama,
                                role = "ADMIN • ${user.email}",
                                status = if (user.aktif) "Aktif" else "Nonaktif",
                                onClick = { onUserClick(user.nama) }
                            )
                        }
                    }
                }
            } else {
                if (totalAkunAkademik == 0) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        EmptyStateView(
                            title = "Belum ada data akademik",
                            description = "Belum ada data guru, siswa, atau orang tua. Silakan daftarkan akun baru atau unggah file CSV nilai.",
                            icon = Icons.Default.Group
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (guruUsers.isNotEmpty()) {
                            item {
                                SectionHeader(title = "Guru (${guruUsers.size})")
                            }
                            items(guruUsers.size) { index ->
                                val user = guruUsers[index]
                                val initials = user.nama.take(2).uppercase()
                                UserCardItem(
                                    initials = if (initials.isNotBlank()) initials else "GR",
                                    name = user.nama,
                                    role = "GURU • ${user.email}",
                                    status = if (user.aktif) "Aktif" else "Nonaktif",
                                    onClick = { onUserClick(user.nama) }
                                )
                            }
                        }

                        if (waliUsers.isNotEmpty()) {
                            item {
                                SectionHeader(title = "Wali Kelas (${waliUsers.size})")
                            }
                            items(waliUsers.size) { index ->
                                val user = waliUsers[index]
                                val initials = user.nama.take(2).uppercase()
                                UserCardItem(
                                    initials = if (initials.isNotBlank()) initials else "WK",
                                    name = user.nama,
                                    role = "WALI KELAS • ${user.email}",
                                    status = if (user.aktif) "Aktif" else "Nonaktif",
                                    onClick = { onUserClick(user.nama) }
                                )
                            }
                        }

                        if (studentListGrouped.isNotEmpty()) {
                            item {
                                SectionHeader(title = "Siswa (${studentListGrouped.size})")
                            }
                            items(studentListGrouped.size) { index ->
                                val (user, hasAccount) = studentListGrouped[index]
                                val initials = user.nama.take(2).uppercase()
                                UserCardItem(
                                    initials = if (initials.isNotBlank()) initials else "SW",
                                    name = user.nama,
                                    role = "SISWA • NIS ${user.nis} • ${user.email}",
                                    status = if (hasAccount) "Terdaftar" else "Belum Punya Akun",
                                    statusColor = if (hasAccount) Color(0xFF10B981) else Color(0xFFF59E0B),
                                    onClick = { onUserClick(user.nama) }
                                )
                            }
                        }

                        if (ortuUsers.isNotEmpty()) {
                            item {
                                SectionHeader(title = "Orang Tua (${ortuUsers.size})")
                            }
                            items(ortuUsers.size) { index ->
                                val user = ortuUsers[index]
                                val initials = user.nama.take(2).uppercase()
                                UserCardItem(
                                    initials = if (initials.isNotBlank()) initials else "OT",
                                    name = user.nama,
                                    role = "ORANG TUA • ${user.email}",
                                    status = if (user.aktif) "Aktif" else "Nonaktif",
                                    onClick = { onUserClick(user.nama) }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (!isAdminOnlyTab) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onDaftarkanAkunClick,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Daftarkan Akun Baru", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }

                    OutlinedButton(
                        onClick = { showBatchDialog = true },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryBlue)
                    ) {
                        Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = PrimaryBlue)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Buat Akun dari Data Nilai", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = PrimaryBlue)
                    }
                }
            } else {
                Button(
                    onClick = onDaftarkanAkunClick,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Daftarkan Akun Baru", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showBatchDialog) {
        val uncreatedList = studentListGrouped.filter { !it.second }.map { it.first }

        AlertDialog(
            onDismissRequest = { if (!isGeneratingAccount) showBatchDialog = false },
            title = { Text("Buat Akun Siswa & Ortu dari Data Nilai", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column {
                    Text(
                        text = "Terdapat ${uncreatedList.size} siswa dari data nilai CSV yang belum memiliki akun terdaftar.",
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    if (uncreatedList.isEmpty()) {
                        Text(
                            text = "Semua siswa dari data nilai CSV sudah memiliki akun terdaftar!",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF10B981)
                        )
                    } else {
                        Text(
                            text = "Format email siswa: nis@siswa.scolarsia.ac.id\nFormat email ortu: ortu_nis@scolarsia.ac.id\nKata sandi acak 10 karakter akan dibuatkan otomatis.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                if (uncreatedList.isNotEmpty()) {
                    Button(
                        onClick = {
                            isGeneratingAccount = true
                            coroutineScope.launch {
                                val generatedList = mutableListOf<GeneratedCreds>()
                                uncreatedList.forEach { student ->
                                    val nisClean = student.nis.ifBlank { student.uid.replace("unreg_", "") }
                                    val studentEmail = "$nisClean@siswa.scolarsia.ac.id"
                                    val parentEmail = "ortu_$nisClean@scolarsia.ac.id"

                                    val randomPassStudent = "Sc" + (100000..999999).random().toString() + "!"
                                    val randomPassParent = "Pr" + (100000..999999).random().toString() + "!"

                                    val resStudent = AuthRepository.createAccountSecondary(
                                        context = context,
                                        email = studentEmail,
                                        pass = randomPassStudent,
                                        nama = student.nama,
                                        role = UserRole.SISWA,
                                        nis = nisClean
                                    )

                                    if (resStudent.isSuccess) {
                                        generatedList.add(GeneratedCreds("SISWA", nisClean, student.nama, studentEmail, randomPassStudent))
                                    }

                                    val resParent = AuthRepository.createAccountSecondary(
                                        context = context,
                                        email = parentEmail,
                                        pass = randomPassParent,
                                        nama = "Orang Tua ${student.nama}",
                                        role = UserRole.ORANG_TUA,
                                        childNis = nisClean
                                    )

                                    if (resParent.isSuccess) {
                                        generatedList.add(GeneratedCreds("ORANG_TUA", nisClean, "Orang Tua ${student.nama}", parentEmail, randomPassParent))
                                    }
                                }

                                generatedCredsList = generatedList
                                isGeneratingAccount = false
                                showBatchDialog = false
                                showCredsDialog = true
                                refreshAllData()
                            }
                        },
                        enabled = !isGeneratingAccount
                    ) {
                        if (isGeneratingAccount) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White)
                        } else {
                            Text("Buat Semua Akun")
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showBatchDialog = false },
                    enabled = !isGeneratingAccount
                ) {
                    Text("Batal")
                }
            }
        )
    }

    if (showCredsDialog) {
        AlertDialog(
            onDismissRequest = { showCredsDialog = false },
            title = { Text("Kredensial Akun Berhasil Dibuat", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column {
                    Text(
                        text = "Berhasil membuat ${generatedCredsList.size} akun baru. Simpan kredensial ini karena kata sandi acak hanya ditampilkan sekali:",
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        LazyColumn {
                            items(generatedCredsList.size) { idx ->
                                val item = generatedCredsList[idx]
                                Text(
                                    text = "${item.type} [${item.nis}] - ${item.name}\nEmail: ${item.email} | Pass: ${item.pass}\n",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val csvHeader = "Tipe,NIS,Nama,Email,Password\n"
                        val csvBody = generatedCredsList.joinToString("\n") {
                            "${it.type},${it.nis},\"${it.name}\",${it.email},${it.pass}"
                        }
                        val fullCsv = csvHeader + csvBody
                        clipboardManager.setText(AnnotatedString(fullCsv))
                        Toast.makeText(context, "Kredensial CSV berhasil disalin ke Clipboard!", Toast.LENGTH_LONG).show()
                        showCredsDialog = false
                    }
                ) {
                    Text("Ekspor Kredensial (CSV)")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCredsDialog = false }) {
                    Text("Tutup")
                }
            }
        )
    }
}
}
