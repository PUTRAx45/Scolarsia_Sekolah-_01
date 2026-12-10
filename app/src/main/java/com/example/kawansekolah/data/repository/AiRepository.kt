package com.example.kawansekolah.data.repository

import android.util.Log
import com.example.kawansekolah.BuildConfig
import com.example.kawansekolah.data.model.AiInsightRequest
import com.example.kawansekolah.data.model.AiInsightResponse
import com.example.kawansekolah.data.network.ApiService
import com.example.kawansekolah.domain.AiFailure
import com.example.kawansekolah.domain.AiFailureMapper
import com.example.kawansekolah.utils.DevHost
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import retrofit2.HttpException
import kotlin.system.measureTimeMillis

object AiRepository {

    private val apiService: ApiService by lazy { ApiService.create() }

    suspend fun fetchAiInsight(request: AiInsightRequest): AiInsightResponse {
        if (!BuildConfig.USE_EMULATOR && DevHost.isPlaceholderBaseUrl()) {
            throw IllegalStateException("Fitur AI memerlukan URL Backend Online. Silakan isi URL server backend Anda di 'app/build.gradle.kts'.")
        }

        val startTime = System.currentTimeMillis()
        var httpCode = 200
        val targetUrl = DevHost.getBackendBaseUrl().trimEnd('/') + "/api/v1/ai-analytics/insight"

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
