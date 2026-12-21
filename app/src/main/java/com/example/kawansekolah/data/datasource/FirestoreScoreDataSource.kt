package com.example.kawansekolah.data.datasource

import com.example.kawansekolah.data.model.PenilaianPerilaku
import com.example.kawansekolah.data.model.Penugasan
import com.example.kawansekolah.data.model.Publikasi
import com.example.kawansekolah.data.model.RiwayatNilai
import com.example.kawansekolah.data.model.Score
import com.example.kawansekolah.data.model.UploadItem
import com.google.firebase.Firebase
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.tasks.await

class FirestoreScoreDataSource : ScoreDataSource {

    private val db by lazy { Firebase.firestore }

    override suspend fun fetchScoresForClassAndSubject(classId: String, subjectId: String): List<Score> {
        val snapshot = db.collection("scores")
            .whereEqualTo("classId", classId)
            .whereEqualTo("subjectId", subjectId)
            .get()
            .await()
        return snapshot.toObjects(Score::class.java)
    }

    override suspend fun fetchScoresForClass(classId: String): List<Score> {
        val snapshot = db.collection("scores")
            .whereEqualTo("classId", classId)
            .get()
            .await()
        return snapshot.toObjects(Score::class.java)
    }

    override suspend fun fetchScoresForCombination(classId: String, periodId: String): List<Score> {
        val snapshot = db.collection("scores")
            .whereEqualTo("classId", classId)
            .whereEqualTo("periodId", periodId)
            .get()
            .await()
        return snapshot.toObjects(Score::class.java)
    }

    override suspend fun fetchScoresForComboAndSubject(classId: String, periodId: String, subjectId: String): List<Score> {
        val snapshot = db.collection("scores")
            .whereEqualTo("classId", classId)
            .whereEqualTo("periodId", periodId)
            .whereEqualTo("subjectId", subjectId)
            .get()
            .await()
        return snapshot.toObjects(Score::class.java)
    }

    override suspend fun fetchPerilakuForCombination(classId: String, periodId: String): List<PenilaianPerilaku> {
        val snapshot = db.collection("penilaianPerilaku")
            .whereEqualTo("classId", classId)
            .whereEqualTo("periodId", periodId)
            .get()
            .await()
        return snapshot.toObjects(PenilaianPerilaku::class.java)
    }

    override suspend fun fetchSharedScoresForStudent(nis: String): List<Score> {
        val snapshot = db.collection("scores")
            .whereEqualTo("dibagikan", true)
            .whereEqualTo("nis", nis)
            .get()
            .await()
        return snapshot.toObjects(Score::class.java)
    }

    override suspend fun fetchPublicationStatus(classId: String, periodId: String): Boolean {
        val pubKey = "${classId}_${periodId}"
        val snapshot = db.collection("publikasi").document(pubKey).get().await()
        return if (snapshot.exists()) {
            snapshot.getString("status") == "dibagikan"
        } else {
            false
        }
    }

