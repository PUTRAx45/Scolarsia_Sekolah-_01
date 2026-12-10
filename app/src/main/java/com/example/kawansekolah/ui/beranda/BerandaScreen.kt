package com.example.kawansekolah.ui.beranda

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Class
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.kawansekolah.data.model.Subject
import com.example.kawansekolah.data.model.Task
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.data.repository.ScoreRepository
import com.example.kawansekolah.ui.components.EmptyStateView
import com.example.kawansekolah.ui.components.SectionHeader
import com.example.kawansekolah.ui.components.TopBarArea
import com.example.kawansekolah.ui.theme.ColorWhite
import com.example.kawansekolah.ui.theme.PrimaryBlue

@Composable
fun BerandaScreen(
    navController: NavController,
    userName: String = "Pengguna",
    userRole: UserRole = UserRole.SISWA,
    subjects: List<Subject> = emptyList(),
    tasks: List<Task> = emptyList(),
    unreadCount: Int = 0,
    isViewAsMode: Boolean = false,
    viewAsRoleName: String = "",
    onBackToAdminClick: () -> Unit = {},
    onNotificationClick: () -> Unit = {},
    onToggleTask: (Int) -> Unit = {},
    onSelectSubject: (Subject) -> Unit = {}
) {
    val scoresState by ScoreRepository.scoresState.collectAsState()
    val evaluatedCount = scoresState.map { it.studentId }.distinct().size
    val totalCount = evaluatedCount
    val hasUploadedScores = scoresState.isNotEmpty()

    val progressRatio = if (hasUploadedScores && totalCount > 0) {
        (evaluatedCount.toFloat() / totalCount).coerceIn(0f, 1f)
    } else {
        0f
    }
    val percentageStr = if (hasUploadedScores) "${(progressRatio * 100).toInt()}%" else "0%"
    val mainProgressText = if (hasUploadedScores) "$evaluatedCount / $totalCount siswa sudah dinilai" else "Belum ada file nilai diunggah"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopBarArea(
            userName = userName,
            unreadCount = unreadCount,
            isViewAsMode = isViewAsMode,
            viewAsRoleName = viewAsRoleName,
            onBackToAdminClick = onBackToAdminClick,
            onNotificationClick = onNotificationClick
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 90.dp, start = 16.dp, end = 16.dp, top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (userRole) {
                UserRole.GURU -> {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = PrimaryBlue)
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "PROGRES PENILAIAN",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ColorWhite.copy(alpha = 0.85f)
                                    )

                                    Surface(
                                        shape = CircleShape,
                                        color = ColorWhite.copy(alpha = 0.2f)
                                    ) {
                                        Text(
                                            text = percentageStr,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ColorWhite,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = mainProgressText,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ColorWhite
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                LinearProgressIndicator(
                                    progress = { progressRatio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = ColorWhite,
                                    trackColor = ColorWhite.copy(alpha = 0.25f)
                                )
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = { navController.navigate("guru_input") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                        ) {
                            Icon(Icons.Default.Class, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Kelola Penilaian Kelas", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (!hasUploadedScores) {
                        item {
                            EmptyStateView(
                                title = "Belum ada data nilai",
                                description = "Gunakan tombol Kelola Penilaian Kelas atau Unggah CSV untuk mulai menginput nilai siswa."
                            )
                        }
                    } else {
                        item {
                            SectionHeader(title = "Daftar Siswa Dinilai Terakhir", onSeeAllClick = { navController.navigate("guru_input") })
                        }

                        val sortedScores = scoresState.sortedBy { if (it.rowIndex > 0) it.rowIndex else 9999 }
                        items(sortedScores) { score ->
                            val typeLabel = if (score.scoreType == "REKAP_NILAI") "Rekap Nilai" else score.scoreType
                            val displayScore = if (score.nilaiAkhir > 0) score.nilaiAkhir else score.scoreValue
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(score.studentName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("NIS: ${score.studentId} • $typeLabel", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        text = "$displayScore",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                UserRole.WALI_KELAS -> {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = PrimaryBlue)
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text(
                                    text = "REKAPITULASI KELAS X-A",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ColorWhite.copy(alpha = 0.85f)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = if (hasUploadedScores) "Rata-Rata Kelas: ${String.format("%.2f", scoresState.map { if (it.nilaiAkhir > 0) it.nilaiAkhir else it.scoreValue }.average()).replace('.', ',')}" else "Belum ada nilai diunggah",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ColorWhite
                                )
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = { navController.navigate("rekap_wali") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                        ) {
                            Text("Buka Rekap Rapor & Peringkat Siswa", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                UserRole.ORANG_TUA -> {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = PrimaryBlue)
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text(
                                    text = "PERKEMBANGAN NILAI ANAK",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ColorWhite.copy(alpha = 0.85f)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = if (hasUploadedScores) String.format("%.2f", scoresState.map { if (it.nilaiAkhir > 0) it.nilaiAkhir else it.scoreValue }.average()).replace('.', ',') else "Nilai belum diunggah oleh guru",
                                    fontSize = if (hasUploadedScores) 32.sp else 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ColorWhite
                                )
                                if (hasUploadedScores) {
                                    Text(
                                        text = "SMA Kelas X-A",
                                        fontSize = 12.sp,
                                        color = ColorWhite.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = { navController.navigate("nilai") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                        ) {
                            Icon(Icons.Default.Assessment, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Lihat Nilai Lengkap Anak", fontWeight = FontWeight.Bold)
                        }
                    }

                    item {
                        OutlinedButton(
                            onClick = { navController.navigate("ai") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = PrimaryBlue)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Tanyakan Ke AI Analytics Orang Tua", fontWeight = FontWeight.Bold, color = PrimaryBlue)
                        }
                    }

                    item {
                        SectionHeader(title = "Mata Pelajaran Anak")
                    }

                    items(subjects) { subject ->
                        Card(
                            onClick = { onSelectSubject(subject) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(subject.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("Kategori: ${subject.category}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("${subject.modulesCount} modul", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryBlue)
                            }
                        }
                    }
                }

                else -> {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = PrimaryBlue)
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text(
                                    text = "RATA-RATA SEMESTER",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ColorWhite.copy(alpha = 0.85f)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = if (hasUploadedScores) String.format("%.2f", scoresState.map { if (it.nilaiAkhir > 0) it.nilaiAkhir else it.scoreValue }.average()).replace('.', ',') else "Nilai belum diunggah oleh guru",
                                    fontSize = if (hasUploadedScores) 32.sp else 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ColorWhite
                                )
                            }
                        }
                    }

                    item {
                        SectionHeader(title = "Mata Pelajaran")
                    }

                    items(subjects) { subject ->
                        Card(
                            onClick = { onSelectSubject(subject) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(subject.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("Kategori: ${subject.category}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("${subject.modulesCount} modul", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryBlue)
                            }
                        }
                    }

                    item {
                        SectionHeader(title = "Tugas Mendatang")
                    }

                    items(tasks) { task ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = task.isChecked,
                                    onCheckedChange = { onToggleTask(task.id) }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(task.title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text("${task.subject} • Tenggat: ${task.deadline}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
