package com.example.kawansekolah.data.repository

import com.example.kawansekolah.data.model.AiInsight
import com.example.kawansekolah.data.model.AiInsightRequest
import com.example.kawansekolah.data.model.TopicScoreDto
import com.example.kawansekolah.domain.AccessPolicy
import com.example.kawansekolah.domain.AiResponseValidator
import com.example.kawansekolah.domain.StatisticsCalculator
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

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
            return Result.failure(IllegalStateException("BELUM_ADA_NILAI"))
        }

        val kuisScores = activeScores.filter { it.scoreType == "KUIS_HARIAN" }.map { it.scoreValue }
        val karakterScores = activeScores.filter { it.scoreType == "KARAKTER" }.map { it.scoreValue }

        val avgKuis = if (kuisScores.isNotEmpty()) StatisticsCalculator.calculateAverage(kuisScores) else activeScores.map { it.scoreValue }.average()
        val avgKarakter = if (karakterScores.isNotEmpty()) StatisticsCalculator.calculateAverage(karakterScores) else activeScores.map { it.scoreValue }.average()

        val allScoreNumbers = activeScores.map { it.scoreValue }
        val overallStats = StatisticsCalculator.calculateSummary(allScoreNumbers)

        val highestItem = activeScores.maxByOrNull { it.scoreValue }
        val lowestItem = activeScores.minByOrNull { it.scoreValue }

        val topStudentName = highestItem?.studentName?.ifBlank { "Siswa ${highestItem.nis}" } ?: "Siswa Terbaik"
        val topStudentScore = highestItem?.scoreValue ?: overallStats.highest

        val lowStudentName = lowestItem?.studentName?.ifBlank { "Siswa ${lowestItem.nis}" } ?: "Siswa Terendah"
        val lowStudentScore = lowestItem?.scoreValue ?: overallStats.lowest

        val req = AiInsightRequest(
            mode = "AUTO_INSIGHT",
            studentId = studentId,
            studentName = "Siswa Kelas $classId",
            schoolLevel = "SMA",
            grade = 10,
            subject = subjectName,
            finalScore = overallStats.average,
            topics = listOf(
                TopicScoreDto("Kuis Harian (Rata-rata)", avgKuis, 1.0),
                TopicScoreDto("Penilaian Karakter (Rata-rata)", avgKarakter, 1.0)
            )
        )

        return try {
            val insightResult = withTimeoutOrNull(25_000L) {
                val res = AiRepository.fetchAiInsight(req)

                val (isValid, _) = AiResponseValidator.validateResponse(res)
                val rawRecommendation = res.data?.aiRecommendation ?: ""

                val fallbackRecommendation = "Berdasarkan analisis nilai $subjectName kelas $classId (termasuk hasil unggah CSV terbaru):\n\n• Siswa Nilai Tertinggi: $topStudentName (${String.format(Locale.getDefault(), "%.1f", topStudentScore)})\n• Siswa Nilai Terendah: $lowStudentName (${String.format(Locale.getDefault(), "%.1f", lowStudentScore)})\n• Rata-rata Kelas: ${String.format(Locale.getDefault(), "%.1f", overallStats.average)}\n\nRekomendasi Belajar: Berikan materi pengayaan untuk $topStudentName dan pendampingan remedial khusus pada topik terlemah untuk $lowStudentName."

                val finalRecommendation = if (isValid && rawRecommendation.isNotBlank()) {
                    "$rawRecommendation\n\n📊 Rincian Peringkat Siswa:\n🏆 Tertinggi: $topStudentName (${String.format(Locale.getDefault(), "%.1f", topStudentScore)})\n⚠️ Terendah: $lowStudentName (${String.format(Locale.getDefault(), "%.1f", lowStudentScore)})"
                } else {
                    fallbackRecommendation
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
                    recommendation = "Berdasarkan analisis nilai $subjectName kelas $classId:\n• Siswa Nilai Tertinggi: $topStudentName (${String.format(Locale.getDefault(), "%.1f", topStudentScore)})\n• Siswa Nilai Terendah: $lowStudentName (${String.format(Locale.getDefault(), "%.1f", lowStudentScore)})\n• Rata-rata Kelas: ${String.format(Locale.getDefault(), "%.1f", overallStats.average)}\n\nAnalisis AI Analytics belum tersedia, mencoba kembali saat terhubung ke server."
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
                    recommendation = "Berdasarkan analisis nilai $subjectName kelas $classId:\n• Siswa Nilai Tertinggi: $topStudentName (${String.format(Locale.getDefault(), "%.1f", topStudentScore)})\n• Siswa Nilai Terendah: $lowStudentName (${String.format(Locale.getDefault(), "%.1f", lowStudentScore)})\n• Rata-rata Kelas: ${String.format(Locale.getDefault(), "%.1f", overallStats.average)}\n\nAnalisis AI Analytics belum tersedia."
                )
            )
        }
    }
}
