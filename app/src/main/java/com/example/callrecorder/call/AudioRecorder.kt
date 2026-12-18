package com.example.callrecorder.call

import android.content.ContentValues
import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.example.callrecorder.util.FileNaming
import java.io.IOException

/**
 * Thin wrapper around [MediaRecorder] that writes straight into a
 * MediaStore-managed file (no broad storage permissions needed, works the
 * same on Android 10+ scoped storage).
 *
 * IMPORTANT -- audio source availability:
 * [MediaRecorder.AudioSource.VOICE_CALL] captures both sides of a call, but
 * since Android 10 it is restricted to privileged/system apps on stock
 * AOSP; a regular app requesting it on a Pixel/AOSP-based ROM will get
 * silence or a security exception. Many OEM ROMs (various MIUI/ColorOS/
 * custom builds, older devices, and some carriers' builds) still allow it
 * for a normal app holding RECORD_AUDIO. This class tries VOICE_CALL first
 * and falls back to MIC (which reliably captures only your own side) so the
 * app still produces a usable recording everywhere, instead of failing
 * outright. See the README's "Android 10-16 restrictions" section.
 */
class AudioRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputUri: Uri? = null
    var startTimeMillis: Long = 0L
        private set

    fun start(phoneNumber: String?): Uri {
        val fileName = FileNaming.buildFileName(phoneNumber)
        val uri = createMediaStoreEntry(fileName)
        outputUri = uri

        // VOICE_CALL (both sides) only works on some OEM ROMs; if it fails,
        // fall back to VOICE_COMMUNICATION and finally MIC (own side only).
        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_CALL,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.MIC
        )
        var lastError: Exception? = null
        for (source in sources) {
            try {
                startWithSource(uri, source)
                startTimeMillis = System.currentTimeMillis()
                return uri
            } catch (e: Exception) {
                lastError = e
                try { recorder?.release() } catch (_: Exception) {}
                recorder = null
            }
        }
        discardMediaStoreEntry()
        throw IOException("No audio source could be started", lastError)
    }

    private fun startWithSource(uri: Uri, source: Int) {
        val pfd = context.contentResolver.openFileDescriptor(uri, "w")
            ?: throw IOException("Could not open output file descriptor")
        pfd.use { descriptor ->
            val mediaRecorder = newMediaRecorderInstance()
            recorder = mediaRecorder
            mediaRecorder.apply {
                setAudioSource(source)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(128_000)
                setAudioSamplingRate(44_100)
                setOutputFile(descriptor.fileDescriptor)
                prepare()
                start()
            }
        }
    }

    fun stop() {
        try {
            recorder?.stop()
        } catch (_: RuntimeException) {
            // stop() throws if start() never actually began recording
            // (e.g. call dropped instantly); the MediaStore row is cleaned
            // up by the service in that case.
        } finally {
            recorder?.release()
            recorder = null
        }
    }

    private fun newMediaRecorderInstance(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

    private fun createMediaStoreEntry(fileName: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/CallRecorder")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("MediaStore rejected the new recording entry")
        return uri
    }

    /** Call after [stop] succeeds to make the file visible to other apps. */
    fun finalizeMediaStoreEntry() {
        val uri = outputUri ?: return
        val values = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
        context.contentResolver.update(uri, values, null, null)
    }

    /** Call if recording failed, to remove the half-written MediaStore row. */
    fun discardMediaStoreEntry() {
        val uri = outputUri ?: return
        context.contentResolver.delete(uri, null, null)
    }
}
