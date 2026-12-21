package com.example.kawansekolah.data.datasource

import com.example.kawansekolah.data.model.PenilaianPerilaku
import com.example.kawansekolah.data.model.Penugasan
import com.example.kawansekolah.data.model.RiwayatNilai
import com.example.kawansekolah.data.model.Score
import com.example.kawansekolah.data.model.UploadItem

class FakeMemoryScoreDataSource : ScoreDataSource {

    val memoryScores = mutableMapOf<String, Score>()
    val memoryPerilaku = mutableMapOf<String, PenilaianPerilaku>()
    val memoryPublikasi = mutableMapOf<String, String>() // key "${classId}_${periodId}" -> status
    val memoryRiwayat = mutableMapOf<String, RiwayatNilai>()
    val memoryPenugasan = mutableListOf<Penugasan>()
    val memoryUploads = mutableListOf<UploadItem>()

    var shouldFailNextCommit = false
    var failMessage = "Koneksi database terputus (Simulasi Gagal)"
    var isHomeroomAssignedMap = mutableMapOf<String, Boolean>("kelas_xa" to true, "kelas_xb" to true)

    override suspend fun fetchScoresForClassAndSubject(classId: String, subjectId: String): List<Score> {
        return memoryScores.values.filter { it.classId == classId && it.subjectId == subjectId }
    }

    override suspend fun fetchScoresForClass(classId: String): List<Score> {
        return memoryScores.values.filter { it.classId == classId }
    }

    override suspend fun fetchScoresForCombination(classId: String, periodId: String): List<Score> {
        return memoryScores.values.filter { it.classId == classId && it.periodId == periodId }
    }

    override suspend fun fetchScoresForComboAndSubject(classId: String, periodId: String, subjectId: String): List<Score> {
        return memoryScores.values.filter { it.classId == classId && it.periodId == periodId && it.subjectId == subjectId }
    }

    override suspend fun fetchPerilakuForCombination(classId: String, periodId: String): List<PenilaianPerilaku> {
        return memoryPerilaku.values.filter { it.classId == classId && it.periodId == periodId }
    }

    override suspend fun fetchSharedScoresForStudent(nis: String): List<Score> {
        return memoryScores.values.filter { it.dibagikan && (it.nis == nis || it.studentId == nis) }
    }

    override suspend fun fetchPublicationStatus(classId: String, periodId: String): Boolean {
        val pubKey = "${classId}_${periodId}"
        return memoryPublikasi[pubKey] == "dibagikan"
    }

    override suspend fun isHomeroomAssigned(classId: String): Boolean {
        return isHomeroomAssignedMap[classId] ?: false
    }

    override suspend fun saveScoresAndPerilakuBatch(
        classId: String,
        periodId: String,
        scoresToSave: List<Score>,
        scoresToDelete: List<Score>,
        perilakuToSave: List<PenilaianPerilaku>,
        perilakuToDelete: List<PenilaianPerilaku>,
        uploadMeta: Map<String, Any>
    ) {
        if (shouldFailNextCommit) {
            throw IllegalStateException(failMessage)
        }

        scoresToDelete.forEach { memoryScores.remove(it.id) }
        perilakuToDelete.forEach { memoryPerilaku.remove(it.id) }

        scoresToSave.forEach { memoryScores[it.id] = it }
        perilakuToSave.forEach { memoryPerilaku[it.id] = it }
    }

    override suspend fun publishScores(
        classId: String,
        periodId: String,
        homeroomTeacherId: String,
        scoreIdsToPublish: List<String>,
        perilakuIdsToPublish: List<String>
    ) {
        if (shouldFailNextCommit) {
            throw IllegalStateException(failMessage)
        }

        val pubKey = "${classId}_${periodId}"
        memoryPublikasi[pubKey] = "dibagikan"

        scoreIdsToPublish.forEach { id ->
            memoryScores[id]?.let { memoryScores[id] = it.copy(dibagikan = true) }
        }
        perilakuIdsToPublish.forEach { id ->
            memoryPerilaku[id]?.let { memoryPerilaku[id] = it.copy(dibagikan = true) }
        }
    }

    override suspend fun unpublishScores(
        classId: String,
        periodId: String,
        homeroomTeacherId: String,
        scoreIdsToUnpublish: List<String>,
        perilakuIdsToUnpublish: List<String>
    ) {
        if (shouldFailNextCommit) {
            throw IllegalStateException(failMessage)
        }

        val pubKey = "${classId}_${periodId}"
        memoryPublikasi[pubKey] = "draf"

        scoreIdsToUnpublish.forEach { id ->
            memoryScores[id]?.let { memoryScores[id] = it.copy(dibagikan = false) }
        }
        perilakuIdsToUnpublish.forEach { id ->
            memoryPerilaku[id]?.let { memoryPerilaku[id] = it.copy(dibagikan = false) }
        }
    }

    override suspend fun saveScoreAndRiwayat(score: Score?, perilaku: PenilaianPerilaku?, riwayat: RiwayatNilai) {
        if (shouldFailNextCommit) {
            throw IllegalStateException(failMessage)
        }

        if (score != null) memoryScores[score.id] = score
        if (perilaku != null) memoryPerilaku[perilaku.id] = perilaku
        memoryRiwayat[riwayat.id] = riwayat
    }

    override suspend fun fetchPenilaianPerilaku(classId: String, periodId: String, nis: String): PenilaianPerilaku? {
        val pId = "${classId}_${periodId}_${nis}"
        return memoryPerilaku[pId]
    }

    override suspend fun verifySavedScoresCountForSubjectAndComp(classId: String, periodId: String, subjectId: String, competenceId: String): Int {
        return memoryScores.values.count { it.classId == classId && it.periodId == periodId && it.subjectId == subjectId && it.competenceId == competenceId }
    }

    override suspend fun fetchPreviousAverage(classId: String, periodId: String, subjectId: String): Double? {
        val matching = memoryScores.values.filter { it.classId == classId && it.periodId == periodId && it.subjectId == subjectId }
        return if (matching.isNotEmpty()) {
            Math.round((matching.map { it.nilaiAkhir }.average()) * 10.0) / 10.0
        } else null
    }

    override suspend fun fetchPenugasanForTeacher(teacherId: String): Penugasan? {
        return memoryPenugasan.firstOrNull { it.teacherId == teacherId }
    }

    override suspend fun fetchAssignedSubjectIdsForTeacherAndClass(teacherId: String, classId: String): List<String> {
        return memoryPenugasan.filter { it.teacherId == teacherId && it.classId == classId }.map { it.subjectId }
    }

    override suspend fun fetchAllUploads(): List<UploadItem> {
        return memoryUploads.toList()
    }
}
