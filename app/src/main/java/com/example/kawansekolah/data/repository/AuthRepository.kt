package com.example.kawansekolah.data.repository

import android.content.Context
import android.util.Log
import com.example.kawansekolah.FirebaseEmulatorHelper
import com.example.kawansekolah.data.model.User
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.demo.DemoAccounts
import com.example.kawansekolah.utils.DeviceSessionManager
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

object AuthRepository {

    private val auth get() = Firebase.auth
    private val firestore get() = Firebase.firestore

    private val userMemoryCache = mutableMapOf<String, User>()
    private var activeUserUid: String? = null

    fun setCachedUser(user: User) {
        if (user.uid.isNotBlank()) {
            userMemoryCache[user.uid] = user
            activeUserUid = user.uid
        }
    }

    fun getCachedUser(uid: String): User? = userMemoryCache[uid]

    fun clearCache() {
        userMemoryCache.clear()
        activeUserUid = null
    }

    fun normalizeRole(roleStr: String): String = roleStr.trim().lowercase()

    fun getCurrentUserUid(): String? = auth.currentUser?.uid ?: activeUserUid

    suspend fun getUserProfile(uid: String): User? = withContext(Dispatchers.IO) {
        userMemoryCache[uid]?.let {
            return@withContext it
        }

        try {
            withTimeoutOrNull(3500L) {
                var userDoc: User? = null

                val doc1 = firestore.collection("pengguna").document(uid).get().await()
                if (doc1.exists()) {
                    val parsed = doc1.toObject(User::class.java)
                    val namaVal = doc1.getString("namaLengkap") ?: doc1.getString("nama") ?: parsed?.name ?: ""
                    val emailVal = doc1.getString("email") ?: parsed?.email ?: ""
                    val roleVal = doc1.getString("role") ?: parsed?.role ?: "SISWA"
                    val isAktif = doc1.getBoolean("aktif") ?: doc1.getBoolean("isActive") ?: parsed?.aktif ?: true
                    val isSuperAdmin = doc1.getBoolean("isSuperAdmin") ?: parsed?.isSuperAdmin ?: false
                    @Suppress("UNCHECKED_CAST")
                    val docRoles = doc1.get("roles") as? List<String> ?: emptyList()

                    val demoInfo = DemoAccounts.getDemoAccountInfo(emailVal)
                    val finalRoles = if (demoInfo != null) {
                        demoInfo.allowedRoles.map { it.name }
                    } else if (docRoles.isNotEmpty()) {
                        docRoles
                    } else {
                        listOf(roleVal)
                    }

                    val finalSuperAdmin = demoInfo?.isSuperAdmin ?: isSuperAdmin
                    val primaryRoleStr = demoInfo?.allowedRoles?.firstOrNull()?.name ?: roleVal

                    userDoc = User(
                        uid = uid,
                        name = namaVal,
                        email = emailVal,
                        role = primaryRoleStr,
                        aktif = isAktif,
                        roles = finalRoles,
                        isSuperAdmin = finalSuperAdmin
                    )
                } else {
                    val doc2 = firestore.collection("users").document(uid).get().await()
                    if (doc2.exists()) {
                        val parsed = doc2.toObject(User::class.java)
                        val namaVal = doc2.getString("namaLengkap") ?: doc2.getString("nama") ?: parsed?.name ?: ""
                        val emailVal = doc2.getString("email") ?: parsed?.email ?: ""
                        val roleVal = doc2.getString("role") ?: parsed?.role ?: "SISWA"
                        val isAktif = doc2.getBoolean("aktif") ?: doc2.getBoolean("isActive") ?: parsed?.aktif ?: true
                        val isSuperAdmin = doc2.getBoolean("isSuperAdmin") ?: parsed?.isSuperAdmin ?: false
                        @Suppress("UNCHECKED_CAST")
                        val docRoles = doc2.get("roles") as? List<String> ?: emptyList()

                        val demoInfo = DemoAccounts.getDemoAccountInfo(emailVal)
                        val finalRoles = if (demoInfo != null) {
                            demoInfo.allowedRoles.map { it.name }
                        } else if (docRoles.isNotEmpty()) {
                            docRoles
                        } else {
                            listOf(roleVal)
                        }

                        val finalSuperAdmin = demoInfo?.isSuperAdmin ?: isSuperAdmin
                        val primaryRoleStr = demoInfo?.allowedRoles?.firstOrNull()?.name ?: roleVal

                        userDoc = User(
                            uid = uid,
                            name = namaVal,
                            email = emailVal,
                            role = primaryRoleStr,
                            aktif = isAktif,
                            roles = finalRoles,
                            isSuperAdmin = finalSuperAdmin
                        )
                    }
                }

                userDoc?.let { setCachedUser(it) }
                userDoc
            }
        } catch (e: Exception) {
            Log.e("AuthRepository", "Error getUserProfile untuk UID $uid: ${e.message}")
            null
        }
    }

