package com.example.kawansekolah.data.repository

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object AdminRegistrationRepository {

    suspend fun registerSchool(
        namaSekolah: String,
        namaAdmin: String,
        email: String,
        pass: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val auth = Firebase.auth
        val firestore = Firebase.firestore

        try {
            val authRes = auth.createUserWithEmailAndPassword(email.trim(), pass).await()
            val uid = authRes.user?.uid ?: throw IllegalStateException("Gagal membuat akun registrasi.")

            val regDoc = mapOf(
                "uid" to uid,
                "namaSekolah" to namaSekolah.trim(),
                "namaAdmin" to namaAdmin.trim(),
                "email" to email.trim(),
                "status" to "pending",
                "createdAt" to System.currentTimeMillis()
            )

            firestore.collection("pendaftaranSekolah").document(uid).set(regDoc).await()
            auth.signOut()

            Result.success(uid)
        } catch (e: Exception) {
            try { auth.signOut() } catch (_: Exception) {}
            Result.failure(e)
        }
    }

    suspend fun checkRegistrationStatus(uid: String): String? = withContext(Dispatchers.IO) {
        if (uid.isBlank()) return@withContext null
        val firestore = Firebase.firestore
        try {
            val doc = withTimeoutOrNull(3000L) {
                firestore.collection("pendaftaranSekolah").document(uid).get().await()
            }
            doc?.getString("status")
        } catch (_: Exception) {
            null
        }
    }

    suspend fun sendPasswordResetEmail(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        val auth = Firebase.auth
        try {
            auth.sendPasswordResetEmail(email.trim()).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
