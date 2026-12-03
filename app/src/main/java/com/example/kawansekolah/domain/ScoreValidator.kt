package com.example.kawansekolah.domain

import java.util.Locale

data class CsvParseResult(
    val lineNumber: Int,
    val studentId: String,
    val studentName: String,
    val score: Double,
    val scoreType: String,
    val isValid: Boolean,
    val errorMessage: String? = null
)

data class ColumnMapping(
    var idIndex: Int = -1,
    var nameIndex: Int = -1,
    var scoreIndex: Int = -1,
    var typeIndex: Int = -1,
    var tugasIndex: Int = -1,
    var utsIndex: Int = -1,
    var uasIndex: Int = -1,
    var nilaiAkhirIndex: Int = -1,
    var gradeIndex: Int = -1,
    var isWideFormat: Boolean = false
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

    fun detectColumnMapping(headerLine: String): ColumnMapping {
        val trimmed = headerLine.trim().replace("\uFEFF", "").replace("\uFFFE", "")
        val delimiter = if (trimmed.contains(";")) ";" else ","
        val tokens = trimmed.split(delimiter).map { it.trim().lowercase().removeSurrounding("\"") }

        val mapping = ColumnMapping()

        tokens.forEachIndexed { index, token ->
            when {
                token.contains("tugas") -> mapping.tugasIndex = index
                token.contains("uts") -> mapping.utsIndex = index
                token.contains("uas") -> mapping.uasIndex = index
                token.contains("nilai_akhir") || token.contains("akhir") -> mapping.nilaiAkhirIndex = index
                token.contains("grade") -> mapping.gradeIndex = index
                mapping.idIndex == -1 && (token.contains("id") || token.contains("nis") || token.contains("nim") || token.contains("no") || token.contains("code")) -> mapping.idIndex = index
                mapping.nameIndex == -1 && (token.contains("nama") || token.contains("name") || token.contains("siswa") || token.contains("murid")) -> mapping.nameIndex = index
                mapping.scoreIndex == -1 && (token.contains("nilai") || token.contains("score") || token.contains("kuis") || token.contains("point") || token.contains("angka")) -> mapping.scoreIndex = index
                mapping.typeIndex == -1 && (token.contains("jenis") || token.contains("tipe") || token.contains("type") || token.contains("kategori")) -> mapping.typeIndex = index
            }
        }

        if (mapping.tugasIndex != -1 || mapping.utsIndex != -1 || mapping.uasIndex != -1 || mapping.nilaiAkhirIndex != -1) {
            mapping.isWideFormat = true
        }

        return mapping
    }

    fun parseCsvRow(lineNumber: Int, line: String): CsvParseResult {
        val mapping = ColumnMapping(idIndex = 0, nameIndex = 1, scoreIndex = 2, typeIndex = 3)
        return parseCsvRowSmart(lineNumber, line, mapping)
    }

    fun parseCsvRowSmart(lineNumber: Int, line: String, mapping: ColumnMapping): CsvParseResult {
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

        if (tokens.isEmpty()) {
            return CsvParseResult(lineNumber, "", "", 0.0, "", false, "Baris kosong")
        }

        var detectedId = ""
        var detectedName = ""
        var detectedScore: Double? = null
        var rawType = "KUIS_HARIAN"

        if (mapping.idIndex in tokens.indices) {
            detectedId = tokens[mapping.idIndex]
        }
        if (mapping.nameIndex in tokens.indices) {
            detectedName = tokens[mapping.nameIndex]
        }

        if (mapping.isWideFormat) {
            val tugasVal = tokens.getOrNull(mapping.tugasIndex)?.replace(",", ".")?.toDoubleOrNull()
            val utsVal = tokens.getOrNull(mapping.utsIndex)?.replace(",", ".")?.toDoubleOrNull()
            val uasVal = tokens.getOrNull(mapping.uasIndex)?.replace(",", ".")?.toDoubleOrNull()
            val akhirVal = tokens.getOrNull(mapping.nilaiAkhirIndex)?.replace(",", ".")?.toDoubleOrNull()

            val components = listOfNotNull(tugasVal, utsVal, uasVal, akhirVal)
            val invalidComponent = components.firstOrNull { !validateScore(it) }

            if (invalidComponent != null) {
                return CsvParseResult(
                    lineNumber = lineNumber,
                    studentId = detectedId.ifBlank { "std_$lineNumber" },
                    studentName = detectedName.ifBlank { "Siswa $lineNumber" },
                    score = invalidComponent,
                    scoreType = "KUIS_HARIAN",
                    isValid = false,
                    errorMessage = "Komponen nilai '$invalidComponent' tidak valid (harus 0.0 - 100.0)"
                )
            }

            detectedScore = akhirVal ?: if (components.isNotEmpty()) components.average() else null
        } else {
            if (mapping.scoreIndex in tokens.indices) {
                detectedScore = tokens[mapping.scoreIndex].replace(",", ".").toDoubleOrNull()
            }
            if (mapping.typeIndex in tokens.indices) {
                rawType = tokens[mapping.typeIndex].uppercase()
            }
        }

        if (detectedScore == null) {
            tokens.forEachIndexed { idx, token ->
                val num = token.replace(",", ".").toDoubleOrNull()
                if (num != null && validateScore(num) && detectedScore == null && idx != mapping.idIndex) {
                    detectedScore = num
                }
            }
        }

        if (detectedId.isBlank()) {
            tokens.forEachIndexed { idx, token ->
                if (detectedId.isBlank() && idx != mapping.nameIndex && idx != mapping.scoreIndex) {
                    if (token.all { it.isDigit() } || token.startsWith("std", ignoreCase = true) || token.startsWith("nis", ignoreCase = true) || token.startsWith("nim", ignoreCase = true)) {
                        detectedId = token
                    }
                }
            }
        }

        if (detectedName.isBlank()) {
            tokens.forEachIndexed { idx, token ->
                if (detectedName.isBlank() && idx != mapping.idIndex && idx != mapping.scoreIndex && token.isNotBlank() && token.any { it.isLetter() }) {
                    detectedName = token
                }
            }
        }

        if (detectedId.isBlank() && detectedName.isNotBlank()) {
            detectedId = "std_${detectedName.lowercase(Locale.ROOT).replace(" ", "_")}"
        }

        if (detectedName.isBlank() && detectedId.isNotBlank()) {
            detectedName = "Siswa $detectedId"
        }

        if (detectedId.isBlank() || detectedName.isBlank()) {
            return CsvParseResult(
                lineNumber = lineNumber,
                studentId = detectedId,
                studentName = detectedName,
                score = detectedScore ?: 0.0,
                scoreType = rawType,
                isValid = false,
                errorMessage = "Format baris CSV tidak dapat diidentifikasi (wajib memuat ID/NIS, Nama, dan Nilai)"
            )
        }

        val scoreVal = detectedScore
        if (scoreVal == null || !validateScore(scoreVal)) {
            return CsvParseResult(
                lineNumber = lineNumber,
                studentId = detectedId,
                studentName = detectedName,
                score = scoreVal ?: 0.0,
                scoreType = rawType,
                isValid = false,
                errorMessage = "Nilai '${detectedScore ?: tokens.getOrNull(2) ?: "kosong"}' tidak valid (harus rentang 0.0 - 100.0)"
            )
        }

        val scoreType = when {
            rawType.contains("KARAKTER") || rawType.contains("SIKAP") -> "KARAKTER"
            rawType.contains("KUIS_HARIAN") || rawType.contains("KUIS") || rawType.contains("HARIAN") -> "KUIS_HARIAN"
            else -> ""
        }

        if (scoreType.isBlank()) {
            return CsvParseResult(
                lineNumber = lineNumber,
                studentId = detectedId,
                studentName = detectedName,
                score = scoreVal,
                scoreType = rawType,
                isValid = false,
                errorMessage = "Jenis nilai '$rawType' tidak valid. Gunakan KUIS_HARIAN atau KARAKTER"
            )
        }

        return CsvParseResult(
            lineNumber = lineNumber,
            studentId = detectedId,
            studentName = detectedName,
            score = scoreVal,
            scoreType = scoreType,
            isValid = true,
            errorMessage = null
        )
    }

    fun validateCsvContent(csvContent: String): List<CsvParseResult> {
        val cleanContent = csvContent.replace("\uFEFF", "").replace("\uFFFE", "").replace("\r", "")
        val lines = cleanContent.lines().filter { it.trim().isNotBlank() }
        if (lines.isEmpty()) return emptyList()

        val results = mutableListOf<CsvParseResult>()
        val firstLine = lines.first()

        val mapping = detectColumnMapping(firstLine)
        val hasHeader = mapping.idIndex != -1 || mapping.nameIndex != -1 || mapping.scoreIndex != -1 || mapping.isWideFormat

        val startIndex = if (hasHeader) 1 else 0

        for (i in startIndex until lines.size) {
            val line = lines[i]
            val lineNumber = i + 1
            results.add(parseCsvRowSmart(lineNumber, line, mapping))
        }

        return results
    }
}
