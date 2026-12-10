package com.example.kawansekolah.domain

object LoginGuard {
    fun isLoginAllowed(
        loginSubmitted: Boolean,
        firebaseUid: String?,
        profileUid: String,
        selectedRole: String,
        verifiedRoles: List<String>
    ): Boolean {
        if (!loginSubmitted) return false
        if (firebaseUid.isNullOrBlank() || firebaseUid != profileUid) return false
        val selected = selectedRole.trim().uppercase()
        return verifiedRoles.any { it.trim().uppercase() == selected }
    }
}
