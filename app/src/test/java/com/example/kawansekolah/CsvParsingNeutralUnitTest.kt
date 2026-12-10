package com.example.kawansekolah

import com.example.kawansekolah.domain.ScoreValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvParsingNeutralUnitTest {

    @Test
    fun `1 validateCsvContent parses 15 neutral rows correctly from in-memory string`() {
        val header = "nim,nama,tugas,uts,uas,nilai_akhir,grade"
        val dataRows = (1..15).joinToString("\n") { index ->
            val nis = "20260${String.format("%02d", index)}"
            "$nis,Siswa Uji $index,85,80,88,84.7,A"
        }
        val csvString = "$header\n$dataRows"

        val results = ScoreValidator.validateCsvContent(csvString)

        assertEquals(15, results.size)
        assertTrue(results.all { it.isValid })
        assertEquals("2026001", results.first().studentId)
        assertEquals("Siswa Uji 1", results.first().studentName)
        assertEquals("2026015", results.last().studentId)
        assertEquals("Siswa Uji 15", results.last().studentName)
    }
}
