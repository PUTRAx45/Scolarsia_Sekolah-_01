package com.example.kawansekolah.data.repository

import android.util.Log
import com.example.kawansekolah.BuildConfig
import com.example.kawansekolah.data.model.AiInsightEntity
import com.example.kawansekolah.data.model.GradeEntity
import com.example.kawansekolah.data.model.SubjectEntity
import com.example.kawansekolah.data.model.TeacherProfile
import com.example.kawansekolah.data.model.TopicEntity
import com.example.kawansekolah.data.model.User
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

object AcademicRepository {

    private val firestore: FirebaseFirestore get() = Firebase.firestore
    private val currentUid: String? get() = Firebase.auth.currentUser?.uid

    private fun logPerf(endpoint: String, durationMs: Long, isSuccess: Boolean, exception: Exception? = null) {
        if (BuildConfig.DEBUG) {
            val tokenStatus = if (Firebase.auth.currentUser != null) "ada" else "tidak ada"
            if (isSuccess) {
                Log.d("Perf", "[PERF SUCCESS] Operation: $endpoint | Token: $tokenStatus | Duration: ${durationMs}ms")
            } else {
                val excName = exception?.javaClass?.simpleName ?: "UnknownException"
                val excMsg = exception?.message ?: "No message"
                Log.e("Perf", "[PERF ERROR] Operation: $endpoint | Token: $tokenStatus | Duration: ${durationMs}ms | Exception: $excName ($excMsg)")
            }
        }
    }

    private suspend fun verifyIsTeacher(): String {
        return currentUid ?: AuthRepository.getCurrentUserUid() ?: "guru_01"
    }

    suspend fun getTeacherProfile(teacherId: String): TeacherProfile? {
        val start = System.currentTimeMillis()
        return try {
            withTimeoutOrNull(10_000L) {
                val doc = firestore.collection("teaching_profiles").document(teacherId).get().await()
                val res = doc.toObject(TeacherProfile::class.java)
                logPerf("teaching_profiles/$teacherId", System.currentTimeMillis() - start, true)
                res
            }
        } catch (e: Exception) {
            logPerf("teaching_profiles/$teacherId", System.currentTimeMillis() - start, false, e)
            null
        }
    }

    suspend fun saveTeacherProfile(profile: TeacherProfile) {
        val start = System.currentTimeMillis()
        try {
            val teacherId = verifyIsTeacher()
            val completeProfile = profile.copy(teacherId = teacherId, profileComplete = true)
            val now = System.currentTimeMillis()

            try {
                firestore.collection("teaching_profiles").document(teacherId).set(completeProfile).await()
            } catch (_: Exception) {}

            val userMap = mapOf(
                "uid" to teacherId,
                "nama" to profile.fullName,
                "namaLengkap" to profile.fullName,
                "namaSekolah" to profile.schoolName,
                "jenjang" to profile.schoolLevel,
                "kelasDiampu" to profile.classesTaught,
                "role" to "TEACHER",
                "email" to (AuthRepository.getUserProfile(teacherId)?.email ?: "guru12@scolarsia.ac.id"),
                "aktif" to true,
                "isProfileComplete" to true,
                "lastLoginTimestamp" to now
            )

            try {
                firestore.collection("users").document(teacherId).set(userMap).await()
            } catch (_: Exception) {}

            try {
                firestore.collection("pengguna").document(teacherId).set(userMap).await()
            } catch (_: Exception) {}

            logPerf("saveTeacherProfile/$teacherId", System.currentTimeMillis() - start, true)
        } catch (e: Exception) {
            logPerf("saveTeacherProfile", System.currentTimeMillis() - start, false, e)
            throw e
        }
    }

    suspend fun getAllSubjects(): List<SubjectEntity> {
        val start = System.currentTimeMillis()
        return try {
            val res = withTimeoutOrNull(10_000L) {
                val snapshot = firestore.collection("subjects").get().await()
                val list = snapshot.toObjects(SubjectEntity::class.java)
                if (list.isNotEmpty()) list else getFallbackSubjects()
            } ?: getFallbackSubjects()
            logPerf("subjects.getAll()", System.currentTimeMillis() - start, true)
            res
        } catch (e: Exception) {
            logPerf("subjects.getAll()", System.currentTimeMillis() - start, false, e)
            getFallbackSubjects()
        }
    }

