package com.shiny.music.importer

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ImportEntryPoint {
    fun importMatcher(): ImportMatcher
}

class ImportWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val matcher = EntryPointAccessors.fromApplication(applicationContext, ImportEntryPoint::class.java).importMatcher()
        return when (matcher.run(untilMs = System.currentTimeMillis() + RUN_MS)) {
            ImportMatcher.Outcome.Done -> Result.success()
            ImportMatcher.Outcome.TryLater -> Result.retry()
            ImportMatcher.Outcome.MoreToDo -> {
                enqueue(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
                Result.success()
            }
        }
    }

    companion object {
        private const val NAME = "import_matching"
        private const val RUN_MS = 8 * 60_000L

        fun start(context: Context) = enqueue(context, ExistingWorkPolicy.REPLACE)

        fun resume(context: Context) = enqueue(context, ExistingWorkPolicy.KEEP)

        private fun enqueue(context: Context, policy: ExistingWorkPolicy) {
            val request = OneTimeWorkRequestBuilder<ImportWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, policy, request)
        }
    }
}
