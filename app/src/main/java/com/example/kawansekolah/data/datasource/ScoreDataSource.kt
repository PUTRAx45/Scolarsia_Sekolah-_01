package com.example.kawansekolah.data.datasource

import com.example.kawansekolah.data.model.PenilaianPerilaku
import com.example.kawansekolah.data.model.Penugasan
import com.example.kawansekolah.data.model.RiwayatNilai
import com.example.kawansekolah.data.model.Score
import com.example.kawansekolah.data.model.UploadItem

interface ScoreDataSource {
    suspend fun fetchScoresForClassAndSubject(classId: String, subjectId: String): List<Score>
    suspend fun fetchScoresForClass(classId: String): List<Score>
    suspend fun fetchScoresForCombination(classId: String, periodId: String): List<Score>
    suspend fun fetchScoresForComboAndSubject(classId: String, periodId: String, subjectId: String): List<Score>
    suspend fun fetchPerilakuForCombination(classId: String, periodId: String): List<PenilaianPerilaku>
    suspend fun fetchSharedScoresForStudent(nis: String): List<Score>
    suspend fun fetchPublicationStatus(classId: String, periodId: String): Boolean
    suspend fun isHomeroomAssigned(classId: String): Boolean
    suspend fun saveScoresAndPerilakuBatch(
        classId: String,
        periodId: String,
        scoresToSave: List<Score>,
        scoresToDelete: List<Score>,
        perilakuToSave: List<PenilaianPerilaku>,
        perilakuToDelete: List<PenilaianPerilaku>,
        uploadMeta: Map<String, Any>
    )
    suspend fun publishScores(
        classId: String,
        periodId: String,
        homeroomTeacherId: String,
        scoreIdsToPublish: List<String>,
        perilakuIdsToPublish: List<String>
    )
    suspend fun unpublishScores(
        classId: String,
        periodId: String,
        homeroomTeacherId: String,
        scoreIdsToUnpublish: List<String>,
        perilakuIdsToUnpublish: List<String>
    )
    suspend fun saveScoreAndRiwayat(score: Score?, perilaku: PenilaianPerilaku?, riwayat: RiwayatNilai)
    suspend fun fetchPenilaianPerilaku(classId: String, periodId: String, nis: String): PenilaianPerilaku?
    suspend fun verifySavedScoresCountForSubjectAndComp(classId: String, periodId: String, subjectId: String, competenceId: String): Int
    suspend fun fetchPreviousAverage(classId: String, periodId: String, subjectId: String): Double?
    suspend fun fetchPenugasanForTeacher(teacherId: String): Penugasan?
    suspend fun fetchAssignedSubjectIdsForTeacherAndClass(teacherId: String, classId: String): List<String>
    suspend fun fetchAllUploads(): List<UploadItem>
}