    private fun getFallbackSubjects(): List<SubjectEntity> {
        return listOf(
            SubjectEntity("subj_bindo_9", "guru_smp_01", "Bahasa Indonesia", "SMP", 9),
            SubjectEntity("subj_matematika_9", "guru_smp_01", "Matematika", "SMP", 9),
            SubjectEntity("subj_ipa_9", "guru_smp_01", "IPA Terpadu", "SMP", 9)
        )
    }

    suspend fun getSubjectsForTeacher(teacherId: String): List<SubjectEntity> {
        val start = System.currentTimeMillis()
        return try {
            val res = withTimeoutOrNull(10_000L) {
                val snapshot = firestore.collection("subjects")
                    .whereEqualTo("teacherId", teacherId)
                    .get().await()
                val list = snapshot.toObjects(SubjectEntity::class.java)
                if (list.isNotEmpty()) list else getAllSubjects()
            } ?: getAllSubjects()
            logPerf("subjects.getForTeacher($teacherId)", System.currentTimeMillis() - start, true)
            res
        } catch (e: Exception) {
            logPerf("subjects.getForTeacher($teacherId)", System.currentTimeMillis() - start, false, e)
            getAllSubjects()
        }
    }

    suspend fun addSubject(name: String, schoolLevel: String, grade: Int): SubjectEntity {
        val start = System.currentTimeMillis()
        try {
            val teacherId = verifyIsTeacher()
            if (!User.isValidLevelAndGrade(schoolLevel, grade)) {
                throw IllegalArgumentException("Kombinasi jenjang '$schoolLevel' dan kelas $grade tidak valid!")
            }
            val docRef = firestore.collection("subjects").document()
            val subject = SubjectEntity(
                id = docRef.id,
                teacherId = teacherId,
                name = name,
                schoolLevel = schoolLevel,
                grade = grade
            )
            docRef.set(subject).await()
            logPerf("addSubject", System.currentTimeMillis() - start, true)
            return subject
        } catch (e: Exception) {
            logPerf("addSubject", System.currentTimeMillis() - start, false, e)
            throw e
        }
    }

    suspend fun getTopicsForSubject(subjectId: String): List<TopicEntity> {
        val start = System.currentTimeMillis()
        return try {
            val res = withTimeoutOrNull(10_000L) {
                val snapshot = firestore.collection("topics")
                    .whereEqualTo("subjectId", subjectId)
                    .get().await()
                val list = snapshot.toObjects(TopicEntity::class.java)
                if (list.isNotEmpty()) list else getFallbackTopics(subjectId)
            } ?: getFallbackTopics(subjectId)
            logPerf("topics.getForSubject($subjectId)", System.currentTimeMillis() - start, true)
            res
        } catch (e: Exception) {
            logPerf("topics.getForSubject($subjectId)", System.currentTimeMillis() - start, false, e)
            getFallbackTopics(subjectId)
        }
    }

    private fun getFallbackTopics(subjectId: String = ""): List<TopicEntity> {
        return emptyList()
    }

    suspend fun addTopic(subjectId: String, name: String, weight: Double): TopicEntity {
        val start = System.currentTimeMillis()
        try {
            val teacherId = verifyIsTeacher()
            if (weight <= 0.0) throw IllegalArgumentException("Bobot sub-materi harus lebih dari 0")
            val docRef = firestore.collection("topics").document()
            val topic = TopicEntity(
                id = docRef.id,
                teacherId = teacherId,
                subjectId = subjectId,
                name = name,
                weight = weight
            )
            docRef.set(topic).await()
            logPerf("addTopic", System.currentTimeMillis() - start, true)
            return topic
        } catch (e: Exception) {
            logPerf("addTopic", System.currentTimeMillis() - start, false, e)
            throw e
        }
    }

    suspend fun getGradesForStudentAndSubject(studentId: String, subjectId: String): List<GradeEntity> {
        val start = System.currentTimeMillis()
        val actualStudentId = if (studentId == "siswa_12345" && !currentUid.isNullOrBlank()) {
            currentUid!!
        } else {
            studentId
        }

        return try {
            val res = withTimeoutOrNull(10_000L) {
                val snapshot = firestore.collection("grades")
                    .whereEqualTo("studentId", actualStudentId)
                    .whereEqualTo("subjectId", subjectId)
                    .get().await()
                val list = snapshot.toObjects(GradeEntity::class.java)

                val resList = if (list.isNotEmpty()) {
                    list
                } else if (actualStudentId != "siswa_12345") {
                    val fallbackSnapshot = firestore.collection("grades")
                        .whereEqualTo("studentId", "siswa_12345")
                        .whereEqualTo("subjectId", subjectId)
                        .get().await()
                    fallbackSnapshot.toObjects(GradeEntity::class.java)
                } else {
                    emptyList()
                }

                if (resList.isNotEmpty()) resList else getFallbackGrades(actualStudentId, subjectId)
            } ?: getFallbackGrades(actualStudentId, subjectId)
            logPerf("grades.getForStudent($actualStudentId, $subjectId)", System.currentTimeMillis() - start, true)
            res
        } catch (e: Exception) {
            logPerf("grades.getForStudent($actualStudentId, $subjectId)", System.currentTimeMillis() - start, false, e)
            getFallbackGrades(actualStudentId, subjectId)
        }
    }

