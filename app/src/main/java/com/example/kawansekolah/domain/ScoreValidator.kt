package com.example.kawansekolah.domain

import java.util.Locale

data class CsvParseResult(
    val lineNumber: Int,
    val rowIndex: Int,
    val studentId: String,
    val studentName: String,
    val score: Double,
    val tugas: Double = 0.0,
    val uts: Double = 0.0,
    val uas: Double = 0.0,
    val nilaiAkhir: Double = 0.0,
    val grade: String = "",
    val scoreType: String,
    val subjectName: String = "",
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
    var subjectIndex: Int = -1,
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
        val tokens = trimmed.split(delimiter).map { it.trim().lowercase(Locale.ROOT).removeSurrounding("\"") }

        val mapping = ColumnMapping()

        tokens.forEachIndexed { index, token ->
            val cleanToken = token.trim().lowercase(Locale.ROOT)
            when {
                cleanToken.contains("tugas") -> mapping.tugasIndex = index
                cleanToken.contains("uts") -> mapping.utsIndex = index
                cleanToken.contains("uas") -> mapping.uasIndex = index
                cleanToken.contains("nilai_akhir") || cleanToken.contains("akhir") -> mapping.nilaiAkhirIndex = index
                cleanToken.contains("grade") -> mapping.gradeIndex = index
                cleanToken.contains("mapel") || cleanToken.contains("subject") || cleanToken.contains("mata pelajaran") -> mapping.subjectIndex = index
                mapping.idIndex == -1 && (cleanToken.contains("nim") || cleanToken.contains("nis") || cleanToken.contains("id") || cleanToken.contains("no") || cleanToken.contains("code")) -> mapping.idIndex = index
                mapping.nameIndex == -1 && (cleanToken.contains("nama") || cleanToken.contains("name") || cleanToken.contains("siswa") || cleanToken.contains("murid")) -> mapping.nameIndex = index
                mapping.scoreIndex == -1 && (cleanToken.contains("nilai") || cleanToken.contains("score") || cleanToken.contains("kuis") || cleanToken.contains("point") || cleanToken.contains("angka")) -> mapping.scoreIndex = index
                mapping.typeIndex == -1 && (cleanToken.contains("jenis") || cleanToken.contains("tipe") || cleanToken.contains("type") || cleanToken.contains("kategori")) -> mapping.typeIndex = index
            }
        }

        if (mapping.tugasIndex != -1 || mapping.utsIndex != -1 || mapping.uasIndex != -1 || mapping.nilaiAkhirIndex != -1) {
            mapping.isWideFormat = true
        }

        return mapping
    }

    fun parseCsvRow(lineNumber: Int, line: String): CsvParseResult {
        val mapping = ColumnMapping(idIndex = 0, nameIndex = 1, scoreIndex = 2, typeIndex = 3)
        return parseCsvRowSmart(lineNumber, lineNumber, line, mapping)
    }

    fun parseCsvRowSmart(lineNumber: Int, rowIndex: Int, line: String, mapping: ColumnMapping): CsvParseResult {
        val trimmed = line.trim().replace("\uFEFF", "").replace("\uFFFE", "")
        if (trimmed.isBlank() || trimmed.startsWith("#")) {
            return CsvParseResult(
                lineNumber = lineNumber,
                rowIndex = rowIndex,
                studentId = "",
                studentName = "",
                score = 0.0,
                scoreType = "REKAP_NILAI",
                isValid = false,
                errorMessage = "Baris kosong atau komentar"
            )
        }

        val delimiter = if (trimmed.contains(";")) ";" else ","
        val tokens = trimmed.split(delimiter).map { it.trim().removeSurrounding("\"") }

        if (tokens.isEmpty()) {
            return CsvParseResult(lineNumber, rowIndex, "", "", 0.0, scoreType = "REKAP_NILAI", isValid = false, errorMessage = "Baris kosong")
        }

        var detectedId = ""
        var detectedName = ""
        var tugasVal: Double
        var utsVal: Double
        var uasVal: Double
        var akhirVal: Double
        var gradeStr: String
        var rawType = if (mapping.isWideFormat) "REKAP_NILAI" else "KUIS_HARIAN"

        if (mapping.idIndex in tokens.indices) {
            detectedId = tokens[mapping.idIndex]
        }
        if (mapping.nameIndex in tokens.indices) {
            detectedName = tokens[mapping.nameIndex]
        }

        if (detectedId.isBlank()) {
            return CsvParseResult(lineNumber, rowIndex, "", detectedName, 0.0, scoreType = rawType, isValid = false, errorMessage = "NIS/NIM wajib diisi")
        }

        if (detectedName.isBlank()) {
            return CsvParseResult(lineNumber, rowIndex, detectedId, "", 0.0, scoreType = rawType, isValid = false, errorMessage = "Nama siswa wajib diisi")
        }

        if (mapping.isWideFormat) {
            val rawTugas = tokens.getOrNull(mapping.tugasIndex)?.replace(",", ".")?.toDoubleOrNull()
            val rawUts = tokens.getOrNull(mapping.utsIndex)?.replace(",", ".")?.toDoubleOrNull()
            val rawUas = tokens.getOrNull(mapping.uasIndex)?.replace(",", ".")?.toDoubleOrNull()
            val rawAkhir = tokens.getOrNull(mapping.nilaiAkhirIndex)?.replace(",", ".")?.toDoubleOrNull()
            gradeStr = tokens.getOrNull(mapping.gradeIndex)?.uppercase(Locale.ROOT) ?: ""

            if (rawTugas == null || !validateScore(rawTugas)) {
                return CsvParseResult(lineNumber, rowIndex, detectedId, detectedName, 0.0, scoreType = "REKAP_NILAI", isValid = false, errorMessage = "Nilai Tugas '${tokens.getOrNull(mapping.tugasIndex)}' tidak valid (harus 0 - 100)")
            }
            if (rawUts == null || !validateScore(rawUts)) {
                return CsvParseResult(lineNumber, rowIndex, detectedId, detectedName, 0.0, scoreType = "REKAP_NILAI", isValid = false, errorMessage = "Nilai UTS '${tokens.getOrNull(mapping.utsIndex)}' tidak valid (harus 0 - 100)")
            }
            if (rawUas == null || !validateScore(rawUas)) {
                return CsvParseResult(lineNumber, rowIndex, detectedId, detectedName, 0.0, scoreType = "REKAP_NILAI", isValid = false, errorMessage = "Nilai UAS '${tokens.getOrNull(mapping.uasIndex)}' tidak valid (harus 0 - 100)")
            }

            tugasVal = rawTugas
            utsVal = rawUts
            uasVal = rawUas
            akhirVal = rawAkhir ?: ((tugasVal * 0.3) + (utsVal * 0.3) + (uasVal * 0.4))

            if (!validateScore(akhirVal)) {
                return CsvParseResult(lineNumber, rowIndex, detectedId, detectedName, 0.0, scoreType = "REKAP_NILAI", isValid = false, errorMessage = "Nilai Akhir '$akhirVal' tidak valid (harus 0 - 100)")
            }

            if (gradeStr.isBlank() || gradeStr !in listOf("A", "B", "C", "D")) {
                gradeStr = when {
                    akhirVal >= 85.0 -> "A"
                    akhirVal >= 75.0 -> "B"
                    akhirVal >= 65.0 -> "C"
                    else -> "D"
                }
            }

            val detectedSubject = if (mapping.subjectIndex in tokens.indices) tokens[mapping.subjectIndex] else ""

            return CsvParseResult(
                lineNumber = lineNumber,
                rowIndex = rowIndex,
                studentId = detectedId,
                studentName = detectedName,
                score = akhirVal,
                tugas = tugasVal,
                uts = utsVal,
                uas = uasVal,
                nilaiAkhir = akhirVal,
                grade = gradeStr,
                scoreType = "REKAP_NILAI",
                subjectName = detectedSubject,
                isValid = true
            )
        } else {
            var scoreNum: Double? = null
            if (mapping.scoreIndex in tokens.indices) {
                scoreNum = tokens[mapping.scoreIndex].replace(",", ".").toDoubleOrNull()
            }
            if (mapping.typeIndex in tokens.indices) {
                rawType = tokens[mapping.typeIndex].uppercase(Locale.ROOT)
            }

            if (scoreNum == null || !validateScore(scoreNum)) {
                return CsvParseResult(lineNumber, rowIndex, detectedId, detectedName, 0.0, scoreType = rawType, isValid = false, errorMessage = "Nilai '$scoreNum' tidak valid (harus 0 - 100)")
            }

            val finalType = when {
                rawType.contains("KARAKTER") || rawType.contains("SIKAP") -> "KARAKTER"
                rawType.contains("REKAP") -> "REKAP_NILAI"
                rawType.contains("KUIS") || rawType.contains("HARIAN") -> "KUIS_HARIAN"
                else -> ""
            }

            if (finalType.isBlank()) {
                return CsvParseResult(
                    lineNumber = lineNumber,
                    rowIndex = rowIndex,
                    studentId = detectedId,
                    studentName = detectedName,
                    score = scoreNum,
                    scoreType = rawType,
                    isValid = false,
                    errorMessage = "Jenis nilai '$rawType' tidak valid"
                )
            }

            return CsvParseResult(
                lineNumber = lineNumber,
                rowIndex = rowIndex,
                studentId = detectedId,
                studentName = detectedName,
                score = scoreNum,
                tugas = scoreNum,
                uts = scoreNum,
                uas = scoreNum,
                nilaiAkhir = scoreNum,
                grade = if (scoreNum >= 85) "A" else if (scoreNum >= 75) "B" else "C",
                scoreType = finalType,
                isValid = true
            )
        }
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
        var currentDataRow = 1

        for (i in startIndex until lines.size) {
            val line = lines[i]
            val lineNumber = i + 1
            results.add(parseCsvRowSmart(lineNumber, currentDataRow, line, mapping))
            currentDataRow++
        }

        return results
    }
}
