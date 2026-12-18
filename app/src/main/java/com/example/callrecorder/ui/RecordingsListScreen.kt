package com.example.callrecorder.ui

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.callrecorder.R
import com.example.callrecorder.data.Recording
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun RecordingsListScreen(viewModel: RecordingsViewModel) {
    val recordings by viewModel.visibleRecordings.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val context = LocalContext.current

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.recordings_title)) }) }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onSearchQueryChange,
                label = { Text(stringResource(R.string.search_hint)) },
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            )

            if (recordings.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_recordings),
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                LazyColumn {
                    items(recordings, key = { it.uri }) { recording ->
                        RecordingRow(
                            recording = recording,
                            onPlay = { playRecording(context, recording.uri) },
                            onShare = { shareRecording(context, recording.uri) },
                            onDelete = { viewModel.delete(recording) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingRow(
    recording: Recording,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(recording.phoneNumber, style = MaterialTheme.typography.titleMedium)
                Text(
                    dateFormat.format(Date(recording.timestampMillis)),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            IconButton(onClick = onPlay) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Play")
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Filled.Share, contentDescription = "Share")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete")
            }
        }
    }
}

private var currentPlayer: MediaPlayer? = null

/** Plays a MediaStore content:// URI (stops any previous playback first). */
private fun playRecording(context: android.content.Context, uriString: String) {
    currentPlayer?.release()
    val player = MediaPlayer()
    currentPlayer = player
    try {
        player.setDataSource(context, Uri.parse(uriString))
        player.setOnPreparedListener { it.start() }
        player.setOnCompletionListener { it.release(); if (currentPlayer === it) currentPlayer = null }
        player.setOnErrorListener { mp, _, _ -> mp.release(); if (currentPlayer === mp) currentPlayer = null; true }
        player.prepareAsync()
    } catch (e: Exception) {
        player.release()
        currentPlayer = null
    }
}

private fun shareRecording(context: android.content.Context, uriString: String) {
    val uri = Uri.parse(uriString)
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "audio/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, "Share recording"))
}
