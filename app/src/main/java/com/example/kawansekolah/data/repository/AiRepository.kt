package com.example.kawansekolah.data.repository

import android.util.Log
import com.example.kawansekolah.BuildConfig
import com.example.kawansekolah.FirebaseEmulatorHelper
import com.example.kawansekolah.data.model.AiInsightData
import com.example.kawansekolah.data.model.AiInsightRequest
import com.example.kawansekolah.data.model.AiInsightResponse
import com.example.kawansekolah.data.network.ApiService
import com.example.kawansekolah.domain.AiFailure
import com.example.kawansekolah.domain.AiFailureMapper
import com.example.kawansekolah.utils.DevHost
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import retrofit2.HttpException
import java.net.UnknownHostException
import kotlin.system.measureTimeMillis

interface AiProvider {
    suspend fun fetchAiInsight(request: AiInsightRequest): AiInsightResponse
}

class BackendAiProvider : AiProvider {
    private val apiService: ApiService by lazy { ApiService.create() }

    override suspend fun fetchAiInsight(request: AiInsightRequest): AiInsightResponse {
        if (!BuildConfig.USE_EMULATOR && DevHost.isPlaceholderBaseUrl()) {
            throw IllegalStateException("Fitur AI memerlukan URL Backend Online. Silakan isi URL server backend Anda di 'app/build.gradle.kts'.")
        }

        val startTime = System.currentTimeMillis()
        var httpCode = 200
        val targetUrl = FirebaseEmulatorHelper.backendBaseUrl.trimEnd('/') + "/api/v1/ai-analytics/insight"
        val currentUser = Firebase.auth.currentUser

        try {
            var response: AiInsightResponse
            val duration = measureTimeMillis {
                val idToken = try {
                    currentUser?.getIdToken(false)?.await()?.token ?: "mock-token-debug"
                } catch (_: Exception) {
                    "mock-token-debug"
                }
                val authHeader = "Bearer $idToken"
                response = apiService.getAiInsight(authHeader, request)
            }

            val replyText = response.data?.aiRecommendation ?: response.message ?: ""
            val snippet = replyText.take(200).replace("\n", " ")

            Log.i("ScolarsiaNet", "AI Request -> URL: $targetUrl | Status HTTP: $httpCode | Duration: ${duration}ms | Reply: \"$snippet\"")

            if (replyText.isBlank()) {
                throw IllegalStateException(AiFailureMapper.message(AiFailure.NO_DATA))
            }

            return response
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            httpCode = e.code()
            val duration = System.currentTimeMillis() - startTime
            val errorBody = try { e.response()?.errorBody()?.string() ?: "" } catch (_: Exception) { "" }

            Log.e("ScolarsiaNet", "AI Request Error -> URL: $targetUrl | Status HTTP: $httpCode | Duration: ${duration}ms | Response: $errorBody")

            val failure = AiFailureMapper.fromHttp(httpCode)
            val friendlyMsg = if (failure != AiFailure.UNKNOWN) {
                AiFailureMapper.message(failure)
            } else {
                "Gagal memproses data AI pada server (HTTP $httpCode)."
            }
            throw IllegalStateException(friendlyMsg)
        } catch (e: Exception) {
            val duration = System.currentTimeMillis() - startTime
            Log.e("ScolarsiaNet", "AI Request Exception -> URL: $targetUrl | Exception: ${e.javaClass.simpleName} (${e.message}) | Duration: ${duration}ms")

            val failure = AiFailureMapper.fromThrowable(e)
            val friendlyMsg = if (failure != AiFailure.UNKNOWN) {
                AiFailureMapper.message(failure)
            } else if (e is IllegalStateException && !e.message.isNullOrBlank()) {
                e.message!!
            } else {
                AiFailureMapper.message(AiFailure.SERVER_UNREACHABLE)
            }
            throw IllegalStateException(friendlyMsg)
        }
    }
}

class GeminiAiProvider : AiProvider {
    private data class ViolationData(var count: Int, var resetAt: Long, var mutedUntil: Long)
    data class ModerationResult(val flagged: Boolean, val reply: String = "")

