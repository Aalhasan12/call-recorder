package com.example.callrecorder.storage

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.example.callrecorder.data.Recording

/**
 * Reads recordings back out of MediaStore. No custom database is needed --
 * MediaStore already indexes everything AudioRecorder wrote, which keeps
 * this app's storage layer thin and automatically SAF/MediaStore-compliant.
 */
class RecordingRepository(private val context: Context) {

    fun loadAll(): List<Recording> {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.RELATIVE_PATH
        )
        val selection = "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("Music/CallRecorder%")
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        val results = mutableListOf<Recording>()
        context.contentResolver.query(collection, projection, selection, selectionArgs, sortOrder)
            ?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri: Uri = ContentUris.withAppendedId(collection, id)
                    val displayName = cursor.getString(nameCol) ?: continue
                    val phoneNumber = displayName.substringBefore('_')

                    results += Recording(
                        uri = uri.toString(),
                        displayName = displayName,
                        phoneNumber = phoneNumber,
                        timestampMillis = cursor.getLong(dateCol) * 1000L,
                        durationMillis = cursor.getLong(durationCol),
                        sizeBytes = cursor.getLong(sizeCol)
                    )
                }
            }
        return results
    }

    fun delete(recording: Recording): Boolean {
        val uri = Uri.parse(recording.uri)
        return context.contentResolver.delete(uri, null, null) > 0
    }
}
