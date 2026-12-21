package com.example.kawansekolah

import com.example.kawansekolah.data.datasource.FakeMemoryScoreDataSource
import com.example.kawansekolah.data.model.Score
import com.example.kawansekolah.data.model.SubjectEntity
import com.example.kawansekolah.data.repository.ScoreRepository
import com.example.kawansekolah.domain.AcademicNormalizer
import com.example.kawansekolah.domain.ScoreValidator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class CsvMultiSubjectParserUnitTest {

    private lateinit var fakeDataSource: FakeMemoryScoreDataSource
    private val allMasterSubjects = ScoreValidator.MASTER_15_SUBJECTS.map { SubjectEntity(id = it.id, name = it.name) }

    @Before
    fun setUp() {
        fakeDataSource = FakeMemoryScoreDataSource()
        ScoreRepository.dataSource = fakeDataSource
        ScoreRepository.clearLocalScores()
    }

    @Test
    fun `1 Test format lebar 15 mapel + nilai_sikap + nilai_karakter`() {
        val csvHeader = "nis,nama_siswa,kelas,semester," +
                "Pendidikan Agama,Pendidikan Pancasila,Bahasa Indonesia,Matematika," +
                "Fisika,Kimia,Biologi,Sosiologi,Ekonomi,Sejarah,Geografi," +
                "Bahasa Inggris,PJOK,Informatika,Seni Budaya,nilai_sikap,nilai_karakter,total_nilai,rata_rata"

        val dataRow = "2026001,Siswa Fiktif 1,X-A,Ganjil," +
                "85,88,90,92,80,82,84,86,88,90,92,85,87,89,91,95,96,2000,87.5"

        val csvText = "$csvHeader\n$dataRow"

        val summary = ScoreValidator.processCsvSummary(
            csvContent = csvText,
            assignedSubjects = allMasterSubjects
        )

        assertEquals(1, summary.totalRows)
        assertEquals(15, summary.validRowCount)
        assertEquals(1, summary.uniqueStudentCount)
        assertEquals(15, summary.parsedSubjects.size)

        val agamaScore = summary.validScores.find { it.subjectId == "subj_agama" }
        assertNotNull(agamaScore)
        assertEquals(85.0, agamaScore?.nilaiAkhir ?: 0.0, 0.01)
        assertEquals(95.0, agamaScore?.sikap ?: 0.0, 0.01)
        assertEquals(96.0, agamaScore?.karakter ?: 0.0, 0.01)

        val infoScore = summary.validScores.find { it.subjectId == "subj_informatika" }
        assertNotNull(infoScore)
        assertEquals("subj_informatika", infoScore?.subjectId)
        assertEquals(89.0, infoScore?.nilaiAkhir ?: 0.0, 0.01)
    }

    @Test
    fun `2 Test kolom A tanpa header tapi berisi NIS`() {
        val csvHeader = ",nama_siswa,kelas,semester,Matematika,Bahasa Indonesia"
        val dataRow = "09231,Siswa NoHeader,X-A,Ganjil,85,90"
        val csvText = "$csvHeader\n$dataRow"

        val summary = ScoreValidator.processCsvSummary(
            csvContent = csvText,
            assignedSubjects = allMasterSubjects
        )

        assertEquals(1, summary.totalRows)
        assertEquals(2, summary.validRowCount)
        val sampleScore = summary.validScores.first()
        assertEquals("09231", sampleScore.nis)
        assertEquals("Siswa NoHeader", sampleScore.studentName)
    }

    @Test
    fun `3 Test titik koma dan koma desimal`() {
        val csvText = "nis;nama_siswa;kelas;semester;Matematika;nilai_sikap\n" +
                "2026002;Siswa Desimal;X-A;Ganjil;85,5;90,2"

        val summary = ScoreValidator.processCsvSummary(
            csvContent = csvText,
            assignedSubjects = allMasterSubjects
        )

        assertEquals(1, summary.totalRows)
        assertEquals(1, summary.validRowCount)
        val score = summary.validScores.first()
        assertEquals(85.5, score.nilaiAkhir, 0.01)
        assertEquals(90.2, score.sikap ?: 0.0, 0.01)
    }

    @Test
    fun `4 Test tanda kutip pada teks CSV`() {
        val csvText = "\"nis\",\"nama_siswa\",\"kelas\",\"semester\",\"Matematika\"\n" +
                "\"2026003\",\"Siswa, Kutip A.\",\"X-A\",\"Ganjil\",\"88.0\""

        val summary = ScoreValidator.processCsvSummary(
            csvContent = csvText,
            assignedSubjects = allMasterSubjects
        )

        assertEquals(1, summary.totalRows)
        assertEquals(1, summary.validRowCount)
        val score = summary.validScores.first()
        assertEquals("2026003", score.nis)
        assertEquals("Siswa, Kutip A.", score.studentName)
        assertEquals(88.0, score.nilaiAkhir, 0.01)
    }

    @Test
    fun `5 Test NIS ganda dalam satu file dilaporkan sebagai error`() {
        val csvText = "nis,nama_siswa,kelas,semester,Matematika\n" +
                "2026004,Siswa Pertama,X-A,Ganjil,80\n" +
                "2026004,Siswa Ganda,X-A,Ganjil,90"

        val summary = ScoreValidator.processCsvSummary(
            csvContent = csvText,
            assignedSubjects = allMasterSubjects
        )

        assertEquals(1, summary.errors.size)
        assertTrue(summary.errors.first().contains("NIS '2026004' ganda"))
        assertEquals(1, summary.uniqueStudentCount)
        assertEquals(1, summary.validScores.size)
    }

    @Test
    fun `6 Test nilai di luar 0-100`() {
        val csvText = "nis,nama_siswa,kelas,semester,Matematika\n" +
                "2026005,Siswa Invalid,X-A,Ganjil,150"

        val summary = ScoreValidator.processCsvSummary(
            csvContent = csvText,
            assignedSubjects = allMasterSubjects
        )

        assertEquals(1, summary.errors.size)
        assertTrue(summary.errors.first().contains("150"))
        assertEquals(0, summary.validRowCount)
    }

    @Test
    fun `7 Test mapel di luar penugasan dilewati`() {
        val teacherAssignments = listOf(
            SubjectEntity(id = "subj_matematika_10", name = "Matematika")
        )

        val csvText = "nis,nama_siswa,kelas,semester,Matematika,Fisika,Kimia\n" +
                "2026006,Siswa Penugasan,X-A,Ganjil,85,90,95"

        val summary = ScoreValidator.processCsvSummary(
            csvContent = csvText,
            assignedSubjects = teacherAssignments
        )

        assertEquals(1, summary.validScores.size)
        assertEquals("subj_matematika_10", summary.validScores.first().subjectId)
        assertEquals(2, summary.skippedSubjects.size)
        assertTrue(summary.skippedSubjects.contains("Fisika"))
        assertTrue(summary.skippedSubjects.contains("Kimia"))
    }

    @Test
    fun `8 Test total_nilai dan rata_rata dihitung ulang oleh sistem`() {
        val csvText = "nis,nama_siswa,kelas,semester,Matematika,Bahasa Indonesia,total_nilai,rata_rata\n" +
                "2026007,Siswa HitungUlang,X-A,Ganjil,80,90,999,99.9"

        val summary = ScoreValidator.processCsvSummary(
            csvContent = csvText,
            assignedSubjects = allMasterSubjects
        )

        val matScore = summary.validScores.find { it.subjectId == "subj_matematika_10" }?.nilaiAkhir ?: 0.0
        val bindoScore = summary.validScores.find { it.subjectId == "subj_bindo_10" }?.nilaiAkhir ?: 0.0

        assertEquals(80.0, matScore, 0.01)
        assertEquals(90.0, bindoScore, 0.01)

        val matStat = summary.parsedSubjects.find { it.subjectId == "subj_matematika_10" }
        val bindoStat = summary.parsedSubjects.find { it.subjectId == "subj_bindo_10" }

        assertEquals(80.0, matStat?.averageScore ?: 0.0, 0.01)
        assertEquals(90.0, bindoStat?.averageScore ?: 0.0, 0.01)
    }

    @Test
    fun `9 Test Informatika tidak lagi menjadi Matematika`() {
        val normInfo = AcademicNormalizer.normalizeSubjectId("Informatika")
        assertEquals("subj_informatika", normInfo)

        val normMat = AcademicNormalizer.normalizeSubjectId("Matematika")
        assertEquals("subj_matematika_10", normMat)

        val csvText = "nis,nama_siswa,kelas,semester,Informatika\n" +
                "2026008,Siswa Info,X-A,Ganjil,88"

        val summary = ScoreValidator.processCsvSummary(
            csvContent = csvText,
            assignedSubjects = allMasterSubjects
        )
        val score = summary.validScores.first()
        assertEquals("subj_informatika", score.subjectId)
        assertNotEquals("subj_matematika_10", score.subjectId)
    }

    @Test
    fun `10 Test normalisasi kelas dan semester dari CSV`() {
        val normCls1 = AcademicNormalizer.normalizeClassId("X-A")
        val normCls2 = AcademicNormalizer.normalizeClassId("kelas X-B")
        assertEquals("kelas_xa", normCls1)
        assertEquals("kelas_xb", normCls2)

        val normPer1 = AcademicNormalizer.normalizePeriodId("Ganjil")
        val normPer2 = AcademicNormalizer.normalizePeriodId("Semester 2")
        assertEquals("periode_ganjil", normPer1)
        assertEquals("periode_genap", normPer2)
    }

    @Test
    fun `11 Test unggah ulang mengganti seluruh daftar`() = runBlocking {
        val oldScores = listOf(
            Score(id = "sc_kelas_xa_subj_matematika_10_periode_ganjil_komp_1_2026001", nis = "2026001", studentId = "2026001", studentName = "Siswa Lama 1", subjectId = "subj_matematika_10", classId = "kelas_xa", periodId = "periode_ganjil", scoreValue = 70.0, nilaiAkhir = 70.0),
            Score(id = "sc_kelas_xa_subj_matematika_10_periode_ganjil_komp_1_2026002", nis = "2026002", studentId = "2026002", studentName = "Siswa Lama 2", subjectId = "subj_matematika_10", classId = "kelas_xa", periodId = "periode_ganjil", scoreValue = 75.0, nilaiAkhir = 75.0)
        )

        val newScores = listOf(
            Score(id = "sc_kelas_xa_subj_matematika_10_periode_ganjil_komp_1_2026003", nis = "2026003", studentId = "2026003", studentName = "Siswa Baru 3", subjectId = "subj_matematika_10", classId = "kelas_xa", periodId = "periode_ganjil", scoreValue = 85.0, nilaiAkhir = 85.0)
        )

        val resOld = ScoreRepository.saveScoresBatchMultiSubject("GURU", "guru_01", "kelas_xa", "periode_ganjil", "komp_1", oldScores)
        assertTrue(resOld.isSuccess)

        val resNew = ScoreRepository.saveScoresBatchMultiSubject("GURU", "guru_01", "kelas_xa", "periode_ganjil", "komp_1", newScores)
        assertTrue(resNew.isSuccess)

        val currentMatScores = ScoreRepository.scoresState.value.filter { it.classId == "kelas_xa" && it.subjectId == "subj_matematika_10" && it.periodId == "periode_ganjil" }
        assertEquals(1, currentMatScores.size)
        assertEquals("2026003", currentMatScores.first().nis)
    }

    @Test
    fun `12 Test error batch tidak dilaporkan sukses`() = runBlocking {
        val invalidScoreList = listOf(
            Score(id = "sc_1", nis = "2026009", studentId = "2026009", studentName = "Siswa Err", subjectId = "subj_matematika_10", classId = "kelas_xa", periodId = "periode_ganjil", scoreValue = 199.0, nilaiAkhir = 199.0)
        )

        val result = ScoreRepository.saveScoresBatchMultiSubject("GURU", "guru_01", "kelas_xa", "periode_ganjil", "komp_1", invalidScoreList)
        assertTrue(result.isFailure)
        assertNotNull(result.exceptionOrNull())
    }
}
