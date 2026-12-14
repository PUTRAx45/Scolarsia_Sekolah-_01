package com.example.kawansekolah.data.repository

import com.example.kawansekolah.data.model.AiInsight
import com.example.kawansekolah.data.model.AiInsightRequest
import com.example.kawansekolah.data.model.TopicScoreDto
import com.example.kawansekolah.domain.AccessPolicy
import com.example.kawansekolah.domain.AiResponseValidator
import com.example.kawansekolah.domain.StatisticsCalculator
import kotlinx.coroutines.withTimeoutOrNull

object InsightRepository {

    suspend fun generateClassInsight(
        userRole: String,
        userId: String,
        classHomeroomTeacherId: String,
        assignedTeacherId: String,
        studentId: String,
        classId: String,
        subjectId: String,
        subjectName: String,
        scores: List<com.example.kawansekolah.data.model.Score> = emptyList()
    ): Result<AiInsight> {

        if (!AccessPolicy.canViewClassScores(userRole, userId, classHomeroomTeacherId, assignedTeacherId)) {
            return Result.failure(
                IllegalStateException("Akses ditolak: Anda tidak memiliki wewenang melihat rekapitulasi/insight kelas ini.")
            )
        }

        val activeScores = if (scores.isNotEmpty()) {
            scores
        } else if (subjectId == "SEMUA" || subjectName.equals("Semua Mapel", ignoreCase = true)) {
            ScoreRepository.getScoresForClass(
                userRole = userRole,
                userId = userId,
                classId = classId,
                classHomeroomTeacherId = classHomeroomTeacherId
            )
        } else {
            ScoreRepository.getScoresForClassAndSubject(
                userRole = userRole,
                userId = userId,
                classId = classId,
                subjectId = subjectId,
                classHomeroomTeacherId = classHomeroomTeacherId,
                assignedTeacherId = assignedTeacherId
            )
        }

        if (activeScores.isEmpty()) {
            return Result.failure(IllegalStateException("Belum ada nilai diunggah untuk kelas/mapel ini"))
        }

        val allScoreNumbers = activeScores.map { if (it.nilaiAkhir > 0) it.nilaiAkhir else it.scoreValue }
        val overallStats = StatisticsCalculator.calculateSummary(allScoreNumbers)

        val highestItem = activeScores.maxByOrNull { if (it.nilaiAkhir > 0) it.nilaiAkhir else it.scoreValue }
        val lowestItem = activeScores.minByOrNull { if (it.nilaiAkhir > 0) it.nilaiAkhir else it.scoreValue }

        val topStudentName = highestItem?.studentName?.ifBlank { "NIS ${highestItem.nis}" } ?: "-"
        val topStudentScore = if ((highestItem?.nilaiAkhir ?: 0.0) > 0) highestItem!!.nilaiAkhir else (highestItem?.scoreValue ?: 0.0)

        val lowStudentName = lowestItem?.studentName?.ifBlank { "NIS ${lowestItem.nis}" } ?: "-"
        val lowStudentScore = if ((lowestItem?.nilaiAkhir ?: 0.0) > 0) lowestItem!!.nilaiAkhir else (lowestItem?.scoreValue ?: 0.0)

        val req = AiInsightRequest(
            mode = "AUTO_INSIGHT",
            studentId = studentId,
            studentName = "Siswa Kelas $classId",
            schoolLevel = "SMP",
            grade = 9,
            subject = subjectName,
            finalScore = overallStats.average,
            topics = listOf(
                TopicScoreDto("Nilai Akhir", overallStats.average, 1.0)
            )
        )

        return try {
            val insightResult = withTimeoutOrNull(20_000L) {
                val res = AiRepository.fetchAiInsight(req)

                val (isValid, _) = AiResponseValidator.validateResponse(res)
                val rawRecommendation = res.data?.aiRecommendation ?: ""

                val finalRecommendation = if (isValid && rawRecommendation.isNotBlank() && !rawRecommendation.contains("Belum ada data nilai")) {
                    rawRecommendation
                } else {
                    "Analisis AI tidak dapat ditampilkan, silakan coba lagi"
                }

                val insight = AiInsight(
                    id = "ins_${System.currentTimeMillis()}",
                    studentId = studentId,
                    classId = classId,
                    subjectId = subjectId,
                    averageScore = overallStats.average,
                    lowestScore = lowStudentScore,
                    highestScore = topStudentScore,
                    highestStudentName = topStudentName,
                    lowestStudentName = lowStudentName,
                    recommendation = finalRecommendation
                )
                Result.success(insight)
            }

            insightResult ?: Result.success(
                AiInsight(
                    id = "ins_${System.currentTimeMillis()}",
                    studentId = studentId,
                    classId = classId,
                    subjectId = subjectId,
                    averageScore = overallStats.average,
                    lowestScore = lowStudentScore,
                    highestScore = topStudentScore,
                    highestStudentName = topStudentName,
                    lowestStudentName = lowStudentName,
                    recommendation = "Analisis AI tidak dapat ditampilkan, silakan coba lagi"
                )
            )
        } catch (_: Exception) {
            Result.success(
                AiInsight(
                    id = "ins_${System.currentTimeMillis()}",
                    studentId = studentId,
                    classId = classId,
                    subjectId = subjectId,
                    averageScore = overallStats.average,
                    lowestScore = lowStudentScore,
                    highestScore = topStudentScore,
                    highestStudentName = topStudentName,
                    lowestStudentName = lowStudentName,
                    recommendation = "Analisis AI tidak dapat ditampilkan, silakan coba lagi"
                )
            )
        }
    }
}
