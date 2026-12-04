package com.example.kawansekolah

import com.example.kawansekolah.utils.SessionRecoveryManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRecoveryQuotaTest {

    @Test
    fun `1 login pertama mengatur ulang kuota ke nol`() {
        val manager = SessionRecoveryManager()
        manager.onLoginSuccess()

        assertTrue(manager.isSessionActive())
        assertEquals(0, manager.getRecoveryCount())
        assertTrue(manager.canAutoRestoreSession())
    }

    @Test
    fun `2 keluar tidak sengaja pertama berhasil dipulihkan kuota 1`() {
        val manager = SessionRecoveryManager()
        manager.onLoginSuccess()

        // Keluar tidak sengaja ke-1 (Pemulihan ke-1)
        assertTrue(manager.canAutoRestoreSession())
        manager.onSessionRestored()

        assertEquals(1, manager.getRecoveryCount())
        assertTrue(manager.isSessionActive())
        assertTrue(manager.canAutoRestoreSession())
    }

    @Test
    fun `3 keluar tidak sengaja kedua berhasil dipulihkan kuota 2`() {
        val manager = SessionRecoveryManager()
        manager.onLoginSuccess()

        // Pemulihan 1
        manager.onSessionRestored()
        assertEquals(1, manager.getRecoveryCount())

        // Pemulihan 2
        manager.onSessionRestored()
        assertEquals(2, manager.getRecoveryCount())

        // Setelah 2 kali dipulihkan, kuota habis: pemulihan berikutnya ditolak
        assertFalse(manager.canAutoRestoreSession())
        assertFalse(manager.isSessionActive())
    }

    @Test
    fun `4 logout manual menghapus sesi dan mengatur ulang kuota ke nol`() {
        val manager = SessionRecoveryManager()
        manager.onLoginSuccess()
        manager.onSessionRestored() // kuota 1

        manager.onManualLogout()

        assertFalse(manager.isSessionActive())
        assertEquals(0, manager.getRecoveryCount())
        assertFalse(manager.canAutoRestoreSession())
    }

    @Test
    fun `5 login ulang dengan kata sandi mengatur ulang kuota ke nol`() {
        val manager = SessionRecoveryManager()
        manager.onLoginSuccess()
        manager.onSessionRestored() // kuota 1
        manager.onSessionRestored() // kuota 2 (habis)

        // Login ulang dengan kata sandi
        manager.onLoginSuccess()

        assertTrue(manager.isSessionActive())
        assertEquals(0, manager.getRecoveryCount())
        assertTrue(manager.canAutoRestoreSession())
    }
}
