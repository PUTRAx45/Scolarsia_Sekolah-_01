package com.example.kawansekolah.utils

import android.content.Context
import android.content.SharedPreferences

class NotificationPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREF_NAME = "scolarsia_notif_prefs"
        private const val KEY_NOTIF_NILAI = "notif_nilai_enabled"
        private const val KEY_INSIGHT_AI = "insight_ai_enabled"
        private const val KEY_PENGINGAT = "pengingat_enabled"
    }

    fun isNotifNilaiEnabled(): Boolean {
        return prefs.getBoolean(KEY_NOTIF_NILAI, true)
    }

    fun setNotifNilaiEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIF_NILAI, enabled).apply()
    }

    fun isInsightAiEnabled(): Boolean {
        return prefs.getBoolean(KEY_INSIGHT_AI, true)
    }

    fun setInsightAiEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INSIGHT_AI, enabled).apply()
    }

    fun isPengingatEnabled(): Boolean {
        return prefs.getBoolean(KEY_PENGINGAT, false)
    }

    fun setPengingatEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PENGINGAT, enabled).apply()
    }
}
