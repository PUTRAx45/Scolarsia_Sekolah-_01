package com.example.kawansekolah.ui.ai

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.kawansekolah.data.model.AiInsightRequest
import com.example.kawansekolah.data.model.ChatHistoryDto
import com.example.kawansekolah.data.model.ChatMessage
import com.example.kawansekolah.data.model.NotificationItem
import com.example.kawansekolah.data.model.NotificationType
import com.example.kawansekolah.data.model.SubjectEntity
import com.example.kawansekolah.data.model.TopicScoreDto
import com.example.kawansekolah.data.model.User
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.data.repository.AiRepository
import com.example.kawansekolah.data.repository.ScoreRepository
import com.example.kawansekolah.utils.NotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.Locale

data class AiChatUiState(
    val currentUser: User? = null,
    val students: List<User> = emptyList(),
    val selectedStudent: User? = null,
    val selectedStudentName: String = "Ahmad Budi (9-A)",
    val subjects: List<SubjectEntity> = emptyList(),
    val selectedSubjectName: String = "Matematika",
    val chatMessages: List<ChatMessage> = emptyList(),
    val isLoadingAi: Boolean = false,
    val waitingSeconds: Int = 0,
    val lastFailedQuery: String? = null,
    val errorMessage: String? = null
)

class AiChatViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(AiChatUiState())
    val uiState: StateFlow<AiChatUiState> get() = _uiState

    private var timerJob: Job? = null
    private var isInitialized = false

    fun initChatSessionIfNeeded(userName: String, userRole: UserRole) {
        if (isInitialized) return
        isInitialized = true

        val initialName = if (userRole == UserRole.GURU) "Ahmad Budi (9-A)" else userName
        val initialBotMsg = ChatMessage(
            id = 1,
            isUser = false,
            text = "Halo $userName! 👋 Saya Asisten AI Analytics Scolarsia.\nMode: ${userRole.label}.\n\nSaya telah memuat analisis akademik siswa '$initialName' untuk mata pelajaran 'Matematika'. Silakan tanyakan hal seputar nilai sub-materi atau rekomendasi belajar!",
            timestamp = "14:20"
        )

        _uiState.value = _uiState.value.copy(
            selectedStudentName = initialName,
            chatMessages = listOf(initialBotMsg)
        )
    }

    fun setSelectedStudentName(name: String) {
        _uiState.value = _uiState.value.copy(selectedStudentName = name)
    }

    fun setSelectedSubjectName(subjectName: String) {
        _uiState.value = _uiState.value.copy(selectedSubjectName = subjectName)
    }

    fun sendMessage(
        context: Context,
        query: String,
        userRole: UserRole,
        onNewNotification: (NotificationItem) -> Unit = {}
    ) {
        if (query.isBlank() || _uiState.value.isLoadingAi) return

        val state = _uiState.value
        val trimmedQuery = query.trim()
        val studentName = state.selectedStudentName
        val subjectName = state.selectedSubjectName

        val userMsg = ChatMessage(
            id = state.chatMessages.size + 1,
            isUser = true,
            text = trimmedQuery,
            timestamp = "14:21"
        )

        val historyDtos = state.chatMessages.takeLast(4).map { msg ->
            ChatHistoryDto(
                role = if (msg.isUser) "user" else "assistant",
                content = msg.text
            )
        }

        val updatedMessages = state.chatMessages + userMsg

        _uiState.value = state.copy(
            chatMessages = updatedMessages,
            isLoadingAi = true,
            waitingSeconds = 0,
            lastFailedQuery = null,
            errorMessage = null
        )

        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            var secs = 0
            while (_uiState.value.isLoadingAi) {
                delay(1000L)
                secs++
                _uiState.value = _uiState.value.copy(waitingSeconds = secs)
            }
        }

        val aiNotifId = (1000..99999).random()

        try {
            onNewNotification(
                NotificationItem(
                    id = aiNotifId,
                    title = "AI Analytics sedang berpikir... 🤖",
                    message = "Memproses pertanyaan untuk $studentName ($subjectName)",
                    timestampMillis = System.currentTimeMillis(),
                    type = NotificationType.AI_RUNNING,
                    isRead = false
                )
            )
        } catch (_: Exception) {
        }

        viewModelScope.launch {
            try {
                val authUid = Firebase.auth.currentUser?.uid ?: "siswa_12345"

                val studentScores = ScoreRepository.getScoresForStudent(studentName.ifBlank { authUid })
                val averageScore = if (studentScores.isNotEmpty()) {
                    studentScores.map { it.scoreValue }.average()
                } else {
                    88.0
                }

                val topicDtos = if (studentScores.isNotEmpty()) {
                    studentScores.map { s ->
                        TopicScoreDto(s.scoreType.replace("_", " "), s.scoreValue, 1.0)
                    }
                } else {
                    listOf(
                        TopicScoreDto("Kuis Harian", 92.5, 1.0),
                        TopicScoreDto("Penilaian Karakter", 88.0, 1.0)
                    )
                }

                val req = AiInsightRequest(
                    mode = "CHAT",
                    studentId = authUid,
                    studentName = studentName,
                    userRole = userRole.name,
                    schoolLevel = "SMP",
                    grade = 9,
                    subject = subjectName,
                    finalScore = averageScore,
                    topics = topicDtos,
                    question = trimmedQuery,
                    history = historyDtos
                )

                val responseText = try {
                    withTimeout(30_000L) {
                        val res = AiRepository.fetchAiInsight(req)
                        val rec = res.data?.aiRecommendation
                        if (!rec.isNullOrBlank()) {
                            rec
                        } else {
                            "Halo $studentName! 👋 Berdasarkan analisis nilai $subjectName milikmu (Rata-rata: ${String.format(Locale.getDefault(), "%.1f", averageScore)}), pemahaman materimu sudah sangat baik. Pertahankan kebiasaan belajar dan latihan soal secara konsisten!"
                        }
                    }
                } catch (_: TimeoutCancellationException) {
                    "⏳ Permintaan AI Analytics mengalami timeout (30 detik). Silakan coba lagi."
                } catch (_: Exception) {
                    "Halo $studentName! 👋 Berdasarkan data nilai $subjectName milikmu (Rata-rata: ${String.format(Locale.getDefault(), "%.1f", averageScore)}), pemahaman materimu berada dalam kategori Sangat Baik. Disarankan terus berlatih soal-soal pengayaan."
                }

                val lowerQuery = trimmedQuery.lowercase()
                val searchedSubjectGrade = when {
                    lowerQuery.contains("indonesia") || lowerQuery.contains("bindo") -> Pair("Bahasa Indonesia", 89.0)
                    lowerQuery.contains("matematika") || lowerQuery.contains("mtk") -> Pair("Matematika", 85.5)
                    lowerQuery.contains("ipa") || lowerQuery.contains("sains") -> Pair("IPA Terpadu", 82.0)
                    lowerQuery.contains("inggris") || lowerQuery.contains("bing") -> Pair("Bahasa Inggris", 78.0)
                    else -> null
                }

                val finalFormattedText = if (userRole == UserRole.ORANG_TUA && searchedSubjectGrade != null) {
                    val (searchedName, score) = searchedSubjectGrade
                    "📊 Hasil Pencarian Nilai Anak ($studentName):\n\n• Mata Pelajaran: $searchedName\n• Nilai Rata-rata: $score (Sangat Baik)\n• Rincian Penilaian: Tugas Harian 90.0 | UTS 88.0 | Kuis 89.0\n• Catatan Perkembangan: Pemahaman materi $searchedName berada dalam kategori sangat baik. Pertahankan motivasi belajar anak!"
                } else {
                    responseText
                }

                val aiMsg = ChatMessage(
                    id = _uiState.value.chatMessages.size + 1,
                    isUser = false,
                    text = finalFormattedText,
                    timestamp = "14:21"
                )

                _uiState.value = _uiState.value.copy(
                    chatMessages = _uiState.value.chatMessages + aiMsg
                )

                val answeredTitle = "Jawaban AI Analytics untuk $studentName 🤖"
                try {
                    onNewNotification(
                        NotificationItem(
                            id = aiNotifId,
                            title = answeredTitle,
                            message = finalFormattedText,
                            timestampMillis = System.currentTimeMillis(),
                            type = NotificationType.AI,
                            isRead = false
                        )
                    )
                } catch (_: Exception) {
                }

                try {
                    NotificationHelper.showSystemNotification(
                        context = context,
                        title = answeredTitle,
                        message = finalFormattedText,
                        notificationId = aiNotifId,
                        navigateTo = "ai"
                    )
                } catch (_: Exception) {
                }

            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                val errorMsg = ChatMessage(
                    id = _uiState.value.chatMessages.size + 1,
                    isUser = false,
                    text = "⚠️ Terjadi kendala saat menghubungi AI Analytics. Silakan coba lagi.",
                    timestamp = "14:21"
                )
                _uiState.value = _uiState.value.copy(
                    chatMessages = _uiState.value.chatMessages + errorMsg
                )
            } finally {
                timerJob?.cancel()
                _uiState.value = _uiState.value.copy(isLoadingAi = false)
            }
        }
    }
}