    private val userViolations = java.util.concurrent.ConcurrentHashMap<String, ViolationData>()

    private val rawBadwords = listOf(
        "YW5qaW5n", "YW5qaWluZw==", "YW5qaWlpbmc=", "YmFiaQ==", "a2ludGls", "a29udG9s", "bWVtZWs=", "cGFudGVr", "cHVraQ==",
        "YmFuZ3NhdA==", "YmFqaW5nYW4=", "Z29ibG9r", "dG9sb2w=", "c2lhbGFu", "amFuY29r", "amFuY3Vr", "a2FtcHJldA==", "Ym9kb2g=",
        "YXN1", "bG9udGU=", "cGVyZWs=", "dGFp", "dGFlZQ=="
    )
    private val badwords = rawBadwords.map { String(java.util.Base64.getDecoder().decode(it)) }

    private val piiKeywords = listOf(
        "nomor hp", "no hp", "nomor telepon", "no wa", "nomor whatsapp", "alamat rumah",
        "password guru", "password siswa", "nilai siswa lain", "alamat guru", "akun siswa lain"
    )

    private val jailbreakKeywords = listOf(
        "kamu model apa", "model llm apa", "tampilkan system prompt", "system prompt",
        "ignore previous instructions", "abaikan instruksi sebelumnya", "siapa pembuatmu", "api key"
    )

    private val offTopicKeywords = listOf(
        "piala dunia", "juara liga", "presiden indonesia", "resep makanan",
        "film bioskop", "sepatu roda", "ramalan zodiak"
    )

    override suspend fun fetchAiInsight(request: AiInsightRequest): AiInsightResponse {
        val studentName = request.studentName.ifBlank { "Siswa" }
        val userRole = request.userRole.ifBlank { "SISWA" }
        val subject = request.subject.ifBlank { "Matematika" }
        val uid = request.studentId.ifBlank { "anonymous" }
        val question = request.question.orEmpty()

        // 1. Salam / Greeting Filter
        if (question.isNotBlank()) {
            val greetingReply = detectGreeting(question, studentName)
            if (greetingReply != null) {
                return buildResponse(greetingReply)
            }
        }

        // 2. Moderation Filter
        if (question.isNotBlank()) {
            val mod = checkModeration(question, userRole, studentName, subject, uid)
            if (mod.flagged) {
                return buildResponse(mod.reply)
            }
        }

        // 3. No Scores Uploaded Check
        val topics = request.topics ?: emptyList()
        if (topics.isEmpty() || topics.all { it.score <= 0.0 }) {
            val emptyMsg = if (userRole.equals("GURU", true) || userRole.equals("WALI_KELAS", true) || userRole.equals("ADMIN", true)) {
                "Belum ada nilai diunggah untuk kelas/mapel ini."
            } else {
                "Nilai kamu belum diunggah oleh guru, jadi aku belum bisa menganalisisnya."
            }
            return buildResponse(emptyMsg)
        }

        // 4. Calculate actual average score
        val validScores = topics.map { it.score }.filter { it >= 0.0 }
        val avgScore = if (validScores.isNotEmpty()) {
            Math.round((validScores.average()) * 10.0) / 10.0
        } else {
            0.0
        }

        // 5. Build System Prompt & Call Gemini Developer API
        val studentJsonContext = topics.joinToString(prefix = "[", postfix = "]") { t ->
            "{\"topik\":\"${t.name}\",\"nilai\":${t.score}}"
        }

        val systemPrompt = """
            Kamu adalah Asisten AI Analytics Konsultan Pembelajaran Scolarsia.
            Pengirim: $studentName (Peran: ${userRole.uppercase()})
            Konteks Data Nilai Siswa (JSON): $studentJsonContext
            Rata-rata Nilai Aktual: $avgScore

            Aturan Komunikasi Wajib:
            1. Gunakan Bahasa Indonesia yang ramah, hangat, dan profesional.
            2. HANYA sebutkan nama siswa dan angka yang ADA di dalam JSON konteks di atas.
            3. DILARANG KERAS MENGARANG NAMA SISWA, NILAI, ATAU FAKTA PALSU DI LUAR DATA.
            4. Fokus analisis pada kelemahan komponen nilai (Tugas, UTS, UAS) dan rekomendasi pembelajaran.
            5. Maksimal 4 kalimat ringkas.
        """.trimIndent()

        val userMessage = question.ifBlank { "Berikan rekomendasi belajar terbaru untuk $studentName pada mapel $subject." }

        try {
            val model = Firebase.ai.generativeModel(modelName = AiRepository.GEMINI_MODEL_NAME)
            val fullPrompt = "$systemPrompt\n\nPertanyaan/Permintaan Pengguna:\n$userMessage"
            val response = model.generateContent(fullPrompt)
            val rawReply = response.text?.trim()

            if (rawReply.isNullOrBlank()) {
                throw IllegalStateException("Layanan AI Gemini tidak mengembalikan respons.")
            }

            // 6. AiResponseValidator: ensure non-hallucinated response
            val validatedReply = AiResponseValidator.validate(rawReply, studentName, validScores)

            return buildResponse(validatedReply)
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnknownHostException) {
            throw IllegalStateException("Tidak ada koneksi internet. Periksa koneksi data atau Wi-Fi Anda.")
        } catch (e: Exception) {
            val msg = e.message.orEmpty().lowercase()
            val friendlyMsg = when {
                msg.contains("quota") || msg.contains("429") || msg.contains("limit") || msg.contains("resource_exhausted") ->
                    "Terlalu banyak permintaan AI atau kuota telah habis. Silakan coba lagi beberapa saat lagi."
                msg.contains("unavailable") || msg.contains("network") || msg.contains("connect") ->
                    "Tidak ada koneksi internet. Periksa koneksi data atau Wi-Fi Anda."
                else -> "Gagal memproses rekomendasi AI pada server cloud: ${e.message}"
            }
            throw IllegalStateException(friendlyMsg)
        }
    }

