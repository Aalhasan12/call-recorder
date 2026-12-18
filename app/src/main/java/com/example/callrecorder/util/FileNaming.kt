package com.example.callrecorder.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Builds a filesystem-safe, human-readable file name for a recording from
 * the counterparty's phone number plus a timestamp suffix, e.g.
 *
 *   +963XXXXXXXX_20261218_070000.m4a
 *
 * The timestamp suffix guarantees uniqueness even if the same number calls
 * twice in the same second, and avoids MediaStore silently renaming files
 * with "(1)", "(2)", etc.
 */
object FileNaming {

    private val timestampFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    /** Keeps digits and a single leading '+'; everything else becomes '_'. */
    fun sanitizePhoneNumber(rawNumber: String?): String {
        val number = rawNumber?.trim().orEmpty()
        if (number.isEmpty()) return "unknown"

        val hasLeadingPlus = number.startsWith("+")
        val digits = number.filter { it.isDigit() }
        if (digits.isEmpty()) return "unknown"

        return if (hasLeadingPlus) "+$digits" else digits
    }

    fun buildFileName(rawNumber: String?, whenMillis: Long = System.currentTimeMillis()): String {
        val safeNumber = sanitizePhoneNumber(rawNumber)
        val timestamp = timestampFormat.format(Date(whenMillis))
        return "${safeNumber}_${timestamp}.m4a"
    }
}
