package com.example.kawansekolah.domain

enum class AiFailure {
    SERVER_UNREACHABLE,
    TIMEOUT,
    UNAUTHORIZED,
    FORBIDDEN,
    NO_DATA,
    SERVER_ERROR,
    UNKNOWN
}

object AiFailureMapper {
    fun fromHttp(code: Int): AiFailure = when (code) {
        401 -> AiFailure.UNAUTHORIZED
        403 -> AiFailure.FORBIDDEN
        404 -> AiFailure.NO_DATA
        in 500..599 -> AiFailure.SERVER_ERROR
        else -> AiFailure.UNKNOWN
    }

    fun fromThrowable(t: Throwable): AiFailure = when (t) {
        is java.net.SocketTimeoutException -> AiFailure.TIMEOUT
        is java.net.ConnectException, is java.net.UnknownHostException -> AiFailure.SERVER_UNREACHABLE
        else -> AiFailure.UNKNOWN
    }

    fun message(f: AiFailure): String = when (f) {
        AiFailure.SERVER_UNREACHABLE -> "Server AI belum tersambung. Pastikan laptop menyala dan layanan lokal berjalan."
        AiFailure.TIMEOUT -> "Server AI terlalu lama menjawab. Coba lagi sebentar lagi."
        AiFailure.UNAUTHORIZED -> "Sesi tidak valid. Silakan keluar lalu masuk kembali."
        AiFailure.FORBIDDEN -> "Akun ini tidak memiliki akses ke fitur ini."
        AiFailure.NO_DATA -> "Belum ada data nilai untuk dianalisis."
        AiFailure.SERVER_ERROR -> "Server AI sedang bermasalah. Coba lagi nanti."
        AiFailure.UNKNOWN -> "Terjadi kesalahan. Coba lagi."
    }
}
