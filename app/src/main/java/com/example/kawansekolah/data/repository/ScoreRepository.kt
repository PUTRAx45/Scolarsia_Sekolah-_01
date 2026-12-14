package com.example.kawansekolah.data.repository

import com.example.kawansekolah.data.model.Kelas
import com.example.kawansekolah.data.model.Kompetensi
import com.example.kawansekolah.data.model.Penugasan
import com.example.kawansekolah.data.model.Periode
import com.example.kawansekolah.data.model.Score
import com.example.kawansekolah.data.model.Student
import com.example.kawansekolah.data.model.SubjectEntity
import com.example.kawansekolah.domain.AccessPolicy
import com.example.kawansekolah.domain.ScoreValidator
import com.google.firebase.Firebase
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

object ScoreRepository {

    private val firestore by lazy { Firebase.firestore }

    private val localScores = mutableListOf<Score>()
    private val localPenugasan = mutableListOf<Penugasan>()

    private val _scoresState = MutableStateFlow<List<Score>>(emptyList())
    val scoresState: StateFlow<List<Score>> get() = _scoresState

    init {
        localScores.clear()
        _scoresState.value = emptyList()
    }

    fun clearLocalScores() {
        localScores.clear()
        _scoresState.value = emptyList()
    }

    fun normalizeClassId(classId: String): String {
        val clean = classId.trim().uppercase()
        return when {
            clean.contains("X-A") || clean.contains("XA") || clean.contains("CLS_XA") || clean.contains("KELAS X-A") -> "kelas_xa"
            clean.contains("X-B") || clean.contains("XB") || clean.contains("CLS_XB") || clean.contains("KELAS X-B") -> "kelas_xb"
            else -> classId.trim()
        }
    }

    fun normalizeSubjectId(subjectId: String): String {
        val clean = subjectId.trim().lowercase()
        return when {
            clean.contains("mat") || clean.contains("mtk") -> "subj_matematika_10"
            clean.contains("indo") || clean.contains("bindo") -> "subj_bindo_10"
            clean.contains("ipa") || clean.contains("sains") -> "subj_ipa_10"
            clean.contains("ips") || clean.contains("sosial") -> "subj_ips_10"
            else -> subjectId.trim()
        }
    }

    suspend fun saveScore(
        userRole: String,
        userId: String,
        assignedTeacherId: String,
        score: Score
    ): Result<String> {
        if (!AccessPolicy.canInputScore(userRole, userId, assignedTeacherId)) {
            return Result.failure(IllegalStateException("Akses ditolak: Anda tidak memiliki wewenang menginput nilai pada mata pelajaran ini."))
        }

        if (!ScoreValidator.validateScore(score.scoreValue)) {
            return Result.failure(IllegalArgumentException("Format/Rentang nilai ${score.scoreValue} tidak valid (harus 0.0 - 100.0)."))
        }

        return try {
            val normClassId = normalizeClassId(score.classId)
            val normSubjectId = normalizeSubjectId(score.subjectId)
            val cleanNis = score.nis.ifBlank { score.studentId }
            val normPeriodId = score.periodId.ifBlank { "periode_ganjil" }
            val normCompId = score.competenceId.ifBlank { "komp_1" }

            val scoreId = "sc_${normClassId}_${normSubjectId}_${normPeriodId}_${normCompId}_${cleanNis}"
            val scoreToSave = score.copy(
                id = scoreId,
                studentId = cleanNis,
                nis = cleanNis,
                classId = normClassId,
                subjectId = normSubjectId,
                periodId = normPeriodId,
                competenceId = normCompId,
                timestamp = System.currentTimeMillis()
            )

            localScores.removeAll {
                it.id == scoreToSave.id || (it.nis == scoreToSave.nis && it.classId == normClassId && it.subjectId == normSubjectId && it.periodId == normPeriodId && it.competenceId == normCompId)
            }
            localScores.add(scoreToSave)
            _scoresState.value = localScores.toList()

            withTimeoutOrNull(2000L) {
                try {
                    val docRef = firestore.collection("scores").document(scoreId)
                    docRef.set(scoreToSave).await()
                } catch (_: Exception) {}
            }

            Result.success(scoreId)
        } catch (e: Exception) {
            val normClassId = normalizeClassId(score.classId)
            val normSubjectId = normalizeSubjectId(score.subjectId)
            val cleanNis = score.nis.ifBlank { score.studentId }
            val normPeriodId = score.periodId.ifBlank { "periode_ganjil" }
            val normCompId = score.competenceId.ifBlank { "komp_1" }
            val scoreId = "sc_${normClassId}_${normSubjectId}_${normPeriodId}_${normCompId}_${cleanNis}"
            val scoreToSave = score.copy(
                id = scoreId,
                studentId = cleanNis,
                nis = cleanNis,
                classId = normClassId,
                subjectId = normSubjectId,
                periodId = normPeriodId,
                competenceId = normCompId,
                timestamp = System.currentTimeMillis()
            )
            localScores.removeAll { it.id == scoreToSave.id }
            localScores.add(scoreToSave)
            _scoresState.value = localScores.toList()
            Result.success(scoreId)
        }
    }

