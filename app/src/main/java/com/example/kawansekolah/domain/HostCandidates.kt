package com.example.kawansekolah.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withTimeoutOrNull
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL

data class HostCandidate(val host: String, val source: String)

object HostCandidates {
    fun build(
        isEmulator: Boolean,
        lastGood: String?,
        saved: String?,
        buildConfigHost: String?,
        discovered: List<String>
    ): List<HostCandidate> {
        val ordered = mutableListOf<HostCandidate>()
        if (isEmulator) ordered += HostCandidate("10.0.2.2", "EMULATOR")
        lastGood?.takeIf { it.isNotBlank() }?.let { ordered += HostCandidate(it, "TERAKHIR_BERHASIL") }
        ordered += HostCandidate("127.0.0.1", "USB")
        saved?.takeIf { it.isNotBlank() }?.let { ordered += HostCandidate(it, "TERSIMPAN") }
        buildConfigHost?.takeIf { it.isNotBlank() }?.let { ordered += HostCandidate(it, "BUILD") }
        discovered.forEach { ordered += HostCandidate(it, "DITEMUKAN") }
        if (!isEmulator) ordered += HostCandidate("10.0.2.2", "EMULATOR")
        return ordered.distinctBy { it.host }
    }

    fun pickFirstHealthy(
        candidates: List<HostCandidate>,
        healthy: Map<String, Boolean>
    ): HostCandidate? = candidates.firstOrNull { healthy[it.host] == true }
}

object ConnectionProbe {
    fun tcpOpen(host: String, port: Int, timeoutMs: Int): Boolean =
        runCatching {
            Socket().use { s ->
                s.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        }.getOrDefault(false)

    fun backendHealthy(host: String, port: Int, timeoutMs: Int): Boolean =
        runCatching {
            val conn = URL("http://$host:$port/health").openConnection() as HttpURLConnection
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "GET"
            conn.responseCode in 200..299
        }.getOrDefault(false)

    fun allServicesUp(host: String, timeoutMs: Int = 800): Boolean =
        backendHealthy(host, 3000, timeoutMs) &&
            tcpOpen(host, 9099, timeoutMs) &&
            tcpOpen(host, 8081, timeoutMs)
}

fun discoverHosts(timeoutMs: Int = 1200): List<String> {
    val found = linkedSetOf<String>()
    runCatching {
        DatagramSocket().use { socket ->
            socket.broadcast = true
            socket.soTimeout = 300
            val payload = "SCOLARSIA_DISCOVER".toByteArray()
            val targets = mutableListOf(InetAddress.getByName("255.255.255.255"))
            try {
                val interfaces = NetworkInterface.getNetworkInterfaces()
                while (interfaces.hasMoreElements()) {
                    val ni = interfaces.nextElement()
                    if (!ni.isLoopback && ni.isUp) {
                        for (addr in ni.interfaceAddresses) {
                            addr.broadcast?.let { targets.add(it) }
                        }
                    }
                }
            } catch (_: Exception) {}

            targets.distinct().forEach { target ->
                try {
                    socket.send(DatagramPacket(payload, payload.size, target, 41234))
                } catch (_: Exception) {}
            }

            val deadline = System.currentTimeMillis() + timeoutMs
            val buffer = ByteArray(64)
            while (System.currentTimeMillis() < deadline) {
                try {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    if (String(packet.data, 0, packet.length).trim() == "SCOLARSIA_OK") {
                        packet.address.hostAddress?.let { found += it }
                    }
                } catch (_: SocketTimeoutException) {
                }
            }
        }
    }
    return found.toList()
}

@OptIn(ExperimentalCoroutinesApi::class)
suspend fun resolveHost(candidates: List<HostCandidate>): HostCandidate? {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    return try {
        val jobs = candidates.map { c -> c to scope.async { ConnectionProbe.allServicesUp(c.host) } }
        val inOrder = withTimeoutOrNull(2500L) {
            var winner: HostCandidate? = null
            for ((c, job) in jobs) {
                if (job.await()) {
                    winner = c
                    break
                }
            }
            winner
        }
        inOrder ?: jobs.firstOrNull { (_, job) -> job.isCompleted && !job.isCancelled && job.getCompleted() }?.first
    } finally {
        scope.cancel()
    }
}
