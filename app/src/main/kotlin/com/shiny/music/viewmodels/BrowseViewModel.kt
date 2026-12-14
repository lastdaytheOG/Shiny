

package com.shiny.music.viewmodels
 
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.models.YTItem
import com.shiny.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BrowseViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle
) : ViewModel() {
    val browseId: String? = savedStateHandle.get<String>("browseId")

    val items = MutableStateFlow<List<YTItem>?>(null)
    val title = MutableStateFlow<String?>("")

    init {
        viewModelScope.launch {
            val id = browseId
            if (id == null) {
                items.value = emptyList()
                return@launch
            }
            YouTube.browse(id, null).onSuccess { result ->
                title.value = result.title
                items.value = result.items.flatMap { it.items }
            }.onFailure {
                reportException(it)
                items.value = emptyList()
            }
        }
    }
}
