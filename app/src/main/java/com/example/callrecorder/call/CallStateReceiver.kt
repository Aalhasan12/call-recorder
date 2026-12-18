package com.example.callrecorder.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.callrecorder.util.ConsentPrefs

/**
 * Listens for call-state broadcasts and the outgoing-call-number broadcast,
 * and starts/stops [CallRecordingService] accordingly.
 *
 * Does NOT touch the microphone itself -- it only decides *when* to record,
 * based on call state, and only if the user has already completed the
 * first-run consent screen (see [ConsentPrefs]).
 */
class CallStateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (!ConsentPrefs.hasUserAgreed(context)) {
            // User hasn't agreed to recording yet -- do nothing at all.
            return
        }

        when (intent.action) {
            Intent.ACTION_NEW_OUTGOING_CALL -> {
                // Deprecated on API 29+ but still delivered on many OEM ROMs;
                // gives us the dialed number a little earlier than CallLog does.
                val dialedNumber = intent.getStringExtra(Intent.EXTRA_PHONE_NUMBER)
                CallSessionState.pendingOutgoingNumber = dialedNumber
            }

            TelephonyManager.ACTION_PHONE_STATE_CHANGED -> {
                val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
                val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

                when (state) {
                    TelephonyManager.EXTRA_STATE_RINGING -> {
                        CallSessionState.direction = CallDirection.INCOMING
                        CallSessionState.counterpartyNumber = incomingNumber
                    }

                    TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                        // Call connected. If we didn't see RINGING first, this is
                        // an outgoing call -- use the number captured above, or
                        // fall back to the most recent CallLog entry inside the
                        // service if that's empty (e.g. on API 29+ where
                        // NEW_OUTGOING_CALL may be restricted).
                        if (CallSessionState.direction != CallDirection.INCOMING) {
                            CallSessionState.direction = CallDirection.OUTGOING
                            CallSessionState.counterpartyNumber =
                                CallSessionState.pendingOutgoingNumber
                        }
                        startRecording(context)
                    }

                    TelephonyManager.EXTRA_STATE_IDLE -> {
                        stopRecording(context)
                        CallSessionState.reset()
                    }
                }
            }
        }
    }

    private fun startRecording(context: Context) {
        val serviceIntent = Intent(context, CallRecordingService::class.java).apply {
            action = CallRecordingService.ACTION_START
            putExtra(CallRecordingService.EXTRA_PHONE_NUMBER, CallSessionState.counterpartyNumber)
            putExtra(CallRecordingService.EXTRA_DIRECTION, CallSessionState.direction.name)
        }
        ContextCompat.startForegroundService(context, serviceIntent)
    }

    private fun stopRecording(context: Context) {
        val serviceIntent = Intent(context, CallRecordingService::class.java).apply {
            action = CallRecordingService.ACTION_STOP
        }
        context.startService(serviceIntent)
    }
}

enum class CallDirection { INCOMING, OUTGOING, UNKNOWN }

/** Tiny in-memory scratchpad shared between broadcasts of the same call. */
object CallSessionState {
    var direction: CallDirection = CallDirection.UNKNOWN
    var counterpartyNumber: String? = null
    var pendingOutgoingNumber: String? = null

    fun reset() {
        direction = CallDirection.UNKNOWN
        counterpartyNumber = null
        pendingOutgoingNumber = null
    }
}
