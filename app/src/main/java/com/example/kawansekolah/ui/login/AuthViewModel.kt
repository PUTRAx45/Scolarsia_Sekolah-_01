package com.example.kawansekolah.ui.login

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.kawansekolah.data.model.User
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.data.repository.AuthRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed class AuthUiState {
    object Idle : AuthUiState()
    object Loading : AuthUiState()
    data class Success(val user: User) : AuthUiState()
    data class Error(val message: String) : AuthUiState()
}

class AuthViewModel : ViewModel() {

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.Idle)
    val uiState: StateFlow<AuthUiState> get() = _uiState

    private val errorHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("AuthViewModel", "Unhandled exception in coroutine: ${throwable.message}", throwable)
        _uiState.value = AuthUiState.Error(throwable.message ?: "Terjadi kendala koneksi atau server.")
    }

    fun login(
        identifier: String,
        pass: String,
        expectedRole: UserRole = UserRole.SISWA,
        context: Context? = null
    ) {
        viewModelScope.launch(errorHandler) {
            _uiState.value = AuthUiState.Loading
            try {
                val user = AuthRepository.loginWithEmailOrNis(identifier, pass, expectedRole, context)
                _uiState.value = AuthUiState.Success(user)
            } catch (e: Exception) {
                _uiState.value = AuthUiState.Error(e.message ?: "Gagal masuk. Periksa kembali akun Anda.")
            }
        }
    }

    fun createStudentAccount(
        context: Context,
        name: String,
        nis: String,
        pass: String,
        schoolLevel: String,
        grade: Int,
        className: String,
        onSuccess: (User) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch(errorHandler) {
            try {
                val student = AuthRepository.createStudentAccount(context, name, nis, pass, schoolLevel, grade, className)
                onSuccess(student)
            } catch (e: Exception) {
                onError(e.message ?: "Gagal membuat akun Siswa")
            }
        }
    }

    fun createParentAccount(
        context: Context,
        name: String,
        email: String,
        pass: String,
        linkedStudentIds: List<String>,
        onSuccess: (User) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch(errorHandler) {
            try {
                val parent = AuthRepository.createParentAccount(context, name, email, pass, linkedStudentIds)
                onSuccess(parent)
            } catch (e: Exception) {
                onError(e.message ?: "Gagal membuat akun Orang Tua")
            }
        }
    }

    fun resetState() {
        _uiState.value = AuthUiState.Idle
    }
}
