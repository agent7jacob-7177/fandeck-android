package com.code7.fandeck.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.code7.fandeck.data.settings.SettingsRepository
import com.code7.fandeck.data.settings.Sports
import com.code7.fandeck.data.settings.SportsStep
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The sports choice (task 2038, MULTI_SPORT section 3.3): the picker at a first start, the one-time
 * notice for an existing user, and the same choice in Settings. At least one sport stays on.
 *
 * [apply] hands a new choice to the content layer at once (hiding the cards of sports that went off,
 * and telling the downloader what to fetch); [download] then fetches the star packs of sports that
 * came on. Neither is awaited by the UI, and a failed download is retried by the daily update.
 */
class SportsViewModel(
    private val settings: SettingsRepository,
    private val apply: (Set<String>) -> Unit,
    private val download: suspend () -> Unit,
) : ViewModel() {
    /** Whether the picker, the notice or nothing shows. Nothing until the stored state is read. */
    val step: StateFlow<SportsStep> =
        settings.sportsStep.stateIn(viewModelScope, SharingStarted.Eagerly, SportsStep.DONE)

    /** The sports followed, as stored (all of them, until the user chooses). */
    val followed: StateFlow<Set<String>> =
        settings.followedSports.stateIn(viewModelScope, SharingStarted.Eagerly, Sports.ALL.toSet())

    /** The two feedback switches (CARD_FEEL section 1), both on until the user chooses. */
    val soundsOn: StateFlow<Boolean> = settings.soundsOn.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val vibrationOn: StateFlow<Boolean> = settings.vibrationOn.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setSoundsOn(on: Boolean) {
        viewModelScope.launch { settings.setSoundsOn(on) }
    }

    fun setVibrationOn(on: Boolean) {
        viewModelScope.launch { settings.setVibrationOn(on) }
    }

    /** The picker's choice before it is confirmed: every sport on. */
    private val _picked = MutableStateFlow(Sports.ALL.toSet())
    val picked: StateFlow<Set<String>> = _picked

    /** Flips [sport] in the picker; the last sport left on stays on. */
    fun togglePicked(sport: String) {
        _picked.update { flipped(it, sport) ?: it }
    }

    /** Stores the picker's choice, ends the picker, and downloads the star packs of the chosen sports. */
    fun confirmPicked() {
        val chosen = _picked.value
        viewModelScope.launch {
            settings.finishSportsStep(chosen)
            apply(chosen)
            download()
        }
    }

    /** Flips [sport] in Settings; the last sport left on stays on. Switching one on downloads its star pack. */
    fun toggleFollowed(sport: String) {
        viewModelScope.launch {
            val current = settings.followedSports.first()
            val next = flipped(current, sport) ?: return@launch
            settings.setFollowedSports(next)
            apply(next)
            if (sport in next) download()
        }
    }

    /** Ends the one-time notice (both its buttons do). */
    fun dismissNotice() {
        viewModelScope.launch { settings.finishSportsStep() }
    }

    private companion object {
        /** [sports] with [sport] flipped, or null when that would switch the last sport off. */
        fun flipped(
            sports: Set<String>,
            sport: String,
        ): Set<String>? {
            if (sport !in Sports.ALL) return null
            val next = if (sport in sports) sports - sport else sports + sport
            return next.takeIf { it.isNotEmpty() }
        }
    }
}
