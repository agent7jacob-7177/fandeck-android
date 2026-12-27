package com.code7.fandeck.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.code7.fandeck.data.athlete.AthleteRepository
import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.content.athletes
import com.code7.fandeck.data.content.packAthlete
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.wikidata.SearchHit
import com.code7.fandeck.domain.table.key
import com.code7.fandeck.ui.theme.sportStyle
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val term: String = "",
    val status: Status = Status.Idle,
    val selectedSport: String? = null,
    val sports: List<String> = DEFAULT_SPORTS,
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
        ) : Status {
            /** Hits matching [sportId], or all hits when [sportId] is null ("All"). */
            fun filteredHits(sportId: String?): List<SearchHit> =
                if (sportId == null) {
                    hits
                } else {
                    hits.filter { hit -> hit.sport == sportId }
                }
        }

        data object Empty : Status

        data object Error : Status
    }

    companion object {
        /** Default sport chip order (`docs/MULTI_SPORT.md` section 3.3 and `screens.html`). */
        val DEFAULT_SPORTS: List<String> =
            Sports.ALL
    }
}

class SearchViewModel(
    private val repository: AthleteRepository,
    private val ready: StateFlow<Boolean>,
    private val content: ContentRepository? = null,
) : ViewModel() {
    private val _state =
        MutableStateFlow(
            SearchUiState(sports = availableSports(content?.index?.value, content?.followed?.value)),
        )
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        if (content != null) {
            viewModelScope.launch {
                // Chips are for the followed sports; one that is switched off while chosen falls back to "All".
                combine(content.index, content.followed, ::availableSports).collect { sports ->
                    _state.update { current ->
                        val selected = current.selectedSport?.takeIf { it in sports }
                        current.copy(sports = sports, selectedSport = selected)
                    }
                }
            }
            // The result cards show numbers too.
            viewModelScope.launch { content.stats.drop(1).collect { takeNewNumbers(content) } }
        }
    }

    private fun takeNewNumbers(content: ContentRepository) {
        _state.update { current ->
            val results = current.status as? SearchUiState.Status.Results ?: return@update current
            val athletes = results.athletes.mapValues { (key, shown) -> content.packAthlete(key) ?: shown }
            current.copy(status = results.copy(athletes = athletes))
        }
    }

    fun onTermChange(term: String) {
        _state.update { it.copy(term = term) }
        start(debounce = true)
    }

    /** Filter search results by sport id ([sportId]), or pass `null` for "All". */
    fun onSportSelect(sportId: String?) {
        _state.update { it.copy(selectedSport = sportId) }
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
        // A live hit's key is its bare QID, which is also the key of a soccer pack card: only pack hits count.
        val keys = hits.filter { it.pack }.mapTo(mutableSetOf()) { it.key }
        // Only reviewed pack athletes are featured; an extra pack's unreviewed athlete (task 534)
        // is listed like a live hit, with the "Unreviewed" tag.
        val athletes =
            content
                ?.athletes()
                ?.filter { it.reviewed && it.key in keys }
                ?.associateBy { it.key }
                .orEmpty()
        val (featured, live) = hits.partition { it.pack && it.key in athletes }
        return SearchUiState.Status.Results(featured + live, athletes.keys.toSet(), athletes, offline)
    }

    private companion object {
        const val DEBOUNCE_MS = 400L

        fun availableSports(
            index: ContentIndex?,
            followed: Set<String>?,
        ): List<String> {
            val known =
                if (index == null) {
                    SearchUiState.DEFAULT_SPORTS
                } else {
                    val ids = index.sports.mapTo(mutableSetOf()) { it.id }
                    SearchUiState.DEFAULT_SPORTS.filter { it in ids } +
                        index.sports
                            .map { it.id }
                            .filter { it !in SearchUiState.DEFAULT_SPORTS && sportStyle(it) != null }
                }
            val ordered = known.filter { followed == null || it in followed }
            return if (ordered.size <= 1) emptyList() else ordered
        }
    }
}
