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
    val totalCount = if (evaluatedCount > 0) evaluatedCount else 15
    val progressRatio = (evaluatedCount.toFloat() / totalCount).coerceIn(0f, 1f)
    val percentageStr = "${(progressRatio * 100).toInt()}%"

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
                                    text = "$evaluatedCount / $totalCount siswa sudah dinilai",
                                    fontSize = 22.sp,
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

                    if (scoresState.isEmpty()) {
                        item {
                            EmptyStateView(
                                title = "Belum ada data nilai",
                                description = "Gunakan tombol Kelola Penilaian Kelas atau Unggah CSV untuk mulai menginput nilai siswa."
                            )
                        }
                    } else {
                        item {
                            SectionHeader(title = "Daftar Siswa Dinilai Terakhir")
                        }

                        items(scoresState.take(5)) { score ->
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
                                        Text("NIS: ${score.studentId} • ${score.scoreType}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        text = "${score.scoreValue}",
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
                                    text = "REKAPITULASI KELAS 9-A",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ColorWhite.copy(alpha = 0.85f)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Rata-Rata Kelas: 79,20",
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
                                    text = "PERKEMBANGAN NILAI ANAK (Andi Pratama)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ColorWhite.copy(alpha = 0.85f)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "85,67",
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ColorWhite
                                )
                                Text(
                                    text = "SMP Kelas 9-A • Peringkat 3 dari 32 siswa",
                                    fontSize = 12.sp,
                                    color = ColorWhite.copy(alpha = 0.9f)
                                )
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
                                    text = "85,67",
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ColorWhite
                                )
                                Text(
                                    text = "Peringkat 3 dari 32 siswa",
                                    fontSize = 12.sp,
                                    color = ColorWhite.copy(alpha = 0.9f)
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
