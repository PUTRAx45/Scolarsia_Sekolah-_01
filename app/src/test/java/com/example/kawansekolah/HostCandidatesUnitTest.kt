package com.example.kawansekolah

import com.example.kawansekolah.domain.HostCandidate
import com.example.kawansekolah.domain.HostCandidates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HostCandidatesUnitTest {

    @Test
    fun `1 HostCandidates build ordering for emulator`() {
        val candidates = HostCandidates.build(
            isEmulator = true,
            lastGood = "192.168.1.5",
            saved = "192.168.1.10",
            buildConfigHost = "192.168.1.2",
            discovered = listOf("192.168.1.20")
        )

        assertEquals("10.0.2.2", candidates.first().host)
        assertEquals("EMULATOR", candidates.first().source)
        assertEquals("192.168.1.5", candidates[1].host)
        assertEquals("TERAKHIR_BERHASIL", candidates[1].source)
        assertEquals("127.0.0.1", candidates[2].host)
        assertEquals("USB", candidates[2].source)
    }

    @Test
    fun `2 HostCandidates build ordering for physical device`() {
        val candidates = HostCandidates.build(
            isEmulator = false,
            lastGood = "192.168.1.2",
            saved = "127.0.0.1",
            buildConfigHost = null,
            discovered = listOf("192.168.1.100")
        )

        assertEquals("192.168.1.2", candidates.first().host)
        assertEquals("TERAKHIR_BERHASIL", candidates.first().source)
        assertEquals("127.0.0.1", candidates[1].host)
        assertEquals("USB", candidates[1].source)
        assertEquals("192.168.1.100", candidates[2].host)
        assertEquals("DITEMUKAN", candidates[2].source)
        assertEquals("10.0.2.2", candidates.last().host)
        assertEquals("EMULATOR", candidates.last().source)
    }

    @Test
    fun `3 HostCandidates build removes duplicates`() {
        val candidates = HostCandidates.build(
            isEmulator = false,
            lastGood = "127.0.0.1",
            saved = "127.0.0.1",
            buildConfigHost = "127.0.0.1",
            discovered = listOf("127.0.0.1")
        )

        assertEquals(2, candidates.size)
        assertEquals("127.0.0.1", candidates[0].host)
        assertEquals("TERAKHIR_BERHASIL", candidates[0].source)
        assertEquals("10.0.2.2", candidates[1].host)
        assertEquals("EMULATOR", candidates[1].source)
    }

    @Test
    fun `4 HostCandidates pickFirstHealthy selects highest priority healthy candidate`() {
        val candidates = listOf(
            HostCandidate("10.0.2.2", "EMULATOR"),
            HostCandidate("127.0.0.1", "USB"),
            HostCandidate("192.168.1.2", "WiFi")
        )

        val healthyMap = mapOf(
            "10.0.2.2" to false,
            "127.0.0.1" to true,
            "192.168.1.2" to true
        )

        val winner = HostCandidates.pickFirstHealthy(candidates, healthyMap)
        assertEquals("127.0.0.1", winner?.host)
        assertEquals("USB", winner?.source)
    }

    @Test
    fun `5 HostCandidates pickFirstHealthy returns null when no candidate is healthy`() {
        val candidates = listOf(
            HostCandidate("10.0.2.2", "EMULATOR"),
            HostCandidate("127.0.0.1", "USB")
        )

        val healthyMap = mapOf(
            "10.0.2.2" to false,
            "127.0.0.1" to false
        )

        val winner = HostCandidates.pickFirstHealthy(candidates, healthyMap)
        assertNull(winner)
    }
}
