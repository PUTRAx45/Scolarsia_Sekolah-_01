package com.example.kawansekolah.data.repository

import com.example.kawansekolah.data.datasource.FirestoreScoreDataSource
import com.example.kawansekolah.data.datasource.ScoreDataSource
import com.example.kawansekolah.data.model.Kelas
import com.example.kawansekolah.data.model.Kompetensi
import com.example.kawansekolah.data.model.PenilaianPerilaku
import com.example.kawansekolah.data.model.Penugasan
import com.example.kawansekolah.data.model.Periode
import com.example.kawansekolah.data.model.Publikasi
import com.example.kawansekolah.data.model.RiwayatNilai
import com.example.kawansekolah.data.model.Score
import com.example.kawansekolah.data.model.Student
import com.example.kawansekolah.data.model.SubjectEntity
import com.example.kawansekolah.domain.AcademicNormalizer
import com.example.kawansekolah.domain.AccessPolicy
import com.example.kawansekolah.domain.ScoreValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

object ScoreRepository {

    var dataSource: ScoreDataSource = FirestoreScoreDataSource()

    private val localScores = mutableListOf<Score>()
    private val localPenugasan = mutableListOf<Penugasan>()
    private val localPerilaku = mutableMapOf<String, PenilaianPerilaku>()
    private val localPublikasi = mutableMapOf<String, Publikasi>()
    private val localRiwayat = mutableListOf<RiwayatNilai>()

    private val _scoresState = MutableStateFlow<List<Score>>(emptyList())
    val scoresState: StateFlow<List<Score>> get() = _scoresState

    init {
        localScores.clear()
        _scoresState.value = emptyList()
    }

    fun clearLocalScores() {
        localScores.clear()
        localPerilaku.clear()
        localPublikasi.clear()
        localRiwayat.clear()
        _scoresState.value = emptyList()
    }

    fun normalizeClassId(classId: String): String {
        return AcademicNormalizer.normalizeClassId(classId)
    }

    fun normalizePeriodId(periodId: String): String {
        return AcademicNormalizer.normalizePeriodId(periodId)
    }

    fun normalizeSubjectId(subjectIdOrName: String): String {
        return AcademicNormalizer.normalizeSubjectId(subjectIdOrName)
    }

    suspend fun getPublicationStatus(classId: String, periodId: String): Boolean {
        val normClassId = normalizeClassId(classId)
        val normPeriodId = normalizePeriodId(periodId)
        if (normClassId.isBlank() || normPeriodId.isBlank()) return false

        val pubKey = "${normClassId}_${normPeriodId}"
        val localPub = localPublikasi[pubKey]
        if (localPub != null) return localPub.status == "dibagikan"

        return try {
            val isShared = dataSource.fetchPublicationStatus(normClassId, normPeriodId)
            localPublikasi[pubKey] = Publikasi(
                id = pubKey,
                classId = normClassId,
                periodId = normPeriodId,
                status = if (isShared) "dibagikan" else "draf"
            )
            isShared
        } catch (_: Exception) {
            false
        }
    }

