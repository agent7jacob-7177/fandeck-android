package com.code7.fandeck.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.code7.fandeck.data.athlete.AthleteRepository
import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.model.Athlete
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

        /** [athletes] are the featured hits' pack athletes, so their cards match the table's. */
        data class Results(
            val hits: List<SearchHit>,
            val featuredIds: Set<String> = emptySet(),
            val athletes: Map<String, Athlete> = emptyMap(),
        ) : Status

        data object Empty : Status

        data object Error : Status
    }
}

class SearchViewModel(
    private val repository: AthleteRepository,
    private val ready: StateFlow<Boolean>,
    private val content: ContentRepository? = null,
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
                            val featuredIds =
                                if (content != null) {
                                    val c = content
                                    c.packs.value.values
                                        .flatMap { it.athletes }
                                        .map { it.id }
                                        .toSet()
                                        // A hit is featured when it is in a curated pack (by id, not by name).
                                        .intersect(hits.map { it.id }.toSet())
                                } else {
                                    emptySet()
                                }
                            val filtered =
                                if (featuredIds.isNotEmpty()) {
                                    hits.filter { it.id in featuredIds } + hits.filter { it.id !in featuredIds }
                                } else {
                                    hits
                                }
                            val finalStatus =
                                if (filtered.isEmpty()) {
                                    SearchUiState.Status.Empty
                                } else {
                                    val athletes =
                                        content
                                            ?.packs
                                            ?.value
                                            ?.values
                                            ?.flatMap { it.athletes }
                                            ?.filter { it.id in featuredIds }
                                            ?.associateBy { it.id }
                                            .orEmpty()
                                    SearchUiState.Status.Results(filtered, featuredIds, athletes)
                                }
                            finalStatus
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
