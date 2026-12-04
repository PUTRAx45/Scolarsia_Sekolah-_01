package com.example.kawansekolah.ui.feature_wali

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kawansekolah.data.model.TeacherProfile
import com.example.kawansekolah.data.model.User
import com.example.kawansekolah.data.repository.AcademicRepository
import com.example.kawansekolah.data.repository.AuthRepository
import com.example.kawansekolah.domain.AccessPolicy
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.util.Locale

data class StudentSummaryItem(
    val id: String,
    val name: String,
    val nis: String,
    val averageScore: Double,
    val status: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RekapNilaiScreen(
    userRole: String,
    userId: String,
    onNavigateToStatistik: () -> Unit = {},
    onBack: () -> Unit = {}
) {
    var userSession by remember { mutableStateOf<User?>(null) }
    var teacherProfile by remember { mutableStateOf<TeacherProfile?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    var studentList by remember { mutableStateOf<List<StudentSummaryItem>>(emptyList()) }
    var selectedFilter by remember { mutableIntStateOf(0) }
    var selectedStudentForRapor by remember { mutableStateOf<StudentSummaryItem?>(null) }

    if (selectedStudentForRapor != null) {
        WaliRaporSiswaScreen(
            studentName = selectedStudentForRapor!!.name,
            studentNis = selectedStudentForRapor!!.nis,
            subjectGrades = listOf(
                SubjectGradeItem(subjectId = "s1", subjectName = "Matematika", teacherName = "Drs. Budi Raharjo", finalScore = selectedStudentForRapor!!.averageScore, status = "Sangat baik"),
                SubjectGradeItem(subjectId = "s2", subjectName = "IPA Terpadu", teacherName = "Drs. Budi Raharjo", finalScore = (selectedStudentForRapor!!.averageScore - 2.0).coerceAtLeast(0.0), status = "Baik"),
                SubjectGradeItem(subjectId = "s3", subjectName = "Bahasa Indonesia", teacherName = "Dra. Siti Aminah", finalScore = (selectedStudentForRapor!!.averageScore + 3.0).coerceAtMost(100.0), status = "Sangat baik")
            ),
            onBackClick = { selectedStudentForRapor = null }
        )
        return
    }

    LaunchedEffect(userId) {
        isLoading = true
        val uid = if (userId.isNotBlank()) userId else AuthRepository.getCurrentUserUid() ?: Firebase.auth.currentUser?.uid
        if (uid != null) {
            userSession = AuthRepository.getUserProfile(uid)
            teacherProfile = AcademicRepository.getTeacherProfile(uid)
        }

        studentList = listOf(
            StudentSummaryItem("std_1", "Ahmad Budi", "1001", 92.5, "🏆 Terbaik"),
            StudentSummaryItem("std_2", "Siti Rahma", "1002", 88.0, "🏆 Terbaik"),
            StudentSummaryItem("std_3", "Budi Pratama", "1003", 78.5, "📊 Menengah"),
            StudentSummaryItem("std_4", "Dewi Lestari", "1004", 75.0, "📊 Menengah"),
            StudentSummaryItem("std_5", "Eko Saputra", "1005", 62.0, "⚠️ Perhatian")
        )
        isLoading = false
    }

    val className = remember(teacherProfile, userSession) {
        val cls = teacherProfile?.classesTaught?.firstOrNull { it != "-" && it.isNotBlank() }
            ?: userSession?.className.orEmpty()
        if (cls.isNotBlank()) "Kelas $cls" else "Kelas X-A"
    }

    val homeroomTeacherName = remember(teacherProfile, userSession) {
        val profName = teacherProfile?.fullName.orEmpty()
        val userName = userSession?.name.orEmpty()
        val authName = Firebase.auth.currentUser?.displayName.orEmpty()

        when {
            profName.isNotBlank() -> profName
            userName.isNotBlank() -> userName
            authName.isNotBlank() -> authName
            else -> "Drs. Budi Raharjo"
        }
    }

    val totalStudents = studentList.size
    val topCount = studentList.count { it.status.contains("Terbaik") }
    val midCount = studentList.count { it.status.contains("Menengah") }
    val lowCount = studentList.count { it.status.contains("Perhatian") }

    val classAverage = if (studentList.isNotEmpty()) {
        String.format(Locale.getDefault(), "%.2f", studentList.map { it.averageScore }.average()).replace('.', ',')
    } else {
        "79,20"
    }

    val filteredStudents = remember(studentList, selectedFilter) {
        when (selectedFilter) {
            1 -> studentList.filter { it.status.contains("Terbaik") }
            2 -> studentList.filter { it.status.contains("Menengah") }
            3 -> studentList.filter { it.status.contains("Perhatian") }
            else -> studentList
        }
    }

    val isWali = AccessPolicy.isWaliKelas(userRole) || userRole.contains("WALI", ignoreCase = true)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            title = { Text("Rekapitulasi Rapor & Peringkat", fontWeight = FontWeight.Bold) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                scrolledContainerColor = MaterialTheme.colorScheme.background
            )
        )

        if (!isWali) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Akses Ditolak (Khusus Wali Kelas)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Halaman ini khusus untuk Wali Kelas yang berwenang memantau rekapitulasi nilai siswa di kelas bimbingannya.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "🔒 Rekapitulasi Kelas Wali: $homeroomTeacherName • $className",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFF1C64F2),
                            contentColor = Color.White
                        )
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.School,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = className.uppercase(),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = Color.White
                                    )
                                }
                                TextButton(onClick = onNavigateToStatistik) {
                                    Text("Grafik 📊", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = classAverage,
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = "Rata-Rata Keseluruhan Kelas Wali",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("🏆 Terbaik", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("$topCount", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF166534))
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("📊 Menengah", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("$midCount", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("⚠️ Perhatian", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("$lowCount", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                item {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Filter Kategori Siswa",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("Semua ($totalStudents)", "🏆 Terbaik ($topCount)", "📊 Menengah ($midCount)", "⚠️ Perhatian ($lowCount)").forEachIndexed { idx, label ->
                                FilterChip(
                                    selected = selectedFilter == idx,
                                    onClick = { selectedFilter = idx },
                                    label = { Text(label, fontSize = 10.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                if (isLoading) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                } else {
                    items(filteredStudents) { student ->
                        Card(
                            onClick = { selectedStudentForRapor = student },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(student.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("NIS: ${student.nis} • Kategori: ${student.status}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                Text(
                                    text = String.format(Locale.getDefault(), "%.1f", student.averageScore),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = if (student.averageScore >= 85.0) Color(0xFF166534) else if (student.averageScore >= 70.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )

                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
