package com.shiny.music.ui.liquid.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.shiny.music.R
import com.shiny.music.ui.liquid.LiquidAlert
import com.shiny.music.viewmodels.BackupRestoreViewModel
import com.shiny.music.viewmodels.BackupRestoreViewModel.RestoreResult
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
fun BackupScreen(navController: NavController, viewModel: BackupRestoreViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var refused by remember { mutableStateOf<String?>(null) }
    var other by remember { mutableStateOf<Uri?>(null) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch {
            busy = "Backing up…"
            viewModel.backup(context, uri)
            busy = null
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked = it }

    SettingsPage(title = stringResource(R.string.backup_restore), navController = navController) {
        item(key = "backup") {
            SettingsSection(footer = "One file with your playlists, history and settings. Downloaded music isn't included.") {
                SettingsActionRow(
                    title = busy ?: "Back up Shiny",
                    enabled = busy == null,
                    onClick = {
                        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                        save.launch("${context.getString(R.string.app_name)}_$stamp.backup")
                    },
                )
                SettingsActionRow(
                    title = "Restore a Shiny backup",
                    enabled = busy == null,
                    onClick = { open.launch(arrayOf("*/*")) },
                    divider = false,
                )
            }
        }
        item(key = "import") {
            SettingsSection {
                SettingsNavRow(
                    title = "Import from another app",
                    subtitle = "Playlists and listening history",
                    onClick = { navController.navigate("settings/import") },
                    divider = false,
                )
            }
        }
        item(key = "tail") { SettingsTailSpace() }
    }

    picked?.let { uri ->
        LiquidAlert(
            title = "Restore this backup?",
            message = "It replaces your playlists, history and settings in Shiny. Shiny then restarts.",
            confirmLabel = stringResource(R.string.action_restore),
            destructive = true,
            onConfirm = {
                picked = null
                scope.launch {
                    busy = "Restoring…"
                    when (val result = viewModel.restore(context, uri)) {
                        RestoreResult.Restarting -> Unit
                        RestoreResult.OtherApp -> other = uri
                        is RestoreResult.Refused -> refused = result.message
                    }
                    busy = null
                }
            },
            onDismiss = { picked = null },
        )
    }
    other?.let { uri ->
        LiquidAlert(
            title = "This isn't a Shiny backup",
            message = "It looks like it comes from another music app. Nothing was changed. You can add its playlists and history to Shiny instead.",
            confirmLabel = "Import",
            onConfirm = {
                other = null
                viewModel.session.readFiles(listOf(uri))
                navController.navigate("settings/import")
            },
            onDismiss = { other = null },
        )
    }
    refused?.let { message ->
        LiquidAlert(
            title = "Not restored",
            message = message,
            confirmLabel = stringResource(android.R.string.ok),
            onConfirm = { refused = null },
            onDismiss = { refused = null },
        )
    }
}
