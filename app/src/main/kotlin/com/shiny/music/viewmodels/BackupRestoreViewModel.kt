

package com.shiny.music.viewmodels

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.ViewModel
import com.shiny.music.BuildConfig
import com.shiny.music.MainActivity
import com.shiny.music.R
import com.shiny.music.db.InternalDatabase
import com.shiny.music.db.MusicDatabase
import com.shiny.music.extensions.div
import com.shiny.music.extensions.zipOutputStream
import com.shiny.music.importer.ImportSession
import com.shiny.music.importer.ShinyBackup
import com.shiny.music.playback.MusicService
import com.shiny.music.playback.MusicService.Companion.PERSISTENT_QUEUE_FILE
import com.shiny.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.zip.ZipEntry
import javax.inject.Inject
import kotlin.system.exitProcess

@HiltViewModel
class BackupRestoreViewModel @Inject constructor(
    val database: MusicDatabase,
    val session: ImportSession,
) : ViewModel() {

    suspend fun backup(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        runCatching {
            requireNotNull(context.applicationContext.contentResolver.openOutputStream(uri)).use {
                it.buffered().zipOutputStream().use { outputStream ->
                    (context.filesDir / "datastore" / ShinyBackup.SETTINGS).inputStream().buffered()
                        .use { inputStream ->
                            outputStream.putNextEntry(ZipEntry(ShinyBackup.SETTINGS))
                            inputStream.copyTo(outputStream)
                        }
                    database.checkpoint()
                    outputStream.putNextEntry(ZipEntry(ShinyBackup.MARK))
                    outputStream.write(BuildConfig.VERSION_NAME.toByteArray())
                    FileInputStream(database.openHelper.writableDatabase.path).use { inputStream ->
                        outputStream.putNextEntry(ZipEntry(InternalDatabase.DB_NAME))
                        inputStream.copyTo(outputStream)
                    }
                }
            }
        }.onSuccess {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, R.string.backup_create_success, Toast.LENGTH_SHORT).show()
            }
        }.onFailure {
            reportException(it)
            withContext(Dispatchers.Main) {
                Toast.makeText(context, R.string.backup_create_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    sealed interface RestoreResult {
        data object Restarting : RestoreResult
        data object OtherApp : RestoreResult
        class Refused(val message: String) : RestoreResult
    }

    suspend fun restore(context: Context, uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, "restore")
        try {
            val input = context.applicationContext.contentResolver.openInputStream(uri)
                ?: return@withContext RestoreResult.Refused("This file can't be opened.")
            when (val checked = input.use { ShinyBackup.check(it, folder, database.openHelper.writableDatabase.version) }) {
                ShinyBackup.Checked.OtherApp -> RestoreResult.OtherApp
                is ShinyBackup.Checked.Refused -> RestoreResult.Refused(checked.message)
                is ShinyBackup.Checked.Ready -> {
                    val path = File(requireNotNull(database.openHelper.writableDatabase.path))
                    val settings = ShinyBackup.settingsFile(context)
                    val staged = try {
                        ShinyBackup.stage(checked, path, settings)
                    } catch (error: IOException) {
                        return@withContext RestoreResult.Refused(ShinyBackup.NO_SPACE)
                    }
                    withContext(Dispatchers.Main) { context.stopService(Intent(context, MusicService::class.java)) }
                    database.checkpoint()
                    database.close()
                    val installed = runCatching { ShinyBackup.install(staged, path, settings) }.onFailure(::reportException).isSuccess
                    if (!installed) withContext(Dispatchers.Main) { Toast.makeText(context, R.string.restore_failed, Toast.LENGTH_LONG).show() }
                    if (installed && checked.settings != null) File(context.filesDir, "clear_export_state").createNewFile()
                    context.filesDir.resolve(PERSISTENT_QUEUE_FILE).delete()
                    folder.deleteRecursively()
                    restart(context)
                    RestoreResult.Restarting
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            reportException(error)
            RestoreResult.Refused(ShinyBackup.DAMAGED)
        } finally {
            folder.deleteRecursively()
        }
    }

    private suspend fun restart(context: Context): Unit = withContext(Dispatchers.Main) {
        context.startActivity(
            Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK },
        )
        exitProcess(0)
    }
}
