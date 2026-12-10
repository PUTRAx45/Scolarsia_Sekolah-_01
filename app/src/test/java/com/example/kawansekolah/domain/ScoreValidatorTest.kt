package com.example.kawansekolah.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreValidatorTest {

    @Test
    fun `validateScore returns true for valid score range`() {
        assertTrue(ScoreValidator.validateScore(0.0))
        assertTrue(ScoreValidator.validateScore(50.5))
        assertTrue(ScoreValidator.validateScore(100.0))
    }

    @Test
    fun `validateScore returns false for out of range score`() {
        assertFalse(ScoreValidator.validateScore(-1.0))
        assertFalse(ScoreValidator.validateScore(100.1))
        assertFalse(ScoreValidator.validateScore(150.0))
    }

    @Test
    fun `parseScoreInput parses valid and invalid score string`() {
        val (valid1, score1) = ScoreValidator.parseScoreInput("85.5")
        assertTrue(valid1)
        assertEquals(85.5, score1!!, 0.001)

        val (valid2, score2) = ScoreValidator.parseScoreInput("120.0")
        assertFalse(valid2)
        assertNull(score2)

        val (valid3, score3) = ScoreValidator.parseScoreInput("abc")
        assertFalse(valid3)
        assertNull(score3)
    }

    @Test
    fun `parseCsvRow validates valid CSV line correctly`() {
        val line = "std_1, Siswa Uji 1, 88.5, KUIS_HARIAN"
        val result = ScoreValidator.parseCsvRow(1, line)

        assertTrue(result.isValid)
        assertEquals("std_1", result.studentId)
        assertEquals("Siswa Uji 1", result.studentName)
        assertEquals(88.5, result.score, 0.001)
        assertEquals("KUIS_HARIAN", result.scoreType)
        assertNull(result.errorMessage)
    }

    @Test
    fun `parseCsvRow flags invalid score or format`() {
        val lineInvalidScore = "std_1, Siswa Uji 1, 120.0, KUIS_HARIAN"
        val res1 = ScoreValidator.parseCsvRow(1, lineInvalidScore)

        assertFalse(res1.isValid)
        assertNotNull(res1.errorMessage)

        val lineInvalidType = "std_1, Siswa Uji 1, 85.0, TYPE_SALAH"
        val res2 = ScoreValidator.parseCsvRow(2, lineInvalidType)

        assertFalse(res2.isValid)
        assertNotNull(res2.errorMessage)
    }

    @Test
    fun `parseCsvRow handles semicolon delimiter and decimal comma`() {
        val lineSemicolon = "std_2; Siswa Uji 2; 85,5; KARAKTER"
        val res = ScoreValidator.parseCsvRow(1, lineSemicolon)

        assertTrue(res.isValid)
        assertEquals("std_2", res.studentId)
        assertEquals("Siswa Uji 2", res.studentName)
        assertEquals(85.5, res.score, 0.001)
        assertEquals("KARAKTER", res.scoreType)
    }

    @Test
    fun `validateCsvContent strips UTF-8 BOM and ignores empty lines`() {
        val csvWithBom = "\uFEFFid,nama,nilai,jenis\nstd_1,Siswa Uji 1,90.0,KUIS_HARIAN\n\n\nstd_2,Siswa Uji 2,85.0,KARAKTER"
        val results = ScoreValidator.validateCsvContent(csvWithBom)

        assertEquals(2, results.size)
        assertTrue(results[0].isValid)
        assertEquals("std_1", results[0].studentId)
        assertTrue(results[1].isValid)
        assertEquals("std_2", results[1].studentId)
    }

    @Test
    fun `validateCsvContent handles empty content safely`() {
        val resultsEmpty = ScoreValidator.validateCsvContent("")
        assertTrue(resultsEmpty.isEmpty())

        val resultsSpaces = ScoreValidator.validateCsvContent("   \n   \r\n ")
        assertTrue(resultsSpaces.isEmpty())
    }

    @Test
    fun `validateCsvContent supports wide CSV format with components`() {
        val wideCsv = "nis,nama,tugas,uts,uas,nilai_akhir,grade\n1001,Siswa Uji 1,85,90,88,87.6,A\n1002,Siswa Uji 2,90,88,85,87.6,A"
        val results = ScoreValidator.validateCsvContent(wideCsv)

        assertEquals(2, results.size)
        assertTrue(results[0].isValid)
        assertEquals("1001", results[0].studentId)
        assertEquals("Siswa Uji 1", results[0].studentName)
        assertEquals(87.6, results[0].score, 0.001)
    }
}
