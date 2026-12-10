package com.example.kawansekolah

import com.example.kawansekolah.data.repository.ScoreRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EmptyScoresProgressUnitTest {

    @Before
    fun setup() {
        ScoreRepository.clearLocalScores()
    }

    @Test
    fun `1 empty localScores returns zero evaluated count and empty students list`() {
        val scoresState = ScoreRepository.scoresState.value
        assertTrue(scoresState.isEmpty())

        val evaluatedCount = scoresState.map { it.studentId }.distinct().size
        assertEquals(0, evaluatedCount)

        val studentsFromScores = ScoreRepository.getStudentsFromScores("kelas_xa")
        assertTrue(studentsFromScores.isEmpty())
    }

    @Test
    fun `2 progress string when empty is Belum ada file nilai diunggah`() {
        val scoresState = ScoreRepository.scoresState.value
        val hasUploadedScores = scoresState.isNotEmpty()

        val mainProgressText = if (hasUploadedScores) {
            val count = scoresState.map { it.studentId }.distinct().size
            "$count / $count siswa sudah dinilai"
        } else {
            "Belum ada file nilai diunggah"
        }

        assertEquals("Belum ada file nilai diunggah", mainProgressText)
    }
}