    suspend fun saveScoresBatch(
        userRole: String,
        userId: String,
        assignedTeacherId: String,
        scores: List<Score>
    ): Result<Int> {
        if (!AccessPolicy.canUploadCsv(userRole, userId, assignedTeacherId)) {
            return Result.failure(IllegalStateException("Akses ditolak: Hanya Guru Mapel bersangkutan yang dapat mengunggah file nilai."))
        }

        val invalidScores = scores.filter { !ScoreValidator.validateScore(it.scoreValue) }
        if (invalidScores.isNotEmpty()) {
            return Result.failure(IllegalArgumentException("Terdapat ${invalidScores.size} baris nilai di luar rentang 0.0 - 100.0."))
        }

        if (scores.isEmpty()) {
            return Result.success(0)
        }

        val backupScores = localScores.toList()

        return try {
            val sampleScore = scores.first()
            val normClassId = normalizeClassId(sampleScore.classId)
            val normSubjectId = normalizeSubjectId(sampleScore.subjectId)
            val normPeriodId = sampleScore.periodId.ifBlank { "periode_ganjil" }
            val normCompId = sampleScore.competenceId.ifBlank { "komp_1" }

            val newNisSet = scores.map { it.nis.ifBlank { it.studentId } }.toSet()

            val existingForCombination = localScores.filter {
                it.classId == normClassId && it.subjectId == normSubjectId && it.periodId == normPeriodId && it.competenceId == normCompId
            }

            val scoresToDelete = existingForCombination.filter { it.nis !in newNisSet }
            scoresToDelete.forEach { oldScore ->
                localScores.removeAll { it.id == oldScore.id }
            }

            val preparedScores = scores.map { score ->
                val cleanNis = score.nis.ifBlank { score.studentId }
                val scoreId = "sc_${normClassId}_${normSubjectId}_${normPeriodId}_${normCompId}_${cleanNis}"
                score.copy(
                    id = scoreId,
                    studentId = cleanNis,
                    nis = cleanNis,
                    classId = normClassId,
                    subjectId = normSubjectId,
                    periodId = normPeriodId,
                    competenceId = normCompId,
                    timestamp = System.currentTimeMillis()
                )
            }

            preparedScores.forEach { newScore ->
                localScores.removeAll { it.id == newScore.id }
                localScores.add(newScore)
            }
            _scoresState.value = localScores.toList()

            val firstRow = preparedScores.sortedBy { if (it.rowIndex > 0) it.rowIndex else 9999 }.firstOrNull()
            val firstNis = firstRow?.nis.orEmpty()
            val firstName = firstRow?.studentName?.ifBlank { "Siswa $firstNis" }.orEmpty()

            val comboId = "${normClassId}_${normSubjectId}_${normPeriodId}_${normCompId}"
            val studentListForUpload = preparedScores.map { score ->
                mapOf(
                    "nis" to score.nis.ifBlank { score.studentId },
                    "nama" to score.studentName,
                    "rowIndex" to score.rowIndex
                )
            }

            val uploadMeta = mapOf(
                "id" to "upl_$comboId",
                "combinationId" to comboId,
                "classId" to normClassId,
                "subjectId" to normSubjectId,
                "periodId" to normPeriodId,
                "competenceId" to normCompId,
                "guruUid" to userId,
                "teacherUid" to userId,
                "uploadedAt" to System.currentTimeMillis(),
                "rowCount" to preparedScores.size,
                "firstRowNis" to firstNis,
                "firstRowName" to firstName,
                "students" to studentListForUpload
            )

            val studentUpdate = mapOf(
                "nis" to firstNis,
                "nama" to firstName,
                "namaLengkap" to firstName,
                "isDemo" to true
            )
            val parentUpdate = mapOf(
                "childNis" to firstNis,
                "studentIds" to listOf("siswa_01"),
                "isDemo" to true
            )

            val allOperations = mutableListOf<suspend (com.google.firebase.firestore.WriteBatch) -> Unit>()

            scoresToDelete.forEach { oldScore ->
                allOperations.add { batch ->
                    batch.delete(firestore.collection("scores").document(oldScore.id))
                }
            }

            preparedScores.forEach { newScore ->
                allOperations.add { batch ->
                    batch.set(firestore.collection("scores").document(newScore.id), newScore, SetOptions.merge())
                }
            }

            allOperations.add { batch ->
                batch.set(firestore.collection("uploads").document("upl_$comboId"), uploadMeta, SetOptions.merge())
            }

            if (firstNis.isNotBlank()) {
                allOperations.add { batch ->
                    batch.set(firestore.collection("pengguna").document("siswa_01"), studentUpdate, SetOptions.merge())
                    batch.set(firestore.collection("pengguna").document("ortu_01"), parentUpdate, SetOptions.merge())
                }
            }

            try {
                val chunks = allOperations.chunked(400)
                withTimeoutOrNull(8000L) {
                    for (chunk in chunks) {
                        val batch = firestore.batch()
                        chunk.forEach { op -> op(batch) }
                        batch.commit().await()
                    }
                }
            } catch (_: Exception) {}

            Result.success(preparedScores.size)
        } catch (e: Exception) {
            localScores.clear()
            localScores.addAll(backupScores)
            _scoresState.value = localScores.toList()
            Result.failure(e)
        }
    }

