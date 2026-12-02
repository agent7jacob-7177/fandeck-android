package com.code7.fandeck.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.code7.fandeck.data.athlete.AthleteNotFound
import com.code7.fandeck.data.athlete.AthleteRepository
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Photo
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.TeamSpell
import com.code7.fandeck.domain.TimelineBuilder
import com.code7.fandeck.domain.TimelineEntry
import com.code7.fandeck.domain.cardStats
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class TeamUi(
    val name: String,
    val years: String,
    val loan: Boolean,
)

data class StatUi(
    val label: String,
    val value: Int,
)

data class AwardUi(
    val name: String,
    val year: String?,
)

data class ProfileUi(
    val name: String,
    val description: String?,
    val sportName: String,
    val birthDate: String?,
    val introText: String?,
    val introSourceUrl: String?,
    val photo: Photo?,
    val teams: List<TeamUi>,
    val stats: List<StatUi>,
    val awards: List<AwardUi>,
    val timeline: List<TimelineEntry>,
)

sealed interface ProfileUiState {
    data object Loading : ProfileUiState

    data class Loaded(
        val profile: ProfileUi,
    ) : ProfileUiState

    data class Error(
        val notFound: Boolean,
    ) : ProfileUiState
}

class ProfileViewModel(
    private val id: String,
    private val repository: AthleteRepository,
    private val ready: StateFlow<Boolean>,
    private val sports: () -> List<SportConfig>,
) : ViewModel() {
    private val _state = MutableStateFlow<ProfileUiState>(ProfileUiState.Loading)
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        job?.cancel()
        _state.value = ProfileUiState.Loading
        job =
            viewModelScope.launch {
                ready.first { it }
                _state.value =
                    repository.athlete(id).fold(
                        onSuccess = { ProfileUiState.Loaded(toUi(it)) },
                        onFailure = { ProfileUiState.Error(notFound = it is AthleteNotFound) },
                    )
            }
    }

    private fun toUi(athlete: Athlete): ProfileUi {
        val sport = sports().firstOrNull { it.id == athlete.sport }
        return ProfileUi(
            name = athlete.name,
            description = athlete.description,
            sportName = sport?.name ?: athlete.sport,
            birthDate = athlete.birthDate?.value,
            introText = athlete.intro?.text,
            introSourceUrl = athlete.intro?.sourceUrl,
            photo = athlete.photo,
            teams = athlete.teams.map { TeamUi(it.teamName, years(it), it.loan) },
            stats = cardStats(athlete, sport).map { (key, value) -> StatUi(key.label, value) },
            awards = athlete.awards.map { AwardUi(it.name, it.year?.value) },
            timeline = TimelineBuilder.build(athlete),
        )
    }

    private fun years(spell: TeamSpell): String = teamYears(spell.start?.year, spell.end?.year)
}

/** "2004–2021", "2023–" while the spell is open, "–2021" when only the end is known, "" when neither is. */
internal fun teamYears(
    start: Int?,
    end: Int?,
): String = if (start == null && end == null) "" else "${start ?: ""}–${end ?: ""}"
