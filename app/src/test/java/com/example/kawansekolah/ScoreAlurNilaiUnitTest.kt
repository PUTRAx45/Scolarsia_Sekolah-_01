package com.example.kawansekolah

import com.example.kawansekolah.data.model.Score
import com.example.kawansekolah.data.model.SubjectEntity
import com.example.kawansekolah.data.repository.ScoreRepository
import com.example.kawansekolah.domain.ScoreValidator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ScoreAlurNilaiUnitTest {

    private val assignedSubjects = listOf(
        SubjectEntity(id = "subj_matematika_10", name = "Matematika"),
        SubjectEntity(id = "subj_bindo_10", name = "Bahasa Indonesia"),
        SubjectEntity(id = "subj_ipa_10", name = "IPA")
    )

    @Before
    fun setUp() {
        ScoreRepository.dataSource = com.example.kawansekolah.data.datasource.FakeMemoryScoreDataSource()
        ScoreRepository.clearLocalScores()
    }

    @Test
    fun testMultiSubjectCsvParsing() {
        val csvText = """
            nim,nama,mapel,tugas,uts,uas,sikap,karakter
            2026001,Siswa Uji 1,Matematika,80,80,80,90,85
            2026001,Siswa Uji 1,Bahasa Indonesia,90,90,90,90,85
            2026002,Siswa Uji 2,Matematika,70,70,70,80,80
        """.trimIndent()

        val summary = ScoreValidator.processCsvSummary(
            csvContent = csvText,
            assignedSubjects = assignedSubjects,
            classId = "kelas_xa",
            periodId = "periode_ganjil"
        )

        assertEquals(3, summary.totalRows)
        assertEquals(3, summary.validRowCount)
        assertEquals(2, summary.uniqueStudentCount)
        assertEquals(2, summary.parsedSubjects.size)

        val matStat = summary.parsedSubjects.find { it.subjectId == "subj_matematika_10" }
        assertNotNull(matStat)
        assertEquals(2, matStat?.studentCount)
        assertEquals(75.0, matStat?.averageScore ?: 0.0, 0.1)

        val bindoStat = summary.parsedSubjects.find { it.subjectId == "subj_bindo_10" }
        assertNotNull(bindoStat)
        assertEquals(1, bindoStat?.studentCount)
        assertEquals(90.0, bindoStat?.averageScore ?: 0.0, 0.1)
    }

    @Test
    fun testSkippedSubjectHandling() {
        val csvText = """
            nim,nama,mapel,tugas,uts,uas
            2026001,Siswa Uji 1,Matematika,80,80,80
            2026001,Siswa Uji 1,Seni Musik,90,90,90
        """.trimIndent()

        val summary = ScoreValidator.processCsvSummary(
            csvContent = csvText,
            assignedSubjects = assignedSubjects,
            classId = "kelas_xa",
            periodId = "periode_ganjil"
        )

        assertEquals(2, summary.totalRows)
        assertEquals(1, summary.validRowCount)
        assertEquals(1, summary.skippedSubjects.size)
        assertTrue(summary.skippedSubjects.contains("Seni Musik"))
    }

    @Test
    fun testSummaryAndStatisticsCalculation() {
        val csvText = """
            nim,nama,mapel,tugas,uts,uas
            2026001,Siswa Uji 1,Matematika,100,100,100
            2026002,Siswa Uji 2,Matematika,60,60,60
            2026003,Siswa Uji 3,Matematika,80,80,80
        """.trimIndent()

        val summary = ScoreValidator.processCsvSummary(
            csvContent = csvText,
            assignedSubjects = assignedSubjects,
            classId = "kelas_xa",
            periodId = "periode_ganjil"
        )

        val stat = summary.parsedSubjects.find { it.subjectId == "subj_matematika_10" }
        assertNotNull(stat)
        assertEquals(80.0, stat?.averageScore ?: 0.0, 0.1)
        assertEquals(100.0, stat?.highestScore ?: 0.0, 0.1)
        assertEquals("Siswa Uji 1", stat?.highestStudentName)
        assertEquals(60.0, stat?.lowestScore ?: 0.0, 0.1)
        assertEquals("Siswa Uji 2", stat?.lowestStudentName)
    }

    @Test
    fun testTrendCalculation() {
        val previousAverages = mapOf("subj_matematika_10" to 75.0)

        val csvText = """
            nim,nama,mapel,tugas,uts,uas
            2026001,Siswa Uji 1,Matematika,85,85,85
            2026002,Siswa Uji 2,Matematika,85,85,85
        """.trimIndent()

        val summary = ScoreValidator.processCsvSummary(
            csvContent = csvText,
            assignedSubjects = assignedSubjects,
            previousAverages = previousAverages,
            classId = "kelas_xa",
            periodId = "periode_ganjil"
        )

        val stat = summary.parsedSubjects.find { it.subjectId == "subj_matematika_10" }
        assertNotNull(stat)
        assertEquals(85.0, stat?.averageScore ?: 0.0, 0.1)
        assertNotNull(stat?.trend)
        assertEquals(10.0, stat?.trend ?: 0.0, 0.1)
    }

    @Test
    fun testAttitudeCharacterConsistency() {
        val csvText = """
            nim,nama,mapel,tugas,uts,uas,sikap,karakter
            2026001,Siswa Uji 1,Matematika,80,80,80,90,85
            2026001,Siswa Uji 1,Bahasa Indonesia,90,90,90,70,60
        """.trimIndent()

        val summary = ScoreValidator.processCsvSummary(
            csvContent = csvText,
            assignedSubjects = assignedSubjects,
            classId = "kelas_xa",
            periodId = "periode_ganjil"
        )

        assertTrue(summary.warnings.any { it.contains("berbeda antar baris") })
        val studentPerilaku = summary.studentPerilaku["2026001"]
        assertNotNull(studentPerilaku)
        assertEquals(90.0, studentPerilaku?.first ?: 0.0, 0.1)
        assertEquals(85.0, studentPerilaku?.second ?: 0.0, 0.1)
    }

    @Test
    fun testPerSubjectReplacement() = runBlocking {
        val matScores = listOf(
            Score(id = "sc_kelas_xa_subj_matematika_10_periode_ganjil_komp_1_2026001", nis = "2026001", studentName = "Siswa Uji 1", subjectId = "subj_matematika_10", classId = "kelas_xa", periodId = "periode_ganjil", scoreValue = 85.0, nilaiAkhir = 85.0)
        )
        ScoreRepository.saveScoresBatchMultiSubject(
            userRole = "guru",
            userId = "guru_01",
            classId = "kelas_xa",
            periodId = "periode_ganjil",
            competenceId = "komp_1",
            scores = matScores
        )

        val bindoScores = listOf(
            Score(id = "sc_kelas_xa_subj_bindo_10_periode_ganjil_komp_1_2026002", nis = "2026002", studentName = "Siswa Uji 2", subjectId = "subj_bindo_10", classId = "kelas_xa", periodId = "periode_ganjil", scoreValue = 90.0, nilaiAkhir = 90.0)
        )
        ScoreRepository.saveScoresBatchMultiSubject(
            userRole = "guru",
            userId = "guru_01",
            classId = "kelas_xa",
            periodId = "periode_ganjil",
            competenceId = "komp_1",
            scores = bindoScores
        )

        val allScores = ScoreRepository.scoresState.value
        assertEquals(2, allScores.size)
        assertTrue(allScores.any { it.subjectId == "subj_matematika_10" && it.nis == "2026001" })
        assertTrue(allScores.any { it.subjectId == "subj_bindo_10" && it.nis == "2026002" })
    }

    @Test
    fun testPublishAndUnshareBatching() = runBlocking {
        val testScores = (1..100).map { i ->
            Score(
                id = "sc_kelas_xa_subj_matematika_10_periode_ganjil_komp_1_202600$i",
                nis = "202600$i",
                studentName = "Siswa Uji $i",
                subjectId = "subj_matematika_10",
                classId = "kelas_xa",
                periodId = "periode_ganjil",
                scoreValue = 80.0
            )
        }

        ScoreRepository.saveScoresBatchMultiSubject(
            userRole = "guru",
            userId = "guru_01",
            classId = "kelas_xa",
            periodId = "periode_ganjil",
            competenceId = "komp_1",
            scores = testScores
        )

        assertFalse(ScoreRepository.getPublicationStatus("kelas_xa", "periode_ganjil"))

        val pubRes = ScoreRepository.publishScores("kelas_xa", "periode_ganjil", "wali_01")
        assertTrue(pubRes.isSuccess)
        assertTrue(ScoreRepository.getPublicationStatus("kelas_xa", "periode_ganjil"))

        val sharedScores = ScoreRepository.getSharedScoresForStudent("2026001")
        assertEquals(1, sharedScores.size)
        assertTrue(sharedScores.first().dibagikan)

        val unpubRes = ScoreRepository.unpublishScores("kelas_xa", "periode_ganjil", "wali_01")
        assertTrue(unpubRes.isSuccess)
        assertFalse(ScoreRepository.getPublicationStatus("kelas_xa", "periode_ganjil"))

        val sharedScoresAfterUnpub = ScoreRepository.getSharedScoresForStudent("2026001")
        assertEquals(0, sharedScoresAfterUnpub.size)
    }

    @Test
    fun testPublicationStatusInheritanceOnReupload() = runBlocking {
        ScoreRepository.publishScores("kelas_xa", "periode_ganjil", "wali_01")
        assertTrue(ScoreRepository.getPublicationStatus("kelas_xa", "periode_ganjil"))

        val newScores = listOf(
            Score(
                id = "sc_kelas_xa_subj_matematika_10_periode_ganjil_komp_1_2026099",
                nis = "2026099",
                studentName = "Siswa Uji Baru",
                subjectId = "subj_matematika_10",
                classId = "kelas_xa",
                periodId = "periode_ganjil",
                scoreValue = 95.0
            )
        )

        ScoreRepository.saveScoresBatchMultiSubject(
            userRole = "guru",
            userId = "guru_01",
            classId = "kelas_xa",
            periodId = "periode_ganjil",
            competenceId = "komp_1",
            scores = newScores
        )

        val savedShared = ScoreRepository.getSharedScoresForStudent("2026099")
        assertEquals(1, savedShared.size)
        assertTrue(savedShared.first().dibagikan)
    }
}
