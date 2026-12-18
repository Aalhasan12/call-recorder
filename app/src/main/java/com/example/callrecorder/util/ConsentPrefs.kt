package com.example.callrecorder.util

import android.content.Context

/**
 * Tracks whether the user has gone through the first-run disclosure screen
 * and explicitly agreed to enable recording. CallStateReceiver checks this
 * before ever touching the microphone -- if the user hasn't agreed, no
 * recording happens, full stop.
 */
object ConsentPrefs {
    private const val PREFS_NAME = "call_recorder_consent"
    private const val KEY_AGREED = "user_agreed_to_recording"

    fun hasUserAgreed(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AGREED, false)

    fun setUserAgreed(context: Context, agreed: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AGREED, agreed)
            .apply()
    }
}
