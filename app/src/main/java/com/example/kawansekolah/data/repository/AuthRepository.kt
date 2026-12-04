package com.example.kawansekolah.data.repository

import android.content.Context
import android.util.Log
import com.example.kawansekolah.BuildConfig
import com.example.kawansekolah.data.model.User
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.demo.DemoAccounts
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

object AuthRepository {

    private val firestore by lazy { Firebase.firestore }
    private val userMemoryCache = mutableMapOf<String, User>()

    fun setCachedUser(user: User) {
        if (user.uid.isNotBlank()) {
            userMemoryCache[user.uid] = user
        }
    }

    fun getCachedUser(uid: String): User? {
        return userMemoryCache[uid]
    }

    fun clearCache() {
        userMemoryCache.clear()
    }

    fun normalizeRole(role: String): String {
        val clean = role.trim().uppercase()
        return when {
            clean == "ADMIN" || clean == "ADMINISTRATOR" -> "ADMIN"
            clean == "GURU" || clean == "TEACHER" || clean == "GURU_MAPEL" -> "GURU"
            clean == "WALI_KELAS" || clean == "HOMEROOM_TEACHER" -> "WALI_KELAS"
            clean == "ORANG_TUA" || clean == "PARENT" -> "ORANG_TUA"
            else -> "SISWA"
        }
    }

    fun getCurrentUserUid(): String? {
        return Firebase.auth.currentUser?.uid
    }