    suspend fun isHomeroomAssignedForClass(classId: String): Boolean {
        val normClassId = normalizeClassId(classId)
        if (normClassId.isBlank()) return false

        return try {
            dataSource.isHomeroomAssigned(normClassId)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun getPreviousAverage(classId: String, periodId: String, subjectId: String): Double? {
        val normClassId = normalizeClassId(classId)
        val normSubjectId = normalizeSubjectId(subjectId)
        val normPeriodId = normalizePeriodId(periodId)

        val matching = localScores.filter {
            it.classId == normClassId && it.subjectId == normSubjectId && it.periodId == normPeriodId
        }
        if (matching.isNotEmpty()) {
            return Math.round((matching.map { it.nilaiAkhir }.average()) * 10.0) / 10.0
        }

        return try {
            dataSource.fetchPreviousAverage(normClassId, normPeriodId, normSubjectId)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getPenugasanForTeacher(teacherId: String): Penugasan? {
        if (teacherId.isBlank()) return null
        val local = localPenugasan.firstOrNull { it.teacherId == teacherId }
        if (local != null) return local

        return try {
            val fetched = dataSource.fetchPenugasanForTeacher(teacherId)
            if (fetched != null) {
                localPenugasan.removeAll { it.id == fetched.id }
                localPenugasan.add(fetched)
            }
            fetched
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getAssignedSubjectIdsForTeacherAndClass(teacherId: String, classId: String): List<String> {
        val normClassId = normalizeClassId(classId)
        val local = localPenugasan.filter { it.teacherId == teacherId && it.classId == normClassId }.map { it.subjectId }
        if (local.isNotEmpty()) return local

        return try {
            dataSource.fetchAssignedSubjectIdsForTeacherAndClass(teacherId, normClassId)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun getAllUploads(): List<com.example.kawansekolah.data.model.UploadItem> {
        return try {
            dataSource.fetchAllUploads()
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun getStudentsFromUploads(classIdFilter: String = ""): List<com.example.kawansekolah.data.model.StudentUploadItem> {
        val uploads = getAllUploads()
        val result = mutableListOf<com.example.kawansekolah.data.model.StudentUploadItem>()
        val seenNis = mutableSetOf<String>()

        uploads.forEach { upload ->
            if (classIdFilter.isBlank() || normalizeClassId(upload.classId) == normalizeClassId(classIdFilter)) {
                upload.students.forEach { sMap ->
                    val nis = sMap["nis"]?.toString().orEmpty()
                    val name = sMap["nama"]?.toString().orEmpty()
                    val rowIndex = (sMap["rowIndex"] as? Number)?.toInt() ?: 0
                    if (nis.isNotBlank() && seenNis.add(nis)) {
                        result.add(
                            com.example.kawansekolah.data.model.StudentUploadItem(
                                nis = nis,
                                name = name,
                                classId = upload.classId,
                                subjectId = upload.subjectId,
                                rowIndex = rowIndex
                            )
                        )
                    }
                }
            }
        }
        return result.sortedBy { if (it.rowIndex > 0) it.rowIndex else 9999 }
    }

    suspend fun saveScoresBatchMultiSubject(
        userRole: String,
        userId: String,
        classId: String,
        periodId: String,
        competenceId: String,
        scores: List<Score>,
        studentPerilaku: Map<String, Pair<Double, Double>> = emptyMap()
    ): Result<Int> {
        val invalidScores = scores.filter { !ScoreValidator.validateScore(it.scoreValue) }
        if (invalidScores.isNotEmpty()) {
            return Result.failure(IllegalArgumentException("Gagal menyimpan: Terdapat ${invalidScores.size} baris nilai di luar rentang 0.0 - 100.0."))
        }

        if (scores.isEmpty()) {
            return Result.success(0)
        }

        val backupScores = localScores.toList()
        val backupPerilaku = HashMap(localPerilaku)

        val completedComboLabels = mutableListOf<String>()

        return try {
            val scoresGroupedByCombo = scores.groupBy { score ->
                val rowCls = normalizeClassId(score.classId).ifBlank { normalizeClassId(classId) }
                val rowPer = normalizePeriodId(score.periodId).ifBlank { normalizePeriodId(periodId) }
                Pair(rowCls, rowPer)
            }

            var totalSavedCount = 0

            for ((combo, comboScores) in scoresGroupedByCombo) {
                val (normClassId, normPeriodId) = combo

                if (normClassId.isBlank() || normPeriodId.isBlank()) {
                    val prevMsg = if (completedComboLabels.isNotEmpty()) "Kombinasi ${completedComboLabels.joinToString(", ")} tersimpan, namun " else ""
                    throw IllegalArgumentException("${prevMsg}Gagal menyimpan: Kelas dan Semester pada baris CSV tidak boleh kosong.")
                }

                val normCompId = competenceId.ifBlank { "komp_1" }
                val isShared = getPublicationStatus(normClassId, normPeriodId)

                val existingComboDbPerilaku = try {
                    dataSource.fetchPerilakuForCombination(normClassId, normPeriodId)
                } catch (e: Exception) {
                    val prevMsg = if (completedComboLabels.isNotEmpty()) "Kombinasi ${completedComboLabels.joinToString(", ")} tersimpan, namun " else ""
                    throw IllegalStateException("${prevMsg}Gagal membaca data perilaku Firestore: ${e.message}", e)
                }

                val scoresBySubject = comboScores.groupBy { normalizeSubjectId(it.subjectId) }
                val savedSubjectIds = scoresBySubject.keys.toList()

                val scoresToDelete = mutableListOf<Score>()
                val scoresToSave = mutableListOf<Score>()

                scoresBySubject.forEach { (normSubjectId, subjScores) ->
                    val existingSubjectDbScores = try {
                        dataSource.fetchScoresForComboAndSubject(normClassId, normPeriodId, normSubjectId)
                    } catch (e: Exception) {
                        emptyList()
                    }

                    val newNisSet = subjScores.map { it.nis.ifBlank { it.studentId } }.toSet()

                    val oldScoresToDeleteForSubj = existingSubjectDbScores.filter {
                        it.competenceId == normCompId && it.nis !in newNisSet
                    }
                    scoresToDelete.addAll(oldScoresToDeleteForSubj)

                    oldScoresToDeleteForSubj.forEach { old ->
                        localScores.removeAll { it.id == old.id }
                    }

                    subjScores.forEach { s ->
                        val cleanNis = s.nis.ifBlank { s.studentId }
                        val scoreId = "sc_${normClassId}_${normSubjectId}_${normPeriodId}_${normCompId}_${cleanNis}"
                        val (sikapVal, karVal) = studentPerilaku[cleanNis] ?: Pair(s.sikap, s.karakter)

                        val updatedScore = s.copy(
                            id = scoreId,
                            studentId = cleanNis,
                            nis = cleanNis,
                            classId = normClassId,
                            subjectId = normSubjectId,
                            periodId = normPeriodId,
                            competenceId = normCompId,
                            teacherId = userId,
                            dibagikan = isShared,
                            sikap = sikapVal,
                            karakter = karVal,
                            updatedAt = System.currentTimeMillis(),
                            updatedBy = userId,
                            timestamp = System.currentTimeMillis()
                        )

                        scoresToSave.add(updatedScore)
                        localScores.removeAll { it.id == updatedScore.id }
                        localScores.add(updatedScore)
                    }
                }

                val perilakuToSave = mutableListOf<PenilaianPerilaku>()
                val perilakuToDelete = mutableListOf<PenilaianPerilaku>()

                val comboNisSet = comboScores.map { it.nis.ifBlank { it.studentId } }.toSet()
                val comboStudentPerilaku = studentPerilaku.filterKeys { it in comboNisSet }

                val oldPerilakuToDelete = existingComboDbPerilaku.filter {
                    it.nis !in comboNisSet
                }
                perilakuToDelete.addAll(oldPerilakuToDelete)
                oldPerilakuToDelete.forEach { oldPer ->
                    localPerilaku.remove(oldPer.id)
                }

                comboStudentPerilaku.forEach { (nis, pair) ->
                    val (sikapVal, karVal) = pair
                    val perilakuId = "${normClassId}_${normPeriodId}_${nis}"
                    val sName = comboScores.firstOrNull { it.nis == nis || it.studentId == nis }?.studentName ?: "Siswa $nis"

                    val pen = PenilaianPerilaku(
                        id = perilakuId,
                        classId = normClassId,
                        periodId = normPeriodId,
                        nis = nis,
                        studentName = sName,
                        sikap = sikapVal,
                        karakter = karVal,
                        dibagikan = isShared,
                        updatedAt = System.currentTimeMillis(),
                        updatedBy = userId
                    )

                    perilakuToSave.add(pen)
                    localPerilaku[perilakuId] = pen
                }

                val uploadId = "upl_${normClassId}_${normPeriodId}_${System.currentTimeMillis()}"
                val studentListForUpload = comboScores.distinctBy { it.nis.ifBlank { it.studentId } }.map { score ->
                    mapOf(
                        "nis" to score.nis.ifBlank { score.studentId },
                        "nama" to score.studentName,
                        "rowIndex" to score.rowIndex
                    )
                }

                val uploadMeta = mapOf(
                    "id" to uploadId,
                    "classId" to normClassId,
                    "periodId" to normPeriodId,
                    "subjects" to savedSubjectIds,
                    "guruUid" to userId,
                    "uploadedAt" to System.currentTimeMillis(),
                    "students" to studentListForUpload
                )

                try {
                    dataSource.saveScoresAndPerilakuBatch(
                        classId = normClassId,
                        periodId = normPeriodId,
                        scoresToSave = scoresToSave,
                        scoresToDelete = scoresToDelete,
                        perilakuToSave = perilakuToSave,
                        perilakuToDelete = perilakuToDelete,
                        uploadMeta = uploadMeta
                    )
                } catch (e: Exception) {
                    val prevMsg = if (completedComboLabels.isNotEmpty()) "Kombinasi ${completedComboLabels.joinToString(", ")} tersimpan, namun " else ""
                    throw IllegalStateException("${prevMsg}gagal menyimpan kombinasi $normClassId $normPeriodId: ${e.message}", e)
                }

                scoresBySubject.forEach { (normSubjectId, subjScores) ->
                    val verifiedCount = dataSource.verifySavedScoresCountForSubjectAndComp(normClassId, normPeriodId, normSubjectId, normCompId)
                    if (verifiedCount != subjScores.size) {
                        val prevMsg = if (completedComboLabels.isNotEmpty()) "Kombinasi ${completedComboLabels.joinToString(", ")} tersimpan, namun " else ""
                        throw IllegalStateException("${prevMsg}Verifikasi Gagal: Jumlah dokumen tersimpan ($verifiedCount) beda dari yang dikirim (${subjScores.size}) untuk mapel $normSubjectId.")
                    }
                }

                completedComboLabels.add("$normClassId $normPeriodId")
                totalSavedCount += scoresToSave.size
            }

            _scoresState.value = localScores.toList()
            Result.success(totalSavedCount)
        } catch (e: Exception) {
            localScores.clear()
            localScores.addAll(backupScores)
            localPerilaku.clear()
            localPerilaku.putAll(backupPerilaku)
            _scoresState.value = localScores.toList()
            Result.failure(e)
        }
    }

    suspend fun saveScoresBatch(
        userRole: String,
        userId: String,
        assignedTeacherId: String,
        scores: List<Score>
    ): Result<Int> {
        val sample = scores.firstOrNull() ?: return Result.success(0)
        return saveScoresBatchMultiSubject(
            userRole = userRole,
            userId = userId,
            classId = sample.classId,
            periodId = sample.periodId,
            competenceId = sample.competenceId,
            scores = scores
        )
    }

    suspend fun publishScores(classId: String, periodId: String, homeroomTeacherId: String): Result<Boolean> {
        val normClassId = normalizeClassId(classId)
        val normPeriodId = normalizePeriodId(periodId)

        if (normClassId.isBlank() || normPeriodId.isBlank()) {
            return Result.failure(IllegalArgumentException("Kelas dan Semester tidak boleh kosong."))
        }

        if (!isHomeroomAssignedForClass(normClassId)) {
            return Result.failure(IllegalStateException("Gagal membagikan nilai: Kelas '$normClassId' belum memiliki Wali Kelas terdaftar."))
        }

        val backupScores = localScores.toList()
        val backupPerilaku = HashMap(localPerilaku)
        val backupPublikasi = HashMap(localPublikasi)

        return try {
            val pubKey = "${normClassId}_${normPeriodId}"
            val pubDoc = Publikasi(
                id = pubKey,
                classId = normClassId,
                periodId = normPeriodId,
                status = "dibagikan",
                oleh = homeroomTeacherId,
                waktu = System.currentTimeMillis()
            )
            localPublikasi[pubKey] = pubDoc

            val scoresForComboDb = dataSource.fetchScoresForCombination(normClassId, normPeriodId)
            val perilakuForComboDb = dataSource.fetchPerilakuForCombination(normClassId, normPeriodId)

            dataSource.publishScores(
                classId = normClassId,
                periodId = normPeriodId,
                homeroomTeacherId = homeroomTeacherId,
                scoreIdsToPublish = scoresForComboDb.map { it.id },
                perilakuIdsToPublish = perilakuForComboDb.map { it.id }
            )

            scoresForComboDb.forEach { s ->
                val updated = s.copy(dibagikan = true)
                localScores.removeAll { it.id == updated.id }
                localScores.add(updated)
            }

            perilakuForComboDb.forEach { p ->
                val updated = p.copy(dibagikan = true)
                localPerilaku[updated.id] = updated
            }

            _scoresState.value = localScores.toList()
            Result.success(true)
        } catch (e: Exception) {
            localScores.clear()
            localScores.addAll(backupScores)
            localPerilaku.clear()
            localPerilaku.putAll(backupPerilaku)
            localPublikasi.clear()
            localPublikasi.putAll(backupPublikasi)
            _scoresState.value = localScores.toList()
            Result.failure(e)
        }
    }

    suspend fun unpublishScores(classId: String, periodId: String, homeroomTeacherId: String): Result<Boolean> {
        val normClassId = normalizeClassId(classId)
        val normPeriodId = normalizePeriodId(periodId)

        if (normClassId.isBlank() || normPeriodId.isBlank()) {
            return Result.failure(IllegalArgumentException("Kelas dan Semester tidak boleh kosong."))
        }

        val backupScores = localScores.toList()
        val backupPerilaku = HashMap(localPerilaku)
        val backupPublikasi = HashMap(localPublikasi)

        return try {
            val pubKey = "${normClassId}_${normPeriodId}"
            val pubDoc = Publikasi(
                id = pubKey,
                classId = normClassId,
                periodId = normPeriodId,
                status = "draf",
                oleh = homeroomTeacherId,
                waktu = System.currentTimeMillis()
            )
            localPublikasi[pubKey] = pubDoc

            val scoresForComboDb = dataSource.fetchScoresForCombination(normClassId, normPeriodId)
            val perilakuForComboDb = dataSource.fetchPerilakuForCombination(normClassId, normPeriodId)

            dataSource.unpublishScores(
                classId = normClassId,
                periodId = normPeriodId,
                homeroomTeacherId = homeroomTeacherId,
                scoreIdsToUnpublish = scoresForComboDb.map { it.id },
                perilakuIdsToUnpublish = perilakuForComboDb.map { it.id }
            )

            scoresForComboDb.forEach { s ->
                val updated = s.copy(dibagikan = false)
                localScores.removeAll { it.id == updated.id }
                localScores.add(updated)
            }

            perilakuForComboDb.forEach { p ->
                val updated = p.copy(dibagikan = false)
                localPerilaku[updated.id] = updated
            }

            _scoresState.value = localScores.toList()
            Result.success(true)
        } catch (e: Exception) {
            localScores.clear()
            localScores.addAll(backupScores)
            localPerilaku.clear()
            localPerilaku.putAll(backupPerilaku)
            localPublikasi.clear()
            localPublikasi.putAll(backupPublikasi)
            _scoresState.value = localScores.toList()
            Result.failure(e)
        }
    }

    suspend fun editScoreByHomeroom(
        classId: String,
        periodId: String,
        nis: String,
        subjectId: String,
        field: String,
        oldVal: Double,
        newVal: Double,
        teacherId: String,
        teacherRole: String
    ): Result<Boolean> {
        val normClassId = normalizeClassId(classId)
        val normPeriodId = normalizePeriodId(periodId)
        val normSubjectId = normalizeSubjectId(subjectId)

        if (normClassId.isBlank() || normPeriodId.isBlank() || nis.isBlank()) {
            return Result.failure(IllegalArgumentException("Kelas, Semester, dan NIS tidak boleh kosong."))
        }

        val backupScores = localScores.toList()
        val backupPerilaku = HashMap(localPerilaku)
        val backupRiwayat = localRiwayat.toList()

        return try {
            var scoreToSave: Score? = null
            var perilakuToSave: PenilaianPerilaku? = null

            if (field == "sikap" || field == "karakter") {
                val pId = "${normClassId}_${normPeriodId}_${nis}"
                val existing = localPerilaku[pId] ?: dataSource.fetchPenilaianPerilaku(normClassId, normPeriodId, nis)
                if (existing == null) {
                    return Result.failure(IllegalStateException("Gagal mengubah nilai: Data perilaku target untuk NIS '$nis' tidak ditemukan."))
                }
                perilakuToSave = if (field == "sikap") {
                    existing.copy(sikap = newVal, updatedAt = System.currentTimeMillis(), updatedBy = teacherId)
                } else {
                    existing.copy(karakter = newVal, updatedAt = System.currentTimeMillis(), updatedBy = teacherId)
                }
                localPerilaku[pId] = perilakuToSave
            } else {
                val matchingScore = localScores.firstOrNull {
                    it.classId == normClassId && it.periodId == normPeriodId && it.nis == nis && it.subjectId == normSubjectId
                } ?: run {
                    val dbList = dataSource.fetchScoresForComboAndSubject(normClassId, normPeriodId, normSubjectId)
                    dbList.firstOrNull { it.nis == nis }
                }

                if (matchingScore == null) {
                    return Result.failure(IllegalStateException("Gagal mengubah nilai: Skor target untuk NIS '$nis' mapel '$normSubjectId' tidak ditemukan."))
                }

                var newTugas = matchingScore.tugas
                var newUts = matchingScore.uts
                var newUas = matchingScore.uas

                when (field) {
                    "tugas" -> newTugas = newVal
                    "uts" -> newUts = newVal
                    "uas" -> newUas = newVal
                }

                val calcAkhir = Math.round(((newTugas * 0.3) + (newUts * 0.3) + (newUas * 0.4)) * 10.0) / 10.0
                val calcGrade = when {
                    calcAkhir >= 85.0 -> "A"
                    calcAkhir >= 75.0 -> "B"
                    calcAkhir >= 65.0 -> "C"
                    else -> "D"
                }

                scoreToSave = matchingScore.copy(
                    tugas = newTugas,
                    uts = newUts,
                    uas = newUas,
                    nilaiAkhir = calcAkhir,
                    scoreValue = calcAkhir,
                    grade = calcGrade,
                    updatedAt = System.currentTimeMillis(),
                    updatedBy = teacherId
                )

                localScores.removeAll { it.id == scoreToSave.id }
                localScores.add(scoreToSave)
            }

            val logId = "rw_${System.currentTimeMillis()}_${(100..999).random()}"
            val riwayat = RiwayatNilai(
                id = logId,
                classId = normClassId,
                periodId = normPeriodId,
                nis = nis,
                subjectId = normSubjectId,
                field = field,
                nilaiLama = oldVal,
                nilaiBaru = newVal,
                olehUid = teacherId,
                olehPeran = teacherRole,
                timestamp = System.currentTimeMillis()
            )

            dataSource.saveScoreAndRiwayat(scoreToSave, perilakuToSave, riwayat)
            localRiwayat.add(riwayat)

            _scoresState.value = localScores.toList()
            Result.success(true)
        } catch (e: Exception) {
            localScores.clear()
            localScores.addAll(backupScores)
            localPerilaku.clear()
            localPerilaku.putAll(backupPerilaku)
            localRiwayat.clear()
            localRiwayat.addAll(backupRiwayat)
            _scoresState.value = localScores.toList()
            Result.failure(e)
        }
    }

    fun getSharedScoresForStudent(nis: String): List<Score> {
        val clean = nis.trim().lowercase(Locale.ROOT)
        return localScores.filter {
            it.dibagikan && (it.nis.trim().lowercase(Locale.ROOT) == clean || it.studentId.trim().lowercase(Locale.ROOT) == clean)
        }
    }

    suspend fun fetchSharedScoresForStudentFromFirestore(nis: String): List<Score> {
        val clean = nis.trim().lowercase(Locale.ROOT)
        return try {
            val list = dataSource.fetchSharedScoresForStudent(nis)
            if (list.isNotEmpty()) {
                list.forEach { item ->
                    localScores.removeAll { it.id == item.id }
                    localScores.add(item)
                }
                _scoresState.value = localScores.toList()
                list
            } else {
                getSharedScoresForStudent(nis)
            }
        } catch (_: Exception) {
            getSharedScoresForStudent(nis)
        }
    }

    suspend fun getPenilaianPerilakuForStudent(classId: String, periodId: String, nis: String): PenilaianPerilaku? {
        val normClassId = normalizeClassId(classId)
        val normPeriodId = normalizePeriodId(periodId)
        val pId = "${normClassId}_${normPeriodId}_${nis}"

        val local = localPerilaku[pId]
        if (local != null) return local

        return try {
            val pen = dataSource.fetchPenilaianPerilaku(normClassId, normPeriodId, nis)
            if (pen != null) {
                localPerilaku[pId] = pen
                pen
            } else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getScoresForClassAndSubject(
        userRole: String,
        userId: String,
        classId: String,
        subjectId: String,
        classHomeroomTeacherId: String,
        assignedTeacherId: String
    ): List<Score> {
        val normClassId = normalizeClassId(classId)
        val normSubjectId = normalizeSubjectId(subjectId)

        if (!AccessPolicy.canViewClassScores(userRole, userId, classHomeroomTeacherId, assignedTeacherId)) {
            return emptyList()
        }

        return try {
            val list = dataSource.fetchScoresForClassAndSubject(normClassId, normSubjectId)
            if (list.isNotEmpty()) {
                list.forEach { item ->
                    localScores.removeAll { it.id == item.id }
                    localScores.add(item)
                }
                _scoresState.value = localScores.toList()
                list
            } else {
                localScores.filter { it.classId == normClassId && it.subjectId == normSubjectId }
            }
        } catch (_: Exception) {
            localScores.filter { it.classId == normClassId && it.subjectId == normSubjectId }
        }
    }

    fun getScoresForStudent(identifier: String): List<Score> {
        if (identifier.isBlank()) return emptyList()
        val clean = identifier.trim().lowercase(Locale.ROOT)
        return localScores.filter {
            it.studentId.trim().lowercase(Locale.ROOT) == clean ||
            it.nis.trim().lowercase(Locale.ROOT) == clean ||
            it.studentName.trim().lowercase(Locale.ROOT).contains(clean) ||
            clean.contains(it.studentName.trim().lowercase(Locale.ROOT)) ||
            clean.contains(it.studentId.trim().lowercase(Locale.ROOT))
        }
    }

    suspend fun getScoresForClass(
        userRole: String,
        userId: String,
        classId: String,
        classHomeroomTeacherId: String
    ): List<Score> {
        return fetchClassScoresInternal(classId)
    }

    private suspend fun fetchClassScoresInternal(classId: String): List<Score> {
        val normClassId = normalizeClassId(classId)
        return try {
            val list = dataSource.fetchScoresForClass(normClassId)
            if (list.isNotEmpty()) {
                list.forEach { item ->
                    localScores.removeAll { it.id == item.id }
                    localScores.add(item)
                }
                _scoresState.value = localScores.toList()
                list
            } else {
                localScores.filter { it.classId == normClassId }
            }
        } catch (_: Exception) {
            localScores.filter { it.classId == normClassId }
        }
    }

    fun getKelasList(): List<Kelas> {
        return listOf(
            Kelas("kelas_xa", "Kelas X-A", "wali_01", "SMA", 10),
            Kelas("kelas_xb", "Kelas X-B", "guru_01", "SMA", 10)
        )
    }

    fun getStudentsFromScores(classId: String = ""): List<Student> {
        val normClassId = normalizeClassId(classId)
        val matchingScores = if (normClassId.isNotBlank()) localScores.filter { it.classId == normClassId } else localScores
        if (matchingScores.isNotEmpty()) {
            val sortedMatching = matchingScores.sortedBy { if (it.rowIndex > 0) it.rowIndex else 9999 }
            return sortedMatching.map { score ->
                Student(
                    id = score.nis.ifBlank { score.studentId },
                    name = score.studentName.ifBlank { "Siswa ${score.nis}" },
                    nis = score.nis.ifBlank { score.studentId },
                    classId = score.classId
                )
            }.distinctBy { it.id }
        }
        return emptyList()
    }

    fun getSubjectsList(): List<SubjectEntity> {
        return listOf(
            SubjectEntity("subj_matematika_10", "guru_01", "Matematika", "SMA", 10),
            SubjectEntity("subj_bindo_10", "guru_01", "Bahasa Indonesia", "SMA", 10),
            SubjectEntity("subj_ipa_10", "wali_01", "IPA", "SMA", 10),
            SubjectEntity("subj_ips_10", "wali_01", "IPS", "SMA", 10)
        )
    }

    fun getKompetensiList(subjectId: String = ""): List<Kompetensi> {
        val normSubjId = normalizeSubjectId(subjectId)
        return listOf(
            Kompetensi("komp_1", normSubjId, "3.1", "Aritmatika & Aljabar"),
            Kompetensi("komp_2", normSubjId, "3.2", "Geometri & Pengukuran")
        )
    }

    fun getPeriodeList(): List<Periode> {
        return listOf(
            Periode("periode_ganjil", "Semester Ganjil 2026/2027", "Ganjil", "2026/2027"),
            Periode("periode_genap", "Semester Genap 2026/2027", "Genap", "2026/2027")
        )
    }
}