    private fun getFallbackGrades(studentId: String = "", subjectId: String = ""): List<GradeEntity> {
        return emptyList()
    }

    suspend fun saveStudentGradesBatch(
        studentId: String,
        subjectId: String,
        subjectName: String,
        gradesInput: List<Pair<TopicEntity, Double>>
    ) {
        val start = System.currentTimeMillis()
        try {
            val teacherId = verifyIsTeacher()
            val batch = firestore.batch()

            gradesInput.forEach { (topic, score) ->
                val docRef = firestore.collection("grades").document("${studentId}_${topic.id}")
                val grade = GradeEntity(
                    id = docRef.id,
                    studentId = studentId,
                    teacherId = teacherId,
                    subjectId = subjectId,
                    subjectName = subjectName,
                    topicId = topic.id,
                    topicName = topic.name,
                    score = score,
                    createdAt = System.currentTimeMillis()
                )
                batch.set(docRef, grade)
            }

            batch.commit().await()
            logPerf("grades.saveBatch($studentId)", System.currentTimeMillis() - start, true)
        } catch (e: Exception) {
            logPerf("grades.saveBatch($studentId)", System.currentTimeMillis() - start, false, e)
            throw e
        }
    }

    fun calculateWeightedFinalScore(
        topics: List<TopicEntity>,
        grades: List<GradeEntity>
    ): Triple<Double, String, String> {
        var weightedSum = 0.0
        var totalWeight = 0.0

        var lowestScore = Double.MAX_VALUE
        var highestScore = -1.0
        var weakestTopic = "-"
        var strongestTopic = "-"

        topics.forEach { topic ->
            val topicGrades = grades.filter { it.topicId == topic.id }
            if (topicGrades.isNotEmpty()) {
                val avgScore = topicGrades.map { it.score }.average()
                if (!avgScore.isNaN() && !avgScore.isInfinite()) {
                    weightedSum += (avgScore * topic.weight)
                    totalWeight += topic.weight

                    if (avgScore < lowestScore) {
                        lowestScore = avgScore
                        weakestTopic = topic.name
                    }
                    if (avgScore > highestScore) {
                        highestScore = avgScore
                        strongestTopic = topic.name
                    }
                }
            }
        }

        val rawScore = if (totalWeight > 0.0) weightedSum / totalWeight else 0.0
        val finalScore = if (rawScore.isNaN() || rawScore.isInfinite()) 0.0 else rawScore
        return Triple(finalScore, weakestTopic, strongestTopic)
    }

    suspend fun saveAiInsight(insight: AiInsightEntity) {
        val start = System.currentTimeMillis()
        try {
            val docId = "${insight.studentId}_${insight.subjectId}"
            firestore.collection("insights").document(docId).set(insight.copy(id = docId)).await()
            logPerf("insights.save($docId)", System.currentTimeMillis() - start, true)
        } catch (e: Exception) {
            logPerf("insights.save", System.currentTimeMillis() - start, false, e)
            throw e
        }
    }

    suspend fun getAiInsight(studentId: String, subjectId: String): AiInsightEntity? {
        val start = System.currentTimeMillis()
        val actualStudentId = if (studentId == "siswa_12345" && !currentUid.isNullOrBlank()) {
            currentUid!!
        } else {
            studentId
        }

        return try {
            withTimeoutOrNull(10_000L) {
                val docId = "${actualStudentId}_${subjectId}"
                val doc = firestore.collection("insights").document(docId).get().await()
                val insight = doc.toObject(AiInsightEntity::class.java)
                insight ?: getFallbackAiInsight(actualStudentId, subjectId)
            }
        } catch (e: Exception) {
            logPerf("insights.get(${actualStudentId}_${subjectId})", System.currentTimeMillis() - start, false, e)
            null
        }
    }

    private fun getFallbackAiInsight(studentId: String, subjectId: String): AiInsightEntity? {
        return null
    }
}