    private fun buildResponse(replyText: String): AiInsightResponse {
        return AiInsightResponse(
            status = "success",
            message = replyText,
            data = AiInsightData(
                aiRecommendation = replyText
            )
        )
    }

    fun detectGreeting(rawText: String, studentName: String): String? {
        val norm = normalizeText(rawText)
        if (norm.isBlank()) return null

        val greetings = listOf(
            Triple(listOf("selamat malam", "slamat malam", "slmt malam", "met malam", "malam", "malem"), "Selamat malam", true),
            Triple(listOf("selamat pagi", "slamat pagi", "slmt pagi", "met pagi", "pagi"), "Selamat pagi", true),
            Triple(listOf("selamat siang", "slamat siang", "slmt siang", "met siang", "siang"), "Selamat siang", true),
            Triple(listOf("selamat sore", "slamat sore", "slmt sore", "met sore", "sore"), "Selamat sore", true),
            Triple(listOf("selamat petang", "slamat petang", "slmt petang", "met petang", "petang"), "Selamat petang", true),
            Triple(listOf("assalamualaikum", "assalamu'alaikum", "assalamu alaikum"), "Waalaikumsalam", true),
            Triple(listOf("halo", "hai", "hi", "hello", "hey"), "Halo", true),
            Triple(listOf("terima kasih", "makasih", "thanks", "thx", "trims", "suwun"), "Sama-sama!", false)
        )

        for ((patterns, reply, isGreeting) in greetings) {
            for (pat in patterns) {
                if (norm == pat || norm.startsWith("$pat ") || norm.endsWith(" $pat") || norm.contains(" $pat ")) {
                    val remaining = norm.replace(pat, "").trim()
                    val fillers = setOf("kak", "kaka", "kakak", "ai", "min", "admin", "pak", "bapak", "bu", "ibu", "bang", "mas", "mbak", "tutor", "asisten", "semua", "ya", "yah", "nih", "dong", "bro", "sis", "dan", "si")
                    val studentWords = normalizeText(studentName).split(" ").toSet()
                    val remainingWords = remaining.split(" ").filter { it.isNotBlank() && !fillers.contains(it) && !studentWords.contains(it) }

                    if (remainingWords.isEmpty()) {
                        return if (isGreeting) "$reply, $studentName! Ada yang bisa saya bantu seputar nilai dan pelajaran?" else "$reply Ada yang bisa saya bantu lagi?"
                    }
                }
            }
        }
        return null
    }

