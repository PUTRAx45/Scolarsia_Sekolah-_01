package com.example.kawansekolah.domain

import com.example.kawansekolah.data.model.Score
import com.example.kawansekolah.data.model.SubjectEntity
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
    val scoreType: String = "REKAP_NILAI",
    val subjectName: String = "",
    val subjectId: String = "",
    val sikap: Double? = null,
    val karakter: Double? = null,
    val isValid: Boolean,
    val isSkipped: Boolean = false,
    val errorMessage: String? = null,
    val warnings: List<String> = emptyList()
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
    var sikapIndex: Int = -1,
    var karakterIndex: Int = -1,
    var isWideFormat: Boolean = false
)

data class SubjectStats(
    val subjectId: String,
    val subjectName: String,
    val studentCount: Int,
    val averageScore: Double,
    val highestScore: Double,
    val highestStudentName: String,
    val lowestScore: Double,
    val lowestStudentName: String,
    val trend: Double? = null
)

data class CsvSummaryResult(
    val totalRows: Int = 0,
    val validRowCount: Int = 0,
    val uniqueStudentCount: Int = 0,
    val parsedSubjects: List<SubjectStats> = emptyList(),
    val skippedSubjects: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val validScores: List<Score> = emptyList(),
    val studentPerilaku: Map<String, Pair<Double, Double>> = emptyMap(),
    val limitationMessage: String = "Keterbatasan: Kompetensi dasar yang dipilih di layar diterapkan untuk semua mata pelajaran pada file CSV multi-mapel ini."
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
                cleanToken.contains("sikap") -> mapping.sikapIndex = index
                cleanToken.contains("karakter") -> mapping.karakterIndex = index
                mapping.idIndex == -1 && (cleanToken.contains("nim") || cleanToken.contains("nis") || cleanToken.contains("id") || cleanToken.contains("no") || cleanToken.contains("code")) -> mapping.idIndex = index
                mapping.nameIndex == -1 && (cleanToken.contains("nama") || cleanToken.contains("name") || cleanToken.contains("siswa") || cleanToken.contains("murid")) -> mapping.nameIndex = index
                mapping.scoreIndex == -1 && (cleanToken.contains("nilai") || cleanToken.contains("score") || cleanToken.contains("kuis") || cleanToken.contains("point") || cleanToken.contains("angka")) -> mapping.scoreIndex = index
                mapping.typeIndex == -1 && (cleanToken.contains("jenis") || cleanToken.contains("tipe") || cleanToken.contains("type") || cleanToken.contains("kategori")) -> mapping.typeIndex = index
            }
        }

        if (mapping.tugasIndex != -1 || mapping.utsIndex != -1 || mapping.uasIndex != -1 || mapping.nilaiAkhirIndex != -1 || mapping.subjectIndex != -1) {
            mapping.isWideFormat = true
        }

        return mapping
    }

    fun parseCsvRow(lineNumber: Int, line: String): CsvParseResult {
        val mapping = ColumnMapping(idIndex = 0, nameIndex = 1, scoreIndex = 2, typeIndex = 3)
        return parseCsvRowSmart(lineNumber, lineNumber, line, mapping)
    }

    fun parseCsvRowSmart(
        lineNumber: Int,
        rowIndex: Int,
        line: String,
        mapping: ColumnMapping,
        assignedSubjects: List<SubjectEntity> = emptyList(),
        defaultSubject: SubjectEntity? = null
    ): CsvParseResult {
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

        if (mapping.idIndex in tokens.indices) {
            detectedId = tokens[mapping.idIndex]
        }
        if (mapping.nameIndex in tokens.indices) {
            detectedName = tokens[mapping.nameIndex]
        }

        if (detectedId.isBlank()) {
            return CsvParseResult(lineNumber, rowIndex, "", detectedName, 0.0, scoreType = "REKAP_NILAI", isValid = false, errorMessage = "NIS/NIM wajib diisi")
        }

        if (detectedName.isBlank()) {
            return CsvParseResult(lineNumber, rowIndex, detectedId, "", 0.0, scoreType = "REKAP_NILAI", isValid = false, errorMessage = "Nama siswa wajib diisi")
        }

        var rawSubjectName = if (mapping.subjectIndex in tokens.indices) tokens[mapping.subjectIndex].trim() else ""
        var matchedSubject: SubjectEntity? = null

        if (rawSubjectName.isNotBlank()) {
            val cleanRaw = rawSubjectName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
            if (assignedSubjects.isNotEmpty()) {
                matchedSubject = assignedSubjects.firstOrNull { s ->
                    val cleanS = s.name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
                    cleanS.contains(cleanRaw) || cleanRaw.contains(cleanS) || s.id.lowercase(Locale.ROOT).contains(cleanRaw)
                }
                if (matchedSubject == null) {
                    return CsvParseResult(
                        lineNumber = lineNumber,
                        rowIndex = rowIndex,
                        studentId = detectedId,
                        studentName = detectedName,
                        score = 0.0,
                        subjectName = rawSubjectName,
                        isValid = false,
                        isSkipped = true,
                        errorMessage = "Mata pelajaran '$rawSubjectName' dilewati karena tidak cocok dengan penugasan guru"
                    )
                }
            } else {
                matchedSubject = SubjectEntity(id = rawSubjectName.lowercase(Locale.ROOT).replace(" ", "_"), name = rawSubjectName)
            }
        } else {
            matchedSubject = defaultSubject ?: SubjectEntity(id = "subj_matematika_10", name = "Matematika")
        }

        val rowWarnings = mutableListOf<String>()

        val rawSikap = if (mapping.sikapIndex in tokens.indices) tokens[mapping.sikapIndex].replace(",", ".").toDoubleOrNull() else null
        val rawKarakter = if (mapping.karakterIndex in tokens.indices) tokens[mapping.karakterIndex].replace(",", ".").toDoubleOrNull() else null

        if (rawSikap != null && !validateScore(rawSikap)) {
            return CsvParseResult(lineNumber, rowIndex, detectedId, detectedName, 0.0, isValid = false, errorMessage = "Nilai Sikap '$rawSikap' tidak valid (harus 0 - 100)")
        }
        if (rawKarakter != null && !validateScore(rawKarakter)) {
            return CsvParseResult(lineNumber, rowIndex, detectedId, detectedName, 0.0, isValid = false, errorMessage = "Nilai Karakter '$rawKarakter' tidak valid (harus 0 - 100)")
        }

        if (mapping.isWideFormat || mapping.tugasIndex != -1 || mapping.utsIndex != -1 || mapping.uasIndex != -1) {
            val rawTugas = tokens.getOrNull(mapping.tugasIndex)?.replace(",", ".")?.toDoubleOrNull()
            val rawUts = tokens.getOrNull(mapping.utsIndex)?.replace(",", ".")?.toDoubleOrNull()
            val rawUas = tokens.getOrNull(mapping.uasIndex)?.replace(",", ".")?.toDoubleOrNull()
            val rawAkhir = tokens.getOrNull(mapping.nilaiAkhirIndex)?.replace(",", ".")?.toDoubleOrNull()

            if (rawTugas == null || !validateScore(rawTugas)) {
                return CsvParseResult(lineNumber, rowIndex, detectedId, detectedName, 0.0, scoreType = "REKAP_NILAI", isValid = false, errorMessage = "Nilai Tugas '${tokens.getOrNull(mapping.tugasIndex)}' tidak valid (harus 0 - 100)")
            }
            if (rawUts == null || !validateScore(rawUts)) {
                return CsvParseResult(lineNumber, rowIndex, detectedId, detectedName, 0.0, scoreType = "REKAP_NILAI", isValid = false, errorMessage = "Nilai UTS '${tokens.getOrNull(mapping.utsIndex)}' tidak valid (harus 0 - 100)")
            }
            if (rawUas == null || !validateScore(rawUas)) {
                return CsvParseResult(lineNumber, rowIndex, detectedId, detectedName, 0.0, scoreType = "REKAP_NILAI", isValid = false, errorMessage = "Nilai UAS '${tokens.getOrNull(mapping.uasIndex)}' tidak valid (harus 0 - 100)")
            }

            val calcAkhir = Math.round(((rawTugas * 0.3) + (rawUts * 0.3) + (rawUas * 0.4)) * 10.0) / 10.0

            if (rawAkhir != null && Math.abs(rawAkhir - calcAkhir) > 0.1) {
                rowWarnings.add("Baris $lineNumber ($detectedName, ${matchedSubject.name}): Nilai akhir CSV ($rawAkhir) beda > 0.1 dari hasil perhitungan ($calcAkhir), disesuaikan menjadi $calcAkhir")
            }

            val calcGrade = when {
                calcAkhir >= 85.0 -> "A"
                calcAkhir >= 75.0 -> "B"
                calcAkhir >= 65.0 -> "C"
                else -> "D"
            }

            return CsvParseResult(
                lineNumber = lineNumber,
                rowIndex = rowIndex,
                studentId = detectedId,
                studentName = detectedName,
                score = calcAkhir,
                tugas = rawTugas,
                uts = rawUts,
                uas = rawUas,
                nilaiAkhir = calcAkhir,
                grade = calcGrade,
                scoreType = "REKAP_NILAI",
                subjectName = matchedSubject.name,
                subjectId = matchedSubject.id,
                sikap = rawSikap,
                karakter = rawKarakter,
                isValid = true,
                warnings = rowWarnings
            )
        } else {
            var scoreNum: Double? = null
            if (mapping.scoreIndex in tokens.indices) {
                scoreNum = tokens[mapping.scoreIndex].replace(",", ".").toDoubleOrNull()
            }
            val rawType = if (mapping.typeIndex in tokens.indices) tokens[mapping.typeIndex].uppercase(Locale.ROOT) else "REKAP_NILAI"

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
                return CsvParseResult(lineNumber, rowIndex, detectedId, detectedName, scoreNum, scoreType = rawType, isValid = false, errorMessage = "Jenis nilai '$rawType' tidak valid")
            }

            val calcGrade = when {
                scoreNum >= 85.0 -> "A"
                scoreNum >= 75.0 -> "B"
                scoreNum >= 65.0 -> "C"
                else -> "D"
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
                grade = calcGrade,
                scoreType = rawType,
                subjectName = matchedSubject.name,
                subjectId = matchedSubject.id,
                sikap = rawSikap,
                karakter = rawKarakter,
                isValid = true,
                warnings = rowWarnings
            )
        }
    }

    fun validateCsvContent(csvContent: String): List<CsvParseResult> {
        val summary = processCsvSummary(csvContent)
        val validResults = summary.validScores.mapIndexed { idx, score ->
            CsvParseResult(
                lineNumber = idx + 2,
                rowIndex = score.rowIndex,
                studentId = score.nis,
                studentName = score.studentName,
                score = score.scoreValue,
                tugas = score.tugas,
                uts = score.uts,
                uas = score.uas,
                nilaiAkhir = score.nilaiAkhir,
                grade = score.grade,
                scoreType = score.scoreType,
                subjectName = score.subjectId,
                subjectId = score.subjectId,
                isValid = true
            )
        }
        return validResults
    }

    fun processCsvSummary(
        csvContent: String,
        assignedSubjects: List<SubjectEntity> = emptyList(),
        previousAverages: Map<String, Double> = emptyMap(),
        defaultSubject: SubjectEntity? = null,
        classId: String = "kelas_xa",
        periodId: String = "periode_ganjil",
        teacherId: String = "guru_01",
        competenceId: String = "komp_1"
    ): CsvSummaryResult {
        val cleanContent = csvContent.replace("\uFEFF", "").replace("\uFFFE", "").replace("\r", "")
        val lines = cleanContent.lines().filter { it.trim().isNotBlank() }
        if (lines.isEmpty()) return CsvSummaryResult()

        val firstLine = lines.first()
        val mapping = detectColumnMapping(firstLine)
        val hasHeader = mapping.idIndex != -1 || mapping.nameIndex != -1 || mapping.scoreIndex != -1 || mapping.isWideFormat

        val startIndex = if (hasHeader) 1 else 0
        var currentDataRow = 1

        val allParseResults = mutableListOf<CsvParseResult>()
        val skippedSubjectNames = mutableListOf<String>()
        val errorsList = mutableListOf<String>()
        val warningsList = mutableListOf<String>()

        for (i in startIndex until lines.size) {
            val line = lines[i]
            val lineNumber = i + 1
            val res = parseCsvRowSmart(lineNumber, currentDataRow, line, mapping, assignedSubjects, defaultSubject)
            allParseResults.add(res)
            currentDataRow++

            if (res.warnings.isNotEmpty()) {
                warningsList.addAll(res.warnings)
            }

            if (!res.isValid) {
                if (res.isSkipped) {
                    if (res.subjectName.isNotBlank() && res.subjectName !in skippedSubjectNames) {
                        skippedSubjectNames.add(res.subjectName)
                    }
                } else if (!res.errorMessage.isNullOrBlank()) {
                    errorsList.add("Baris $lineNumber (${res.studentName.ifBlank { "NIS " + res.studentId }}): ${res.errorMessage}")
                }
            }
        }

        val validRows = allParseResults.filter { it.isValid }
        val uniqueStudents = validRows.map { it.studentId }.distinct()

        // Validate attitude & character consistency per student
        val studentPerilakuMap = mutableMapOf<String, Pair<Double, Double>>()
        val studentRowsGrouped = validRows.groupBy { it.studentId }

        studentRowsGrouped.forEach { (nis, rows) ->
            val nonNullSikap = rows.mapNotNull { it.sikap }
            val nonNullKarakter = rows.mapNotNull { it.karakter }

            if (nonNullSikap.isNotEmpty() || nonNullKarakter.isNotEmpty()) {
                val firstSikap = nonNullSikap.firstOrNull() ?: 0.0
                val firstKarakter = nonNullKarakter.firstOrNull() ?: 0.0

                val sikapMismatch = nonNullSikap.any { Math.abs(it - firstSikap) > 0.01 }
                val karakterMismatch = nonNullKarakter.any { Math.abs(it - firstKarakter) > 0.01 }

                if (sikapMismatch || karakterMismatch) {
                    val sName = rows.firstOrNull()?.studentName ?: nis
                    warningsList.add("Peringatan: Nilai sikap/karakter untuk siswa $sName ($nis) berbeda antar baris, menggunakan nilai dari baris pertama (sikap=$firstSikap, karakter=$firstKarakter)")
                }

                studentPerilakuMap[nis] = Pair(firstSikap, firstKarakter)
            }
        }

        // Build per-subject stats & trend
        val subjectGroups = validRows.groupBy { it.subjectId.ifBlank { defaultSubject?.id ?: "subj_matematika_10" } }
        val parsedSubjectStats = mutableListOf<SubjectStats>()
        val validScoresList = mutableListOf<Score>()

        subjectGroups.forEach { (subjId, rows) ->
            val subjName = rows.firstOrNull()?.subjectName?.ifBlank { defaultSubject?.name ?: subjId } ?: subjId
            val scoresVals = rows.map { it.nilaiAkhir }

            val avg = Math.round((scoresVals.average()) * 10.0) / 10.0
            val highestRow = rows.maxByOrNull { it.nilaiAkhir }
            val lowestRow = rows.minByOrNull { it.nilaiAkhir }

            val prevAvg = previousAverages[subjId]
            val trendVal = if (prevAvg != null) Math.round((avg - prevAvg) * 10.0) / 10.0 else null

            parsedSubjectStats.add(
                SubjectStats(
                    subjectId = subjId,
                    subjectName = subjName,
                    studentCount = rows.map { it.studentId }.distinct().size,
                    averageScore = avg,
                    highestScore = highestRow?.nilaiAkhir ?: 0.0,
                    highestStudentName = highestRow?.studentName ?: "-",
                    lowestScore = lowestRow?.nilaiAkhir ?: 0.0,
                    lowestStudentName = lowestRow?.studentName ?: "-",
                    trend = trendVal
                )
            )

            rows.forEach { row ->
                val (sikapVal, karVal) = studentPerilakuMap[row.studentId] ?: Pair(row.sikap ?: 0.0, row.karakter ?: 0.0)
                validScoresList.add(
                    Score(
                        id = "sc_${classId}_${subjId}_${periodId}_${competenceId}_${row.studentId}",
                        studentId = row.studentId,
                        nis = row.studentId,
                        studentName = row.studentName,
                        teacherId = teacherId,
                        subjectId = subjId,
                        classId = classId,
                        competenceId = competenceId,
                        periodId = periodId,
                        scoreType = row.scoreType,
                        scoreValue = row.score,
                        tugas = row.tugas,
                        uts = row.uts,
                        uas = row.uas,
                        nilaiAkhir = row.nilaiAkhir,
                        grade = row.grade,
                        sikap = sikapVal,
                        karakter = karVal,
                        rowIndex = row.rowIndex
                    )
                )
            }
        }

        return CsvSummaryResult(
            totalRows = allParseResults.size,
            validRowCount = validRows.size,
            uniqueStudentCount = uniqueStudents.size,
            parsedSubjects = parsedSubjectStats,
            skippedSubjects = skippedSubjectNames,
            errors = errorsList,
            warnings = warningsList.distinct(),
            validScores = validScoresList,
            studentPerilaku = studentPerilakuMap
        )
    }
}