    override suspend fun isHomeroomAssigned(classId: String): Boolean {
        return try {
            val doc = db.collection("kelas").document(classId).get().await()
            if (doc.exists()) {
                val waliUid = doc.getString("waliKelasUid").orEmpty()
                if (waliUid.isNotBlank()) return true
            }
            val userSnap = db.collection("pengguna")
                .whereEqualTo("waliKelasFor", classId)
                .limit(1)
                .get()
                .await()
            userSnap != null && !userSnap.isEmpty
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun saveScoresAndPerilakuBatch(
        classId: String,
        periodId: String,
        scoresToSave: List<Score>,
        scoresToDelete: List<Score>,
        perilakuToSave: List<PenilaianPerilaku>,
        perilakuToDelete: List<PenilaianPerilaku>,
        uploadMeta: Map<String, Any>
    ) {
        val allOps = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()

        scoresToDelete.forEach { oldScore ->
            allOps.add { batch ->
                batch.delete(db.collection("scores").document(oldScore.id))
            }
        }

        perilakuToDelete.forEach { oldPer ->
            allOps.add { batch ->
                batch.delete(db.collection("penilaianPerilaku").document(oldPer.id))
            }
        }

        scoresToSave.forEach { score ->
            allOps.add { batch ->
                batch.set(db.collection("scores").document(score.id), score, SetOptions.merge())
            }
        }

        perilakuToSave.forEach { per ->
            allOps.add { batch ->
                batch.set(db.collection("penilaianPerilaku").document(per.id), per, SetOptions.merge())
            }
        }

        if (uploadMeta.isNotEmpty()) {
            val uploadId = uploadMeta["id"]?.toString() ?: "upl_${classId}_${periodId}_${System.currentTimeMillis()}"
            allOps.add { batch ->
                batch.set(db.collection("uploads").document(uploadId), uploadMeta, SetOptions.merge())
            }
        }

        val chunks = allOps.chunked(400)
        for (chunk in chunks) {
            val batch = db.batch()
            chunk.forEach { op -> op(batch) }
            batch.commit().await()
        }
    }

    override suspend fun publishScores(
        classId: String,
        periodId: String,
        homeroomTeacherId: String,
        scoreIdsToPublish: List<String>,
        perilakuIdsToPublish: List<String>
    ) {
        val pubKey = "${classId}_${periodId}"
        val pubDoc = Publikasi(
            id = pubKey,
            classId = classId,
            periodId = periodId,
            status = "dibagikan",
            oleh = homeroomTeacherId,
            waktu = System.currentTimeMillis()
        )

        val allOps = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
        allOps.add { batch ->
            batch.set(db.collection("publikasi").document(pubKey), pubDoc, SetOptions.merge())
        }
        scoreIdsToPublish.forEach { sId ->
            allOps.add { batch ->
                batch.update(db.collection("scores").document(sId), "dibagikan", true)
            }
        }
        perilakuIdsToPublish.forEach { pId ->
            allOps.add { batch ->
                batch.update(db.collection("penilaianPerilaku").document(pId), "dibagikan", true)
            }
        }

        val chunks = allOps.chunked(400)
        for (chunk in chunks) {
            val batch = db.batch()
            chunk.forEach { op -> op(batch) }
            batch.commit().await()
        }
    }

    override suspend fun unpublishScores(
        classId: String,
        periodId: String,
        homeroomTeacherId: String,
        scoreIdsToUnpublish: List<String>,
        perilakuIdsToUnpublish: List<String>
    ) {
        val pubKey = "${classId}_${periodId}"
        val pubDoc = Publikasi(
            id = pubKey,
            classId = classId,
            periodId = periodId,
            status = "draf",
            oleh = homeroomTeacherId,
            waktu = System.currentTimeMillis()
        )

        val allOps = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
        allOps.add { batch ->
            batch.set(db.collection("publikasi").document(pubKey), pubDoc, SetOptions.merge())
        }
        scoreIdsToUnpublish.forEach { sId ->
            allOps.add { batch ->
                batch.update(db.collection("scores").document(sId), "dibagikan", false)
            }
        }
        perilakuIdsToUnpublish.forEach { pId ->
            allOps.add { batch ->
                batch.update(db.collection("penilaianPerilaku").document(pId), "dibagikan", false)
            }
        }

        val chunks = allOps.chunked(400)
        for (chunk in chunks) {
            val batch = db.batch()
            chunk.forEach { op -> op(batch) }
            batch.commit().await()
        }
    }

    override suspend fun saveScoreAndRiwayat(score: Score?, perilaku: PenilaianPerilaku?, riwayat: RiwayatNilai) {
        val batch = db.batch()
        if (score != null) {
            batch.set(db.collection("scores").document(score.id), score, SetOptions.merge())
        }
        if (perilaku != null) {
            batch.set(db.collection("penilaianPerilaku").document(perilaku.id), perilaku, SetOptions.merge())
        }
        batch.set(db.collection("riwayatNilai").document(riwayat.id), riwayat)
        batch.commit().await()
    }

    override suspend fun fetchPenilaianPerilaku(classId: String, periodId: String, nis: String): PenilaianPerilaku? {
        val pId = "${classId}_${periodId}_${nis}"
        val doc = db.collection("penilaianPerilaku").document(pId).get().await()
        return if (doc.exists()) doc.toObject(PenilaianPerilaku::class.java) else null
    }

    override suspend fun verifySavedScoresCountForSubjectAndComp(classId: String, periodId: String, subjectId: String, competenceId: String): Int {
        val snapshot = db.collection("scores")
            .whereEqualTo("classId", classId)
            .whereEqualTo("periodId", periodId)
            .whereEqualTo("subjectId", subjectId)
            .whereEqualTo("competenceId", competenceId)
            .get()
            .await()
        return snapshot.size()
    }

    override suspend fun fetchPreviousAverage(classId: String, periodId: String, subjectId: String): Double? {
        val snapshot = db.collection("scores")
            .whereEqualTo("classId", classId)
            .whereEqualTo("subjectId", subjectId)
            .whereEqualTo("periodId", periodId)
            .get()
            .await()
        val list = snapshot.toObjects(Score::class.java)
        return if (list.isNotEmpty()) {
            Math.round((list.map { it.nilaiAkhir }.average()) * 10.0) / 10.0
        } else null
    }

    override suspend fun fetchPenugasanForTeacher(teacherId: String): Penugasan? {
        val snapshot = db.collection("penugasan")
            .whereEqualTo("teacherId", teacherId)
            .limit(1)
            .get()
            .await()
        val list = snapshot.toObjects(Penugasan::class.java)
        return list.firstOrNull()
    }

    override suspend fun fetchAssignedSubjectIdsForTeacherAndClass(teacherId: String, classId: String): List<String> {
        val snapshot = db.collection("penugasan")
            .whereEqualTo("teacherId", teacherId)
            .whereEqualTo("classId", classId)
            .get()
            .await()
        return snapshot.toObjects(Penugasan::class.java).map { it.subjectId }
    }

    override suspend fun fetchAllUploads(): List<UploadItem> {
        val snapshot = db.collection("uploads").get().await()
        return snapshot.documents.mapNotNull { doc ->
            val classId = doc.getString("classId").orEmpty()
            val subjectId = doc.getString("subjectId").orEmpty()
            val periodId = doc.getString("periodId").orEmpty()
            val competenceId = doc.getString("competenceId").orEmpty()
            val rowCount = doc.getLong("rowCount")?.toInt() ?: 0
            val teacherUid = doc.getString("teacherUid") ?: doc.getString("guruUid").orEmpty()
            val uploadedAt = doc.getLong("uploadedAt") ?: 0L
            @Suppress("UNCHECKED_CAST")
            val studentsList = doc.get("students") as? List<Map<String, Any>> ?: emptyList()
            UploadItem(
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
        }
    }
}
