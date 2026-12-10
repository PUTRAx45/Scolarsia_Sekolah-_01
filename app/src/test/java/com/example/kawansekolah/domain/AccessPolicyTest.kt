package com.example.kawansekolah.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessPolicyTest {

    @Test
    fun `canInputScore allows only assigned subject teacher`() {
        assertTrue(AccessPolicy.canInputScore("GURU_MAPEL", "guru_smp_01", "guru_smp_01"))

        assertFalse(AccessPolicy.canInputScore("GURU_MAPEL", "guru_smp_02", "guru_smp_01"))

        assertFalse(AccessPolicy.canInputScore("WALI_KELAS", "guru_wali_01", "guru_smp_01"))

        assertFalse(AccessPolicy.canInputScore("SISWA", "std_1", "guru_smp_01"))

        assertFalse(AccessPolicy.canInputScore("ORANG_TUA", "ortu_1", "guru_smp_01"))
    }

    @Test
    fun `canInputScore rejects ADMIN and SUPERADMIN`() {
        assertFalse(AccessPolicy.canInputScore("ADMIN", "admin_01", "guru_smp_01"))
        assertFalse(AccessPolicy.canInputScore("SUPERADMIN", "admin_01", "guru_smp_01"))
    }

    @Test
    fun `canViewClassScores allows Wali Kelas for their homeroom class`() {
        assertTrue(AccessPolicy.canViewClassScores("WALI_KELAS", "guru_wali_01", "guru_wali_01", "guru_smp_01"))

        assertFalse(AccessPolicy.canViewClassScores("WALI_KELAS", "guru_wali_02", "guru_wali_01", "guru_smp_01"))

        assertTrue(AccessPolicy.canViewClassScores("GURU_MAPEL", "guru_smp_01", "guru_wali_01", "guru_smp_01"))

        assertFalse(AccessPolicy.canViewClassScores("GURU_MAPEL", "guru_smp_02", "guru_wali_01", "guru_smp_01"))

        assertFalse(AccessPolicy.canViewClassScores("SISWA", "std_1", "guru_wali_01", "guru_smp_01"))

        assertFalse(AccessPolicy.canViewClassScores("ORANG_TUA", "ortu_1", "guru_wali_01", "guru_smp_01"))
    }

    @Test
    fun `canViewClassScores rejects ADMIN and SUPERADMIN`() {
        assertFalse(AccessPolicy.canViewClassScores("ADMIN", "admin_01", "guru_wali_01", "guru_smp_01"))
        assertFalse(AccessPolicy.canViewClassScores("SUPERADMIN", "admin_01", "guru_wali_01", "guru_smp_01"))
    }
}
