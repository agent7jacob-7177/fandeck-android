@file:Suppress("TooManyFunctions") // one small composable per profile section keeps each function short

package com.code7.fandeck.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.code7.fandeck.R
import com.code7.fandeck.domain.TimelineEntry
import com.code7.fandeck.domain.TimelineKind

@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ProfileContent(state = state, onRetry = viewModel::retry, onBack = onBack, modifier = modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileContent(
    state: ProfileUiState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.profile_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            backIcon,
                            contentDescription = stringResource(R.string.profile_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (state) {
                ProfileUiState.Loading -> LoadingBody()
                is ProfileUiState.Error -> ErrorBody(state.notFound, onRetry)
                is ProfileUiState.Loaded -> ProfileBody(state.profile)
            }
        }
    }
}

@Composable
private fun LoadingBody() {
    Row(
        modifier = Modifier.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CircularProgressIndicator()
        Text(stringResource(R.string.profile_loading), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ErrorBody(
    notFound: Boolean,
    onRetry: () -> Unit,
) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val message = if (notFound) R.string.profile_not_found else R.string.profile_error
        Text(stringResource(message), style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onRetry) { Text(stringResource(R.string.profile_retry)) }
    }
}

@Composable
private fun ProfileBody(profile: ProfileUi) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Header(profile)
        PhotoSection(profile)
        IntroSection(profile)
        TeamsSection(profile.teams)
        StatsSection(profile.stats)
        AwardsSection(profile.awards)
        TimelineSection(profile.timeline)
    }
}

@Composable
private fun Header(profile: ProfileUi) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(profile.name, style = MaterialTheme.typography.headlineMedium)
        profile.description?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        Text(stringResource(R.string.profile_sport, profile.sportName), style = MaterialTheme.typography.bodyMedium)
        profile.birthDate?.let {
            Text(stringResource(R.string.profile_born, it), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Section(
    heading: Int,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(heading), style = MaterialTheme.typography.titleLarge)
        content()
    }
}

@Composable
private fun timelineText(entry: TimelineEntry): String {
    val subject = entry.subject.orEmpty()
    return when (entry.kind) {
        TimelineKind.BIRTH -> {
            if (entry.subject == null) {
                stringResource(R.string.profile_timeline_born)
            } else {
                stringResource(R.string.profile_timeline_born_in, subject)
            }
        }

        TimelineKind.JOINED -> {
            if (entry.loan) {
                stringResource(R.string.profile_timeline_joined_loan, subject)
            } else {
                stringResource(R.string.profile_timeline_joined, subject)
            }
        }

        TimelineKind.LEFT -> {
            stringResource(R.string.profile_timeline_left, subject)
        }

        TimelineKind.AWARD -> {
            stringResource(R.string.profile_timeline_award, subject)
        }

        TimelineKind.EVENT -> {
            subject
        }

        TimelineKind.DEATH -> {
            stringResource(R.string.profile_timeline_died)
        }
    }
}

/** Material "back" glyph, drawn here because the icons library is not a dependency. */
private val backIcon: ImageVector by lazy {
    ImageVector
        .Builder(
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData =
                PathParser()
                    .parsePathString(
                        "M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z",
                    ).toNodes(),
            fill = SolidColor(Color.Black),
        ).build()
}

@Composable
private fun PhotoSection(profile: ProfileUi) {
    val photo = profile.photo ?: return
    Column {
        AsyncImage(
            model = photo.url,
            contentDescription = stringResource(R.string.profile_photo_description, profile.name),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(R.string.profile_photo_credit, photo.credit, photo.licence),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun IntroSection(profile: ProfileUi) {
    val intro = profile.introText ?: return
    Section(R.string.profile_intro_heading) {
        Text(intro, style = MaterialTheme.typography.bodyLarge)
        profile.introSourceUrl?.let {
            Text(stringResource(R.string.profile_intro_source, it), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun TeamsSection(teams: List<TeamUi>) {
    if (teams.isEmpty()) return
    Section(R.string.profile_teams_heading) {
        teams.forEach { team ->
            val name = if (team.loan) stringResource(R.string.profile_team_loan, team.name) else team.name
            Text(name, style = MaterialTheme.typography.bodyLarge)
            if (team.years.isNotEmpty()) Text(team.years, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun StatsSection(stats: List<StatUi>) {
    if (stats.isEmpty()) return
    Section(R.string.profile_stats_heading) {
        stats.forEach {
            Text(
                stringResource(R.string.profile_stat_line, it.label, it.value),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
private fun AwardsSection(awards: List<AwardUi>) {
    if (awards.isEmpty()) return
    Section(R.string.profile_awards_heading) {
        awards.forEach {
            val text = it.year?.let { year -> stringResource(R.string.profile_award_year, it.name, year) } ?: it.name
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun TimelineSection(timeline: List<TimelineEntry>) {
    if (timeline.isEmpty()) return
    Section(R.string.profile_timeline_heading) {
        timeline.forEach { entry ->
            Text(
                stringResource(R.string.profile_timeline_line, entry.date.value, timelineText(entry)),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
