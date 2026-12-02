package com.example.kawansekolah.domain

data class CsvParseResult(
    val lineNumber: Int,
    val studentId: String,
    val studentName: String,
    val score: Double,
    val scoreType: String,
    val isValid: Boolean,
    val errorMessage: String? = null
)

object ScoreValidator {

    fun validateScore(score: Double): Boolean {
        return score in 0.0..100.0
    }

    fun parseScoreInput(input: String): Pair<Boolean, Double?> {
        val clean = input.trim().replace("\uFEFF", "").replace(",", ".")
        val score = clean.toDoubleOrNull()
        return if (score != null && validateScore(score)) {
            Pair(true, score)
        } else {
            Pair(false, null)
        }
    }

    fun parseCsvRow(lineNumber: Int, line: String): CsvParseResult {
        val trimmed = line.trim().replace("\uFEFF", "").replace("\uFFFE", "")
        if (trimmed.isBlank() || trimmed.startsWith("#")) {
            return CsvParseResult(
                lineNumber = lineNumber,
                studentId = "",
                studentName = "",
                score = 0.0,
                scoreType = "",
                isValid = false,
                errorMessage = "Baris kosong atau komentar"
            )
        }

        val delimiter = if (trimmed.contains(";")) ";" else ","
        val tokens = trimmed.split(delimiter).map { it.trim().removeSurrounding("\"") }

        if (tokens.size < 3) {
            return CsvParseResult(
                lineNumber = lineNumber,
                studentId = tokens.getOrElse(0) { "" },
                studentName = tokens.getOrElse(1) { "" },
                score = 0.0,
                scoreType = "KUIS_HARIAN",
                isValid = false,
                errorMessage = "Format kolom tidak sesuai. Minimal: ID/NIS, Nama, Nilai"
            )
        }

        val studentId = tokens[0]
        val studentName = tokens[1]
        val rawScore = tokens[2].replace(",", ".")
        val rawType = tokens.getOrElse(3) { "KUIS_HARIAN" }.trim().uppercase()

        if (studentId.isBlank()) {
            return CsvParseResult(
                lineNumber = lineNumber,
                studentId = "",
                studentName = studentName,
                score = 0.0,
                scoreType = "KUIS_HARIAN",
                isValid = false,
                errorMessage = "ID/NIS Siswa tidak boleh kosong"
            )
        }

        val scoreVal = rawScore.toDoubleOrNull()
        if (scoreVal == null || !validateScore(scoreVal)) {
            return CsvParseResult(
                lineNumber = lineNumber,
                studentId = studentId,
                studentName = studentName,
                score = scoreVal ?: 0.0,
                scoreType = "KUIS_HARIAN",
                isValid = false,
                errorMessage = "Nilai '$rawScore' tidak valid (harus angka 0.0 - 100.0)"
            )
        }

        val scoreType = when {
            rawType == "KARAKTER" || rawType == "SIKAP" -> "KARAKTER"
            rawType == "KUIS_HARIAN" || rawType == "KUIS" || rawType == "HARIAN" -> "KUIS_HARIAN"
            else -> ""
        }

        if (scoreType.isBlank()) {
            return CsvParseResult(
                lineNumber = lineNumber,
                studentId = studentId,
                studentName = studentName,
                score = scoreVal,
                scoreType = rawType,
                isValid = false,
                errorMessage = "Jenis nilai '$rawType' tidak valid. Gunakan KUIS_HARIAN atau KARAKTER"
            )
        }

        return CsvParseResult(
            lineNumber = lineNumber,
            studentId = studentId,
            studentName = studentName,
            score = scoreVal,
            scoreType = scoreType,
            isValid = true,
            errorMessage = null
        )
    }

    fun validateCsvContent(csvContent: String): List<CsvParseResult> {
        val cleanContent = csvContent.replace("\uFEFF", "").replace("\uFFFE", "").replace("\r", "")
        val lines = cleanContent.lines()
        val results = mutableListOf<CsvParseResult>()

        lines.forEachIndexed { index, line ->
            val lineNumber = index + 1
            val trimmed = line.trim().lowercase()
            val isHeader = trimmed.startsWith("studentid") ||
                    trimmed.startsWith("id") ||
                    trimmed.startsWith("nis") ||
                    trimmed.startsWith("no")

            if (trimmed.isNotBlank() && !isHeader) {
                results.add(parseCsvRow(lineNumber, line))
            }
        }
        return results
    }
}
