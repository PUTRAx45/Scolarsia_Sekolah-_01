package com.example.kawansekolah

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseEmulatorHelperHostSelectionUnitTest {

    private class FakeHostConnectionProbe(
        private val reachableHosts: Set<String> = emptySet(),
        private val udpResponses: List<String> = emptyList()
    ) : HostConnectionProbe {
        val tcpAttempts = mutableListOf<Triple<String, Int, Int>>()
        val udpAttempts = mutableListOf<Pair<Int, Int>>()

        override fun isPortReachable(host: String, port: Int, timeoutMs: Int): Boolean {
            tcpAttempts += Triple(host, port, timeoutMs)
            return "$host:$port" in reachableHosts
        }

        override fun discoverLaptopHosts(port: Int, timeoutMs: Int): List<String> {
            udpAttempts += port to timeoutMs
            return udpResponses
        }
    }

    private class FakeLastHostStore(initialHost: String? = null) : LastHostStore {
        var storedHost: String? = initialHost
        var getCalls = 0
        var saveCalls = 0

        override fun getLastSuccessfulHost(): String? {
            getCalls++
            return storedHost
        }

        override fun saveLastSuccessfulHost(host: String) {
            saveCalls++
            storedHost = host
        }
    }

    @Test
    fun `a emulator selects 10_0_2_2 without trying adb or udp`() {
        val probe = FakeHostConnectionProbe(
            reachableHosts = setOf("10.0.2.2:9099", "127.0.0.1:9099"),
            udpResponses = listOf("192.168.1.50")
        )
        val store = FakeLastHostStore("192.168.1.10")
        val logs = mutableListOf<String>()

        val result = FirebaseEmulatorHelper.selectBestHost(
            isEmulator = true,
            probe = probe,
            store = store,
            logger = { logs += it }
        )

        assertEquals(HostSelectionResult.Selected("10.0.2.2", HostSource.EMULATOR), result)
        assertEquals(1, probe.tcpAttempts.size)
        assertEquals(Triple("10.0.2.2", 9099, 700), probe.tcpAttempts.first())
        assertTrue(probe.udpAttempts.isEmpty())
        assertEquals(0, store.getCalls)
        assertTrue(logs.any { it.contains("10.0.2.2") && it.contains("BERHASIL") })
    }

    @Test
    fun `a emulator returns Failed when 10_0_2_2 is unreachable`() {
        val probe = FakeHostConnectionProbe(
            reachableHosts = setOf("127.0.0.1:9099"),
            udpResponses = listOf("192.168.1.50")
        )
        val store = FakeLastHostStore("192.168.1.10")

        val result = FirebaseEmulatorHelper.selectBestHost(
            isEmulator = true,
            probe = probe,
            store = store,
            logger = {}
        )

        assertEquals(HostSelectionResult.Failed, result)
        assertEquals(1, probe.tcpAttempts.size)
        assertTrue(probe.udpAttempts.isEmpty())
    }

    @Test
    fun `b physical device prefers 127_0_0_1 adb reverse within 700ms timeout`() {
        val probe = FakeHostConnectionProbe(
            reachableHosts = setOf("127.0.0.1:9099", "192.168.1.50:9099"),
            udpResponses = listOf("192.168.1.50")
        )
        val store = FakeLastHostStore("192.168.1.10")

        val result = FirebaseEmulatorHelper.selectBestHost(
            isEmulator = false,
            probe = probe,
            store = store,
            logger = {}
        )

        assertEquals(HostSelectionResult.Selected("127.0.0.1", HostSource.ADB_REVERSE), result)
        assertEquals(1, probe.tcpAttempts.size)
        val (host, port, timeout) = probe.tcpAttempts.first()
        assertEquals("127.0.0.1", host)
        assertEquals(9099, port)
        assertTrue(timeout <= 700)
        assertTrue(probe.udpAttempts.isEmpty())
        assertEquals(0, store.getCalls)
    }

    @Test
    fun `c physical device falls back to UDP discovery port 41234 max 2000ms and saves IP`() {
        val probe = FakeHostConnectionProbe(
            reachableHosts = setOf("192.168.1.45:9099"),
            udpResponses = listOf("192.168.1.45")
        )
        val store = FakeLastHostStore("192.168.1.10")

        val result = FirebaseEmulatorHelper.selectBestHost(
            isEmulator = false,
            probe = probe,
            store = store,
            logger = {}
        )

        assertEquals(HostSelectionResult.Selected("192.168.1.45", HostSource.UDP_DISCOVERY), result)
        assertEquals(listOf(41234 to 2000), probe.udpAttempts)
        assertEquals("127.0.0.1", probe.tcpAttempts[0].first)
        assertEquals("192.168.1.45", probe.tcpAttempts[1].first)
        assertEquals("192.168.1.45", store.storedHost)
        assertEquals(1, store.saveCalls)
    }

    @Test
    fun `d physical device falls back to last saved IP when adb and UDP fail`() {
        val probe = FakeHostConnectionProbe(
            reachableHosts = setOf("192.168.1.10:9099"),
            udpResponses = emptyList()
        )
        val store = FakeLastHostStore("192.168.1.10")

        val result = FirebaseEmulatorHelper.selectBestHost(
            isEmulator = false,
            probe = probe,
            store = store,
            logger = {}
        )

        assertEquals(HostSelectionResult.Selected("192.168.1.10", HostSource.LAST_SAVED_IP), result)
        assertEquals(listOf("127.0.0.1", "192.168.1.10"), probe.tcpAttempts.map { it.first })
        assertEquals(listOf(41234 to 2000), probe.udpAttempts)
        assertEquals(1, store.getCalls)
    }

    @Test
    fun `e physical device returns Failed when adb UDP and last saved IP all fail`() {
        val probe = FakeHostConnectionProbe(
            reachableHosts = emptySet(),
            udpResponses = listOf("192.168.1.99")
        )
        val store = FakeLastHostStore("192.168.1.10")

        val result = FirebaseEmulatorHelper.selectBestHost(
            isEmulator = false,
            probe = probe,
            store = store,
            logger = {}
        )

        assertEquals(HostSelectionResult.Failed, result)
        assertEquals(listOf("127.0.0.1", "192.168.1.99", "192.168.1.10"), probe.tcpAttempts.map { it.first })
    }

    @Test
    fun `emulator detection identifies emulator properties vs physical device`() {
        assertTrue(
            FirebaseEmulatorHelper.isEmulatorBuildInfo(
                fingerprint = "google/sdk_gphone64_x86_64/emu64xa:14/UE1A",
                model = "sdk_gphone64_x86_64",
                manufacturer = "Google",
                brand = "google",
                product = "sdk_gphone64_x86_64",
                hardware = "ranchu",
                board = "goldfish_x86_64"
            )
        )
        assertFalse(
            FirebaseEmulatorHelper.isEmulatorBuildInfo(
                fingerprint = "xiaomi/marble/marble:14/UKQ1.230804.001/V816:user/release-keys",
                model = "23049PCD8G",
                manufacturer = "Xiaomi",
                brand = "POCO",
                product = "marble_global",
                hardware = "qcom",
                board = "kalama"
            )
        )
    }
}
