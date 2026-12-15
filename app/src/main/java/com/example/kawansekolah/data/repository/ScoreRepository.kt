package com.example.kawansekolah.data.repository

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
import com.example.kawansekolah.domain.AccessPolicy
import com.example.kawansekolah.domain.ScoreValidator
import com.google.firebase.Firebase
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

object ScoreRepository {

    private val firestore by lazy { Firebase.firestore }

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
        val clean = classId.trim().uppercase()
        return when {
            clean.contains("X-A") || clean.contains("XA") || clean.contains("CLS_XA") || clean.contains("KELAS X-A") -> "kelas_xa"
            clean.contains("X-B") || clean.contains("XB") || clean.contains("CLS_XB") || clean.contains("KELAS X-B") -> "kelas_xb"
            else -> classId.trim()
        }
    }

    fun normalizeSubjectId(subjectId: String): String {
        val clean = subjectId.trim().lowercase()
        return when {
            clean.contains("mat") || clean.contains("mtk") -> "subj_matematika_10"
            clean.contains("indo") || clean.contains("bindo") -> "subj_bindo_10"
            clean.contains("ipa") || clean.contains("sains") -> "subj_ipa_10"
            clean.contains("ips") || clean.contains("sosial") -> "subj_ips_10"
            else -> subjectId.trim()
        }
    }

    suspend fun getPublicationStatus(classId: String, periodId: String): Boolean {
        val normClassId = normalizeClassId(classId)
        val normPeriodId = periodId.ifBlank { "periode_ganjil" }
        val pubKey = "${normClassId}_${normPeriodId}"

        val localPub = localPublikasi[pubKey]
        if (localPub != null) return localPub.status == "dibagikan"

        return try {
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("publikasi").document(pubKey).get().await()
            }
            if (snapshot != null && snapshot.exists()) {
                val statusStr = snapshot.getString("status").orEmpty()
                val isShared = statusStr == "dibagikan"
                localPublikasi[pubKey] = Publikasi(
                    id = pubKey,
                    classId = normClassId,
                    periodId = normPeriodId,
                    status = if (isShared) "dibagikan" else "draf",
                    oleh = snapshot.getString("oleh").orEmpty(),
                    waktu = snapshot.getLong("waktu") ?: 0L
                )
                isShared
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun getPreviousAverage(classId: String, periodId: String, subjectId: String): Double? {
        val normClassId = normalizeClassId(classId)
        val normSubjectId = normalizeSubjectId(subjectId)
        val normPeriodId = periodId.ifBlank { "periode_ganjil" }

        val matching = localScores.filter {
            it.classId == normClassId && it.subjectId == normSubjectId && it.periodId == normPeriodId
        }
        if (matching.isNotEmpty()) {
            return Math.round((matching.map { it.nilaiAkhir }.average()) * 10.0) / 10.0
        }

        return try {
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("scores")
                    .whereEqualTo("classId", normClassId)
                    .whereEqualTo("subjectId", normSubjectId)
                    .whereEqualTo("periodId", normPeriodId)
                    .get()
                    .await()
            }
            val list = snapshot?.toObjects(Score::class.java) ?: emptyList()
            if (list.isNotEmpty()) {
                Math.round((list.map { it.nilaiAkhir }.average()) * 10.0) / 10.0
            } else null
        } catch (_: Exception) {
            null
        }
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
        val normClassId = normalizeClassId(classId)
        val normPeriodId = periodId.ifBlank { "periode_ganjil" }
        val normCompId = competenceId.ifBlank { "komp_1" }

        val invalidScores = scores.filter { !ScoreValidator.validateScore(it.scoreValue) }
        if (invalidScores.isNotEmpty()) {
            return Result.failure(IllegalArgumentException("Terdapat ${invalidScores.size} baris nilai di luar rentang 0.0 - 100.0."))
        }

        if (scores.isEmpty()) {
            return Result.success(0)
        }

        val isShared = getPublicationStatus(normClassId, normPeriodId)
        val backupScores = localScores.toList()

        return try {
            val scoresBySubject = scores.groupBy { normalizeSubjectId(it.subjectId) }
            val savedSubjectIds = scoresBySubject.keys.toList()

            val allOps = mutableListOf<suspend (com.google.firebase.firestore.WriteBatch) -> Unit>()

            scoresBySubject.forEach { (normSubjectId, subjScores) ->
                val newNisSet = subjScores.map { it.nis.ifBlank { it.studentId } }.toSet()

                val existingForCombo = localScores.filter {
                    it.classId == normClassId && it.subjectId == normSubjectId && it.periodId == normPeriodId && it.competenceId == normCompId
                }

                val scoresToDelete = existingForCombo.filter { it.nis !in newNisSet }
                scoresToDelete.forEach { oldScore ->
                    localScores.removeAll { it.id == oldScore.id }
                    allOps.add { batch ->
                        batch.delete(firestore.collection("scores").document(oldScore.id))
                    }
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

                    localScores.removeAll { it.id == updatedScore.id }
                    localScores.add(updatedScore)

                    allOps.add { batch ->
                        batch.set(firestore.collection("scores").document(updatedScore.id), updatedScore, SetOptions.merge())
                    }
                }
            }

            _scoresState.value = localScores.toList()

            // Save PenilaianPerilaku per student
            studentPerilaku.forEach { (nis, pair) ->
                val (sikapVal, karVal) = pair
                val perilakuId = "${normClassId}_${normPeriodId}_${nis}"
                val sName = scores.firstOrNull { it.nis == nis || it.studentId == nis }?.studentName ?: "Siswa $nis"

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

                localPerilaku[perilakuId] = pen
                allOps.add { batch ->
                    batch.set(firestore.collection("penilaianPerilaku").document(perilakuId), pen, SetOptions.merge())
                }
            }

            // Save Upload metadata
            val uploadId = "upl_${normClassId}_${normPeriodId}_${System.currentTimeMillis()}"
            val studentListForUpload = scores.distinctBy { it.nis.ifBlank { it.studentId } }.map { score ->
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

            allOps.add { batch ->
                batch.set(firestore.collection("uploads").document(uploadId), uploadMeta, SetOptions.merge())
            }

            try {
                val chunks = allOps.chunked(400)
                withTimeoutOrNull(8000L) {
                    for (chunk in chunks) {
                        val batch = firestore.batch()
                        chunk.forEach { op -> op(batch) }
                        batch.commit().await()
                    }
                }
            } catch (_: Exception) {}

            Result.success(scores.size)
        } catch (e: Exception) {
            localScores.clear()
            localScores.addAll(backupScores)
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
        val normPeriodId = periodId.ifBlank { "periode_ganjil" }
        val pubKey = "${normClassId}_${normPeriodId}"

        return try {
            val pubDoc = Publikasi(
                id = pubKey,
                classId = normClassId,
                periodId = normPeriodId,
                status = "dibagikan",
                oleh = homeroomTeacherId,
                waktu = System.currentTimeMillis()
            )
            localPublikasi[pubKey] = pubDoc

            val matchingScores = localScores.filter { it.classId == normClassId && it.periodId == normPeriodId }
            val updatedScores = matchingScores.map { it.copy(dibagikan = true) }
            updatedScores.forEach { updated ->
                localScores.removeAll { it.id == updated.id }
                localScores.add(updated)
            }
            _scoresState.value = localScores.toList()

            val matchingPerilaku = localPerilaku.filter { it.value.classId == normClassId && it.value.periodId == normPeriodId }
            matchingPerilaku.forEach { (k, v) ->
                localPerilaku[k] = v.copy(dibagikan = true)
            }

            val allOps = mutableListOf<suspend (com.google.firebase.firestore.WriteBatch) -> Unit>()
            allOps.add { batch ->
                batch.set(firestore.collection("publikasi").document(pubKey), pubDoc, SetOptions.merge())
            }

            updatedScores.forEach { score ->
                allOps.add { batch ->
                    batch.update(firestore.collection("scores").document(score.id), "dibagikan", true)
                }
            }

            matchingPerilaku.forEach { (pId, _) ->
                allOps.add { batch ->
                    batch.update(firestore.collection("penilaianPerilaku").document(pId), "dibagikan", true)
                }
            }

            try {
                val chunks = allOps.chunked(400)
                withTimeoutOrNull(8000L) {
                    for (chunk in chunks) {
                        val batch = firestore.batch()
                        chunk.forEach { op -> op(batch) }
                        batch.commit().await()
                    }
                }
            } catch (_: Exception) {}

            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun unpublishScores(classId: String, periodId: String, homeroomTeacherId: String): Result<Boolean> {
        val normClassId = normalizeClassId(classId)
        val normPeriodId = periodId.ifBlank { "periode_ganjil" }
        val pubKey = "${normClassId}_${normPeriodId}"

        return try {
            val pubDoc = Publikasi(
                id = pubKey,
                classId = normClassId,
                periodId = normPeriodId,
                status = "draf",
                oleh = homeroomTeacherId,
                waktu = System.currentTimeMillis()
            )
            localPublikasi[pubKey] = pubDoc

            val matchingScores = localScores.filter { it.classId == normClassId && it.periodId == normPeriodId }
            val updatedScores = matchingScores.map { it.copy(dibagikan = false) }
            updatedScores.forEach { updated ->
                localScores.removeAll { it.id == updated.id }
                localScores.add(updated)
            }
            _scoresState.value = localScores.toList()

            val matchingPerilaku = localPerilaku.filter { it.value.classId == normClassId && it.value.periodId == normPeriodId }
            matchingPerilaku.forEach { (k, v) ->
                localPerilaku[k] = v.copy(dibagikan = false)
            }

            val allOps = mutableListOf<suspend (com.google.firebase.firestore.WriteBatch) -> Unit>()
            allOps.add { batch ->
                batch.set(firestore.collection("publikasi").document(pubKey), pubDoc, SetOptions.merge())
            }

            updatedScores.forEach { score ->
                allOps.add { batch ->
                    batch.update(firestore.collection("scores").document(score.id), "dibagikan", false)
                }
            }

            matchingPerilaku.forEach { (pId, _) ->
                allOps.add { batch ->
                    batch.update(firestore.collection("penilaianPerilaku").document(pId), "dibagikan", false)
                }
            }

            try {
                val chunks = allOps.chunked(400)
                withTimeoutOrNull(8000L) {
                    for (chunk in chunks) {
                        val batch = firestore.batch()
                        chunk.forEach { op -> op(batch) }
                        batch.commit().await()
                    }
                }
            } catch (_: Exception) {}

            Result.success(true)
        } catch (e: Exception) {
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
        val normPeriodId = periodId.ifBlank { "periode_ganjil" }
        val normSubjectId = normalizeSubjectId(subjectId)

        return try {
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
            localRiwayat.add(riwayat)

            if (field == "sikap" || field == "karakter") {
                val pId = "${normClassId}_${normPeriodId}_${nis}"
                val existing = localPerilaku[pId] ?: PenikmatPerilakuDefault(normClassId, normPeriodId, nis)
                val updatedPerilaku = if (field == "sikap") {
                    existing.copy(sikap = newVal, updatedAt = System.currentTimeMillis(), updatedBy = teacherId)
                } else {
                    existing.copy(karakter = newVal, updatedAt = System.currentTimeMillis(), updatedBy = teacherId)
                }
                localPerilaku[pId] = updatedPerilaku

                try {
                    val batch = firestore.batch()
                    batch.set(firestore.collection("penilaianPerilaku").document(pId), updatedPerilaku, SetOptions.merge())
                    batch.set(firestore.collection("riwayatNilai").document(logId), riwayat)
                    batch.commit().await()
                } catch (_: Exception) {}
            } else {
                val matchingScore = localScores.firstOrNull {
                    it.classId == normClassId && it.periodId == normPeriodId && it.nis == nis && it.subjectId == normSubjectId
                }

                if (matchingScore != null) {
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

                    val updatedScore = matchingScore.copy(
                        tugas = newTugas,
                        uts = newUts,
                        uas = newUas,
                        nilaiAkhir = calcAkhir,
                        scoreValue = calcAkhir,
                        grade = calcGrade,
                        updatedAt = System.currentTimeMillis(),
                        updatedBy = teacherId
                    )

                    localScores.removeAll { it.id == updatedScore.id }
                    localScores.add(updatedScore)
                    _scoresState.value = localScores.toList()

                    try {
                        val batch = firestore.batch()
                        batch.set(firestore.collection("scores").document(updatedScore.id), updatedScore, SetOptions.merge())
                        batch.set(firestore.collection("riwayatNilai").document(logId), riwayat)
                        batch.commit().await()
                    } catch (_: Exception) {}
                }
            }

            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun PenikmatPerilakuDefault(classId: String, periodId: String, nis: String): PenilaianPerilaku {
        return PenilaianPerilaku(
            id = "${classId}_${periodId}_${nis}",
            classId = classId,
            periodId = periodId,
            nis = nis
        )
    }

    fun getSharedScoresForStudent(nis: String): List<Score> {
        val clean = nis.trim().lowercase()
        return localScores.filter {
            it.dibagikan && (it.nis.trim().lowercase() == clean || it.studentId.trim().lowercase() == clean)
        }
    }

    suspend fun fetchSharedScoresForStudentFromFirestore(nis: String): List<Score> {
        val clean = nis.trim().lowercase()
        return try {
            val snapshot = withTimeoutOrNull(2500L) {
                firestore.collection("scores")
                    .whereEqualTo("dibagikan", true)
                    .whereEqualTo("nis", nis)
                    .get()
                    .await()
            }
            val list = snapshot?.toObjects(Score::class.java) ?: emptyList()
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
        val normPeriodId = periodId.ifBlank { "periode_ganjil" }
        val pId = "${normClassId}_${normPeriodId}_${nis}"

        val local = localPerilaku[pId]
        if (local != null) return local

        return try {
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("penilaianPerilaku").document(pId).get().await()
            }
            if (snapshot != null && snapshot.exists()) {
                val pen = snapshot.toObject(PenilaianPerilaku::class.java)
                if (pen != null) {
                    localPerilaku[pId] = pen
                    pen
                } else null
            } else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun hasExistingScoresForCombination(
        classId: String,
        subjectId: String,
        periodId: String,
        competenceId: String
    ): Boolean {
        val normClassId = normalizeClassId(classId)
        val normSubjectId = normalizeSubjectId(subjectId)
        val normPeriodId = periodId.ifBlank { "periode_ganjil" }
        val normCompId = competenceId.ifBlank { "komp_1" }

        val localMatch = localScores.any {
            it.classId == normClassId && it.subjectId == normSubjectId && it.periodId == normPeriodId && it.competenceId == normCompId
        }
        if (localMatch) return true

        return try {
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("scores")
                    .whereEqualTo("classId", normClassId)
                    .whereEqualTo("subjectId", normSubjectId)
                    .whereEqualTo("periodId", normPeriodId)
                    .whereEqualTo("competenceId", normCompId)
                    .limit(1)
                    .get()
                    .await()
            }
            !(snapshot?.isEmpty ?: true)
        } catch (_: Exception) {
            false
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
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("scores")
                    .whereEqualTo("classId", normClassId)
                    .whereEqualTo("subjectId", normSubjectId)
                    .get()
                    .await()
            }
            val list = snapshot?.toObjects(Score::class.java) ?: emptyList()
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
        val clean = identifier.trim().lowercase()
        return localScores.filter {
            it.studentId.trim().lowercase() == clean ||
            it.nis.trim().lowercase() == clean ||
            it.studentName.trim().lowercase().contains(clean) ||
            clean.contains(it.studentName.trim().lowercase()) ||
            clean.contains(it.studentId.trim().lowercase())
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
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("scores")
                    .whereEqualTo("classId", normClassId)
                    .get()
                    .await()
            }
            val list = snapshot?.toObjects(Score::class.java) ?: emptyList()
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

    suspend fun getAssignedSubjectIdsForTeacherAndClass(teacherId: String, classId: String): List<String> {
        val normClassId = normalizeClassId(classId)
        return try {
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("penugasan")
                    .whereEqualTo("teacherId", teacherId)
                    .whereEqualTo("classId", normClassId)
                    .get()
                    .await()
            }
            val list = snapshot?.toObjects(Penugasan::class.java) ?: emptyList()
            val ids = list.map { it.subjectId }
            if (ids.isNotEmpty()) ids else localPenugasan.filter { it.teacherId == teacherId && it.classId == normClassId }.map { it.subjectId }
        } catch (_: Exception) {
            localPenugasan.filter { it.teacherId == teacherId && it.classId == normClassId }.map { it.subjectId }
        }
    }

    suspend fun getPenugasanForTeacher(teacherId: String): Penugasan? {
        if (teacherId.isBlank()) return null

        return try {
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("penugasan")
                    .whereEqualTo("teacherId", teacherId)
                    .limit(1)
                    .get()
                    .await()
            }
            val list = snapshot?.toObjects(Penugasan::class.java) ?: emptyList()
            if (list.isNotEmpty()) list.first() else localPenugasan.firstOrNull { it.teacherId == teacherId }
        } catch (_: Exception) {
            localPenugasan.firstOrNull { it.teacherId == teacherId }
        }
    }

    fun getKelasList(): List<Kelas> {
        return listOf(
            Kelas("kelas_xa", "Kelas X-A", "wali_01", "SMA", 10),
            Kelas("kelas_xb", "Kelas X-B", "guru_01", "SMA", 10)
        )
    }

    fun getStudentsFromScores(classId: String = ""): List<Student> {
        val normClassId = normalizeClassId(classId.ifBlank { "kelas_xa" })
        val matchingScores = localScores.filter { it.classId == normClassId }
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

    suspend fun getAllUploads(): List<com.example.kawansekolah.data.model.UploadItem> {
        return try {
            val snapshot = withTimeoutOrNull(2000L) {
                firestore.collection("uploads").get().await()
            }
            snapshot?.documents?.mapNotNull { doc ->
                val classId = doc.getString("classId").orEmpty()
                val subjectId = doc.getString("subjectId").orEmpty()
                val periodId = doc.getString("periodId").orEmpty()
                val competenceId = doc.getString("competenceId").orEmpty()
                val rowCount = doc.getLong("rowCount")?.toInt() ?: 0
                val teacherUid = doc.getString("teacherUid") ?: doc.getString("guruUid").orEmpty()
                val uploadedAt = doc.getLong("uploadedAt") ?: 0L
                @Suppress("UNCHECKED_CAST")
                val studentsList = doc.get("students") as? List<Map<String, Any>> ?: emptyList()
                com.example.kawansekolah.data.model.UploadItem(
                    id = doc.id,
                    classId = classId,
                    subjectId = subjectId,
                    periodId = periodId,
                    competenceId = competenceId,
                    rowCount = rowCount,
                    teacherUid = teacherUid,
                    uploadedAt = uploadedAt,
                    students = studentsList
                )
            } ?: emptyList()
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
}
