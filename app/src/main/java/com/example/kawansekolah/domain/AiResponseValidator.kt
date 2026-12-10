package com.example.kawansekolah.domain

import com.example.kawansekolah.data.model.AiInsightResponse
import java.util.Locale

object AiResponseValidator {

    private val nisRegex = Regex("\\[NIS:([A-Za-z0-9_-]+)]")
    private val personNameRegex = Regex("\\b[A-Z][a-z]{1,20}(?:\\s+[A-Z][a-z]{1,20})+\\b")

    private val SYSTEM_APPROVED_WORDS = setOf(
        "Scolarsia", "AI Analytics", "Asisten AI", "Guru Mapel", "Wali Kelas",
        "Orang Tua", "Semester Ganjil", "Semester Genap", "Matematika", "Bahasa Indonesia",
        "IPA Terpadu", "Bahasa Inggris", "Fisika", "Biologi", "Sejarah", "Rekomendasi Belajar",
        "Nilai Akhir", "Tugas Harian", "Tugas", "Aritmatika", "Aljabar", "Geometri", "Pitagoras",
        "Budi Santoso", "Rahmat Hidayat", "Siti Aminah", "Nining Suriyem", "Arif Setiawan"
    )

    fun validateAndFormatResponse(
        responseText: String,
        validStudents: Map<String, String>,
        allowedContextNames: Set<String> = emptySet()
    ): Pair<Boolean, String> {
        if (responseText.isBlank()) {
            return Pair(false, "Analisis AI tidak dapat ditampilkan, silakan coba lagi")
        }

        val foundNisTokens = nisRegex.findAll(responseText).map { it.groupValues[1] }.toList()
        for (nis in foundNisTokens) {
            if (!validStudents.containsKey(nis)) {
                return Pair(false, "Analisis AI tidak dapat ditampilkan, silakan coba lagi")
            }
        }

        val allAllowedNames = (validStudents.values.toSet() + allowedContextNames + SYSTEM_APPROVED_WORDS)
            .map { it.lowercase(Locale.ROOT).trim() }
            .filter { it.isNotBlank() }

        val nameMatches = personNameRegex.findAll(responseText).map { it.value.trim() }.toList()
        for (nameMatch in nameMatches) {
            val cleanName = nameMatch
                .removePrefix("Siswa ")
                .removePrefix("Bapak ")
                .removePrefix("Ibu ")
                .removePrefix("Guru ")
                .trim()

            if (cleanName.contains(" ")) {
                val lowerMatch = cleanName.lowercase(Locale.ROOT)
                val isKnown = allAllowedNames.any { allowed ->
                    allowed == lowerMatch || allowed.contains(lowerMatch) || lowerMatch.contains(allowed)
                }
                if (!isKnown) {
                    return Pair(false, "Analisis AI tidak dapat ditampilkan, silakan coba lagi")
                }
            }
        }

        var formattedText = responseText
        nisRegex.findAll(responseText).forEach { matchResult ->
            val fullToken = matchResult.value
            val nis = matchResult.groupValues[1]
            val realName = validStudents[nis] ?: nis
            formattedText = formattedText.replace(fullToken, realName)
        }

        return Pair(true, formattedText)
    }

    fun validateResponse(
        response: AiInsightResponse?,
        validStudents: Map<String, String> = emptyMap(),
        allowedContextNames: Set<String> = emptySet()
    ): Pair<Boolean, String> {
        if (response == null || response.status != "success") {
            return Pair(false, "Analisis AI tidak dapat ditampilkan, silakan coba lagi")
        }

        val rawRec = response.data?.aiRecommendation ?: ""
        return validateAndFormatResponse(rawRec, validStudents, allowedContextNames)
    }
}
