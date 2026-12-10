package com.example.kawansekolah

import com.example.kawansekolah.domain.AiFailure
import com.example.kawansekolah.domain.AiFailureMapper
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class AiFailureUnitTest {

    @Test
    fun `1 AiFailureMapper fromHttp maps HTTP status codes correctly`() {
        assertEquals(AiFailure.UNAUTHORIZED, AiFailureMapper.fromHttp(401))
        assertEquals(AiFailure.FORBIDDEN, AiFailureMapper.fromHttp(403))
        assertEquals(AiFailure.NO_DATA, AiFailureMapper.fromHttp(404))
        assertEquals(AiFailure.SERVER_ERROR, AiFailureMapper.fromHttp(500))
        assertEquals(AiFailure.SERVER_ERROR, AiFailureMapper.fromHttp(502))
        assertEquals(AiFailure.UNKNOWN, AiFailureMapper.fromHttp(400))
    }

    @Test
    fun `2 AiFailureMapper fromThrowable maps exceptions correctly`() {
        assertEquals(AiFailure.TIMEOUT, AiFailureMapper.fromThrowable(SocketTimeoutException("timeout")))
        assertEquals(AiFailure.SERVER_UNREACHABLE, AiFailureMapper.fromThrowable(ConnectException("refused")))
        assertEquals(AiFailure.SERVER_UNREACHABLE, AiFailureMapper.fromThrowable(UnknownHostException("host unknown")))
        assertEquals(AiFailure.UNKNOWN, AiFailureMapper.fromThrowable(IllegalStateException("other")))
    }

    @Test
    fun `3 AiFailureMapper message returns expected friendly strings`() {
        assertEquals("Belum ada data nilai untuk dianalisis.", AiFailureMapper.message(AiFailure.NO_DATA))
        assertEquals("Server AI belum tersambung. Pastikan laptop menyala dan layanan lokal berjalan.", AiFailureMapper.message(AiFailure.SERVER_UNREACHABLE))
        assertEquals("Server AI terlalu lama menjawab. Coba lagi sebentar lagi.", AiFailureMapper.message(AiFailure.TIMEOUT))
        assertEquals("Sesi tidak valid. Silakan keluar lalu masuk kembali.", AiFailureMapper.message(AiFailure.UNAUTHORIZED))
        assertEquals("Akun ini tidak memiliki akses ke fitur ini.", AiFailureMapper.message(AiFailure.FORBIDDEN))
        assertEquals("Server AI sedang bermasalah. Coba lagi nanti.", AiFailureMapper.message(AiFailure.SERVER_ERROR))
    }
}
