package com.code7.fandeck.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.code7.fandeck.data.athlete.AthleteRepository
import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.content.athletes
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.wikidata.SearchHit
import com.code7.fandeck.domain.table.key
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

        /**
         * [featuredIds] and the keys of [athletes] are `CardKey`s; [athletes] are the featured hits'
         * pack athletes, so their cards match the table's.
         * [offline]: the live search failed, and these are the bundled matches only.
         */
        data class Results(
            val hits: List<SearchHit>,
            val featuredIds: Set<String> = emptySet(),
            val athletes: Map<String, Athlete> = emptyMap(),
            val offline: Boolean = false,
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
                val status =
                    repository.search(query).fold(
                        onSuccess = { hits -> if (hits.isEmpty()) SearchUiState.Status.Empty else results(hits) },
                        onFailure = {
                            val local = repository.searchFeatured(query)
                            if (local.isEmpty()) SearchUiState.Status.Error else results(local, offline = true)
                        },
                    )
                _state.update { it.copy(status = status) }
            }
    }

    /** [hits] with the reviewed pack athletes (by card key, not by name) first, as featured. */
    private fun results(
        hits: List<SearchHit>,
        offline: Boolean = false,
    ): SearchUiState.Status.Results {
        val keys = hits.mapTo(mutableSetOf()) { it.key }
        // Only reviewed pack athletes are featured; an extra pack's unreviewed athlete (task 534)
        // is listed like a live hit, with the "Unreviewed" tag.
        val athletes =
            content
                ?.athletes()
                ?.filter { it.reviewed && it.key in keys }
                ?.associateBy { it.key }
                .orEmpty()
        val (featured, live) = hits.partition { it.key in athletes }
        return SearchUiState.Status.Results(featured + live, athletes.keys.toSet(), athletes, offline)
    }

    private companion object {
        const val DEBOUNCE_MS = 400L
    }
}
