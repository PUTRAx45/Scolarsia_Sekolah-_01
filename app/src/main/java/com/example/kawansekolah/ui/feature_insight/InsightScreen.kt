package com.example.kawansekolah.ui.feature_insight

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kawansekolah.data.model.AiInsight
import com.example.kawansekolah.data.repository.InsightRepository
import com.example.kawansekolah.data.repository.ScoreRepository
import com.example.kawansekolah.domain.AccessPolicy
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightScreen(
    userRole: String,
    userId: String
) {
    val coroutineScope = rememberCoroutineScope()

    var aiInsight by remember { mutableStateOf<AiInsight?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val isWali = AccessPolicy.isWaliKelas(userRole)

    var selectedSubjectId by remember { mutableStateOf("SEMUA") }
    var selectedSubjectName by remember { mutableStateOf("Semua Mapel") }

    fun fetchInsightData() {
        if (isWali) {
            isLoading = false
            errorMessage = "Akses Ditolak: Halaman AI Auto-Insight tidak tersedia untuk Wali Kelas. Silakan manfaatkan menu Rekap Kelas."
            return
        }

        coroutineScope.launch {
            isLoading = true
            errorMessage = null

            val selectedClass = ScoreRepository.getKelasList().firstOrNull() ?: com.example.kawansekolah.data.model.Kelas("kelas_xa", "Kelas X-A", "wali_01", "SMA", 10)
            val penugasan = ScoreRepository.getPenugasanForTeacher(userId)
            val assignedTeacherId = penugasan?.teacherId ?: userId

            val scores = if (selectedSubjectId == "SEMUA") {
                ScoreRepository.getScoresForClass(userRole, userId, selectedClass.id, selectedClass.homeroomTeacherId)
            } else {
                ScoreRepository.getScoresForClassAndSubject(userRole, userId, selectedClass.id, selectedSubjectId, selectedClass.homeroomTeacherId, assignedTeacherId)
            }

            if (scores.isEmpty()) {
                isLoading = false
                aiInsight = null
                errorMessage = "Belum ada data nilai yang diunggah oleh guru. Silakan unggah nilai terlebih dahulu untuk melihat AI Auto-Insight."
                return@launch
            }

            val res = InsightRepository.generateClassInsight(
                userRole = userRole,
                userId = userId,
                classHomeroomTeacherId = selectedClass.homeroomTeacherId,
                assignedTeacherId = assignedTeacherId,
                studentId = userId,
                classId = selectedClass.id,
                subjectId = selectedSubjectId,
                subjectName = selectedSubjectName,
                scores = scores
            )

            if (res.isSuccess) {
                aiInsight = res.getOrNull()
            } else {
                errorMessage = res.exceptionOrNull()?.message ?: "Gagal memuat rekomendasi AI."
            }
            isLoading = false
        }
    }

    LaunchedEffect(userId, userRole) {
        fetchInsightData()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            title = { Text("AI Auto-Insight Pembelajaran", fontWeight = FontWeight.Bold) },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                scrolledContainerColor = MaterialTheme.colorScheme.background
            )
        )

        if (isWali || userRole.contains("WALI", ignoreCase = true)) {
            com.example.kawansekolah.ui.feature_wali.WaliInsightScreen(
                classAverage = "79,20",
                subjectPerformance = listOf(
                    "Matematika" to 85.5,
                    "IPA Terpadu" to 82.0,
                    "Bahasa Indonesia" to 88.0,
                    "Bahasa Inggris" to 78.0
                ),
                studentsNeedingAttention = listOf(
                    "🏆 Terbaik: Ahmad Budi (92.5) & Siti Rahma (88.0)",
                    "📊 Menengah: Budi Pratama (78.5) & Dewi Lestari (75.0)",
                    "⚠️ Perhatian: Eko Saputra (62.0 - Perlu pendampingan remedial)"
                ),
                onRefresh = { fetchInsightData() }
            )
            return
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Rekomendasi Otomatis AI Analytics Guru", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
                }

                if (isLoading) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator()
                                Spacer(modifier = Modifier.height(12.dp))
                                Text("Menghubungi AI Analytics...", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else if (errorMessage != null) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "⚠️ Kendala Layanan AI Analytics",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = errorMessage ?: "Terjadi kesalahan.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.height(16.dp))

                                Button(
                                    onClick = { fetchInsightData() },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Coba Lagi")
                                }
                            }
                        }
                    }
                } else if (aiInsight != null) {
                    val ins = aiInsight!!

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Card(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFDCFCE7))
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("🏆 Nilai Tertinggi", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF166534))
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(ins.highestStudentName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF166534))
                                    Text("Skor: ${String.format(Locale.getDefault(), "%.1f", ins.highestScore)}", fontSize = 12.sp, color = Color(0xFF166534))
                                }
                            }

                            Card(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFFEE2E2))
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("⚠️ Nilai Terendah", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF991B1B))
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(ins.lowestStudentName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF991B1B))
                                    Text("Skor: ${String.format(Locale.getDefault(), "%.1f", ins.lowestScore)}", fontSize = 12.sp, color = Color(0xFF991B1B))
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text("Data Dasar Pembelajaran", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("Rata-Rata Kelas", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(String.format(Locale.getDefault(), "%.1f", ins.averageScore), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("Terendah", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(String.format(Locale.getDefault(), "%.1f", ins.lowestScore), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("Tertinggi", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(String.format(Locale.getDefault(), "%.1f", ins.highestScore), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text("Hasil Analisis & Rekomendasi AI:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = ins.recommendation,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
