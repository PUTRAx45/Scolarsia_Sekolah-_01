package com.example.kawansekolah.utils

class SessionRecoveryManager(
    private var isLoggedIn: Boolean = false,
    private var recoveryCount: Int = 0
) {
    fun onLoginSuccess() {
        isLoggedIn = true
        recoveryCount = 0
    }

    fun onManualLogout() {
        isLoggedIn = false
        recoveryCount = 0
    }

    fun canAutoRestoreSession(): Boolean {
        if (!isLoggedIn) return false
        if (recoveryCount >= 2) {
            isLoggedIn = false
            return false
        }
        return true
    }

    fun onSessionRestored() {
        if (canAutoRestoreSession()) {
            recoveryCount++
        }
    }

    fun getRecoveryCount(): Int = recoveryCount
    fun isSessionActive(): Boolean = isLoggedIn
}
