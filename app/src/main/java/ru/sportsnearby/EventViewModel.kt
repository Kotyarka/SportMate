package ru.sportsnearby

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed interface LoadState {
    data object Loading : LoadState
    data class Ready(val data: EventData) : LoadState
    data object Error : LoadState
}

class EventViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    private val repository = EventRepository(application)
    private val _state = MutableLiveData<LoadState>(LoadState.Loading)
    val state: LiveData<LoadState> = _state
    private var loadJob: Job? = null

    var filters: FilterSelection?
        get() = saved[KEY_FILTERS]
        set(value) { saved[KEY_FILTERS] = value }
    var query: String
        get() = saved[KEY_QUERY] ?: ""
        set(value) { saved[KEY_QUERY] = value }
    var zoom: Float
        get() = saved[KEY_ZOOM] ?: 1f
        set(value) { saved[KEY_ZOOM] = value }

    init { reload() }

    fun reload() {
        loadJob?.cancel()
        _state.value = LoadState.Loading
        loadJob = viewModelScope.launch {
            try {
                _state.value = LoadState.Ready(repository.load())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.value = LoadState.Error
            }
        }
    }

    companion object {
        private const val KEY_FILTERS = "state_filters"
        private const val KEY_QUERY = "state_query"
        private const val KEY_ZOOM = "state_zoom"
    }
}
