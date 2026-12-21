package com.example.kawansekolah

import com.example.kawansekolah.data.model.Score
import com.example.kawansekolah.data.repository.ScoreRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class ScoreBatchUpsertUnitTest {

    @Before
    fun setup() {
        ScoreRepository.dataSource = com.example.kawansekolah.data.datasource.FakeMemoryScoreDataSource()
        ScoreRepository.clearLocalScores()
    }

    @Test
    fun `1 batch upload twice with 15 rows results in exactly 15 scores in memory`() = runBlocking {
        val scoresList = (1..15).map { index ->
            val nis = "20260${String.format("%02d", index)}"
            Score(
                studentId = nis,
                nis = nis,
                studentName = "Siswa Uji $index",
                teacherId = "guru_01",
                subjectId = "subj_matematika_10",
                classId = "kelas_xa",
                competenceId = "komp_1",
                periodId = "periode_ganjil",
                scoreType = "REKAP_NILAI",
                scoreValue = 85.0 + index,
                tugas = 80.0,
                uts = 85.0,
                uas = 90.0,
                nilaiAkhir = 85.0 + index,
                grade = "A",
                rowIndex = index
            )
        }

        val res1 = ScoreRepository.saveScoresBatch("GURU", "guru_01", "guru_01", scoresList)
        assertEquals(15, res1.getOrNull())
        assertEquals(15, ScoreRepository.scoresState.value.size)

        val res2 = ScoreRepository.saveScoresBatch("GURU", "guru_01", "guru_01", scoresList)
        assertEquals(15, res2.getOrNull())
        assertEquals(15, ScoreRepository.scoresState.value.size)
    }
}
