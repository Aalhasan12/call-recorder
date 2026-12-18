package com.example.callrecorder.call

import android.media.AudioManager
import android.media.ToneGenerator

/**
 * Plays a short, clearly audible tone right before recording starts, so
 * everyone on the line is notified. This is the opposite of a "silent
 * operation" design on purpose: the tone IS the disclosure mechanism.
 *
 * Uses STREAM_VOICE_CALL so the tone is mixed into the call audio itself
 * (where the OEM/ROM allows it) rather than just played locally -- on
 * stock AOSP-restricted devices it may only be audible on the device's own
 * earpiece/speaker, which still satisfies "visible/audible to the user
 * operating the app" but may not reach the other party; see the
 * architecture notes in the README for which environments support each
 * case.
 */
object TonePlayer {

    /** Blocks for the tone's duration; call this from a background thread. */
    fun playDisclosureTone() {
        val toneGenerator = ToneGenerator(AudioManager.STREAM_VOICE_CALL, ToneGenerator.MAX_VOLUME)
        try {
            toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, DURATION_MS)
            Thread.sleep(DURATION_MS.toLong())
        } finally {
            toneGenerator.release()
        }
    }

    private const val DURATION_MS = 500
}
