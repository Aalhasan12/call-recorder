package com.example.callrecorder.data

/**
 * One saved call recording, as exposed to the UI layer.
 *
 * [uri] points at the MediaStore entry (content://...), so playback/share
 * work through the standard MediaStore/SAF APIs without needing raw file
 * paths or extra storage permissions.
 */
data class Recording(
    val uri: String,
    val displayName: String,
    val phoneNumber: String,
    val timestampMillis: Long,
    val durationMillis: Long,
    val sizeBytes: Long
)
