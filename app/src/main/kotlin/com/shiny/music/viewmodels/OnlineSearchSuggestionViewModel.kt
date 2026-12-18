

package com.shiny.music.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.YTItem
import com.music.innertube.models.filterExplicit
import com.music.innertube.models.filterVideoSongs
import com.music.innertube.utils.YouTubeUrlParser
import com.shiny.music.constants.HideExplicitKey
import com.shiny.music.constants.HideVideoSongsKey
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.SearchHistory
import com.shiny.music.search.SearchResults
import com.shiny.music.utils.dataStore
import com.shiny.music.utils.get
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OnlineSearchSuggestionViewModel
@Inject
constructor(
    @ApplicationContext val context: Context,
    database: MusicDatabase,
) : ViewModel() {
    val query = MutableStateFlow("")
    private val _viewState = MutableStateFlow(SearchSuggestionViewState())
    val viewState = _viewState.asStateFlow()

    private val retries = MutableStateFlow(0)
    fun retry() { retries.value++ }

    init {
        viewModelScope.launch {
            combine(query, retries) { q, _ -> q }
                .flatMapLatest { query ->
                    flow<SearchSuggestionViewState> {
                        emit(SearchSuggestionViewState(term = query, loading = query.isNotEmpty()))
                        val states = if (query.isEmpty()) {
                            database.searchHistory().map { history ->
                                SearchSuggestionViewState(
                                    history = history,
                                )
                            }
                        } else {
                            delay(SUGGESTION_DEBOUNCE_MS)
                            val parsedUrl = YouTubeUrlParser.parse(query)
                            val parsedItem = if (parsedUrl != null) withTimeoutOrNull(7000L) { fetchParsedUrlItem(parsedUrl) } else null

                            val result = if (parsedUrl != null) null else withTimeoutOrNull(7000L) { YouTube.searchSuggestions(query).getOrNull() }
                            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                            val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
                            val recommended = result
                                ?.recommendedItems
                                ?.filter { it.id != parsedItem?.id }
                                ?.filterExplicit(hideExplicit)
                                ?.filterVideoSongs(hideVideoSongs)
                                ?.let { items ->
                                    withContext(Dispatchers.Default) { SearchResults.suggestions(query, items) }
                                        .also { SearchResults.log(it.report) }
                                        .items
                                }
                                .orEmpty()

                            database
                                .searchHistory(query)
                                .map { it.take(3) }
                                .map { history ->
                                    SearchSuggestionViewState(
                                        term = query,
                                        failed = result == null && parsedItem == null,
                                        history = history,
                                        suggestions =
                                        result
                                            ?.queries
                                            ?.filter { suggestionQuery ->
                                                history.none { it.query == suggestionQuery }
                                            }.orEmpty(),
                                        items = listOfNotNull(parsedItem) + recommended,
                                        isFromLink = parsedUrl != null
                                    )
                                }
                        }
                        states.collect { emit(it) }
                    }.catch { emit(SearchSuggestionViewState(term = query, failed = true)) }
                }.collect {
                    _viewState.value = it
                }
        }
    }

    private suspend fun fetchParsedUrlItem(parsedUrl: YouTubeUrlParser.ParsedUrl): YTItem? {
        return try {
            when (parsedUrl) {
                is YouTubeUrlParser.ParsedUrl.Video -> {
                    YouTube.queue(listOf(parsedUrl.id)).getOrNull()?.firstOrNull()
                }

                is YouTubeUrlParser.ParsedUrl.Artist -> {
                    YouTube.artist(parsedUrl.id).getOrNull()?.artist
                }
            }
        } catch (e: Exception) {
            null
        }
    }
}

/** How long typing must pause before YouTube is asked for suggestions. */
private const val SUGGESTION_DEBOUNCE_MS = 200L

data class SearchSuggestionViewState(
    val term: String = "",
    val loading: Boolean = false,
    val failed: Boolean = false,
    val history: List<SearchHistory> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val items: List<YTItem> = emptyList(),
    val isFromLink: Boolean = false,
)
