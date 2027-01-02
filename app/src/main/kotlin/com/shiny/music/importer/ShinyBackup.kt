package com.shiny.music.importer

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.shiny.music.db.InternalDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

object ShinyBackup {
    const val SETTINGS = "settings.preferences_pb"
    const val MARK = "shiny_backup"

    val schemas: Map<Int, String> = mapOf(
        36 to "5bff3a3840920687e7ce24c05d5aac57",
        37 to "5bff3a3840920687e7ce24c05d5aac57",
        38 to "5af8b02f9bb530ca24712bca802a472a",
        39 to "5af8b02f9bb530ca24712bca802a472a",
        40 to "4b71dce8500ce58b7e16875d88551700",
        41 to "16d4ebc5e1579ddeb82abe6e0ae1d26f",
        42 to "f2d8b5d18769dea4b0a14fa53e96e100",
        43 to "f2d8b5d18769dea4b0a14fa53e96e100",
        44 to "052ec90b3d26c97e5aafa06cf262e0fe",
        45 to "052ec90b3d26c97e5aafa06cf262e0fe",
        46 to "a2dbf4d2211f53ee103bf41ffffc3edc",
        47 to "3f8b02fdd5dc5e2d5c439e71387ccb26",
        48 to "912b9ae12b3572785692d91d8c87a316",
        49 to "34f69c1f7b9fc6a6f27d7bcbe8056e3c",
        50 to "812bea5fe6481e432836918c750fd04c",
    )

    sealed interface Checked {
        class Ready(val settings: File?, val database: File) : Checked
        data object OtherApp : Checked
        class Refused(val message: String) : Checked
    }

    fun isShiny(db: SQLiteDatabase): Boolean {
        val hash = runCatching {
            db.rawQuery("SELECT identity_hash FROM room_master_table WHERE id = 42", null).use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        return hash != null && schemas[db.version] == hash
    }

    suspend fun check(input: InputStream, folder: File, current: Int): Checked {
        folder.deleteRecursively()
        folder.mkdirs()
        val settings = File(folder, SETTINGS)
        val database = File(folder, InternalDatabase.DB_NAME)
        var marked = false
        var others = false
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                when (entry.name) {
                    SETTINGS -> settings.outputStream().use { zip.copyTo(it) }
                    InternalDatabase.DB_NAME -> database.outputStream().use { zip.copyTo(it) }
                    MARK -> marked = true
                    else -> others = others || entry.name.endsWith(".db", ignoreCase = true)
                }
            }
        }
        if (!database.exists()) return if (others) Checked.OtherApp else Checked.Refused(NOT_A_BACKUP)
        val db = try {
            SQLiteDatabase.openDatabase(database.path, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS) { }
        } catch (error: Exception) {
            return Checked.Refused(DAMAGED)
        }
        val version: Int
        db.use {
            val healthy = runCatching {
                it.rawQuery("PRAGMA quick_check(1)", null).use { row -> row.moveToFirst() && row.getString(0).equals("ok", ignoreCase = true) }
            }.getOrDefault(false)
            if (!healthy) return Checked.Refused(DAMAGED)
            version = it.version
            if (!marked && !isShiny(it)) return if (version <= current) Checked.OtherApp else unknownNewer(it)
            if (version > current) return Checked.Refused(NEWER)
            runCatching { it.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { row -> row.moveToFirst() } }
        }
        if (settings.exists() && !readable(settings)) return Checked.Refused(DAMAGED)
        return Checked.Ready(settings.takeIf { it.exists() }, database)
    }

    private fun unknownNewer(db: SQLiteDatabase): Checked {
        val mine = runCatching {
            db.rawQuery("SELECT COUNT(*) FROM sqlite_master WHERE name = 'smart_playlist'", null).use { it.moveToFirst() && it.getInt(0) > 0 }
        }.getOrDefault(false)
        return if (mine) Checked.Refused(NEWER) else Checked.OtherApp
    }

    private suspend fun readable(settings: File): Boolean {
        val copy = File(settings.parentFile, "check.preferences_pb")
        settings.copyTo(copy, overwrite = true)
        val scope = CoroutineScope(Dispatchers.IO + Job())
        return try {
            PreferenceDataStoreFactory.create(scope = scope) { copy }.data.first()
            true
        } catch (error: Exception) {
            false
        } finally {
            scope.cancel()
            copy.delete()
        }
    }

    class Staged(val database: File, val settings: File?)

    fun stage(ready: Checked.Ready, databasePath: File, settingsPath: File): Staged {
        val database = File(databasePath.path + ".new")
        val settings = ready.settings?.let { File(settingsPath.path + ".new") }
        try {
            ready.database.copyTo(database, overwrite = true)
            if (settings != null) {
                settings.parentFile?.mkdirs()
                ready.settings.copyTo(settings, overwrite = true)
            }
        } catch (error: Exception) {
            database.delete()
            settings?.delete()
            throw error
        }
        return Staged(database, settings)
    }

    fun install(staged: Staged, databasePath: File, settingsPath: File) {
        listOf("-wal", "-shm", "-journal").forEach { File(databasePath.path + it).delete() }
        if (!staged.database.renameTo(databasePath)) throw ImportException(FAILED)
        if (staged.settings != null && !staged.settings.renameTo(settingsPath)) throw ImportException(FAILED)
    }

    fun settingsFile(context: Context) = File(context.filesDir, "datastore/$SETTINGS")

    const val NOT_A_BACKUP = "This isn't a Shiny backup. Nothing was changed."
    const val DAMAGED = "This backup is damaged, so it wasn't restored. Nothing was changed."
    const val NO_SPACE = "There isn't enough free space to restore this backup. Nothing was changed."
    const val NEWER = "This backup was made by a newer version of Shiny. Update the app first. Nothing was changed."
    private const val FAILED = "The backup couldn't be restored."
}