    suspend fun loginWithEmailOrNis(
        identifierInput: String,
        passInput: String,
        expectedRole: UserRole = UserRole.SISWA,
        context: Context? = null
    ): User = withContext(Dispatchers.IO) {
        val identifier = identifierInput.trim()
        val password = passInput.trim()

        if (identifier.isBlank() || password.isBlank()) {
            throw IllegalArgumentException("Email / NISN dan kata sandi tidak boleh kosong.")
        }

        if (context != null) {
            FirebaseEmulatorHelper.setupEmulators(context)
        }

        val targetEmail = if (identifier.contains("@")) {
            identifier
        } else {
            "$identifier@kawansekolah.local"
        }

        val demoInfo = DemoAccounts.getDemoAccountInfo(targetEmail)
        if (demoInfo != null && !demoInfo.allowedRoles.contains(expectedRole)) {
            val roleName = expectedRole.label
            throw IllegalArgumentException("Akses Ditolak: Akun '$targetEmail' tidak terdaftar sebagai $roleName.")
        }

        try {
            withTimeout(12000L) {
                val authResult = auth.signInWithEmailAndPassword(targetEmail, password).await()
                val firebaseUser = authResult.user ?: throw IllegalStateException("User Firebase Auth kosong.")
                val uid = firebaseUser.uid

                val fetchedProfile = getUserProfile(uid)
                val userProfile = fetchedProfile ?: User(
                    uid = uid,
                    name = firebaseUser.displayName ?: (demoInfo?.let { "Pengguna" } ?: "Pengguna"),
                    email = firebaseUser.email ?: targetEmail,
                    role = expectedRole.name
                )

                if (context != null) {
                    DeviceSessionManager.saveCurrentSession(context, uid)
                }

                setCachedUser(userProfile)
                userProfile
            }
        } catch (e: TimeoutCancellationException) {
            throw IllegalStateException("Koneksi ke server autentikasi melebihi batas waktu 12 detik (Timeout). Periksa koneksi internet / emulator.")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            throw IllegalArgumentException("Kata sandi yang Anda masukkan salah. Silakan periksa kembali.")
        } catch (e: FirebaseAuthInvalidUserException) {
            throw IllegalArgumentException("Akun tidak ditemukan. Periksa kembali email / NISN Anda.")
        } catch (e: FirebaseAuthException) {
            if (e.message?.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) == true) {
                throw IllegalArgumentException("Server autentikasi Firebase Emulator (port 9099) belum aktif. Pastikan emulator Firebase berjalan atau konfigurasikan Alamat Server via tombol ⚙️.")
            }
            throw IllegalArgumentException("Gagal autentikasi Firebase Auth (${e.errorCode}): ${e.message}")
        } catch (e: Exception) {
            if (e.message?.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) == true) {
                throw IllegalArgumentException("Server autentikasi Firebase Emulator (port 9099) belum aktif. Pastikan emulator Firebase berjalan atau konfigurasikan Alamat Server via tombol ⚙️.")
            }
            throw IllegalStateException(e.message ?: "Terjadi kesalahan saat masuk.")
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
        FirebaseEmulatorHelper.setupEmulators(context)

        val email = "$nis@kawansekolah.local"
        val tempApp = try {
            val options = FirebaseApp.getInstance().options
            FirebaseApp.initializeApp(context, options, "TempAuthApp_${System.currentTimeMillis()}")
        } catch (_: Exception) {
            null
        }

        val tempAuth = if (tempApp != null) Firebase.auth(tempApp) else auth

        try {
            val authResult = tempAuth.createUserWithEmailAndPassword(email, pass).await()
            val uid = authResult.user?.uid ?: throw IllegalStateException("Gagal membuat user Auth")

            val user = User(
                uid = uid,
                name = name,
                email = email,
                role = "SISWA",
                schoolLevel = schoolLevel,
                grade = grade,
                className = className,
                aktif = true
            )

            firestore.collection("pengguna").document(uid).set(user).await()
            firestore.collection("users").document(uid).set(user).await()

            tempApp?.delete()
            user
        } catch (e: Exception) {
            tempApp?.delete()
            throw e
        }
    }

    suspend fun createParentAccount(
        context: Context,
        name: String,
        email: String,
        pass: String,
        linkedStudentIds: List<String>
    ): User = withContext(Dispatchers.IO) {
        FirebaseEmulatorHelper.setupEmulators(context)

        val tempApp = try {
            val options = FirebaseApp.getInstance().options
            FirebaseApp.initializeApp(context, options, "TempAuthApp_${System.currentTimeMillis()}")
        } catch (_: Exception) {
            null
        }

        val tempAuth = if (tempApp != null) Firebase.auth(tempApp) else auth

        try {
            val authResult = tempAuth.createUserWithEmailAndPassword(email, pass).await()
            val uid = authResult.user?.uid ?: throw IllegalStateException("Gagal membuat user Auth")

            val user = User(
                uid = uid,
                name = name,
                email = email,
                role = "ORANG_TUA",
                studentIds = linkedStudentIds,
                aktif = true
            )

            firestore.collection("pengguna").document(uid).set(user).await()
            firestore.collection("users").document(uid).set(user).await()

            tempApp?.delete()
            user
        } catch (e: Exception) {
            tempApp?.delete()
            throw e
        }
    }
}
