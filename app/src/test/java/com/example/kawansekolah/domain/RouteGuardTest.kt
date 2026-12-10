package com.example.kawansekolah.domain

import com.example.kawansekolah.data.model.UserRole
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteGuardTest {

    @Test
    fun `1 admin role allows admin routes`() {
        assertTrue(RouteGuard.isRouteAllowedForRole(UserRole.ADMIN, "admin_beranda"))
        assertTrue(RouteGuard.isRouteAllowedForRole(UserRole.ADMIN, "admin_pengguna"))
        assertFalse(RouteGuard.isRouteAllowedForRole(UserRole.ADMIN, "guru_input"))
    }

    @Test
    fun `2 guru and wali kelas allow cross role features`() {
        val guruWaliRoles = listOf(UserRole.GURU, UserRole.WALI_KELAS)

        assertTrue(RouteGuard.isRouteAllowedForAccount(UserRole.GURU, UserRole.GURU, guruWaliRoles, false, "guru_input"))
        assertTrue(RouteGuard.isRouteAllowedForAccount(UserRole.GURU, UserRole.WALI_KELAS, guruWaliRoles, false, "rekap_wali"))

        assertTrue(RouteGuard.isRouteAllowedForAccount(UserRole.WALI_KELAS, UserRole.WALI_KELAS, guruWaliRoles, false, "rekap_wali"))
        assertTrue(RouteGuard.isRouteAllowedForAccount(UserRole.WALI_KELAS, UserRole.GURU, guruWaliRoles, false, "guru_input"))
    }

    @Test
    fun `3 siswa and orang tua routes are strictly separated from admin routes`() {
        assertTrue(RouteGuard.isRouteAllowedForRole(UserRole.SISWA, "beranda"))
        assertTrue(RouteGuard.isRouteAllowedForRole(UserRole.SISWA, "ai"))
        assertFalse(RouteGuard.isRouteAllowedForRole(UserRole.SISWA, "admin_beranda"))
        assertFalse(RouteGuard.isRouteAllowedForRole(UserRole.SISWA, "guru_input"))

        assertTrue(RouteGuard.isRouteAllowedForRole(UserRole.ORANG_TUA, "beranda"))
        assertTrue(RouteGuard.isRouteAllowedForRole(UserRole.ORANG_TUA, "nilai"))
        assertFalse(RouteGuard.isRouteAllowedForRole(UserRole.ORANG_TUA, "admin_beranda"))
        assertFalse(RouteGuard.isRouteAllowedForRole(UserRole.ORANG_TUA, "guru_input"))
    }

    @Test
    fun `4 shared account routes are accessible for all roles`() {
        listOf(UserRole.ADMIN, UserRole.GURU, UserRole.WALI_KELAS, UserRole.SISWA, UserRole.ORANG_TUA).forEach { role ->
            assertTrue(RouteGuard.isRouteAllowedForRole(role, "ubah_kata_sandi"))
            assertTrue(RouteGuard.isRouteAllowedForRole(role, "privasi_notifikasi"))
            assertTrue(RouteGuard.isRouteAllowedForRole(role, "perangkat_sesi"))
        }
    }

    @Test
    fun `5 demo semua allows all roles`() {
        val allRoles = listOf(UserRole.ADMIN, UserRole.GURU, UserRole.WALI_KELAS, UserRole.SISWA, UserRole.ORANG_TUA)

        allRoles.forEach { activeView ->
            assertTrue(
                RouteGuard.isRouteAllowedForAccount(
                    loginRole = UserRole.ADMIN,
                    activeViewRole = activeView,
                    allowedRoles = allRoles,
                    isSuperAdmin = true,
                    route = RouteGuard.getHomeRouteForRole(activeView)
                )
            )
        }
    }

    @Test
    fun `6 admin12 allows admin routes without isSuperAdmin`() {
        val loginRole = UserRole.ADMIN
        val allowedRoles = listOf(UserRole.ADMIN)

        assertTrue(RouteGuard.isRouteAllowedForAccount(loginRole, UserRole.ADMIN, allowedRoles, false, "admin_beranda"))
        assertTrue(RouteGuard.isRouteAllowedForAccount(loginRole, UserRole.ADMIN, allowedRoles, false, "admin_pengguna"))
        assertTrue(RouteGuard.isRouteAllowedForAccount(loginRole, UserRole.ADMIN, allowedRoles, false, "admin_profil"))

        assertFalse(RouteGuard.isRouteAllowedForAccount(UserRole.SISWA, UserRole.SISWA, listOf(UserRole.SISWA), false, "admin_beranda"))
        assertFalse(RouteGuard.isRouteAllowedForAccount(UserRole.ORANG_TUA, UserRole.ORANG_TUA, listOf(UserRole.ORANG_TUA), false, "admin_beranda"))
    }
}
