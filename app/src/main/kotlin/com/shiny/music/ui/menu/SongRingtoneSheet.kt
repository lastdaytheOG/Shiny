package com.shiny.music.ui.menu

import android.content.ContentValues
import android.content.Context
import android.Manifest
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.content.ContextCompat
import com.shiny.music.export.AudioExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun SongRingtoneSheet(
    request: AudioExporter.Request,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf<File?>(null) }
    var duration by remember { mutableFloatStateOf(0f) }
    var start by remember { mutableFloatStateOf(0f) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var previewing by remember { mutableStateOf(false) }
    var pendingRingtone by remember { mutableStateOf<Uri?>(null) }
    val mediaPlayer = remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopPreview() {
        mediaPlayer.value?.runCatching { stop() }
        mediaPlayer.value?.release()
        mediaPlayer.value = null
        previewing = false
    }

    fun applyRingtone(uri: Uri) {
        runCatching { RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, uri) }
            .onSuccess {
                android.widget.Toast.makeText(context, "Ringtone set", android.widget.Toast.LENGTH_SHORT).show()
                onDone()
            }
            .onFailure { error = "Shiny couldn't set the ringtone. Try again in system settings." }
    }

    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val uri = pendingRingtone
        if (uri != null && Settings.System.canWrite(context)) applyRingtone(uri)
        else error = "Allow Shiny to change system settings to set the ringtone."
    }

    val saveClip: () -> Unit = {
        val file = source
        if (file != null) {
            stopPreview()
            saving = true
            scope.launch {
                runCatching { saveRingtoneClip(context, AudioExporter.makeRingtoneClip(file, start), request.title) }
                    .onSuccess { uri ->
                        pendingRingtone = uri
                        if (Settings.System.canWrite(context)) applyRingtone(uri)
                        else settingsLauncher.launch(android.content.Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                            data = "package:${context.packageName}".toUri()
                        })
                    }
                    .onFailure { error = it.message ?: "The ringtone couldn't be saved." }
                saving = false
            }
        }
    }
    val storagePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) saveClip() else error = "Storage permission is needed to save the ringtone."
    }

    LaunchedEffect(request.songId) {
        loading = true
        error = null
        runCatching {
            val file = AudioExporter.prepareRingtoneSource(context, request)
            val seconds = withContext(Dispatchers.IO) {
                MediaMetadataRetriever().use { retriever ->
                    retriever.setDataSource(file.absolutePath)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toFloat()?.div(1000f) ?: 0f
                }
            }
            file to seconds
        }.onSuccess { (file, seconds) ->
            source = file
            duration = seconds
            if (seconds < 15f) error = "This song is shorter than 15 seconds."
        }.onFailure { error = it.message ?: "This song couldn't be prepared." }
        loading = false
    }

    DisposableEffect(Unit) { onDispose { stopPreview() } }

    AlertDialog(
        onDismissRequest = { stopPreview(); onDone() },
        title = { Text("Set as ringtone") },
        text = {
            Column {
                Text(request.title, maxLines = 1)
                Spacer(Modifier.height(10.dp))
                when {
                    loading || saving -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator()
                            Text(if (saving) "Creating your 15-second ringtone…" else "Preparing song…")
                        }
                    }
                    error != null -> Text(error!!)
                    else -> {
                        val maxStart = (duration - 15f).coerceAtLeast(0f)
                        Text("Choose the start time · ${clock(start)}–${clock(start + 15f)}")
                        Slider(value = start, onValueChange = { start = it }, valueRange = 0f..maxStart)
                        OutlinedButton(
                            onClick = {
                                val file = source ?: return@OutlinedButton
                                if (previewing) {
                                    stopPreview()
                                } else {
                                    stopPreview()
                                    runCatching {
                                        MediaPlayer().apply {
                                            setDataSource(file.absolutePath)
                                            setOnPreparedListener { player ->
                                                player.seekTo((start * 1000).toInt())
                                                player.start()
                                                previewing = true
                                                scope.launch { delay(15_000); stopPreview() }
                                            }
                                            setOnCompletionListener { stopPreview() }
                                            prepareAsync()
                                        }
                                    }.onSuccess { mediaPlayer.value = it }
                                        .onFailure { error = "Preview isn't available for this song." }
                                }
                            },
                        ) { Text(if (previewing) "Stop preview" else "Preview 15 seconds") }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !loading && !saving && error == null && duration >= 15f,
                onClick = {
                    if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    } else saveClip()
                },
            ) { Text("Set ringtone") }
        },
        dismissButton = { OutlinedButton(onClick = { stopPreview(); onDone() }) { Text("Cancel") } },
    )
}

private suspend fun saveRingtoneClip(context: Context, clip: File, title: String): Uri = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val safeTitle = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(80).ifBlank { "Ringtone" }
    val values = ContentValues().apply {
        put(MediaStore.Audio.Media.DISPLAY_NAME, "$safeTitle ringtone.mp3")
        put(MediaStore.Audio.Media.TITLE, safeTitle)
        put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
        put(MediaStore.Audio.Media.IS_RINGTONE, true)
        put(MediaStore.Audio.Media.IS_MUSIC, false)
        if (Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_RINGTONES)
        } else {
            val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RINGTONES), "")
                .apply { mkdirs() }
            put(MediaStore.Audio.Media.DATA, File(folder, "$safeTitle ringtone.mp3").absolutePath)
        }
    }
    val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
        ?: error("Ringtone storage isn't available.")
    try {
        if (Build.VERSION.SDK_INT < 29) {
            val path = resolver.query(uri, arrayOf(MediaStore.Audio.Media.DATA), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: error("Ringtone storage couldn't be opened.")
            clip.copyTo(File(path), overwrite = true)
            android.media.MediaScannerConnection.scanFile(context, arrayOf(path), arrayOf("audio/mpeg"), null)
        } else {
            resolver.openOutputStream(uri)?.use { output -> clip.inputStream().use { it.copyTo(output) } }
                ?: error("Ringtone storage couldn't be opened.")
        }
        uri
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        throw e
    }
}

private fun clock(seconds: Float): String {
    val value = seconds.toInt().coerceAtLeast(0)
    return "%d:%02d".format(value / 60, value % 60)
}
