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
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Upload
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
                                label = { Text("Mata Pelajaran") },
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
                        Text("Format: NIM, Nama, Tugas, UTS, UAS, Nilai_Akhir, Grade ATAU ID/NIS, Nama, Nilai, JenisNilai", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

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
                            placeholder = { Text("ID/NIS, Nama, Nilai, Jenis") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp),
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
                            loadedFileName = "contoh_valid.csv"
                            csvInputText = """
                            nim,nama,tugas,uts,uas,nilai_akhir,grade
                            2026001,Siswa Contoh 1,85,80,88,84.7,A
                            2026002,Siswa Contoh 2,90,88,92,90.2,A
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
                            nim,nama,tugas,uts,uas,nilai_akhir,grade
                            2026001,Siswa Contoh 1,120,80,88,84.7,A
                            2026002,Siswa Contoh 2,90,-10,92,90.2,SALAH
                            """.trimIndent()
                            statusMessage = "ℹ️ Mode Contoh Demo: Data error hanya untuk simulasi uji pratinjau baris."
                            isError = false
                        },
                        label = { Text("Contoh CSV Error") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Hasil Validasi Baris:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Valid: ${validRows.size} | Salah: ${invalidRows.size}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            items(parseResults) { res ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (res.isValid) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (res.isValid) Icons.Default.CheckCircle else Icons.Default.Error,
                            contentDescription = null,
                            tint = if (res.isValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Baris ${res.lineNumber}: ${res.studentName} (${res.studentId})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("Nilai: ${res.score} | Jenis: ${res.scoreType}", fontSize = 11.sp)
                            if (!res.isValid) {
                                Text(" Error: ${res.errorMessage}", fontSize = 11.sp, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            statusMessage = ""
                            isError = false

                            if (!canUpload) {
                                isError = true
                                statusMessage = "❌ Akses ditolak: Hanya Guru Mapel bersangkutan yang dapat mengunggah file nilai."
                                return@Button
                            }

                            if (sumberData == CsvSourceType.DEMO) {
                                isError = true
                                statusMessage = "ℹ️ Data CONTOH hanya untuk simulasi. Silakan pilih berkas CSV fisik HP untuk memproses unggah nilai."
                                return@Button
                            }

                            if (validRows.isEmpty()) {
                                isError = true
                                statusMessage = "❌ Tidak ada baris CSV yang valid untuk diunggah."
                                return@Button
                            }

                            if (selectedClass == null || selectedSubject == null || selectedPeriode == null || selectedKompetensi == null) {
                                isError = true
                                statusMessage = "❌ Lengkapi parameter target penilaian terlebih dahulu"
                                return@Button
                            }

                            val targetClass = selectedClass!!
                            val targetSubject = selectedSubject!!
                            val targetPeriode = selectedPeriode!!
                            val targetKompetensi = selectedKompetensi!!

                            coroutineScope.launch {
                                val hasExisting = ScoreRepository.hasExistingScoresForCombination(
                                    classId = targetClass.id,
                                    subjectId = targetSubject.id,
                                    periodId = targetPeriode.id,
                                    competenceId = targetKompetensi.id
                                )

                                val performSave = suspend {
                                    val scoresToSave = validRows.map { row ->
                                        Score(
                                            studentId = row.studentId,
                                            nis = row.studentId,
                                            studentName = row.studentName,
                                            teacherId = userId,
                                            subjectId = targetSubject.id,
                                            classId = targetClass.id,
                                            competenceId = targetKompetensi.id,
                                            periodId = targetPeriode.id,
                                            scoreType = row.scoreType,
                                            scoreValue = row.score,
                                            tugas = row.tugas,
                                            uts = row.uts,
                                            uas = row.uas,
                                            nilaiAkhir = row.nilaiAkhir,
                                            grade = row.grade,
                                            rowIndex = row.rowIndex
                                        )
                                    }

                                    val res = ScoreRepository.saveScoresBatch(userRole, userId, assignedTeacherId, scoresToSave)
                                    if (res.isSuccess) {
                                        val count = res.getOrNull() ?: 0
                                        statusMessage = "✅ ${parseResults.size} baris dibaca, $count berhasil disimpan, ${invalidRows.size} error"
                                    } else {
                                        isError = true
                                        statusMessage = "❌ ${res.exceptionOrNull()?.message}"
                                    }
                                }

                                if (hasExisting) {
                                    statusMessage = "Data nilai sebelumnya untuk kelas dan mapel ini akan diganti dengan isi file baru. Lanjutkan?"
                                    isError = false
                                    performSave()
                                } else {
                                    performSave()
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(25.dp),
                        enabled = validRows.isNotEmpty() && canUpload && sumberData == CsvSourceType.FILE
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Proses & Unggah Baris Valid (${validRows.size})", fontWeight = FontWeight.Bold)
                    }

                    if (sumberData == CsvSourceType.DEMO) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "(Tombol unggah hanya aktif untuk berkas CSV fisik)",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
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
