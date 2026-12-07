package com.example.kawansekolah.ui.feature_wali

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kawansekolah.data.model.TeacherProfile
import com.example.kawansekolah.data.model.User
import com.example.kawansekolah.data.repository.AcademicRepository
import com.example.kawansekolah.data.repository.AuthRepository
import com.example.kawansekolah.data.repository.ScoreRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

data class StudentSummaryItem(
    val studentId: String,
    val name: String,
    val nis: String,
    val averageScore: Double,
    val status: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RekapNilaiScreen(
    userRole: String = "WALI_KELAS",
    userId: String = "",
    onNavigateToStatistik: () -> Unit = {},
    onBack: () -> Unit = {}
) {
    var userSession by remember { mutableStateOf<User?>(null) }
    var teacherProfile by remember { mutableStateOf<TeacherProfile?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    var studentList by remember { mutableStateOf<List<StudentSummaryItem>>(emptyList()) }
    var selectedFilter by remember { mutableIntStateOf(0) }

    val scoresState by ScoreRepository.scoresState.collectAsState()

    LaunchedEffect(userId, scoresState) {
        isLoading = true
        val uid = if (userId.isNotBlank()) userId else AuthRepository.getCurrentUserUid() ?: Firebase.auth.currentUser?.uid
        if (uid != null) {
            userSession = AuthRepository.getUserProfile(uid)
            teacherProfile = AcademicRepository.getTeacherProfile(uid)
        }

        if (scoresState.isNotEmpty()) {
            val studentMap = scoresState.groupBy { it.studentId }
            studentList = studentMap.map { (stdId, scores) ->
                val avg = scores.map { it.scoreValue }.average()
                val stdName = scores.firstOrNull()?.studentName?.ifBlank { "Siswa $stdId" } ?: "Siswa $stdId"
                val stdNis = scores.firstOrNull()?.nis?.ifBlank { stdId } ?: stdId
                val statusStr = when {
                    avg >= 85.0 -> "🏆 Terbaik"
                    avg >= 70.0 -> "📊 Menengah"
                    else -> "⚠️ Perhatian"
                }
                StudentSummaryItem(stdId, stdName, stdNis, Math.round(avg * 10) / 10.0, statusStr)
            }.sortedByDescending { it.averageScore }
        } else {
            studentList = emptyList()
        }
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
            else -> "Nining Suriyem, M.Pd."
        }
    }

    val totalStudents = studentList.size
    val topCount = studentList.count { it.status.contains("Terbaik") }
    val midCount = studentList.count { it.status.contains("Menengah") }
    val lowCount = studentList.count { it.status.contains("Perhatian") }

    val filteredStudents = remember(studentList, selectedFilter) {
        when (selectedFilter) {
            1 -> studentList.filter { it.status.contains("Terbaik") }
            2 -> studentList.filter { it.status.contains("Menengah") }
            3 -> studentList.filter { it.status.contains("Perhatian") }
            else -> studentList
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        TopAppBar(
            title = { Text("Rekapitulasi $className", fontWeight = FontWeight.Bold) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                }
            },
            actions = {
                IconButton(onClick = onNavigateToStatistik) {
                    Icon(Icons.Default.BarChart, contentDescription = "Analisis Statistik")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                scrolledContainerColor = MaterialTheme.colorScheme.background
            )
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF0F172A),
                        contentColor = Color.White
                    )
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = className,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "Wali Kelas: $homeroomTeacherName",
                                    fontSize = 12.sp,
                                    color = Color(0xFF94A3B8),
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1E293B))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "$totalStudents Siswa",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF38BDF8)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatSummaryChip(title = "Terbaik", count = topCount, badgeColor = Color(0xFF065F46), textColor = Color(0xFF34D399))
                            StatSummaryChip(title = "Menengah", count = midCount, badgeColor = Color(0xFF1E3A8A), textColor = Color(0xFF60A5FA))
                            StatSummaryChip(title = "Perhatian", count = lowCount, badgeColor = Color(0xFF881337), textColor = Color(0xFFF87171))
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val filterLabels = listOf("Semua ($totalStudents)", "Terbaik ($topCount)", "Menengah ($midCount)", "Perhatian ($lowCount)")
                    filterLabels.forEachIndexed { index, label ->
                        FilterChip(
                            selected = selectedFilter == index,
                            onClick = { selectedFilter = index },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }
            }

            if (filteredStudents.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "📂 Belum ada data nilai terdaftar",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Data rekapitulasi siswa kelas bimbingan akan tampil otomatis setelah Guru Mapel mengunggah file CSV nilai.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredStudents) { student ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = student.name.take(2).uppercase(),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column {
                                    Text(
                                        text = student.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "NIS: ${student.nis}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = String.format(java.util.Locale.getDefault(), "%.1f", student.averageScore),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = student.status,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatSummaryChip(
    title: String,
    count: Int,
    badgeColor: Color,
    textColor: Color
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = badgeColor.copy(alpha = 0.6f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.9f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "$count",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        }
    }
}
