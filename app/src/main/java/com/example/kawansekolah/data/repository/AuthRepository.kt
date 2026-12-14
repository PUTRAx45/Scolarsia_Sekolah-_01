package com.example.kawansekolah.data.repository

import android.content.Context
import android.util.Log
import com.example.kawansekolah.data.model.User
import com.example.kawansekolah.data.model.UserRole
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

sealed interface ProfileResult {
    data class Found(val user: User) : ProfileResult
    data object NotFound : ProfileResult
    data class Failed(val cause: Throwable) : ProfileResult
}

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
            clean == "SISWA" || clean == "STUDENT" -> "SISWA"
            else -> clean
        }
    }

    fun getCurrentUserUid(): String? {
        return Firebase.auth.currentUser?.uid
    }

    fun mapDocumentToUser(uid: String, doc: DocumentSnapshot): User {
        val parsed = doc.toObject(User::class.java)
        val namaVal = doc.getString("namaLengkap") ?: doc.getString("nama") ?: parsed?.name ?: ""
        val emailVal = doc.getString("email") ?: parsed?.email ?: ""
        @Suppress("UNCHECKED_CAST")
        val docRoles = doc.get("roles") as? List<String> ?: emptyList()
        val docRoleStr = doc.getString("role") ?: parsed?.role
        val roleVal = docRoleStr ?: docRoles.firstOrNull() ?: ""
        val finalRoles = if (docRoles.isNotEmpty()) docRoles else if (roleVal.isNotBlank()) listOf(roleVal) else emptyList()
        val isAktif = doc.getBoolean("aktif") ?: doc.getBoolean("isActive") ?: parsed?.aktif ?: true

        val userObj = User(
            uid = uid,
            name = namaVal,
            email = emailVal,
            role = roleVal,
            aktif = isAktif,
            roles = finalRoles,
            nis = doc.getString("nis").orEmpty(),
            childNis = (doc.getString("childNis") ?: doc.getString("studentId")).orEmpty()
        )
        setCachedUser(userObj)
        return userObj
    }

    suspend fun fetchUserProfile(uid: String): ProfileResult = withContext(Dispatchers.IO) {
        userMemoryCache[uid]?.let { return@withContext ProfileResult.Found(it) }
        try {
            withTimeout(10_000L) {
                val doc1 = firestore.collection("pengguna").document(uid).get().await()
                if (doc1.exists()) {
                    return@withTimeout ProfileResult.Found(mapDocumentToUser(uid, doc1))
                }

                val doc2 = firestore.collection("users").document(uid).get().await()
                if (doc2.exists()) {
                    return@withTimeout ProfileResult.Found(mapDocumentToUser(uid, doc2))
                }

                ProfileResult.NotFound
            }
        } catch (e: Exception) {
            Log.e("ScolarsiaAuth", "Gagal membaca profil pengguna dari server: ${e.message}")
            ProfileResult.Failed(e)
        }
    }

    suspend fun getUserProfile(uid: String): User? {
        return when (val res = fetchUserProfile(uid)) {
            is ProfileResult.Found -> res.user
            else -> null
        }
    }

    private fun mapLoginError(e: Exception): String = when {
        e is FirebaseAuthInvalidUserException || e is FirebaseAuthInvalidCredentialsException -> "Email atau kata sandi salah."
        e is FirebaseNetworkException -> if (com.example.kawansekolah.BuildConfig.USE_EMULATOR) "Tidak dapat terhubung ke server. Periksa WiFi dan pastikan emulator dan backend di laptop menyala." else "Tidak dapat terhubung ke server. Periksa koneksi internet Anda."
        e is FirebaseAuthException && e.errorCode == "ERROR_OPERATION_NOT_ALLOWED" -> "Metode login Email/Kata Sandi belum diaktifkan di Firebase Console."
        e.message?.contains("operation is not allowed", ignoreCase = true) == true -> "Metode login Email/Kata Sandi belum diaktifkan di Firebase Console."
        else -> e.message ?: "Gagal masuk. Coba lagi."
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

        val authRes = try {
            Firebase.auth.signInWithEmailAndPassword(emailToUse, pass).await()
        } catch (e: Exception) {
            throw IllegalStateException(mapLoginError(e))
        }

        val uid = authRes.user?.uid ?: throw IllegalStateException("UID tidak valid")
        val user = getUserProfile(uid)
            ?: run {
                Firebase.auth.signOut()
                throw IllegalStateException("Profil akun tidak ditemukan. Hubungi administrator sekolah.")
            }

        val userRolesNorm = if (user.roles.isNotEmpty()) user.roles.map { normalizeRole(it) } else listOf(normalizeRole(user.role))
        if (!userRolesNorm.contains(normalizeRole(expectedRole.name))) {
            Firebase.auth.signOut()
            throw IllegalStateException("Akses Ditolak: Akun '${user.name}' tidak memiliki wewenang untuk masuk sebagai '${expectedRole.label}'.")
        }

        setCachedUser(user)
        return@withContext user
    }

    private fun getSecondaryAuth(context: Context): com.google.firebase.auth.FirebaseAuth {
        val app = try {
            FirebaseApp.getInstance("SecondaryAdminApp")
        } catch (_: Exception) {
            val options = FirebaseApp.getInstance().options
            FirebaseApp.initializeApp(context.applicationContext, options, "SecondaryAdminApp")
        }
        return com.google.firebase.auth.FirebaseAuth.getInstance(app)
    }

    suspend fun createAccountSecondary(
        context: Context,
        email: String,
        pass: String,
        nama: String,
        role: UserRole,
        nis: String = "",
        childNis: String = "",
        noHp: String = ""
    ): Result<User> = withContext(Dispatchers.IO) {
        if (role == UserRole.ADMIN) {
            return@withContext Result.failure(IllegalArgumentException("Tidak dapat membuat akun ADMIN baru lewat aplikasi."))
        }
        val secAuth = getSecondaryAuth(context)
        val firestore = com.google.firebase.firestore.FirebaseFirestore.getInstance()

        try {
            val authResult = secAuth.createUserWithEmailAndPassword(email, pass).await()
            val uid = authResult.user?.uid ?: throw IllegalStateException("Gagal mendapatkan UID untuk akun baru.")

            val userDoc = mapOf(
                "uid" to uid,
                "email" to email,
                "nama" to nama,
                "namaLengkap" to nama,
                "role" to role.name,
                "roles" to listOf(role.name),
                "nis" to nis,
                "childNis" to childNis,
                "noHp" to noHp,
                "aktif" to true,
                "isDemo" to false,
                "wajibGantiSandi" to false,
                "createdAt" to System.currentTimeMillis()
            )

            firestore.collection("pengguna").document(uid).set(userDoc).await()
            secAuth.signOut()

            val newUser = User(
                uid = uid,
                email = email,
                name = nama,
                role = role.name,
                nis = nis
            )
            Result.success(newUser)
        } catch (e: Exception) {
            try { secAuth.signOut() } catch (_: Exception) {}
            Result.failure(e)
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
            childNis = linkedStudentIds.firstOrNull().orEmpty(),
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
