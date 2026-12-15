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
import com.example.kawansekolah.domain.AiFailure
import com.example.kawansekolah.domain.AiFailureMapper
import com.example.kawansekolah.utils.NotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

data class AiChatUiState(
    val currentUser: User? = null,
    val students: List<User> = emptyList(),
    val selectedStudent: User? = null,
    val selectedStudentName: String = "",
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

        val initialName = if (userRole == UserRole.GURU) "Ahmad Budi" else userName
        val initialBotMsg = ChatMessage(
            id = 1,
            isUser = false,
            text = "Halo $userName! 👋 Saya Asisten AI Analytics Scolarsia.\nMode: ${userRole.label}.\n\nSilakan tanyakan hal seputar analisis nilai dan rekomendasi belajar!",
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

        viewModelScope.launch {
            try {
                val authUid = Firebase.auth.currentUser?.uid.orEmpty()
                val targetStudentId = studentName.ifBlank { authUid }

                val allScores = ScoreRepository.getScoresForStudent(targetStudentId)
                val isStudentOrParent = userRole == UserRole.SISWA || userRole == UserRole.ORANG_TUA

                val studentScores = if (isStudentOrParent) {
                    allScores.filter { it.dibagikan }
                } else {
                    allScores
                }

                if (isStudentOrParent && studentScores.isEmpty()) {
                    val notSharedMsg = "Nilai belum dibagikan oleh wali kelas"
                    val botMsg = ChatMessage(
                        id = _uiState.value.chatMessages.size + 1,
                        isUser = false,
                        text = notSharedMsg,
                        timestamp = "14:21"
                    )
                    _uiState.value = _uiState.value.copy(
                        chatMessages = _uiState.value.chatMessages + botMsg,
                        isLoadingAi = false,
                        waitingSeconds = 0
                    )
                    timerJob?.cancel()
                    return@launch
                }

                if (studentScores.isEmpty()) {
                    val noDataMsg = AiFailureMapper.message(AiFailure.NO_DATA)
                    val botMsg = ChatMessage(
                        id = _uiState.value.chatMessages.size + 1,
                        isUser = false,
                        text = noDataMsg,
                        timestamp = "14:21"
                    )
                    _uiState.value = _uiState.value.copy(
                        chatMessages = _uiState.value.chatMessages + botMsg,
                        isLoadingAi = false,
                        waitingSeconds = 0
                    )
                    timerJob?.cancel()
                    return@launch
                }

                val averageScore = studentScores.map { it.scoreValue }.average()
                val topicDtos = studentScores.map { s ->
                    TopicScoreDto(s.scoreType.replace("_", " "), s.scoreValue, 1.0)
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

                val responseText = withTimeout(60_000L) {
                    val res = AiRepository.fetchAiInsight(req)
                    val rec = res.data?.aiRecommendation
                    if (!rec.isNullOrBlank()) rec else res.message.ifBlank { AiFailureMapper.message(AiFailure.NO_DATA) }
                }

                val aiMsg = ChatMessage(
                    id = _uiState.value.chatMessages.size + 1,
                    isUser = false,
                    text = responseText,
                    timestamp = "14:21"
                )

                _uiState.value = _uiState.value.copy(
                    chatMessages = _uiState.value.chatMessages + aiMsg
                )

                val answeredTitle = "Jawaban AI Analytics 🤖"
                try {
                    onNewNotification(
                        NotificationItem(
                            id = aiNotifId,
                            title = answeredTitle,
                            message = responseText,
                            timestampMillis = System.currentTimeMillis(),
                            type = NotificationType.AI,
                            isRead = false
                        )
                    )
                } catch (_: Exception) {}

                try {
                    NotificationHelper.showSystemNotification(
                        context = context,
                        title = answeredTitle,
                        message = responseText,
                        notificationId = aiNotifId,
                        navigateTo = "ai"
                    )
                } catch (_: Exception) {}

            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val failure = AiFailureMapper.fromThrowable(e)
                val displayError = if (failure != AiFailure.UNKNOWN) {
                    AiFailureMapper.message(failure)
                } else if (!e.message.isNullOrBlank()) {
                    e.message!!
                } else {
                    AiFailureMapper.message(AiFailure.SERVER_ERROR)
                }

                val errorMsg = ChatMessage(
                    id = _uiState.value.chatMessages.size + 1,
                    isUser = false,
                    text = "⚠️ $displayError",
                    timestamp = "14:21"
                )
                _uiState.value = _uiState.value.copy(
                    chatMessages = _uiState.value.chatMessages + errorMsg,
                    lastFailedQuery = trimmedQuery
                )
            } finally {
                timerJob?.cancel()
                _uiState.value = _uiState.value.copy(isLoadingAi = false)
            }
        }
    }
}
