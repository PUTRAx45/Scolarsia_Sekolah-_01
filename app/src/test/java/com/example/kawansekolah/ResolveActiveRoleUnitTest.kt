package com.example.kawansekolah

import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.data.repository.ScoreRepository
import com.example.kawansekolah.domain.LoginGuard
import com.example.kawansekolah.domain.SessionRestorePolicy
import com.example.kawansekolah.utils.resolveActiveRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolveActiveRoleUnitTest {

    @Test
    fun `1 resolveActiveRole - uid sama dan peran tersimpan valid`() {
        val result = resolveActiveRole("WALI_KELAS", "guru_01", "guru_01", listOf("GURU", "WALI_KELAS"))
        assertEquals("WALI_KELAS", result)
    }

    @Test
    fun `2 resolveActiveRole - uid berbeda`() {
        val result = resolveActiveRole("WALI_KELAS", "guru_01", "guru_02", listOf("GURU", "WALI_KELAS"))
        assertNull(result)
    }

    @Test
    fun `3 resolveActiveRole - peran tersimpan tidak ada di roles`() {
        val result = resolveActiveRole("ADMIN", "guru_01", "guru_01", listOf("GURU", "WALI_KELAS"))
        assertNull(result)
    }

    @Test
    fun `4 resolveActiveRole - akun satu peran`() {
        val result = resolveActiveRole(null, null, "siswa_01", listOf("SISWA"))
        assertEquals("SISWA", result)
    }

    @Test
    fun `5 resolveActiveRole - akun multi-peran tanpa peran tersimpan menghasilkan null`() {
        val result = resolveActiveRole(null, null, "guru_01", listOf("GURU", "WALI_KELAS"))
        assertNull(result)
    }

    @Test
    fun `6 LoginGuard - state basi tanpa currentUser ditolak`() {
        val allowed = LoginGuard.isLoginAllowed(
            loginSubmitted = true,
            firebaseUid = null,
            profileUid = "admin_01",
            selectedRole = "ADMIN",
            verifiedRoles = listOf("ADMIN")
        )
        assertFalse(allowed)
    }

    @Test
    fun `7 LoginGuard - loginSubmitted false ditolak`() {
        val allowed = LoginGuard.isLoginAllowed(
            loginSubmitted = false,
            firebaseUid = "admin_01",
            profileUid = "admin_01",
            selectedRole = "ADMIN",
            verifiedRoles = listOf("ADMIN")
        )
        assertFalse(allowed)
    }

    @Test
    fun `8 LoginGuard - firebaseUid beda dengan profileUid ditolak`() {
        val allowed = LoginGuard.isLoginAllowed(
            loginSubmitted = true,
            firebaseUid = "admin_01",
            profileUid = "guru_01",
            selectedRole = "ADMIN",
            verifiedRoles = listOf("ADMIN")
        )
        assertFalse(allowed)
    }

    @Test
    fun `9 LoginGuard - peran kartu di luar roles ditolak`() {
        val allowed = LoginGuard.isLoginAllowed(
            loginSubmitted = true,
            firebaseUid = "admin_01",
            profileUid = "admin_01",
            selectedRole = "ADMIN",
            verifiedRoles = listOf("SISWA")
        )
        assertFalse(allowed)
    }

    @Test
    fun `10 LoginGuard - login sah diterima dengan variasi spasi dan huruf kapital`() {
        val allowed = LoginGuard.isLoginAllowed(
            loginSubmitted = true,
            firebaseUid = "admin_01",
            profileUid = "admin_01",
            selectedRole = " admin ",
            verifiedRoles = listOf("ADMIN", "GURU")
        )
        assertTrue(allowed)
    }

    @Test
    fun `11 SessionRestorePolicy - restore pada ProfileResult Failed`() {
        val validSession = SessionRestorePolicy.canKeepSessionOnFailure(
            isLoggedInPrefs = true,
            storedUid = "guru_01",
            currentUid = "guru_01",
            storedViewRole = UserRole.GURU,
            allowedRoles = listOf(UserRole.GURU, UserRole.WALI_KELAS)
        )
        assertTrue(validSession)

        val diffUid = SessionRestorePolicy.canKeepSessionOnFailure(
            isLoggedInPrefs = true,
            storedUid = "guru_01",
            currentUid = "guru_02",
            storedViewRole = UserRole.GURU,
            allowedRoles = listOf(UserRole.GURU)
        )
        assertFalse(diffUid)

        val emptyStoredUid = SessionRestorePolicy.canKeepSessionOnFailure(
            isLoggedInPrefs = true,
            storedUid = "",
            currentUid = "guru_01",
            storedViewRole = UserRole.GURU,
            allowedRoles = listOf(UserRole.GURU)
        )
        assertFalse(emptyStoredUid)

        val invalidRole = SessionRestorePolicy.canKeepSessionOnFailure(
            isLoggedInPrefs = true,
            storedUid = "guru_01",
            currentUid = "guru_01",
            storedViewRole = UserRole.ADMIN,
            allowedRoles = listOf(UserRole.GURU, UserRole.WALI_KELAS)
        )
        assertFalse(invalidRole)
    }

    @Test
    fun `12 Empty nis or childNis does not match any student in ScoreRepository`() {
        ScoreRepository.clearLocalScores()

        val listEmpty = ScoreRepository.getScoresForStudent("")
        assertTrue(listEmpty.isEmpty())

        val listBlank = ScoreRepository.getScoresForStudent("   ")
        assertTrue(listBlank.isEmpty())
    }
}
