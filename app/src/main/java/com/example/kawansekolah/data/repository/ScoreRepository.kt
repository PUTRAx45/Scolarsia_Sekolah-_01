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
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

object ScoreRepository {

    private val firestore by lazy { Firebase.firestore }

    var isDemoMode: Boolean = true

    private val localScores = mutableListOf<Score>()
    private val localPenugasan = mutableListOf<Penugasan>()

    init {
        localScores.addAll(
            listOf(
                Score("sc_1", "std_1", "Ahmad Budi", "guru_smp_01", "subj_matematika_9", "cls_9a", "komp_1", "per_1", "KUIS_HARIAN", 92.5),
                Score("sc_2", "std_2", "Siti Rahma", "guru_smp_01", "subj_matematika_9", "cls_9a", "komp_1", "per_1", "KARAKTER", 88.0),
                Score("sc_3", "std_3", "Budi Pratama", "guru_smp_01", "subj_matematika_9", "cls_9a", "komp_1", "per_1", "KUIS_HARIAN", 78.5),
                Score("sc_4", "std_4", "Dewi Lestari", "guru_smp_01", "subj_matematika_9", "cls_9a", "komp_1", "per_1", "KARAKTER", 75.0),
                Score("sc_5", "std_5", "Eko Saputra", "guru_smp_01", "subj_matematika_9", "cls_9a", "komp_1", "per_1", "KUIS_HARIAN", 62.0)
            )
        )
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
            val scoreId = if (score.id.isBlank()) "sc_${System.currentTimeMillis()}_${(100..999).random()}" else score.id
            val scoreToSave = score.copy(id = scoreId, timestamp = System.currentTimeMillis())

            localScores.removeAll {
                it.id == scoreToSave.id || (it.studentId == scoreToSave.studentId && it.subjectId == scoreToSave.subjectId && it.competenceId == scoreToSave.competenceId && it.scoreType == scoreToSave.scoreType)
            }
            localScores.add(scoreToSave)

            withTimeoutOrNull(2000L) {
                try {
                    val docRef = firestore.collection("scores").document(scoreId)
                    docRef.set(scoreToSave).await()
                } catch (_: Exception) {}
            }

            Result.success(scoreId)
        } catch (e: Exception) {
            val scoreId = if (score.id.isBlank()) "sc_${System.currentTimeMillis()}" else score.id
            val scoreToSave = score.copy(id = scoreId, timestamp = System.currentTimeMillis())
            localScores.removeAll { it.id == scoreToSave.id }
            localScores.add(scoreToSave)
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
        if (!AccessPolicy.canViewClassScores(userRole, userId, classHomeroomTeacherId, assignedTeacherId)) {
            return emptyList()
        }

        return try {
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("scores")
                    .whereEqualTo("classId", classId)
                    .whereEqualTo("subjectId", subjectId)
                    .get()
                    .await()
            }
            val list = snapshot?.toObjects(Score::class.java) ?: emptyList()
            if (list.isNotEmpty()) list else localScores.filter { it.classId == classId && it.subjectId == subjectId }
        } catch (_: Exception) {
            localScores.filter { it.classId == classId && it.subjectId == subjectId }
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

        return localScores.filter { it.studentId == "std_1" || it.studentName.contains("Ahmad", ignoreCase = true) }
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
        return try {
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("scores")
                    .whereEqualTo("classId", classId)
                    .get()
                    .await()
            }
            val list = snapshot?.toObjects(Score::class.java) ?: emptyList()
            if (list.isNotEmpty()) list else localScores.filter { it.classId == classId }
        } catch (_: Exception) {
            localScores.filter { it.classId == classId }
        }
    }

    suspend fun getAssignedSubjectIdsForTeacherAndClass(teacherId: String, classId: String): List<String> {
        return try {
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("penugasan")
                    .whereEqualTo("teacherId", teacherId)
                    .whereEqualTo("classId", classId)
                    .get()
                    .await()
            }
            val list = snapshot?.toObjects(Penugasan::class.java) ?: emptyList()
            val ids = list.map { it.subjectId }
            if (ids.isNotEmpty()) ids else localPenugasan.filter { it.teacherId == teacherId && it.classId == classId }.map { it.subjectId }
        } catch (_: Exception) {
            localPenugasan.filter { it.teacherId == teacherId && it.classId == classId }.map { it.subjectId }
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
            Kelas("cls_9a", "Kelas 9-A", "guru_wali_01", "SMP", 9),
            Kelas("cls_9b", "Kelas 9-B", "guru_wali_01", "SMP", 9)
        )
    }

    fun getDummyStudentsList(classId: String = ""): List<Student> {
        val targetClassId = classId.ifBlank { "cls_9a" }
        return listOf(
            Student("std_1", "Ahmad Budi", "1001", targetClassId),
            Student("std_2", "Siti Rahma", "1002", targetClassId),
            Student("std_3", "Budi Pratama", "1003", targetClassId),
            Student("std_4", "Dewi Lestari", "1004", targetClassId),
            Student("std_5", "Eko Saputra", "1005", targetClassId)
        )
    }

    fun getDummySubjectsList(): List<SubjectEntity> {
        return listOf(
            SubjectEntity("subj_matematika_9", "guru_smp_01", "Matematika", "SMP", 9),
            SubjectEntity("subj_ipa_9", "guru_smp_01", "IPA Terpadu", "SMP", 9)
        )
    }

    fun getDummyKompetensiList(subjectId: String = ""): List<Kompetensi> {
        return listOf(
            Kompetensi("komp_1", "subj_matematika_9", "3.1", "Aritmatika & Aljabar"),
            Kompetensi("komp_2", "subj_matematika_9", "3.2", "Geometri & Pengukuran")
        )
    }

    fun getDummyPeriodeList(): List<Periode> {
        return listOf(
            Periode("per_1", "Semester Ganjil 2026/2027", "Ganjil", "2026/2027"),
            Periode("per_2", "Semester Genap 2026/2027", "Genap", "2026/2027")
        )
    }
}
