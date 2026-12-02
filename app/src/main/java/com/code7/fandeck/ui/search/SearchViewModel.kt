package com.code7.fandeck.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.code7.fandeck.data.athlete.AthleteRepository
import com.code7.fandeck.data.wikidata.SearchHit
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val term: String = "",
    val status: Status = Status.Idle,
) {
    sealed interface Status {
        data object Idle : Status

        data object Loading : Status

        data class Results(
            val hits: List<SearchHit>,
        ) : Status

        data object Empty : Status

        data object Error : Status
    }
}

class SearchViewModel(
    private val repository: AthleteRepository,
    private val ready: StateFlow<Boolean>,
) : ViewModel() {
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var job: Job? = null

    fun onTermChange(term: String) {
        _state.update { it.copy(term = term) }
        start(debounce = true)
    }

    fun retry() = start(debounce = false)

    private fun start(debounce: Boolean) {
        job?.cancel()
        val query = _state.value.term.trim()
        if (query.isEmpty()) {
            job = null
            _state.update { it.copy(status = SearchUiState.Status.Idle) }
            return
        }
        // Cancelling the previous job is what stops an older result from overwriting a newer one.
        job =
            viewModelScope.launch {
                if (debounce) delay(DEBOUNCE_MS)
                _state.update { it.copy(status = SearchUiState.Status.Loading) }
                ready.first { it }
                val result = repository.search(query)
                val status =
                    result.fold(
                        onSuccess = { hits ->
                            if (hits.isEmpty()) SearchUiState.Status.Empty else SearchUiState.Status.Results(hits)
                        },
                        onFailure = { SearchUiState.Status.Error },
                    )
                _state.update { it.copy(status = status) }
            }
    }

    private companion object {
        const val DEBOUNCE_MS = 400L
    }
}