    suspend fun hasExistingScoresForCombination(
        classId: String,
        subjectId: String,
        periodId: String,
        competenceId: String
    ): Boolean {
        val normClassId = normalizeClassId(classId)
        val normSubjectId = normalizeSubjectId(subjectId)
        val normPeriodId = periodId.ifBlank { "periode_ganjil" }
        val normCompId = competenceId.ifBlank { "komp_1" }

        val localMatch = localScores.any {
            it.classId == normClassId && it.subjectId == normSubjectId && it.periodId == normPeriodId && it.competenceId == normCompId
        }
        if (localMatch) return true

        return try {
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("scores")
                    .whereEqualTo("classId", normClassId)
                    .whereEqualTo("subjectId", normSubjectId)
                    .whereEqualTo("periodId", normPeriodId)
                    .whereEqualTo("competenceId", normCompId)
                    .limit(1)
                    .get()
                    .await()
            }
            !(snapshot?.isEmpty ?: true)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun getScoresForClassAndSubject(
        userRole: String,
        userId: String,
        classId: String,
        subjectId: String,
        classHomeroomTeacherId: String,
        assignedTeacherId: String
    ): List<Score> {
        val normClassId = normalizeClassId(classId)
        val normSubjectId = normalizeSubjectId(subjectId)

        if (!AccessPolicy.canViewClassScores(userRole, userId, classHomeroomTeacherId, assignedTeacherId)) {
            return emptyList()
        }

        return try {
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("scores")
                    .whereEqualTo("classId", normClassId)
                    .whereEqualTo("subjectId", normSubjectId)
                    .get()
                    .await()
            }
            val list = snapshot?.toObjects(Score::class.java) ?: emptyList()
            if (list.isNotEmpty()) {
                list.forEach { item ->
                    localScores.removeAll { it.id == item.id }
                    localScores.add(item)
                }
                _scoresState.value = localScores.toList()
                list
            } else {
                localScores.filter { it.classId == normClassId && it.subjectId == normSubjectId }
            }
        } catch (_: Exception) {
            localScores.filter { it.classId == normClassId && it.subjectId == normSubjectId }
        }
    }

