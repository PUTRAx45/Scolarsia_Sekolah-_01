package com.example.kawansekolah.data

import android.util.Log
import com.example.kawansekolah.data.model.User
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.data.repository.AuthRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.tasks.await

object SeedDataHelper {

    private val firestore by lazy { Firebase.firestore }

    suspend fun seedUsersIfNeeded() {
        val currentUser = Firebase.auth.currentUser ?: return
        val uid = currentUser.uid
        val email = currentUser.email?.trim()?.lowercase() ?: return

        try {
            val userDoc = firestore.collection("pengguna").document(uid).get().await()
            if (!userDoc.exists()) {
                val newUser = when (email) {
                    "admin12@scolarsia.ac.id" -> User(
                        uid = uid,
                        name = "Arif Setiawan, S.Kom.",
                        email = email,
                        role = "ADMIN",
                        roles = listOf("ADMIN"),
                        isSuperAdmin = true
                    )
                    "guru12@scolarsia.ac.id" -> User(
                        uid = uid,
                        name = "Budi Santoso, S.Pd.",
                        email = email,
                        role = "GURU",
                        roles = listOf("GURU", "WALI_KELAS"),
                        schoolLevel = "SMA",
                        grade = 10,
                        className = "X-A"
                    )
                    "walikelas12@scolarsia.ac.id" -> User(
                        uid = uid,
                        name = "Nining Suriyem, M.Pd.",
                        email = email,
                        role = "WALI_KELAS",
                        roles = listOf("WALI_KELAS", "GURU"),
                        schoolLevel = "SMA",
                        grade = 10,
                        className = "X-A"
                    )
                    "siswa01@scolarsia.ac.id" -> User(
                        uid = uid,
                        name = "Ahmad Budi",
                        email = email,
                        role = "SISWA",
                        roles = listOf("SISWA"),
                        nis = "09231",
                        schoolLevel = "SMA",
                        grade = 10,
                        className = "X-A"
                    )
                    "ortu_siswa01@scolarsia.ac.id" -> User(
                        uid = uid,
                        name = "Bapak Ahmad",
                        email = email,
                        role = "ORANG_TUA",
                        roles = listOf("ORANG_TUA"),
                        childNis = "09231",
                        studentIds = listOf("09231", "siswa_01")
                    )
                    else -> User(
                        uid = uid,
                        name = currentUser.displayName ?: "Pengguna",
                        email = email,
                        role = "SISWA",
                        roles = listOf("SISWA")
                    )
                }

                val userDataMap = hashMapOf(
                    "uid" to newUser.uid,
                    "nama" to newUser.name,
                    "namaLengkap" to newUser.name,
                    "email" to newUser.email,
                    "role" to newUser.role.lowercase(),
                    "roles" to newUser.roles,
                    "nis" to newUser.nis,
                    "childNis" to newUser.childNis,
                    "schoolLevel" to newUser.schoolLevel,
                    "grade" to newUser.grade,
                    "className" to newUser.className,
                    "studentIds" to newUser.studentIds,
                    "isSuperAdmin" to newUser.isSuperAdmin,
                    "aktif" to true
                )

                firestore.collection("pengguna").document(uid).set(userDataMap).await()
                firestore.collection("users").document(uid).set(userDataMap).await()
                AuthRepository.setCachedUser(newUser)
                Log.i("ScolarsiaSeed", "✅ Document user untuk '$email' berhasil dibuat di Firestore.")
            }
        } catch (e: Exception) {
            Log.w("ScolarsiaSeed", "Gagal melakukan seeding user untuk '$email': ${e.message}")
        }
    }
}
