package com.example.kawansekolah.domain

import com.example.kawansekolah.data.model.AiInsightResponse
import org.junit.Assert.*
import org.junit.Test

class AiResponseValidatorTest {

    private val studentMap = mapOf(
        "2024001" to "Ahmad Fauzi",
        "2024002" to "Budi Santoso"
    )

    @Test
    fun `1 validateAndFormatResponse rejects unknown person name Rina Wulandari`() {
        val textWithUnknownName = "Siswa Rina Wulandari membutuhkan bantuan remedial."
        val (isValid, result) = AiResponseValidator.validateAndFormatResponse(textWithUnknownName, studentMap)

        assertFalse(isValid)
        assertEquals("Analisis AI tidak dapat ditampilkan, silakan coba lagi", result)
    }

    @Test
    fun `2 validateAndFormatResponse rejects unknown NIS token`() {
        val textWithUnknownNis = "Siswa [NIS:999999] memiliki nilai di bawah rata-rata."
        val (isValid, result) = AiResponseValidator.validateAndFormatResponse(textWithUnknownNis, studentMap)

        assertFalse(isValid)
        assertEquals("Analisis AI tidak dapat ditampilkan, silakan coba lagi", result)
    }

    @Test
    fun `3 validateAndFormatResponse substitutes valid NIS token with student name`() {
        val textWithValidNis = "Siswa [NIS:2024001] mencapai nilai tertinggi di kelas."
        val (isValid, result) = AiResponseValidator.validateAndFormatResponse(textWithValidNis, studentMap)

        assertTrue(isValid)
        assertEquals("Siswa Ahmad Fauzi mencapai nilai tertinggi di kelas.", result)
    }

    @Test
    fun `4 validateResponse flags null or error status`() {
        val response = AiInsightResponse(status = "error", message = "Gagal", data = null)
        val (isValid, msg) = AiResponseValidator.validateResponse(response, studentMap)

        assertFalse(isValid)
        assertEquals("Analisis AI tidak dapat ditampilkan, silakan coba lagi", msg)
    }
}
