package com.example.kawansekolah.domain

import com.example.kawansekolah.data.model.UserRole

object SessionRestorePolicy {
    fun canKeepSessionOnFailure(
        isLoggedInPrefs: Boolean,
        storedUid: String?,
        currentUid: String,
        storedViewRole: UserRole,
        allowedRoles: List<UserRole>
    ): Boolean {
        if (!isLoggedInPrefs) return false
        if (storedUid.isNullOrBlank() || storedUid != currentUid) return false
        return storedViewRole in allowedRoles
    }
}
