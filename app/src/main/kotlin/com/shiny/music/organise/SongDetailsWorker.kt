package com.shiny.music.organise

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.shiny.music.constants.FillSongDetailsKey
import com.shiny.music.utils.dataStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface OrganiseEntryPoint {
    fun finder(): SongDetailsFinder
    fun smartPlaylists(): SmartPlaylists
}

class SongDetailsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (applicationContext.dataStore.data.first()[FillSongDetailsKey] == false) return Result.success()
        val deps = EntryPointAccessors.fromApplication(applicationContext, OrganiseEntryPoint::class.java)
        val run = deps.finder().fillMissing(BATCH)
        if (run != null && run.filled > 0) deps.smartPlaylists().refreshAll()
        return Result.success()
    }

    companion object {
        private const val BATCH = 200
        private const val NAME = "song_details"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<SongDetailsWorker>(1, TimeUnit.DAYS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.UNMETERED)
                        .setRequiresCharging(true)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
