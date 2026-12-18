package com.example.callrecorder.call

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.callrecorder.R
import kotlin.concurrent.thread

/**
 * Foreground service that owns the whole lifecycle of a single call
 * recording: play the disclosure tone, start capture, show a visible
 * notification for as long as it runs, and finalize/discard the file when
 * the call ends.
 *
 * Deliberately NOT silent: the notification is required by Android for any
 * foreground service using the microphone, and here it doubles as the
 * visible "you are being recorded" signal described in the consent screen.
 */
class CallRecordingService : Service() {

    private lateinit var audioRecorder: AudioRecorder
    private var isRecording = false

    override fun onCreate() {
        super.onCreate()
        audioRecorder = AudioRecorder(applicationContext)
        createNotificationChannelIfNeeded()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStart(intent)
            ACTION_STOP -> handleStop()
        }
        return START_NOT_STICKY
    }

    private fun handleStart(intent: Intent) {
        if (isRecording) return
        val phoneNumber = intent.getStringExtra(EXTRA_PHONE_NUMBER)

        startForeground(NOTIFICATION_ID, buildNotification())

        // Tone + MediaRecorder setup touch audio hardware and can block
        // briefly; keep them off the main thread.
        thread(name = "call-recorder-start") {
            TonePlayer.playDisclosureTone()
            try {
                audioRecorder.start(phoneNumber)
                isRecording = true
            } catch (e: Exception) {
                // Audio source unavailable (locked-down ROM, another app
                // holding the mic, etc). Nothing to clean up on disk since
                // AudioRecorder.start() throws before any bytes are written
                // in that case; just stop the foreground service.
                stopSelf()
            }
        }
    }

    private fun handleStop() {
        if (!isRecording) {
            stopForegroundCompat()
            stopSelf()
            return
        }
        thread(name = "call-recorder-stop") {
            audioRecorder.stop()
            audioRecorder.finalizeMediaStoreEntry()
            isRecording = false
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notif_recording_title))
            .setContentText(getString(R.string.notif_recording_text))
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            // No sound/vibration for the *notification itself* -- the
            // disclosure tone already covers the "make noise so people
            // know" requirement, so we don't need the notification to
            // also buzz/ring on top of it every time it updates.
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private fun createNotificationChannelIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW // visible, but no sound of its own
        )
        manager.createNotificationChannel(channel)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.example.callrecorder.action.START"
        const val ACTION_STOP = "com.example.callrecorder.action.STOP"
        const val EXTRA_PHONE_NUMBER = "extra_phone_number"
        const val EXTRA_DIRECTION = "extra_direction"

        private const val CHANNEL_ID = "call_recording_channel"
        private const val NOTIFICATION_ID = 42
    }
}