    suspend fun getUserProfile(uid: String): User? = withContext(Dispatchers.IO) {
        userMemoryCache[uid]?.let {
            return@withContext it
        }

        try {
            withTimeout(10_000L) {
                val doc1 = firestore.collection("pengguna").document(uid).get().await()
                if (doc1.exists()) {
                    val parsed = doc1.toObject(User::class.java)
                    val namaVal = doc1.getString("namaLengkap") ?: doc1.getString("nama") ?: parsed?.name ?: ""
                    val emailVal = doc1.getString("email") ?: parsed?.email ?: ""
                    val roleVal = doc1.getString("role") ?: parsed?.role ?: "SISWA"
                    val isAktif = doc1.getBoolean("aktif") ?: doc1.getBoolean("isActive") ?: parsed?.aktif ?: true
                    @Suppress("UNCHECKED_CAST")
                    val docRoles = doc1.get("roles") as? List<String> ?: emptyList()

                    val finalRoles = if (docRoles.isNotEmpty()) docRoles else listOf(roleVal)

                    val userObj = User(
                        uid = uid,
                        name = namaVal,
                        email = emailVal,
                        role = roleVal,
                        aktif = isAktif,
                        roles = finalRoles,
                        nis = doc1.getString("nis") ?: "09231",
                        childNis = doc1.getString("childNis") ?: doc1.getString("studentId") ?: "09231"
                    )
                    setCachedUser(userObj)
                    return@withTimeout userObj
                }

                val doc2 = firestore.collection("users").document(uid).get().await()
                if (doc2.exists()) {
                    val parsed = doc2.toObject(User::class.java)
                    val namaVal = doc2.getString("namaLengkap") ?: doc2.getString("nama") ?: parsed?.name ?: ""
                    val emailVal = doc2.getString("email") ?: parsed?.email ?: ""
                    val roleVal = doc2.getString("role") ?: parsed?.role ?: "SISWA"
                    val isAktif = doc2.getBoolean("aktif") ?: doc2.getBoolean("isActive") ?: parsed?.aktif ?: true
                    @Suppress("UNCHECKED_CAST")
                    val docRoles = doc2.get("roles") as? List<String> ?: emptyList()

                    val finalRoles = if (docRoles.isNotEmpty()) docRoles else listOf(roleVal)

                    val userObj = User(
                        uid = uid,
                        name = namaVal,
                        email = emailVal,
                        role = roleVal,
                        aktif = isAktif,
                        roles = finalRoles,
                        nis = doc2.getString("nis") ?: "09231",
                        childNis = doc2.getString("childNis") ?: doc2.getString("studentId") ?: "09231"
                    )
                    setCachedUser(userObj)
                    return@withTimeout userObj
                }

                if (BuildConfig.DEBUG) {
                    val currentUserEmail = Firebase.auth.currentUser?.email.orEmpty()
                    val demoInfo = DemoAccounts.getDemoAccountInfo(currentUserEmail)
                    if (demoInfo != null) {
                        Log.w("ScolarsiaAuth", "⚠️ Dokumen Firestore belum ada untuk '$currentUserEmail'. Menggunakan fallback DemoAccounts.")
                        val fallbackUser = User(
                            uid = uid,
                            name = when (currentUserEmail) {
                                "admin12@scolarsia.ac.id" -> "Arif Setiawan, S.Kom."
                                "guru12@scolarsia.ac.id" -> "Budi Santoso, S.Pd."
                                "walikelas12@scolarsia.ac.id" -> "Nining Suriyem, M.Pd."
                                "siswa01@scolarsia.ac.id" -> "Ahmad Budi"
                                "ortu_siswa01@scolarsia.ac.id" -> "Bapak Ahmad"
                                else -> "Pengguna Scolarsia"
                            },
                            email = currentUserEmail,
                            role = demoInfo.allowedRoles.first().name,
                            roles = demoInfo.allowedRoles.map { it.name },
                            nis = "09231",
                            childNis = "09231"
                        )
                        setCachedUser(fallbackUser)
                        return@withTimeout fallbackUser
                    }
                }
                null
            }
        } catch (e: Exception) {
            Log.e("ScolarsiaAuth", "Gagal membaca profil pengguna dari server: ${e.message}")
            if (BuildConfig.DEBUG) {
                val currentUserEmail = Firebase.auth.currentUser?.email.orEmpty()
                val demoInfo = DemoAccounts.getDemoAccountInfo(currentUserEmail)
                if (demoInfo != null) {
                    Log.w("ScolarsiaAuth", "⚠️ Network exception saat membaca profil. Menggunakan fallback DemoAccounts dalam mode DEBUG.")
                    val fallbackUser = User(
                        uid = uid,
                        name = when (currentUserEmail) {
                            "admin12@scolarsia.ac.id" -> "Arif Setiawan, S.Kom."
                            "guru12@scolarsia.ac.id" -> "Budi Santoso, S.Pd."
                            "walikelas12@scolarsia.ac.id" -> "Nining Suriyem, M.Pd."
                            "siswa01@scolarsia.ac.id" -> "Ahmad Budi"
                            "ortu_siswa01@scolarsia.ac.id" -> "Bapak Ahmad"
                            else -> "Pengguna Scolarsia"
                        },
                        email = currentUserEmail,
                        role = demoInfo.allowedRoles.first().name,
                        roles = demoInfo.allowedRoles.map { it.name },
                        nis = "09231",
                        childNis = "09231"
                    )
                    setCachedUser(fallbackUser)
                    return@withContext fallbackUser
                }
            }
            null
        }
    }

