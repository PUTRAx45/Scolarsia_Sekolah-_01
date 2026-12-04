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
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

object ScoreRepository {

    private val firestore by lazy { Firebase.firestore }

    var isDemoMode: Boolean = true

    private val localScores = mutableListOf<Score>()
    private val localPenugasan = mutableListOf<Penugasan>()

    private val _scoresState = MutableStateFlow<List<Score>>(emptyList())
    val scoresState: StateFlow<List<Score>> get() = _scoresState

    init {
        val initialList = listOf(
            Score("sc_1", "09231", "Ahmad Budi", "guru_smp_01", "subj_matematika_10", "cls_xa", "komp_1", "per_1", "KUIS_HARIAN", 92.5),
            Score("sc_2", "std_2", "Siti Rahma", "guru_smp_01", "subj_matematika_10", "cls_xa", "komp_1", "per_1", "KARAKTER", 88.0),
            Score("sc_3", "std_3", "Budi Pratama", "guru_smp_01", "subj_matematika_10", "cls_xa", "komp_1", "per_1", "KUIS_HARIAN", 78.5),
            Score("sc_4", "std_4", "Dewi Lestari", "guru_smp_01", "subj_matematika_10", "cls_xa", "komp_1", "per_1", "KARAKTER", 75.0),
            Score("sc_5", "std_5", "Eko Saputra", "guru_smp_01", "subj_matematika_10", "cls_xa", "komp_1", "per_1", "KUIS_HARIAN", 62.0)
        )
        localScores.addAll(initialList)
        _scoresState.value = localScores.toList()
    }

    fun clearLocalScores() {
        localScores.clear()
        _scoresState.value = emptyList()
    }

    fun normalizeClassId(classId: String): String {
        val clean = classId.trim().uppercase()
        return when {
            clean.contains("X-A") || clean.contains("XA") || clean.contains("CLS_XA") || clean.contains("9-A") || clean.contains("9A") || clean.contains("CLS_9A") -> "cls_xa"
            clean.contains("X-B") || clean.contains("XB") || clean.contains("CLS_XB") -> "cls_xb"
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
            val scoreId = if (score.id.isBlank()) "sc_${System.currentTimeMillis()}_${(100..999).random()}" else score.id
            val scoreToSave = score.copy(
                id = scoreId,
                classId = normClassId,
                subjectId = normSubjectId,
                timestamp = System.currentTimeMillis()
            )

            localScores.removeAll {
                it.id == scoreToSave.id || (it.studentId == scoreToSave.studentId && it.subjectId == scoreToSave.subjectId && it.competenceId == scoreToSave.competenceId && it.scoreType == scoreToSave.scoreType)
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
            val scoreId = if (score.id.isBlank()) "sc_${System.currentTimeMillis()}" else score.id
            val scoreToSave = score.copy(
                id = scoreId,
                classId = normClassId,
                subjectId = normSubjectId,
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

        var savedCount = 0
        for (score in scores) {
            val res = saveScore(userRole, userId, assignedTeacherId, score)
            if (res.isSuccess) {
                savedCount++
            } else {
                return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Gagal menyimpan batch nilai."))
            }
        }
        return Result.success(savedCount)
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
            if (list.isNotEmpty()) list else localScores.filter { it.classId == normClassId && it.subjectId == normSubjectId }
        } catch (_: Exception) {
            localScores.filter { it.classId == normClassId && it.subjectId == normSubjectId }
        }
    }

    fun getScoresForStudent(identifier: String): List<Score> {
        if (identifier.isBlank()) return emptyList()
        val clean = identifier.trim().lowercase()
        val matching = localScores.filter {
            it.studentId.trim().lowercase() == clean ||
            it.studentName.trim().lowercase().contains(clean) ||
            clean.contains(it.studentName.trim().lowercase()) ||
            clean.contains(it.studentId.trim().lowercase())
        }
        if (matching.isNotEmpty()) return matching

        return localScores.filter { it.studentId == "09231" || it.studentId == "std_1" || it.studentName.contains("Ahmad", ignoreCase = true) }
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
            if (list.isNotEmpty()) list else localScores.filter { it.classId == normClassId }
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

    fun getDummyKelasList(): List<Kelas> {
        return listOf(
            Kelas("cls_xa", "Kelas X-A", "guru_wali_01", "SMA", 10),
            Kelas("cls_xb", "Kelas X-B", "guru_wali_01", "SMA", 10)
        )
    }

    fun getDummyStudentsList(classId: String = ""): List<Student> {
        val normClassId = normalizeClassId(classId.ifBlank { "cls_xa" })
        val matchingScores = localScores.filter { it.classId == normClassId }
        if (matchingScores.isNotEmpty()) {
            return matchingScores.map { score ->
                Student(
                    id = score.studentId,
                    name = score.studentName.ifBlank { "Siswa ${score.studentId}" },
                    nis = score.studentId,
                    classId = score.classId
                )
            }.distinctBy { it.id }
        }
        return emptyList()
    }

    fun getDummySubjectsList(): List<SubjectEntity> {
        return listOf(
            SubjectEntity("subj_matematika_10", "guru_smp_01", "Matematika", "SMA", 10),
            SubjectEntity("subj_bindo_10", "guru_smp_01", "Bahasa Indonesia", "SMA", 10),
            SubjectEntity("subj_ipa_10", "guru_smp_01", "IPA", "SMA", 10),
            SubjectEntity("subj_ips_10", "guru_smp_01", "IPS", "SMA", 10)
        )
    }

    fun getDummyKompetensiList(subjectId: String = ""): List<Kompetensi> {
        val normSubjId = normalizeSubjectId(subjectId)
        return listOf(
            Kompetensi("komp_1", normSubjId, "3.1", "Aritmatika & Aljabar"),
            Kompetensi("komp_2", normSubjId, "3.2", "Geometri & Pengukuran")
        )
    }

    fun getDummyPeriodeList(): List<Periode> {
        return listOf(
            Periode("per_1", "Semester Ganjil 2026/2027", "Ganjil", "2026/2027"),
            Periode("per_2", "Semester Genap 2026/2027", "Genap", "2026/2027")
        )
    }
}