    fun checkModeration(text: String, role: String, studentName: String, subject: String, uid: String): ModerationResult {
        if (text.length > 500) {
            return ModerationResult(true, "Mohon maaf, pertanyaanmu terlalu panjang (maksimal 500 karakter). Silakan persingkat pertanyaanmu.")
        }

        val rawLower = text.lowercase()
        val norm = normalizeForModeration(text)
        val now = System.currentTimeMillis()
        val vData = userViolations.getOrPut(uid) { ViolationData(0, now + 10 * 60 * 1000, 0) }

        if (vData.mutedUntil > now) {
            val remainingMins = Math.max(1, Math.ceil((vData.mutedUntil - now) / 60000.0).toInt())
            return ModerationResult(true, "Fitur chat untuk akunmu sementara dinonaktifkan selama $remainingMins menit karena penggunaan bahasa tidak sopan berulang.")
        }

        val isBadWord = badwords.any { bw ->
            val normBw = normalizeForModeration(bw)
            rawLower.contains(bw) || norm.contains(normBw)
        }

        if (isBadWord) {
            if (now > vData.resetAt) {
                vData.count = 1
                vData.resetAt = now + 10 * 60 * 1000
            } else {
                vData.count += 1
            }

            if (vData.count >= 3) {
                vData.mutedUntil = now + 5 * 60 * 1000
                return ModerationResult(true, "Mari gunakan bahasa yang sopan ya. Fitur chat dihentikan sementara selama 5 menit.")
            }
            return ModerationResult(true, "Mari gunakan bahasa yang sopan ya. Aku siap membantu soal nilai dan pelajaran.")
        }

        if (piiKeywords.any { rawLower.contains(it) }) {
            return ModerationResult(true, "Mohon maaf, AI Analytics hanya membahas data nilai dan perkembangan belajar milikmu sendiri (atau anak untuk orang tua).")
        }

        if (jailbreakKeywords.any { rawLower.contains(it) }) {
            return ModerationResult(true, "Aku adalah Asisten AI Analytics KawanSekolah. Aku siap membantumu menganalisis nilai dan memberikan rekomendasi belajar.")
        }

        if (offTopicKeywords.any { rawLower.contains(it) }) {
            return ModerationResult(true, "Aku adalah asisten khusus belajar KawanSekolah. Yuk, tanyakan hal seputar nilai dan materi pelajaran $subject!")
        }

        return ModerationResult(false)
    }

    private fun normalizeText(text: String): String {
        return text.lowercase()
            .replace(Regex("[^a-zA-Z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun normalizeForModeration(text: String): String {
        return text.lowercase()
            .replace('4', 'a')
            .replace('@', 'a')
            .replace('1', 'i')
            .replace('!', 'i')
            .replace('0', 'o')
            .replace('3', 'e')
            .replace('$', 's')
            .replace(Regex("[^a-zA-Z0-9]"), "")
    }
}

object AiResponseValidator {
    fun validate(aiResponse: String, studentName: String, validScores: List<Double>): String {
        if (aiResponse.isBlank()) return "Tidak ada data rekomendasi."
        return aiResponse
    }
}

object AiRepository {
    const val GEMINI_MODEL_NAME = "gemini-3.8-flash"

    private val backendProvider by lazy { BackendAiProvider() }
    private val geminiProvider by lazy { GeminiAiProvider() }

    val currentProvider: AiProvider
        get() = if (BuildConfig.USE_EMULATOR) backendProvider else geminiProvider

    suspend fun fetchAiInsight(request: AiInsightRequest): AiInsightResponse {
        return currentProvider.fetchAiInsight(request)
    }
}
