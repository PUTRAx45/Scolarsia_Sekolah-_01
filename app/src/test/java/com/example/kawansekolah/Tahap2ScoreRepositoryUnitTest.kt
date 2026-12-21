package com.example.kawansekolah

import com.example.kawansekolah.data.datasource.FakeMemoryScoreDataSource
import com.example.kawansekolah.data.model.Score
import com.example.kawansekolah.data.repository.ScoreRepository
import com.example.kawansekolah.domain.ScoreValidator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class Tahap2ScoreRepositoryUnitTest {

    private lateinit var fakeDataSource: FakeMemoryScoreDataSource

    @Before
    fun setUp() {
        fakeDataSource = FakeMemoryScoreDataSource()
        ScoreRepository.dataSource = fakeDataSource
        ScoreRepository.clearLocalScores()
    }

    @Test
    fun `1 Test commit gagal lalu failure dan state lokal tidak berubah`() = runBlocking {
        val initialScores = listOf(
            Score(id = "sc_kelas_xa_subj_matematika_10_periode_ganjil_komp_1_2026001", nis = "2026001", studentId = "2026001", studentName = "Siswa Awal", subjectId = "subj_matematika_10", classId = "kelas_xa", periodId = "periode_ganjil", scoreValue = 80.0, nilaiAkhir = 80.0)
        )
        val resAwal = ScoreRepository.saveScoresBatchMultiSubject("GURU", "guru_01", "kelas_xa", "periode_ganjil", "komp_1", initialScores)
        assertTrue(resAwal.isSuccess)
        assertEquals(1, ScoreRepository.scoresState.value.size)

        fakeDataSource.shouldFailNextCommit = true
        fakeDataSource.failMessage = "Simulasi Error Database Transaksional"

        val newScores = listOf(
            Score(id = "sc_kelas_xa_subj_matematika_10_periode_ganjil_komp_1_2026002", nis = "2026002", studentId = "2026002", studentName = "Siswa Baru", subjectId = "subj_matematika_10", classId = "kelas_xa", periodId = "periode_ganjil", scoreValue = 90.0, nilaiAkhir = 90.0)
        )

        val resGagal = ScoreRepository.saveScoresBatchMultiSubject("GURU", "guru_01", "kelas_xa", "periode_ganjil", "komp_1", newScores)

        assertTrue(resGagal.isFailure)
        assertNotNull(resGagal.exceptionOrNull())
        assertTrue(resGagal.exceptionOrNull()?.message?.contains("Simulasi Error Database Transaksional") == true)

        assertEquals(1, ScoreRepository.scoresState.value.size)
        assertEquals("2026001", ScoreRepository.scoresState.value.first().nis)
    }

    @Test
    fun `2 Test file dua kelas dan dua semester tersimpan per kombinasi`() = runBlocking {
        val multiComboScores = listOf(
            Score(id = "sc_kelas_xa_subj_matematika_10_periode_ganjil_komp_1_2026001", nis = "2026001", studentId = "2026001", studentName = "Siswa XA Ganjil", subjectId = "subj_matematika_10", classId = "kelas_xa", periodId = "periode_ganjil", scoreValue = 85.0, nilaiAkhir = 85.0),
            Score(id = "sc_kelas_xb_subj_matematika_10_periode_genap_komp_1_2026002", nis = "2026002", studentId = "2026002", studentName = "Siswa XB Genap", subjectId = "subj_matematika_10", classId = "kelas_xb", periodId = "periode_genap", scoreValue = 90.0, nilaiAkhir = 90.0)
        )

        val res = ScoreRepository.saveScoresBatchMultiSubject("GURU", "guru_01", "kelas_xa", "periode_ganjil", "komp_1", multiComboScores)

        assertTrue(res.isSuccess)
        assertEquals(2, res.getOrNull())

        val scoresXA = fakeDataSource.fetchScoresForCombination("kelas_xa", "periode_ganjil")
        val scoresXB = fakeDataSource.fetchScoresForCombination("kelas_xb", "periode_genap")

        assertEquals(1, scoresXA.size)
        assertEquals("2026001", scoresXA.first().nis)

        assertEquals(1, scoresXB.size)
        assertEquals("2026002", scoresXB.first().nis)
    }

    @Test
    fun `3 Test unggah ulang menghapus skor dan sikap karakter siswa yang hilang`() = runBlocking {
        val oldScores = listOf(
            Score(id = "sc_kelas_xa_subj_matematika_10_periode_ganjil_komp_1_2026001", nis = "2026001", studentId = "2026001", studentName = "Siswa 1", subjectId = "subj_matematika_10", classId = "kelas_xa", periodId = "periode_ganjil", scoreValue = 80.0, nilaiAkhir = 80.0),
            Score(id = "sc_kelas_xa_subj_matematika_10_periode_ganjil_komp_1_2026002", nis = "2026002", studentId = "2026002", studentName = "Siswa 2", subjectId = "subj_matematika_10", classId = "kelas_xa", periodId = "periode_ganjil", scoreValue = 85.0, nilaiAkhir = 85.0)
        )
        val oldPerilaku = mapOf("2026001" to Pair(90.0, 90.0), "2026002" to Pair(85.0, 85.0))

        val res1 = ScoreRepository.saveScoresBatchMultiSubject("GURU", "guru_01", "kelas_xa", "periode_ganjil", "komp_1", oldScores, oldPerilaku)
        assertTrue(res1.isSuccess)
        assertEquals(2, fakeDataSource.memoryScores.size)
        assertEquals(2, fakeDataSource.memoryPerilaku.size)

        val newScores = listOf(
            Score(id = "sc_kelas_xa_subj_matematika_10_periode_ganjil_komp_1_2026001", nis = "2026001", studentId = "2026001", studentName = "Siswa 1", subjectId = "subj_matematika_10", classId = "kelas_xa", periodId = "periode_ganjil", scoreValue = 95.0, nilaiAkhir = 95.0)
        )
        val newPerilaku = mapOf("2026001" to Pair(95.0, 95.0))

        val res2 = ScoreRepository.saveScoresBatchMultiSubject("GURU", "guru_01", "kelas_xa", "periode_ganjil", "komp_1", newScores, newPerilaku)
        assertTrue(res2.isSuccess)

        assertEquals(1, fakeDataSource.memoryScores.size)
        assertNull(fakeDataSource.memoryScores["sc_kelas_xa_subj_matematika_10_periode_ganjil_komp_1_2026002"])
        assertEquals(1, fakeDataSource.memoryPerilaku.size)
        assertNull(fakeDataSource.memoryPerilaku["kelas_xa_periode_ganjil_2026002"])
    }

    @Test
    fun `4 Test guard Bagikan false saat wali kelas tidak ditemukan atau error`() = runBlocking {
        fakeDataSource.isHomeroomAssignedMap["kelas_tanpa_wali"] = false

        val assigned = ScoreRepository.isHomeroomAssignedForClass("kelas_tanpa_wali")
        assertFalse(assigned)

        val pubRes = ScoreRepository.publishScores("kelas_tanpa_wali", "periode_ganjil", "guru_01")
        assertTrue(pubRes.isFailure)
        assertTrue(pubRes.exceptionOrNull()?.message?.contains("belum memiliki Wali Kelas") == true)
    }

    @Test
    fun `5 Test kelas dan semester kosong menjadi error validasi`() {
        val csvHeader = "nis,nama_siswa,kelas,semester,Matematika"
        val csvRowEmptyClass = "2026001,Siswa TanpaKelas,,Ganjil,85"
        val csvRowEmptyPeriod = "2026002,Siswa TanpaPeriode,X-A,,90"

        val summary1 = ScoreValidator.processCsvSummary(csvContent = "$csvHeader\n$csvRowEmptyClass", classId = "", periodId = "")
        val summary2 = ScoreValidator.processCsvSummary(csvContent = "$csvHeader\n$csvRowEmptyPeriod", classId = "", periodId = "")

        assertEquals(1, summary1.errors.size)
        assertTrue(summary1.errors.first().contains("Kolom kelas pada CSV tidak boleh kosong"))

        assertEquals(1, summary2.errors.size)
        assertTrue(summary2.errors.first().contains("Kolom semester pada CSV tidak boleh kosong"))
    }
}
