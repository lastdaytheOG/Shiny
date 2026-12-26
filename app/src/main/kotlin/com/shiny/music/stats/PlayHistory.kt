package com.shiny.music.stats

import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.EventWithSong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.shareIn

object PlayHistory {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var source: MusicDatabase? = null
    private var shared: Flow<List<EventWithSong>>? = null

    @Synchronized
    fun events(database: MusicDatabase): Flow<List<EventWithSong>> {
        shared?.let { if (source === database) return it }
        source = database
        return database.events().conflate()
            .shareIn(scope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000, replayExpirationMillis = 0), replay = 1)
            .also { shared = it }
    }
}
