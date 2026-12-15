package com.example.kawansekolah.ui.feature_nilai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kawansekolah.data.model.Kelas
import com.example.kawansekolah.data.model.Kompetensi
import com.example.kawansekolah.data.model.Periode
import com.example.kawansekolah.data.model.Score
import com.example.kawansekolah.data.model.SubjectEntity
import com.example.kawansekolah.data.repository.ScoreRepository
import com.example.kawansekolah.domain.AccessPolicy
import com.example.kawansekolah.domain.ScoreValidator
import kotlinx.coroutines.launch
import java.io.IOException

enum class CsvSourceType {
    DEMO,
    FILE
}

private fun getFileNameFromUri(context: Context, uri: Uri): String? {
    return try {
        var name: String? = null
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex != -1 && cursor.moveToFirst()) {
                    name = cursor.getString(nameIndex)
                }
            }
        }
        name ?: uri.path?.substringAfterLast('/')
    } catch (_: Exception) {
        null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnggahCsvScreen(
    userRole: String,
    userId: String,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val kelasList = remember { ScoreRepository.getKelasList() }
    val subjectsList = remember { ScoreRepository.getSubjectsList() }
    val periodeList = remember { ScoreRepository.getPeriodeList() }

    var selectedClass by remember { mutableStateOf<Kelas?>(kelasList.firstOrNull()) }
    var selectedSubject by remember { mutableStateOf<SubjectEntity?>(subjectsList.firstOrNull()) }
    var selectedPeriode by remember { mutableStateOf<Periode?>(periodeList.firstOrNull()) }

    val kompetensiList = remember(selectedSubject?.id) { ScoreRepository.getKompetensiList(selectedSubject?.id ?: "") }
    var selectedKompetensi by remember { mutableStateOf<Kompetensi?>(kompetensiList.firstOrNull()) }

    var expandedClass by remember { mutableStateOf(false) }
    var expandedSubject by remember { mutableStateOf(false) }
    var expandedPeriode by remember { mutableStateOf(false) }
    var expandedKompetensi by remember { mutableStateOf(false) }

    val assignedTeacherId = selectedSubject?.teacherId ?: ""
    val canUpload = AccessPolicy.canUploadCsv(userRole, userId, assignedTeacherId)

    var csvInputText by remember { mutableStateOf("") }
    var sumberData by remember { mutableStateOf(CsvSourceType.DEMO) }
    var loadedFileName by remember { mutableStateOf("") }

    var statusMessage by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    val csvPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult

        try {
            val name = getFileNameFromUri(context, uri) ?: "berkas_nilai.csv"
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val cleanText = text.replace("\uFEFF", "").replace("\uFFFE", "").replace("\r", "")
                csvInputText = cleanText
                sumberData = CsvSourceType.FILE
                loadedFileName = name
                statusMessage = "✅ Berkas CSV '$name' berhasil dibaca."
                isError = false
            } ?: run {
                statusMessage = "❌ Aliran berkas dari penyimpan HP tidak dapat dibuka."
                isError = true
            }
        } catch (_: OutOfMemoryError) {
            statusMessage = "❌ Ukuran berkas CSV terlalu besar."
            isError = true
        } catch (e: SecurityException) {
            statusMessage = "❌ Izin membaca berkas ditolak: ${e.message}"
            isError = true
        } catch (e: IOException) {
            statusMessage = "❌ Gagal membaca isi berkas CSV: ${e.message}"
            isError = true
        } catch (e: Exception) {
            statusMessage = "❌ Gagal memproses berkas CSV: ${e.message}"
            isError = true
        }
    }

    val previousAverages = remember { mutableStateMapOf<String, Double>() }

    LaunchedEffect(selectedClass?.id, selectedPeriode?.id) {
        val targetClassId = selectedClass?.id ?: "kelas_xa"
        val targetPeriodId = selectedPeriode?.id ?: "periode_ganjil"
        subjectsList.forEach { subj ->
            val prev = ScoreRepository.getPreviousAverage(targetClassId, targetPeriodId, subj.id)
            if (prev != null) {
                previousAverages[subj.id] = prev
            }
        }
    }

    val summaryResult = remember(csvInputText, selectedClass?.id, selectedPeriode?.id, selectedSubject?.id, selectedKompetensi?.id) {
        if (csvInputText.isNotBlank()) {
            ScoreValidator.processCsvSummary(
                csvContent = csvInputText,
                assignedSubjects = subjectsList,
                previousAverages = previousAverages,
                defaultSubject = selectedSubject,
                classId = selectedClass?.id ?: "kelas_xa",
                periodId = selectedPeriode?.id ?: "periode_ganjil",
                teacherId = userId,
                competenceId = selectedKompetensi?.id ?: "komp_1"
            )
        } else {
            null
        }
    }

    val parseResults = remember(csvInputText) {
        ScoreValidator.validateCsvContent(csvInputText)
    }

    val validRows = parseResults.filter { it.isValid }
    val invalidRows = parseResults.filter { !it.isValid }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        TopAppBar(
            title = { Text("Unggah Nilai via CSV", fontWeight = FontWeight.Bold) },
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

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!canUpload) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "⚠️ Akses Ditolak: Hanya Guru Mapel bersangkutan yang dapat mengunggah file nilai.",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = onBack,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Kembali ke Beranda")
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Parameter Target Penilaian", fontWeight = FontWeight.Bold, fontSize = 14.sp)

                        ExposedDropdownMenuBox(
                            expanded = expandedClass,
                            onExpandedChange = { expandedClass = !expandedClass }
                        ) {
                            OutlinedTextField(
                                value = selectedClass?.name ?: "",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Kelas Target") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedClass) },
                                modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            ExposedDropdownMenu(
                                expanded = expandedClass,
                                onDismissRequest = { expandedClass = false }
                            ) {
                                kelasList.forEach { item ->
                                    DropdownMenuItem(
                                        text = { Text(item.name) },
                                        onClick = {
                                            selectedClass = item
                                            expandedClass = false
                                        }
                                    )
                                }
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = expandedSubject,
                            onExpandedChange = { expandedSubject = !expandedSubject }
                        ) {
                            OutlinedTextField(
                                value = selectedSubject?.name ?: "",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Mata Pelajaran (Default jika CSV tanpa kolom Mapel)") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedSubject) },
                                modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            ExposedDropdownMenu(
                                expanded = expandedSubject,
                                onDismissRequest = { expandedSubject = false }
                            ) {
                                subjectsList.forEach { item ->
                                    DropdownMenuItem(
                                        text = { Text(item.name) },
                                        onClick = {
                                            selectedSubject = item
                                            expandedSubject = false
                                        }
                                    )
                                }
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = expandedPeriode,
                            onExpandedChange = { expandedPeriode = !expandedPeriode }
                        ) {
                            OutlinedTextField(
                                value = selectedPeriode?.name ?: "",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Periode / Semester") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedPeriode) },
                                modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            ExposedDropdownMenu(
                                expanded = expandedPeriode,
                                onDismissRequest = { expandedPeriode = false }
                            ) {
                                periodeList.forEach { item ->
                                    DropdownMenuItem(
                                        text = { Text(item.name) },
                                        onClick = {
                                            selectedPeriode = item
                                            expandedPeriode = false
                                        }
                                    )
                                }
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = expandedKompetensi,
                            onExpandedChange = { expandedKompetensi = !expandedKompetensi }
                        ) {
                            OutlinedTextField(
                                value = if (selectedKompetensi != null) "${selectedKompetensi!!.code} - ${selectedKompetensi!!.name}" else "",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Kompetensi Dasar") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedKompetensi) },
                                modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            ExposedDropdownMenu(
                                expanded = expandedKompetensi,
                                onDismissRequest = { expandedKompetensi = false }
                            ) {
                                kompetensiList.forEach { item ->
                                    DropdownMenuItem(
                                        text = { Text("${item.code} - ${item.name}") },
                                        onClick = {
                                            selectedKompetensi = item
                                            expandedKompetensi = false
                                        }
                                    )
                                }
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
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Pilih Berkas CSV / Tempel Teks Nilai:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Format: NIM, Nama, Mapel, Tugas, UTS, UAS, Nilai_Akhir, Grade, Sikap, Karakter", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        OutlinedButton(
                            onClick = {
                                try {
                                    csvPickerLauncher.launch(
                                        arrayOf("text/csv", "text/comma-separated-values", "application/csv", "application/vnd.ms-excel", "text/plain", "*/*")
                                    )
                                } catch (e: Exception) {
                                    statusMessage = "❌ Gagal membuka pemilih berkas HP: ${e.message}"
                                    isError = true
                                }
                            },
                            enabled = canUpload,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pilih File .CSV", fontWeight = FontWeight.Bold)
                        }

                        if (sumberData == CsvSourceType.FILE && loadedFileName.isNotBlank()) {
                            Text(
                                text = "📄 Berkas Terpilih: $loadedFileName",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        OutlinedTextField(
                            value = csvInputText,
                            onValueChange = {
                                csvInputText = it
                                sumberData = CsvSourceType.FILE
                                loadedFileName = "Teks Tempel Manual"
                            },
                            placeholder = { Text("NIM, Nama, Mapel, Tugas, UTS, UAS, Sikap, Karakter") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AssistChip(
                        onClick = {
                            sumberData = CsvSourceType.DEMO
                            loadedFileName = "contoh_valid_multimapel.csv"
                            csvInputText = """
                            nim,nama,mapel,tugas,uts,uas,sikap,karakter
                            2026001,Siswa Contoh 1,Matematika,85,80,88,90,85
                            2026001,Siswa Contoh 1,Bahasa Indonesia,90,85,88,90,85
                            2026002,Siswa Contoh 2,Matematika,90,88,92,85,88
                            """.trimIndent()
                            statusMessage = "ℹ️ Mode Contoh Demo: Data valid hanya untuk simulasi uji pratinjau baris."
                            isError = false
                        },
                        label = { Text("Contoh CSV Valid") },
                        modifier = Modifier.weight(1f)
                    )

                    AssistChip(
                        onClick = {
                            sumberData = CsvSourceType.DEMO
                            loadedFileName = "contoh_error.csv"
                            csvInputText = """
                            nim,nama,mapel,tugas,uts,uas,sikap,karakter
                            2026001,Siswa Contoh 1,Matematika,120,80,88,90,85
                            2026002,Siswa Contoh 2,IPA,-10,88,92,85,88
                            """.trimIndent()
                            statusMessage = "ℹ️ Mode Contoh Demo: Data error hanya untuk simulasi uji pratinjau baris."
                            isError = false
                        },
                        label = { Text("Contoh CSV Error") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // PANEL RINGKASAN SEBELUM SIMPAN (REQUIRED COMPONENT)
            if (summaryResult != null && csvInputText.isNotBlank()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "📊 Ringkasan Sebelum Simpan",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Jumlah Baris: ${summaryResult.totalRows} (Valid: ${summaryResult.validRowCount})", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("Siswa Unik: ${summaryResult.uniqueStudentCount}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                            Text("Mata Pelajaran Terbaca:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            if (summaryResult.parsedSubjects.isEmpty()) {
                                Text("- Tidak ada mata pelajaran valid terbaca", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                summaryResult.parsedSubjects.forEach { stat ->
                                    val trendStr = if (stat.trend != null) {
                                        if (stat.trend >= 0) " (+${stat.trend})" else " (${stat.trend})"
                                    } else ""

                                    Text(
                                        text = "• ${stat.subjectName} (${stat.studentCount} siswa) — Rata: ${stat.averageScore}$trendStr | Max: ${stat.highestScore} (${stat.highestStudentName}) | Min: ${stat.lowestScore} (${stat.lowestStudentName})",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            if (summaryResult.skippedSubjects.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "⚠️ Mapel Dilewati: ${summaryResult.skippedSubjects.joinToString(", ")}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (summaryResult.errors.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text("❌ Error (${summaryResult.errors.size} baris):", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                                summaryResult.errors.take(3).forEach { err ->
                                    Text("• $err", fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
                                }
                            }

                            if (summaryResult.warnings.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text("⚠️ Peringatan (${summaryResult.warnings.size}):", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = MaterialTheme.colorScheme.tertiary)
                                summaryResult.warnings.forEach { warn ->
                                    Text("• $warn", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }

                            Text(
                                text = summaryResult.limitationMessage,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        csvInputText = ""
                                        statusMessage = "Dibatalkan oleh pengguna."
                                        isError = false
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Batal")
                                }

                                Button(
                                    onClick = {
                                        if (!canUpload) {
                                            isError = true
                                            statusMessage = "❌ Akses ditolak: Hanya Guru Mapel bersangkutan yang dapat mengunggah file nilai."
                                            return@Button
                                        }

                                        if (summaryResult.validScores.isEmpty()) {
                                            isError = true
                                            statusMessage = "❌ Tidak ada baris CSV yang valid untuk disimpan."
                                            return@Button
                                        }

                                        val targetClass = selectedClass ?: kelasList.first()
                                        val targetPeriode = selectedPeriode ?: periodeList.first()
                                        val targetKompetensi = selectedKompetensi ?: kompetensiList.first()

                                        isSaving = true
                                        coroutineScope.launch {
                                            val res = ScoreRepository.saveScoresBatchMultiSubject(
                                                userRole = userRole,
                                                userId = userId,
                                                classId = targetClass.id,
                                                periodId = targetPeriode.id,
                                                competenceId = targetKompetensi.id,
                                                scores = summaryResult.validScores,
                                                studentPerilaku = summaryResult.studentPerilaku
                                            )
                                            isSaving = false
                                            if (res.isSuccess) {
                                                val count = res.getOrNull() ?: 0
                                                statusMessage = "✅ Berhasil menyimpan $count data nilai ke database!"
                                                isError = false
                                                csvInputText = ""
                                            } else {
                                                isError = true
                                                statusMessage = "❌ ${res.exceptionOrNull()?.message}"
                                            }
                                        }
                                    },
                                    enabled = summaryResult.validScores.isNotEmpty() && canUpload && !isSaving,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isSaving) "Menyimpan..." else "Simpan (${summaryResult.validScores.size})")
                                }
                            }
                        }
                    }
                }
            }

            if (statusMessage.isNotBlank()) {
                item {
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
            }
        }
    }
}