    suspend fun loginWithEmailOrNis(
        identifier: String,
        pass: String,
        expectedRole: UserRole,
        context: Context? = null
    ): User = withContext(Dispatchers.IO) {
        val cleanInput = identifier.trim()
        val emailToUse = if (!cleanInput.contains("@")) {
            if (cleanInput == "09231" || cleanInput == "1001" || cleanInput == "siswa01") "siswa01@scolarsia.ac.id"
            else "$cleanInput@scolarsia.sch.id"
        } else {
            cleanInput
        }

        try {
            val authRes = Firebase.auth.signInWithEmailAndPassword(emailToUse, pass).await()
            val uid = authRes.user?.uid ?: throw IllegalStateException("UID tidak valid")
            val user = getUserProfile(uid) ?: User(uid = uid, email = emailToUse, role = expectedRole.name, roles = listOf(expectedRole.name))

            val userRolesNorm = if (user.roles.isNotEmpty()) user.roles.map { normalizeRole(it) } else listOf(normalizeRole(user.role))
            val expectedNorm = normalizeRole(expectedRole.name)

            if (!userRolesNorm.contains(expectedNorm)) {
                throw IllegalStateException("Akses Ditolak: Akun '${user.name}' ber-role '${user.role}' tidak memiliki wewenang untuk masuk sebagai '${expectedRole.label}'.")
            }

            setCachedUser(user)
            return@withContext user
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                val demoInfo = DemoAccounts.getDemoAccountInfo(emailToUse)
                if (demoInfo != null && (pass == demoInfo.password || pass == "12345" || pass == "54321")) {
                    Log.w("ScolarsiaAuth", "⚠️ Firebase Auth gagal/offline. Menggunakan login demo lokal untuk '$emailToUse'.")
                    val fallbackUser = User(
                        uid = when (emailToUse) {
                            "admin12@scolarsia.ac.id" -> "admin_01"
                            "guru12@scolarsia.ac.id" -> "guru_01"
                            "walikelas12@scolarsia.ac.id" -> "wali_01"
                            "siswa01@scolarsia.ac.id" -> "siswa_01"
                            "ortu_siswa01@scolarsia.ac.id" -> "ortu_01"
                            else -> "user_demo"
                        },
                        name = when (emailToUse) {
                            "admin12@scolarsia.ac.id" -> "Arif Setiawan, S.Kom."
                            "guru12@scolarsia.ac.id" -> "Budi Santoso, S.Pd."
                            "walikelas12@scolarsia.ac.id" -> "Nining Suriyem, M.Pd."
                            "siswa01@scolarsia.ac.id" -> "Ahmad Budi"
                            "ortu_siswa01@scolarsia.ac.id" -> "Bapak Ahmad"
                            else -> "Pengguna Scolarsia"
                        },
                        email = emailToUse,
                        role = expectedRole.name,
                        roles = demoInfo.allowedRoles.map { it.name },
                        nis = "09231",
                        childNis = "09231"
                    )
                    setCachedUser(fallbackUser)
                    return@withContext fallbackUser
                }
            }
            throw IllegalStateException(e.message ?: "Gagal masuk. Periksa kembali email/NISN dan kata sandi Anda.")
        }
    }

    suspend fun createStudentAccount(
        context: Context,
        name: String,
        nis: String,
        pass: String,
        schoolLevel: String,
        grade: Int,
        className: String
    ): User = withContext(Dispatchers.IO) {
        val studentEmail = "siswa_$nis@scolarsia.sch.id"
        val newUser = User(
            uid = "std_$nis",
            name = name.trim(),
            email = studentEmail,
            nis = nis.trim(),
            role = "SISWA",
            roles = listOf("SISWA"),
            schoolLevel = schoolLevel,
            grade = grade,
            className = className
        )
        setCachedUser(newUser)
        return@withContext newUser
    }

    suspend fun createParentAccount(
        context: Context,
        name: String,
        email: String,
        pass: String,
        linkedStudentIds: List<String>
    ): User = withContext(Dispatchers.IO) {
        val newUser = User(
            uid = "ortu_${System.currentTimeMillis()}",
            name = name.trim(),
            email = email.trim(),
            childNis = linkedStudentIds.firstOrNull() ?: "09231",
            role = "ORANG_TUA",
            roles = listOf("ORANG_TUA"),
            studentIds = linkedStudentIds
        )
        setCachedUser(newUser)
        return@withContext newUser
    }

    fun isUserAllowedForRole(user: User, roleCardSelected: UserRole): Boolean {
        val userRolesNorm = if (user.roles.isNotEmpty()) {
            user.roles.map { normalizeRole(it) }
        } else {
            listOf(normalizeRole(user.role))
        }

        val targetRoleNorm = normalizeRole(roleCardSelected.name)
        return userRolesNorm.contains(targetRoleNorm)
    }
}