    fun getScoresForStudent(identifier: String): List<Score> {
        if (identifier.isBlank()) return emptyList()
        val clean = identifier.trim().lowercase()
        return localScores.filter {
            it.studentId.trim().lowercase() == clean ||
            it.nis.trim().lowercase() == clean ||
            it.studentName.trim().lowercase().contains(clean) ||
            clean.contains(it.studentName.trim().lowercase()) ||
            clean.contains(it.studentId.trim().lowercase())
        }
    }

    suspend fun getScoresForClass(
        userRole: String,
        userId: String,
        classId: String,
        classHomeroomTeacherId: String
    ): List<Score> {
        return fetchClassScoresInternal(classId)
    }

    private suspend fun fetchClassScoresInternal(classId: String): List<Score> {
        val normClassId = normalizeClassId(classId)
        return try {
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("scores")
                    .whereEqualTo("classId", normClassId)
                    .get()
                    .await()
            }
            val list = snapshot?.toObjects(Score::class.java) ?: emptyList()
            if (list.isNotEmpty()) {
                list.forEach { item ->
                    localScores.removeAll { it.id == item.id }
                    localScores.add(item)
                }
                _scoresState.value = localScores.toList()
                list
            } else {
                localScores.filter { it.classId == normClassId }
            }
        } catch (_: Exception) {
            localScores.filter { it.classId == normClassId }
        }
    }

    suspend fun getAssignedSubjectIdsForTeacherAndClass(teacherId: String, classId: String): List<String> {
        val normClassId = normalizeClassId(classId)
        return try {
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("penugasan")
                    .whereEqualTo("teacherId", teacherId)
                    .whereEqualTo("classId", normClassId)
                    .get()
                    .await()
            }
            val list = snapshot?.toObjects(Penugasan::class.java) ?: emptyList()
            val ids = list.map { it.subjectId }
            if (ids.isNotEmpty()) ids else localPenugasan.filter { it.teacherId == teacherId && it.classId == normClassId }.map { it.subjectId }
        } catch (_: Exception) {
            localPenugasan.filter { it.teacherId == teacherId && it.classId == normClassId }.map { it.subjectId }
        }
    }

    suspend fun getPenugasanForTeacher(teacherId: String): Penugasan? {
        if (teacherId.isBlank()) return null

        return try {
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("penugasan")
                    .whereEqualTo("teacherId", teacherId)
                    .limit(1)
                    .get()
                    .await()
            }
            val list = snapshot?.toObjects(Penugasan::class.java) ?: emptyList()
            if (list.isNotEmpty()) list.first() else localPenugasan.firstOrNull { it.teacherId == teacherId }
        } catch (_: Exception) {
            localPenugasan.firstOrNull { it.teacherId == teacherId }
        }
    }

    fun getKelasList(): List<Kelas> {
        return listOf(
            Kelas("kelas_xa", "Kelas X-A", "wali_01", "SMA", 10),
            Kelas("kelas_xb", "Kelas X-B", "guru_01", "SMA", 10)
        )
    }

    fun getStudentsFromScores(classId: String = ""): List<Student> {
        val normClassId = normalizeClassId(classId.ifBlank { "kelas_xa" })
        val matchingScores = localScores.filter { it.classId == normClassId }
        if (matchingScores.isNotEmpty()) {
            val sortedMatching = matchingScores.sortedBy { if (it.rowIndex > 0) it.rowIndex else 9999 }
            return sortedMatching.map { score ->
                Student(
                    id = score.nis.ifBlank { score.studentId },
                    name = score.studentName.ifBlank { "Siswa ${score.nis}" },
                    nis = score.nis.ifBlank { score.studentId },
                    classId = score.classId
                )
            }.distinctBy { it.id }
        }
        return emptyList()
    }

    fun getSubjectsList(): List<SubjectEntity> {
        return listOf(
            SubjectEntity("subj_matematika_10", "guru_01", "Matematika", "SMA", 10),
            SubjectEntity("subj_bindo_10", "guru_01", "Bahasa Indonesia", "SMA", 10),
            SubjectEntity("subj_ipa_10", "wali_01", "IPA", "SMA", 10),
            SubjectEntity("subj_ips_10", "wali_01", "IPS", "SMA", 10)
        )
    }

    fun getKompetensiList(subjectId: String = ""): List<Kompetensi> {
        val normSubjId = normalizeSubjectId(subjectId)
        return listOf(
            Kompetensi("komp_1", normSubjId, "3.1", "Aritmatika & Aljabar"),
            Kompetensi("komp_2", normSubjId, "3.2", "Geometri & Pengukuran")
        )
    }

    fun getPeriodeList(): List<Periode> {
        return listOf(
            Periode("periode_ganjil", "Semester Ganjil 2026/2027", "Ganjil", "2026/2027"),
            Periode("periode_genap", "Semester Genap 2026/2027", "Genap", "2026/2027")
        )
    }

    suspend fun getAllUploads(): List<com.example.kawansekolah.data.model.UploadItem> {
        return try {
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("uploads").get().await()
            }
            snapshot?.documents?.mapNotNull { doc ->
                val classId = doc.getString("classId").orEmpty()
                val subjectId = doc.getString("subjectId").orEmpty()
                val periodId = doc.getString("periodId").orEmpty()
                val competenceId = doc.getString("competenceId").orEmpty()
                val rowCount = doc.getLong("rowCount")?.toInt() ?: 0
                val teacherUid = doc.getString("teacherUid") ?: doc.getString("guruUid").orEmpty()
                val uploadedAt = doc.getLong("uploadedAt") ?: 0L
                @Suppress("UNCHECKED_CAST")
                val studentsList = doc.get("students") as? List<Map<String, Any>> ?: emptyList()
                com.example.kawansekolah.data.model.UploadItem(
                    id = doc.id,
                    classId = classId,
                    subjectId = subjectId,
                    periodId = periodId,
                    competenceId = competenceId,
                    rowCount = rowCount,
                    teacherUid = teacherUid,
                    uploadedAt = uploadedAt,
                    students = studentsList
                )
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun getStudentsFromUploads(classIdFilter: String = ""): List<com.example.kawansekolah.data.model.StudentUploadItem> {
        val uploads = getAllUploads()
        val result = mutableListOf<com.example.kawansekolah.data.model.StudentUploadItem>()
        val seenNis = mutableSetOf<String>()

        uploads.forEach { upload ->
            if (classIdFilter.isBlank() || normalizeClassId(upload.classId) == normalizeClassId(classIdFilter)) {
                upload.students.forEach { sMap ->
                    val nis = sMap["nis"]?.toString().orEmpty()
                    val name = sMap["nama"]?.toString().orEmpty()
                    val rowIndex = (sMap["rowIndex"] as? Number)?.toInt() ?: 0
                    if (nis.isNotBlank() && seenNis.add(nis)) {
                        result.add(
                            com.example.kawansekolah.data.model.StudentUploadItem(
                                nis = nis,
                                name = name,
                                classId = upload.classId,
                                subjectId = upload.subjectId,
                                rowIndex = rowIndex
                            )
                        )
                    }
                }
            }
        }
        return result.sortedBy { if (it.rowIndex > 0) it.rowIndex else 9999 }
    }
}
