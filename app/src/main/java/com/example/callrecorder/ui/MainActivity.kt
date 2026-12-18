package com.example.callrecorder.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.core.content.ContextCompat
import com.example.callrecorder.util.ConsentPrefs

/**
 * Single-activity host. Flow:
 *   1. If the user hasn't accepted the disclosure screen yet -> show it.
 *   2. On accept -> request the runtime permissions the recorder needs.
 *   3. Otherwise -> show the recordings list.
 *
 * The call-recording receiver/service run independently of this activity
 * (that's the point -- recording must work without the UI open), but they
 * refuse to do anything until step 1 has happened at least once.
 */
class MainActivity : ComponentActivity() {

    private val viewModel: RecordingsViewModel by viewModels()

    private val requiredPermissions: Array<String>
        get() = buildList {
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.READ_CALL_LOG)
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val permissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { /* results observed via hasAllPermissions() on next recompose/resume */ }

        setContent {
            MaterialTheme {
                var hasAgreed by remember { mutableStateOf(ConsentPrefs.hasUserAgreed(this)) }

                if (hasAgreed) {
                    RecordingsListScreen(viewModel = viewModel)
                } else {
                    ConsentScreen(
                        onAccept = {
                            ConsentPrefs.setUserAgreed(this, true)
                            hasAgreed = true
                            permissionLauncher.launch(requiredPermissions)
                        },
                        onDecline = {
                            // Explicitly do nothing: no recording happens
                            // until the user comes back and accepts.
                            finish()
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    private fun hasAllPermissions(): Boolean =
        requiredPermissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
}
