package com.example.kawansekolah.domain

import com.example.kawansekolah.data.model.Score
import com.example.kawansekolah.data.model.SubjectEntity
import java.util.Locale

data class MasterSubjectDef(
    val id: String,
    val name: String,
    val aliases: List<String>,
    val group: String = "" // "IPA", "IPS", or ""
)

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
    val warnings: List<String> = emptyList(),
    val rowClassId: String = "",
    val rowPeriodId: String = ""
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
    var kelasIndex: Int = -1,
    var semesterIndex: Int = -1,
    var totalNilaiIndex: Int = -1,
    var rataRataIndex: Int = -1,
    var isWideFormat: Boolean = false,
    val subjectColumns: MutableMap<Int, MasterSubjectDef> = mutableMapOf()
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

    val MASTER_15_SUBJECTS = listOf(
        MasterSubjectDef("subj_agama", "Pendidikan Agama", listOf("pendidikanagama", "agama")),
        MasterSubjectDef("subj_pancasila", "Pendidikan Pancasila", listOf("pendidikanpancasila", "pancasila", "ppkn")),
        MasterSubjectDef("subj_bindo_10", "Bahasa Indonesia", listOf("bahasaindonesia", "bindo", "indonesia")),
        MasterSubjectDef("subj_matematika_10", "Matematika", listOf("matematika", "mtk")),
        MasterSubjectDef("subj_fisika", "Fisika", listOf("fisika"), "IPA"),
        MasterSubjectDef("subj_kimia", "Kimia", listOf("kimia"), "IPA"),
        MasterSubjectDef("subj_biologi", "Biologi", listOf("biologi"), "IPA"),
        MasterSubjectDef("subj_sosiologi", "Sosiologi", listOf("sosiologi"), "IPS"),
        MasterSubjectDef("subj_ekonomi", "Ekonomi", listOf("ekonomi"), "IPS"),
        MasterSubjectDef("subj_sejarah", "Sejarah", listOf("sejarah"), "IPS"),
        MasterSubjectDef("subj_geografi", "Geografi", listOf("geografi"), "IPS"),
        MasterSubjectDef("subj_binggris", "Bahasa Inggris", listOf("bahasainggris", "binggris", "inggris")),
        MasterSubjectDef("subj_pjok", "PJOK", listOf("pjok", "pendidikanjasmani", "penjaskes")),
        MasterSubjectDef("subj_informatika", "Informatika", listOf("informatika", "tik")),
        MasterSubjectDef("subj_seni_budaya", "Seni Budaya", listOf("senibudaya", "seni"))
    )

    val ALL_MASTER_SUBJECT_ENTITIES = MASTER_15_SUBJECTS.map { SubjectEntity(id = it.id, name = it.name) }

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

    fun parseCsvLine(line: String, delimiterChar: Char? = null): List<String> {
        val cleanLine = line.replace("\uFEFF", "").replace("\uFFFE", "").trimEnd('\r', '\n')
        val actualDelimiter = delimiterChar ?: if (cleanLine.contains(";")) ';' else ','
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < cleanLine.length) {
            val c = cleanLine[i]
            if (c == '"') {
                if (inQuotes && i + 1 < cleanLine.length && cleanLine[i + 1] == '"') {
                    sb.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (c == actualDelimiter && !inQuotes) {
                result.add(sb.toString().trim())
                sb.setLength(0)
            } else {
                sb.append(c)
            }
            i++
        }
        result.add(sb.toString().trim())
        return result.map { it.removeSurrounding("\"").trim() }
    }

    fun matchMasterSubject(cleanToken: String): MasterSubjectDef? {
        val norm = cleanToken.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
        if (norm.isBlank()) return null
        return MASTER_15_SUBJECTS.firstOrNull { def ->
            def.aliases.any { alias -> alias == norm }
        }
    }

    fun isSubjectAssignedToTeacher(subjectNameOrId: String, assignedSubjects: List<SubjectEntity>): Boolean {
        if (assignedSubjects.isEmpty()) return false

        val normTarget = subjectNameOrId.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
        val masterDef = matchMasterSubject(subjectNameOrId)

        return assignedSubjects.any { s ->
            val assignedId = s.id.lowercase(Locale.ROOT)
            val assignedName = s.name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

            if (masterDef != null) {
                if (assignedId == masterDef.id.lowercase(Locale.ROOT) || assignedName == masterDef.name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")) return@any true
                if ((assignedId == "subj_ipa_10" || assignedName.contains("ipa")) && masterDef.group == "IPA") return@any true
                if ((assignedId == "subj_ips_10" || assignedName.contains("ips")) && masterDef.group == "IPS") return@any true
            }

            if (assignedName == normTarget || assignedId == normTarget || assignedName.contains(normTarget) || normTarget.contains(assignedName)) {
                return@any true
            }

            false
        }
    }

    fun detectColumnMapping(headerLine: String): ColumnMapping {
        val tokens = parseCsvLine(headerLine)
        val mapping = ColumnMapping()

        tokens.forEachIndexed { index, token ->
            val cleanNorm = token.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

            when {
                cleanNorm.contains("tugas") -> mapping.tugasIndex = index
                cleanNorm.contains("uts") -> mapping.utsIndex = index
                cleanNorm.contains("uas") -> mapping.uasIndex = index
                cleanNorm.contains("nilaiakhir") || cleanNorm == "akhir" -> mapping.nilaiAkhirIndex = index
                cleanNorm == "grade" -> mapping.gradeIndex = index
                cleanNorm.contains("nilaisikap") || cleanNorm == "sikap" -> mapping.sikapIndex = index
                cleanNorm.contains("nilaikarakter") || cleanNorm == "karakter" -> mapping.karakterIndex = index
                cleanNorm == "totalnilai" || cleanNorm == "total" -> mapping.totalNilaiIndex = index
                cleanNorm.contains("ratarata") || cleanNorm == "rata" || cleanNorm == "average" -> mapping.rataRataIndex = index
                cleanNorm == "kelas" || cleanNorm == "class" || cleanNorm == "classname" -> mapping.kelasIndex = index
                cleanNorm == "semester" || cleanNorm == "periode" || cleanNorm == "period" -> mapping.semesterIndex = index
                cleanNorm == "mapel" || cleanNorm == "subject" || cleanNorm == "matapelajaran" -> mapping.subjectIndex = index
                mapping.nameIndex == -1 && (cleanNorm.contains("namasiswa") || cleanNorm == "nama" || cleanNorm == "name" || cleanNorm == "siswa" || cleanNorm == "murid") -> mapping.nameIndex = index
                mapping.idIndex == -1 && (cleanNorm.contains("nim") || cleanNorm.contains("nis") || cleanNorm == "id" || cleanNorm == "no" || cleanNorm.contains("noinduk") || cleanNorm == "code") -> mapping.idIndex = index
                mapping.scoreIndex == -1 && (cleanNorm == "nilai" || cleanNorm == "score" || cleanNorm == "kuis" || cleanNorm == "point" || cleanNorm == "angka") -> mapping.scoreIndex = index
                mapping.typeIndex == -1 && (cleanNorm == "jenis" || cleanNorm == "tipe" || cleanNorm == "type" || cleanNorm == "kategori") -> mapping.typeIndex = index
            }

            val masterDef = matchMasterSubject(token)
            if (masterDef != null) {
                mapping.subjectColumns[index] = masterDef
            }
        }

        if (mapping.idIndex == -1) {
            mapping.idIndex = 0
        }

        if (mapping.subjectColumns.isNotEmpty()) {
            mapping.isWideFormat = true
        } else if (mapping.tugasIndex != -1 || mapping.utsIndex != -1 || mapping.uasIndex != -1 || mapping.nilaiAkhirIndex != -1 || mapping.subjectIndex != -1) {
            mapping.isWideFormat = true
        }

        return mapping
    }

    fun parseCsvRow(lineNumber: Int, line: String): CsvParseResult {
        val mapping = ColumnMapping(idIndex = 0, nameIndex = 1, scoreIndex = 2, typeIndex = 3)
        return parseCsvRowSmart(
            lineNumber = lineNumber,
            rowIndex = lineNumber,
            line = line,
            mapping = mapping,
            assignedSubjects = ALL_MASTER_SUBJECT_ENTITIES,
            defaultSubject = SubjectEntity(id = "subj_matematika_10", name = "Matematika")
        )
    }

    fun parseCsvRowSmart(
        lineNumber: Int,
        rowIndex: Int,
        line: String,
        mapping: ColumnMapping,
        assignedSubjects: List<SubjectEntity> = emptyList(),
        defaultSubject: SubjectEntity? = null
    ): CsvParseResult {
        val tokens = parseCsvLine(line)
        if (tokens.isEmpty() || tokens.all { it.isBlank() } || tokens.first().startsWith("#")) {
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
            if (assignedSubjects.isNotEmpty() && !isSubjectAssignedToTeacher(rawSubjectName, assignedSubjects)) {
                return CsvParseResult(
                    lineNumber = lineNumber,
                    rowIndex = rowIndex,
                    studentId = detectedId,
                    studentName = detectedName,
                    score = 0.0,
                    subjectName = rawSubjectName,
                    subjectId = rawSubjectName,
                    isValid = false,
                    isSkipped = true,
                    errorMessage = "Mata pelajaran '$rawSubjectName' dilewati karena tidak cocok dengan penugasan guru"
                )
            }
            val masterDef = matchMasterSubject(rawSubjectName)
            matchedSubject = if (masterDef != null) {
                SubjectEntity(id = masterDef.id, name = masterDef.name)
            } else {
                val cleanId = rawSubjectName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
                SubjectEntity(id = if (rawSubjectName.startsWith("subj_")) rawSubjectName else "subj_$cleanId", name = rawSubjectName)
            }
        } else if (defaultSubject != null) {
            matchedSubject = defaultSubject
        } else {
            return CsvParseResult(
                lineNumber = lineNumber,
                rowIndex = rowIndex,
                studentId = detectedId,
                studentName = detectedName,
                score = 0.0,
                scoreType = "REKAP_NILAI",
                isValid = false,
                errorMessage = "Mata pelajaran wajib diisi pada file CSV."
            )
        }

        val rawSikap = if (mapping.sikapIndex in tokens.indices) tokens[mapping.sikapIndex].replace(",", ".").toDoubleOrNull() else null
        val rawKarakter = if (mapping.karakterIndex in tokens.indices) tokens[mapping.karakterIndex].replace(",", ".").toDoubleOrNull() else null

        if (rawSikap != null && !validateScore(rawSikap)) {
            return CsvParseResult(lineNumber, rowIndex, detectedId, detectedName, 0.0, isValid = false, errorMessage = "Nilai Sikap '$rawSikap' tidak valid (harus 0 - 100)")
        }
        if (rawKarakter != null && !validateScore(rawKarakter)) {
            return CsvParseResult(lineNumber, rowIndex, detectedId, detectedName, 0.0, isValid = false, errorMessage = "Nilai Karakter '$rawKarakter' tidak valid (harus 0 - 100)")
        }

        val rowClassId = if (mapping.kelasIndex in tokens.indices) tokens[mapping.kelasIndex] else ""
        val rowPeriodId = if (mapping.semesterIndex in tokens.indices) tokens[mapping.semesterIndex] else ""

        if (mapping.tugasIndex != -1 || mapping.utsIndex != -1 || mapping.uasIndex != -1) {
            val rawTugas = tokens.getOrNull(mapping.tugasIndex)?.replace(",", ".")?.toDoubleOrNull()
            val rawUts = tokens.getOrNull(mapping.utsIndex)?.replace(",", ".")?.toDoubleOrNull()
            val rawUas = tokens.getOrNull(mapping.uasIndex)?.replace(",", ".")?.toDoubleOrNull()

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
                rowClassId = rowClassId,
                rowPeriodId = rowPeriodId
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

            val validTypes = listOf("REKAP_NILAI", "KARAKTER", "SIKAP", "KUIS_HARIAN", "TUGAS", "UTS", "UAS")
            val isTypeValid = rawType.isBlank() || validTypes.any { rawType.contains(it) } || rawType == "REKAP" || rawType == "KUIS"
            if (!isTypeValid) {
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
                rowClassId = rowClassId,
                rowPeriodId = rowPeriodId
            )
        }
    }

    fun validateCsvContent(csvContent: String): List<CsvParseResult> {
        val summary = processCsvSummary(
            csvContent = csvContent,
            assignedSubjects = ALL_MASTER_SUBJECT_ENTITIES,
            defaultSubject = SubjectEntity(id = "subj_matematika_10", name = "Matematika"),
            classId = "kelas_xa",
            periodId = "periode_ganjil"
        )
        return summary.validScores.mapIndexed { idx, score ->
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
                sikap = score.sikap,
                karakter = score.karakter,
                isValid = true
            )
        }
    }

    fun processCsvSummary(
        csvContent: String,
        assignedSubjects: List<SubjectEntity> = emptyList(),
        previousAverages: Map<String, Double> = emptyMap(),
        defaultSubject: SubjectEntity? = null,
        classId: String = "",
        periodId: String = "",
        teacherId: String = "",
        competenceId: String = "komp_1"
    ): CsvSummaryResult {
        val cleanContent = csvContent.replace("\uFEFF", "").replace("\uFFFE", "").replace("\r", "")
        val lines = cleanContent.lines().filter { it.trim().isNotBlank() }
        if (lines.isEmpty()) return CsvSummaryResult()

        val firstLine = lines.first()
        val mapping = detectColumnMapping(firstLine)

        val hasHeader = mapping.subjectColumns.isNotEmpty() ||
                mapping.idIndex != -1 || mapping.nameIndex != -1 ||
                mapping.scoreIndex != -1 || mapping.isWideFormat

        val startIndex = if (hasHeader) 1 else 0
        var currentDataRow = 1

        val allParseResults = mutableListOf<CsvParseResult>()
        val skippedSubjectNames = mutableSetOf<String>()
        val errorsList = mutableListOf<String>()
        val warningsList = mutableListOf<String>()
        val seenNisSet = mutableSetOf<String>()

        val hasKelasHeader = (mapping.kelasIndex != -1)
        val hasSemesterHeader = (mapping.semesterIndex != -1)

        val isMultiSubjectWideTable = mapping.subjectColumns.isNotEmpty()

        if (isMultiSubjectWideTable) {
            for (i in startIndex until lines.size) {
                val line = lines[i]
                val lineNumber = i + 1
                val tokens = parseCsvLine(line)

                if (tokens.isEmpty() || tokens.all { it.isBlank() } || tokens.first().startsWith("#")) {
                    currentDataRow++
                    continue
                }

                val detectedNis = tokens.getOrNull(mapping.idIndex)?.trim().orEmpty()
                val detectedName = tokens.getOrNull(mapping.nameIndex)?.trim().orEmpty()

                if (detectedNis.isBlank()) {
                    errorsList.add("Baris $lineNumber: NIS wajib diisi")
                    currentDataRow++
                    continue
                }

                if (detectedName.isBlank()) {
                    errorsList.add("Baris $lineNumber (NIS $detectedNis): Nama siswa wajib diisi")
                    currentDataRow++
                    continue
                }

                if (detectedNis in seenNisSet) {
                    errorsList.add("Baris $lineNumber ($detectedName, NIS $detectedNis): NIS '$detectedNis' ganda (terdaftar lagi di baris ini). Baris ini diabaikan.")
                    currentDataRow++
                    continue
                }
                seenNisSet.add(detectedNis)

                val rowClassRaw = tokens.getOrNull(mapping.kelasIndex)?.trim().orEmpty()
                val rowPeriodRaw = tokens.getOrNull(mapping.semesterIndex)?.trim().orEmpty()

                if (hasKelasHeader && rowClassRaw.isBlank()) {
                    errorsList.add("Baris $lineNumber ($detectedName): Kolom kelas pada CSV tidak boleh kosong.")
                    currentDataRow++
                    continue
                }

                if (hasSemesterHeader && rowPeriodRaw.isBlank()) {
                    errorsList.add("Baris $lineNumber ($detectedName): Kolom semester pada CSV tidak boleh kosong.")
                    currentDataRow++
                    continue
                }

                val effectiveClass = if (rowClassRaw.isNotBlank()) rowClassRaw else classId
                val effectivePeriod = if (rowPeriodRaw.isNotBlank()) rowPeriodRaw else periodId

                if (effectiveClass.isBlank() || effectivePeriod.isBlank()) {
                    errorsList.add("Baris $lineNumber ($detectedName): Kelas dan Semester wajib diisi pada file CSV.")
                    currentDataRow++
                    continue
                }

                val rawSikapToken = tokens.getOrNull(mapping.sikapIndex)?.replace(",", ".")?.trim().orEmpty()
                val rawKarakterToken = tokens.getOrNull(mapping.karakterIndex)?.replace(",", ".")?.trim().orEmpty()

                val rawSikap = rawSikapToken.toDoubleOrNull()
                val rawKarakter = rawKarakterToken.toDoubleOrNull()

                if (rawSikapToken.isNotBlank() && (rawSikap == null || !validateScore(rawSikap))) {
                    errorsList.add("Baris $lineNumber ($detectedName): Nilai Sikap '$rawSikapToken' tidak valid (harus 0 - 100)")
                }
                if (rawKarakterToken.isNotBlank() && (rawKarakter == null || !validateScore(rawKarakter))) {
                    errorsList.add("Baris $lineNumber ($detectedName): Nilai Karakter '$rawKarakterToken' tidak valid (harus 0 - 100)")
                }

                mapping.subjectColumns.forEach { (colIdx, masterSubj) ->
                    val scoreToken = tokens.getOrNull(colIdx)?.replace(",", ".")?.trim().orEmpty()
                    if (scoreToken.isNotBlank()) {
                        if (assignedSubjects.isEmpty() || !isSubjectAssignedToTeacher(masterSubj.name, assignedSubjects)) {
                            skippedSubjectNames.add(masterSubj.name)
                        } else {
                            val scoreVal = scoreToken.toDoubleOrNull()
                            if (scoreVal == null || !validateScore(scoreVal)) {
                                errorsList.add("Baris $lineNumber ($detectedName, ${masterSubj.name}): Nilai '$scoreToken' tidak valid (harus 0 - 100)")
                            } else {
                                val calcGrade = when {
                                    scoreVal >= 85.0 -> "A"
                                    scoreVal >= 75.0 -> "B"
                                    scoreVal >= 65.0 -> "C"
                                    else -> "D"
                                }
                                allParseResults.add(
                                    CsvParseResult(
                                        lineNumber = lineNumber,
                                        rowIndex = currentDataRow,
                                        studentId = detectedNis,
                                        studentName = detectedName,
                                        score = scoreVal,
                                        tugas = scoreVal,
                                        uts = scoreVal,
                                        uas = scoreVal,
                                        nilaiAkhir = scoreVal,
                                        grade = calcGrade,
                                        scoreType = "REKAP_NILAI",
                                        subjectName = masterSubj.name,
                                        subjectId = masterSubj.id,
                                        sikap = rawSikap,
                                        karakter = rawKarakter,
                                        isValid = true,
                                        rowClassId = effectiveClass,
                                        rowPeriodId = effectivePeriod
                                    )
                                )
                            }
                        }
                    }
                }

                currentDataRow++
            }
        } else {
            val seenNisSubjectSet = mutableSetOf<String>()

            for (i in startIndex until lines.size) {
                val line = lines[i]
                val lineNumber = i + 1
                val res = parseCsvRowSmart(lineNumber, currentDataRow, line, mapping, assignedSubjects, defaultSubject)

                val rowClassRaw = res.rowClassId
                val rowPeriodRaw = res.rowPeriodId

                if (hasKelasHeader && rowClassRaw.isBlank()) {
                    errorsList.add("Baris $lineNumber (${res.studentName}): Kolom kelas pada CSV tidak boleh kosong.")
                    currentDataRow++
                    continue
                }

                if (hasSemesterHeader && rowPeriodRaw.isBlank()) {
                    errorsList.add("Baris $lineNumber (${res.studentName}): Kolom semester pada CSV tidak boleh kosong.")
                    currentDataRow++
                    continue
                }

                val effectiveClass = if (rowClassRaw.isNotBlank()) rowClassRaw else classId
                val effectivePeriod = if (rowPeriodRaw.isNotBlank()) rowPeriodRaw else periodId

                if (res.isValid && (effectiveClass.isBlank() || effectivePeriod.isBlank())) {
                    errorsList.add("Baris $lineNumber (${res.studentName}): Kelas dan Semester wajib diisi pada file CSV.")
                    currentDataRow++
                    continue
                }

                val nisSubjKey = "${res.studentId}_${res.subjectId}"
                if (res.studentId.isNotBlank()) {
                    if (nisSubjKey in seenNisSubjectSet && res.isValid) {
                        errorsList.add("Baris $lineNumber (${res.studentName}, NIS ${res.studentId}): NIS '${res.studentId}' ganda untuk mapel '${res.subjectName}'. Baris ini diabaikan.")
                        currentDataRow++
                        continue
                    }
                    if (res.isValid) {
                        seenNisSubjectSet.add(nisSubjKey)
                    }
                }

                val updatedRes = res.copy(rowClassId = effectiveClass, rowPeriodId = effectivePeriod)
                allParseResults.add(updatedRes)
                currentDataRow++

                if (updatedRes.warnings.isNotEmpty()) {
                    warningsList.addAll(updatedRes.warnings)
                }

                if (!updatedRes.isValid) {
                    if (updatedRes.isSkipped) {
                        if (updatedRes.subjectName.isNotBlank()) {
                            skippedSubjectNames.add(updatedRes.subjectName)
                        }
                    } else if (!updatedRes.errorMessage.isNullOrBlank()) {
                        errorsList.add("Baris $lineNumber (${updatedRes.studentName.ifBlank { "NIS " + updatedRes.studentId }}): ${updatedRes.errorMessage}")
                    }
                }
            }
        }

        val validRows = allParseResults.filter { it.isValid }
        val uniqueStudents = validRows.map { it.studentId }.distinct()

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

        val subjectGroups = validRows.groupBy { it.subjectId.ifBlank { defaultSubject?.id.orEmpty() } }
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
                val rowTargetClass = if (row.rowClassId.isNotBlank()) AcademicNormalizer.normalizeClassId(row.rowClassId) else AcademicNormalizer.normalizeClassId(classId)
                val rowTargetPeriod = if (row.rowPeriodId.isNotBlank()) AcademicNormalizer.normalizePeriodId(row.rowPeriodId) else AcademicNormalizer.normalizePeriodId(periodId)

                validScoresList.add(
                    Score(
                        id = "sc_${rowTargetClass}_${subjId}_${rowTargetPeriod}_${competenceId}_${row.studentId}",
                        studentId = row.studentId,
                        nis = row.studentId,
                        studentName = row.studentName,
                        teacherId = teacherId,
                        subjectId = subjId,
                        classId = rowTargetClass,
                        competenceId = competenceId,
                        periodId = rowTargetPeriod,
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
            totalRows = if (isMultiSubjectWideTable) (lines.size - startIndex) else allParseResults.size,
            validRowCount = validRows.size,
            uniqueStudentCount = uniqueStudents.size,
            parsedSubjects = parsedSubjectStats,
            skippedSubjects = skippedSubjectNames.toList(),
            errors = errorsList,
            warnings = warningsList.distinct(),
            validScores = validScoresList,
            studentPerilaku = studentPerilakuMap
        )
    }
}
