package com.example.kawansekolah.ui.feature_nilai

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kawansekolah.data.model.Kelas
import com.example.kawansekolah.data.model.Kompetensi
import com.example.kawansekolah.data.model.Periode
import com.example.kawansekolah.data.model.Score
import com.example.kawansekolah.data.model.Student
import com.example.kawansekolah.data.model.SubjectEntity
import com.example.kawansekolah.data.repository.ScoreRepository
import com.example.kawansekolah.domain.AccessPolicy
import com.example.kawansekolah.domain.ScoreValidator
import kotlinx.coroutines.launch

enum class HomeroomCheckState { CHECKING, HAS_HOMEROOM, NO_HOMEROOM }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InputNilaiScreen(
    userRole: String,
    userId: String,
    onNavigateToCsvUpload: () -> Unit = {},
    onBack: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()

    val kelasList = remember { ScoreRepository.getKelasList() }
    val periodeList = remember { ScoreRepository.getPeriodeList() }

    val MASTER_SUBJECTS_LIST = remember {
        listOf(
            SubjectEntity("subj_matematika_10", "guru_01", "Matematika", "SMA", 10),
            SubjectEntity("subj_bindo_10", "guru_01", "Bahasa Indonesia", "SMA", 10),
            SubjectEntity("subj_fisika", "guru_01", "Fisika", "SMA", 10),
            SubjectEntity("subj_kimia", "guru_01", "Kimia", "SMA", 10),
            SubjectEntity("subj_biologi", "guru_01", "Biologi", "SMA", 10),
            SubjectEntity("subj_sosiologi", "guru_01", "Sosiologi", "SMA", 10),
            SubjectEntity("subj_ekonomi", "guru_01", "Ekonomi", "SMA", 10),
            SubjectEntity("subj_sejarah", "guru_01", "Sejarah", "SMA", 10),
            SubjectEntity("subj_geografi", "guru_01", "Geografi", "SMA", 10),
            SubjectEntity("subj_agama", "guru_01", "Pendidikan Agama", "SMA", 10),
            SubjectEntity("subj_pancasila", "guru_01", "Pendidikan Pancasila", "SMA", 10),
            SubjectEntity("subj_binggris", "guru_01", "Bahasa Inggris", "SMA", 10),
            SubjectEntity("subj_pjok", "guru_01", "PJOK", "SMA", 10),
            SubjectEntity("subj_informatika", "guru_01", "Informatika", "SMA", 10),
            SubjectEntity("subj_seni_budaya", "guru_01", "Seni Budaya", "SMA", 10)
        )
    }

    val defaultClass = Kelas("kelas_xa", "Kelas X-A", "wali_01", "SMA", 10)
    val defaultSubject = SubjectEntity("subj_matematika_10", "guru_01", "Matematika", "SMA", 10)
    val defaultPeriode = Periode("periode_ganjil", "Semester Ganjil 2026/2027", "Ganjil", "2026/2027")
    val defaultKompetensi = Kompetensi("komp_1", "subj_matematika_10", "3.1", "Aritmatika & Aljabar")

    var selectedClass by remember { mutableStateOf(kelasList.firstOrNull() ?: defaultClass) }
    var subjectsList by remember { mutableStateOf<List<SubjectEntity>>(emptyList()) }
    var selectedSubject by remember { mutableStateOf(defaultSubject) }
    var selectedPeriode by remember { mutableStateOf(periodeList.firstOrNull() ?: defaultPeriode) }

    LaunchedEffect(userId, selectedClass.id) {
        if (userId.isNotBlank()) {
            val assignedIds = ScoreRepository.getAssignedSubjectIdsForTeacherAndClass(userId, selectedClass.id)
            val teacherPenugasan = ScoreRepository.getPenugasanForTeacher(userId)

            val effectiveSubjectIds = if (assignedIds.isNotEmpty()) {
                assignedIds
            } else if (teacherPenugasan != null && teacherPenugasan.subjectId.isNotBlank()) {
                listOf(teacherPenugasan.subjectId)
            } else {
                emptyList()
            }

            if (effectiveSubjectIds.isEmpty()) {
                subjectsList = emptyList()
            } else {
                val assignedEntities = effectiveSubjectIds.map { id -> SubjectEntity(id = id, name = id) }
                val filtered = MASTER_SUBJECTS_LIST.filter { subj ->
                    ScoreValidator.isSubjectAssignedToTeacher(subj.name, assignedEntities)
                }
                subjectsList = filtered
            }

            if (selectedSubject !in subjectsList && subjectsList.isNotEmpty()) {
                selectedSubject = subjectsList.first()
            }
        }
    }

    val kompetensiList = remember(selectedSubject.id) { ScoreRepository.getKompetensiList(selectedSubject.id) }
    var selectedKompetensi by remember { mutableStateOf(kompetensiList.firstOrNull() ?: defaultKompetensi) }

    var selectedScoreType by remember { mutableStateOf("REKAP_NILAI") }

    var expandedClass by remember { mutableStateOf(false) }
    var expandedSubject by remember { mutableStateOf(false) }
    var expandedPeriode by remember { mutableStateOf(false) }
    var expandedKompetensi by remember { mutableStateOf(false) }

    var currentScores by remember { mutableStateOf<List<Score>>(emptyList()) }
    var students by remember { mutableStateOf<List<Student>>(emptyList()) }

    val tugasInputs = remember { mutableStateMapOf<String, String>() }
    val utsInputs = remember { mutableStateMapOf<String, String>() }
    val uasInputs = remember { mutableStateMapOf<String, String>() }
    val scoreInputs = remember { mutableStateMapOf<String, String>() }
    val sikapInputs = remember { mutableStateMapOf<String, String>() }
    val karakterInputs = remember { mutableStateMapOf<String, String>() }

    var statusMessage by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    var showShareConfirmDialog by remember { mutableStateOf(false) }
    var showUnshareConfirmDialog by remember { mutableStateOf(false) }

    val isHomeroomTeacher = remember(userRole, userId, selectedClass) {
        userRole == "WALI_KELAS" || userRole == "wali_kelas" || selectedClass.homeroomTeacherId == userId || userId == "wali_01"
    }

    var homeroomState by remember { mutableStateOf(HomeroomCheckState.CHECKING) }

    LaunchedEffect(selectedClass.id) {
        homeroomState = HomeroomCheckState.CHECKING
        if (selectedClass.id.isNotBlank()) {
            val hasWali = ScoreRepository.isHomeroomAssignedForClass(selectedClass.id)
            homeroomState = if (hasWali) HomeroomCheckState.HAS_HOMEROOM else HomeroomCheckState.NO_HOMEROOM
        } else {
            homeroomState = HomeroomCheckState.NO_HOMEROOM
        }
    }

    var isPublicationShared by remember { mutableStateOf(false) }

    val assignedTeacherId = selectedSubject.teacherId
    val canInput = isHomeroomTeacher || AccessPolicy.canInputScore(userRole, userId, assignedTeacherId)

    LaunchedEffect(selectedClass.id, selectedSubject.id, selectedPeriode.id, selectedKompetensi.id) {
        isPublicationShared = ScoreRepository.getPublicationStatus(selectedClass.id, selectedPeriode.id)

        val fetchedScores = ScoreRepository.getScoresForClassAndSubject(
            userRole = userRole,
            userId = userId,
            classId = selectedClass.id,
            subjectId = selectedSubject.id,
            classHomeroomTeacherId = selectedClass.homeroomTeacherId,
            assignedTeacherId = assignedTeacherId
        ).filter {
            it.periodId == selectedPeriode.id &&
            (it.competenceId.isBlank() || selectedKompetensi.id.isBlank() || it.competenceId == selectedKompetensi.id)
        }
        currentScores = fetchedScores

        val sortedScores = fetchedScores.sortedBy { if (it.rowIndex > 0) it.rowIndex else 9999 }
        val extractedStudents = sortedScores.map { score ->
            Student(
                id = score.studentId,
                name = score.studentName.ifBlank { "Siswa ${score.studentId}" },
                nis = score.nis.ifBlank { score.studentId },
                classId = score.classId
            )
        }.distinctBy { it.id }

        students = extractedStudents

        tugasInputs.clear()
        utsInputs.clear()
        uasInputs.clear()
        scoreInputs.clear()
        sikapInputs.clear()
        karakterInputs.clear()

        fetchedScores.forEach { score ->
            tugasInputs[score.studentId] = score.tugas.toString()
            utsInputs[score.studentId] = score.uts.toString()
            uasInputs[score.studentId] = score.uas.toString()
            scoreInputs[score.studentId] = score.scoreValue.toString()
            sikapInputs[score.studentId] = score.sikap.toString()
            karakterInputs[score.studentId] = score.karakter.toString()
        }
    }

    LaunchedEffect(selectedScoreType) {
        if (selectedScoreType != "REKAP_NILAI") {
            scoreInputs.clear()
            currentScores.filter { it.scoreType == selectedScoreType }.forEach { score ->
                scoreInputs[score.studentId] = score.scoreValue.toString()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        TopAppBar(
            title = { Text("Input & Kelola Nilai", fontWeight = FontWeight.Bold) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                }
            },
            actions = {
                if (AccessPolicy.canUploadCsv(userRole, userId, assignedTeacherId)) {
                    IconButton(onClick = onNavigateToCsvUpload) {
                        Icon(Icons.Default.UploadFile, contentDescription = "Unggah CSV")
                    }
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
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Parameter Penilaian", fontWeight = FontWeight.Bold, fontSize = 14.sp)

                        ExposedDropdownMenuBox(
                            expanded = expandedClass,
                            onExpandedChange = { expandedClass = !expandedClass }
                        ) {
                            OutlinedTextField(
                                value = selectedClass.name,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Kelas") },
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
                                value = selectedSubject.name,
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
                                value = selectedPeriode.name,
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
                                value = "${selectedKompetensi.code} - ${selectedKompetensi.name}",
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

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = selectedScoreType == "REKAP_NILAI",
                                onClick = { selectedScoreType = "REKAP_NILAI" },
                                label = { Text("Rekap Nilai") }
                            )
                            FilterChip(
                                selected = selectedScoreType == "KUIS_HARIAN",
                                onClick = { selectedScoreType = "KUIS_HARIAN" },
                                label = { Text("Kuis Harian") }
                            )
                            FilterChip(
                                selected = selectedScoreType == "KARAKTER",
                                onClick = { selectedScoreType = "KARAKTER" },
                                label = { Text("Penilaian Karakter") }
                            )
                        }
                    }
                }
            }

            // HOMEROOM TEACHER PUBLICATION CONTROL PANEL (REQUIRED COMPONENT)
            if (isHomeroomTeacher) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "👑 Pintu Gerbang Wali Kelas",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Status Publikasi Rapor: ${if (isPublicationShared) "DIBAGIKAN (Dapat dilihat siswa & orang tua)" else "DRAF (Belum dibagikan)"}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isPublicationShared) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (homeroomState == HomeroomCheckState.NO_HOMEROOM) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Kelas ini belum punya wali kelas",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { showShareConfirmDialog = true },
                                    enabled = (homeroomState == HomeroomCheckState.HAS_HOMEROOM) && !isPublicationShared,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Publish, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Bagikan ke siswa dan orang tua", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }

                                OutlinedButton(
                                    onClick = { showUnshareConfirmDialog = true },
                                    enabled = (homeroomState == HomeroomCheckState.HAS_HOMEROOM) && isPublicationShared,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Tarik kembali", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            if (!canInput) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "⚠️ Akses Ditolak: Anda tidak memiliki wewenang menginput nilai untuk mata pelajaran ini.",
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
            } else if (students.isEmpty()) {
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
                                text = "📂 Belum Ada Data Siswa Terdaftar",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Belum ada data nilai terdaftar untuk ${selectedClass.name} (${selectedSubject.name}). Silakan unggah berkas CSV fisik untuk memuat daftar siswa dan nilai kelas.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = onNavigateToCsvUpload,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Unggah File CSV Nilai", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                items(students) { student ->
                    if (selectedScoreType == "REKAP_NILAI") {
                        val tText = tugasInputs[student.id] ?: "0"
                        val utText = utsInputs[student.id] ?: "0"
                        val uaText = uasInputs[student.id] ?: "0"
                        val sikText = sikapInputs[student.id] ?: "0"
                        val karText = karakterInputs[student.id] ?: "0"

                        val tVal = tText.toDoubleOrNull() ?: 0.0
                        val utVal = utText.toDoubleOrNull() ?: 0.0
                        val uaVal = uaText.toDoubleOrNull() ?: 0.0

                        val akhir = (tVal * 0.3) + (utVal * 0.3) + (uaVal * 0.4)
                        val roundedAkhir = Math.round(akhir * 10.0) / 10.0
                        val calcGrade = when {
                            roundedAkhir >= 85.0 -> "A"
                            roundedAkhir >= 75.0 -> "B"
                            roundedAkhir >= 65.0 -> "C"
                            else -> "D"
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(student.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("NIS: ${student.nis}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "Akhir: $roundedAkhir ($calcGrade)",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = tText,
                                        onValueChange = { tugasInputs[student.id] = it },
                                        label = { Text("Tugas (30%)", fontSize = 10.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = utText,
                                        onValueChange = { utsInputs[student.id] = it },
                                        label = { Text("UTS (30%)", fontSize = 10.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = uaText,
                                        onValueChange = { uasInputs[student.id] = it },
                                        label = { Text("UAS (40%)", fontSize = 10.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                }

                                if (isHomeroomTeacher) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = sikText,
                                            onValueChange = { sikapInputs[student.id] = it },
                                            label = { Text("Sikap", fontSize = 10.sp) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true
                                        )
                                        OutlinedTextField(
                                            value = karText,
                                            onValueChange = { karakterInputs[student.id] = it },
                                            label = { Text("Karakter", fontSize = 10.sp) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        val scoreText = scoreInputs[student.id] ?: ""
                        val (isValid, _) = ScoreValidator.parseScoreInput(scoreText)

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(student.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("NIS: ${student.nis}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                OutlinedTextField(
                                    value = scoreText,
                                    onValueChange = { scoreInputs[student.id] = it },
                                    label = { Text("Nilai (0-100)") },
                                    isError = !isValid && scoreText.isNotBlank(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.width(130.dp),
                                    singleLine = true
                                )
                            }
                        }
                    }
                }

                item {
                    Button(
                        onClick = {
                            statusMessage = ""
                            isError = false
                            val scoresToSave = mutableListOf<Score>()
                            var hasInvalid = false

                            students.forEachIndexed { idx, std ->
                                if (selectedScoreType == "REKAP_NILAI") {
                                    val tVal = tugasInputs[std.id]?.toDoubleOrNull() ?: 0.0
                                    val utVal = utsInputs[std.id]?.toDoubleOrNull() ?: 0.0
                                    val uaVal = uasInputs[std.id]?.toDoubleOrNull() ?: 0.0
                                    val sikVal = sikapInputs[std.id]?.toDoubleOrNull() ?: 0.0
                                    val karVal = karakterInputs[std.id]?.toDoubleOrNull() ?: 0.0

                                    val akhir = (tVal * 0.3) + (utVal * 0.3) + (uaVal * 0.4)
                                    val roundedAkhir = Math.round(akhir * 10.0) / 10.0
                                    val calcGrade = when {
                                        roundedAkhir >= 85.0 -> "A"
                                        roundedAkhir >= 75.0 -> "B"
                                        roundedAkhir >= 65.0 -> "C"
                                        else -> "D"
                                    }

                                    scoresToSave.add(
                                        Score(
                                            studentId = std.id,
                                            studentName = std.name,
                                            nis = std.nis,
                                            teacherId = userId,
                                            subjectId = selectedSubject.id,
                                            classId = selectedClass.id,
                                            competenceId = selectedKompetensi.id,
                                            periodId = selectedPeriode.id,
                                            scoreType = "REKAP_NILAI",
                                            scoreValue = roundedAkhir,
                                            tugas = tVal,
                                            uts = utVal,
                                            uas = uaVal,
                                            nilaiAkhir = roundedAkhir,
                                            grade = calcGrade,
                                            sikap = sikVal,
                                            karakter = karVal,
                                            rowIndex = idx + 1
                                        )
                                    )
                                } else {
                                    val txt = scoreInputs[std.id] ?: "0"
                                    val (valid, valNum) = ScoreValidator.parseScoreInput(txt)
                                    if (!valid || valNum == null) {
                                        hasInvalid = true
                                    } else {
                                        scoresToSave.add(
                                            Score(
                                                studentId = std.id,
                                                studentName = std.name,
                                                nis = std.nis,
                                                teacherId = userId,
                                                subjectId = selectedSubject.id,
                                                classId = selectedClass.id,
                                                competenceId = selectedKompetensi.id,
                                                periodId = selectedPeriode.id,
                                                scoreType = selectedScoreType,
                                                scoreValue = valNum,
                                                rowIndex = idx + 1
                                            )
                                        )
                                    }
                                }
                            }

                            if (hasInvalid) {
                                isError = true
                                statusMessage = "❌ Terdapat nilai yang tidak valid (harus angka 0.0 - 100.0)."
                            } else {
                                coroutineScope.launch {
                                    val res = ScoreRepository.saveScoresBatch(userRole, userId, assignedTeacherId, scoresToSave)
                                    if (res.isSuccess) {
                                        statusMessage = "✅ Berhasil menyimpan ${res.getOrNull()} data nilai siswa!"
                                    } else {
                                        isError = true
                                        statusMessage = "❌ ${res.exceptionOrNull()?.message}"
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(25.dp)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Simpan Batch Nilai", fontWeight = FontWeight.Bold)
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

    // CONFIRMATION DIALOGS FOR HOMEROOM TEACHER ACTIONS
    if (showShareConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showShareConfirmDialog = false },
            title = { Text("Bagikan Nilai Rapor") },
            text = { Text("Apakah Anda yakin ingin membagikan nilai kelas ${selectedClass.name} periode ${selectedPeriode.name} ke siswa dan orang tua?") },
            confirmButton = {
                Button(
                    onClick = {
                        showShareConfirmDialog = false
                        coroutineScope.launch {
                            val res = ScoreRepository.publishScores(selectedClass.id, selectedPeriode.id, userId)
                            if (res.isSuccess) {
                                isPublicationShared = true
                                statusMessage = "✅ Nilai berhasil dibagikan ke siswa dan orang tua!"
                                isError = false
                            } else {
                                statusMessage = "❌ Gagal membagikan nilai: ${res.exceptionOrNull()?.message}"
                                isError = true
                            }
                        }
                    }
                ) {
                    Text("Ya, Bagikan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showShareConfirmDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showUnshareConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showUnshareConfirmDialog = false },
            title = { Text("Tarik Kembali Publikasi") },
            text = { Text("Apakah Anda yakin ingin menarik kembali publikasi nilai kelas ${selectedClass.name}? Nilai akan kembali ke status draf.") },
            confirmButton = {
                Button(
                    onClick = {
                        showUnshareConfirmDialog = false
                        coroutineScope.launch {
                            val res = ScoreRepository.unpublishScores(selectedClass.id, selectedPeriode.id, userId)
                            if (res.isSuccess) {
                                isPublicationShared = false
                                statusMessage = "ℹ️ Publikasi nilai ditarik kembali (menjadi draf)."
                                isError = false
                            } else {
                                statusMessage = "❌ Gagal menarik publikasi: ${res.exceptionOrNull()?.message}"
                                isError = true
                            }
                        }
                    }
                ) {
                    Text("Ya, Tarik Kembali")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnshareConfirmDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}
