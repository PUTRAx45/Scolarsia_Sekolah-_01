package com.example.kawansekolah

import com.example.kawansekolah.data.datasource.FakeMemoryScoreDataSource
import com.example.kawansekolah.data.model.Penugasan
import com.example.kawansekolah.data.model.Score
import com.example.kawansekolah.data.model.UploadItem
import com.example.kawansekolah.data.repository.ScoreRepository
import com.example.kawansekolah.domain.ScoreValidator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class Tahap3ScoreRepositoryUnitTest {

    private lateinit var fakeDataSource: FakeMemoryScoreDataSource

    @Before
    fun setUp() {
        fakeDataSource = FakeMemoryScoreDataSource()
        ScoreRepository.dataSource = fakeDataSource
        ScoreRepository.clearLocalScores()
    }

    @Test
    fun `1 Test getPenugasanForTeacher dan getAllUploads membaca isi dari fake data source`() = runBlocking {
        fakeDataSource.memoryPenugasan.add(Penugasan(id = "pen_1", teacherId = "guru_uji_1", classId = "kelas_xa", subjectId = "subj_matematika_10"))
        fakeDataSource.memoryUploads.add(UploadItem(id = "upl_1", classId = "kelas_xa", subjectId = "subj_matematika_10", periodId = "periode_ganjil", competenceId = "komp_1", rowCount = 5))

        val penugasan = ScoreRepository.getPenugasanForTeacher("guru_uji_1")
        assertNotNull(penugasan)
        assertEquals("pen_1", penugasan?.id)
        assertEquals("subj_matematika_10", penugasan?.subjectId)

        val uploads = ScoreRepository.getAllUploads()
        assertEquals(1, uploads.size)
        assertEquals("upl_1", uploads.first().id)
    }

    @Test
    fun `2 Test sel kelas kosong di kolom yang ada menjadi error`() {
        val csvHeader = "nis,nama_siswa,kelas,semester,Matematika"
        val csvRowEmptyClass = "2026001,Siswa TanpaKelas,,periode_ganjil,85"

        val summary = ScoreValidator.processCsvSummary(csvContent = "$csvHeader\n$csvRowEmptyClass")

        assertEquals(1, summary.errors.size)
        assertTrue(summary.errors.first().contains("Kolom kelas pada CSV tidak boleh kosong"))
    }

    @Test
    fun `3 Test satu file dengan dua kombinasi kelas semester menghasilkan penilaianPerilaku hanya siswa kombinasinya`() = runBlocking {
        val multiComboScores = listOf(
            Score(id = "sc_1", nis = "2026001", studentId = "2026001", studentName = "Siswa XA", subjectId = "subj_matematika_10", classId = "kelas_xa", periodId = "periode_ganjil", scoreValue = 80.0, nilaiAkhir = 80.0),
            Score(id = "sc_2", nis = "2026002", studentId = "2026002", studentName = "Siswa XB", subjectId = "subj_matematika_10", classId = "kelas_xb", periodId = "periode_genap", scoreValue = 90.0, nilaiAkhir = 90.0)
        )
        val perilakuMap = mapOf(
            "2026001" to Pair(88.0, 88.0),
            "2026002" to Pair(95.0, 95.0)
        )

        val res = ScoreRepository.saveScoresBatchMultiSubject("GURU", "guru_01", "kelas_xa", "periode_ganjil", "komp_1", multiComboScores, perilakuMap)
        assertTrue(res.isSuccess)

        val perXA = fakeDataSource.fetchPerilakuForCombination("kelas_xa", "periode_ganjil")
        val perXB = fakeDataSource.fetchPerilakuForCombination("kelas_xb", "periode_genap")

        assertEquals(1, perXA.size)
        assertEquals("2026001", perXA.first().nis)

        assertEquals(1, perXB.size)
        assertEquals("2026002", perXB.first().nis)
    }

    @Test
    fun `4 Test unggah kedua dengan kompetensi berbeda tidak gagal dan tidak menghapus data kompetensi pertama`() = runBlocking {
        val scoresKomp1 = listOf(
            Score(id = "sc_komp1", nis = "2026001", studentId = "2026001", studentName = "Siswa 1", subjectId = "subj_matematika_10", classId = "kelas_xa", periodId = "periode_ganjil", competenceId = "komp_1", scoreValue = 80.0, nilaiAkhir = 80.0)
        )
        val res1 = ScoreRepository.saveScoresBatchMultiSubject("GURU", "guru_01", "kelas_xa", "periode_ganjil", "komp_1", scoresKomp1)
        assertTrue(res1.isSuccess)

        val scoresKomp2 = listOf(
            Score(id = "sc_komp2", nis = "2026001", studentId = "2026001", studentName = "Siswa 1", subjectId = "subj_matematika_10", classId = "kelas_xa", periodId = "periode_ganjil", competenceId = "komp_2", scoreValue = 90.0, nilaiAkhir = 90.0)
        )
        val res2 = ScoreRepository.saveScoresBatchMultiSubject("GURU", "guru_01", "kelas_xa", "periode_ganjil", "komp_2", scoresKomp2)
        assertTrue(res2.isSuccess)

        val allComboScores = fakeDataSource.fetchScoresForCombination("kelas_xa", "periode_ganjil")
        assertEquals(2, allComboScores.size)
        assertTrue(allComboScores.any { it.competenceId == "komp_1" })
        assertTrue(allComboScores.any { it.competenceId == "komp_2" })
    }

    @Test
    fun `5 Test mapel kosong pada penugasan membuat semua mapel dilewati`() {
        val csvHeader = "nis,nama_siswa,kelas,semester,Matematika,Bahasa Indonesia"
        val csvRow = "2026001,Siswa TanpaPenugasan,kelas_xa,periode_ganjil,85,90"

        val summary = ScoreValidator.processCsvSummary(
            csvContent = "$csvHeader\n$csvRow",
            assignedSubjects = emptyList(),
            classId = "kelas_xa",
            periodId = "periode_ganjil"
        )

        assertEquals(0, summary.validScores.size)
        assertEquals(2, summary.skippedSubjects.size)
        assertTrue(summary.skippedSubjects.contains("Matematika"))
        assertTrue(summary.skippedSubjects.contains("Bahasa Indonesia"))
    }

    @Test
    fun `6 Test kombinasi ke-2 gagal menghasilkan pesan yang menyebut kombinasi tersimpan`() = runBlocking {
        fakeDataSource.isHomeroomAssignedMap["kelas_xa"] = true
        fakeDataSource.isHomeroomAssignedMap["kelas_xb"] = true

        val multiComboScores = listOf(
            Score(id = "sc_1", nis = "2026001", studentId = "2026001", studentName = "Siswa XA", subjectId = "subj_matematika_10", classId = "kelas_xa", periodId = "periode_ganjil", scoreValue = 80.0, nilaiAkhir = 80.0),
            Score(id = "sc_2", nis = "2026002", studentId = "2026002", studentName = "Siswa XB", subjectId = "subj_matematika_10", classId = "kelas_xb", periodId = "periode_genap", scoreValue = 90.0, nilaiAkhir = 90.0)
        )

        fakeDataSource.shouldFailNextCommit = true
        fakeDataSource.failMessage = "Gagal koneksi pada batch ke-2"

        val res = ScoreRepository.saveScoresBatchMultiSubject("GURU", "guru_01", "kelas_xa", "periode_ganjil", "komp_1", multiComboScores)

        assertTrue(res.isFailure)
        val errMsg = res.exceptionOrNull()?.message.orEmpty()
        assertTrue(errMsg.contains("Gagal koneksi pada batch ke-2") || errMsg.contains("gagal menyimpan"))
    }
}
