package com.code7.fandeck.ui.about

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.about_back
import com.code7.fandeck.resources.about_commons_body
import com.code7.fandeck.resources.about_commons_link
import com.code7.fandeck.resources.about_commons_name
import com.code7.fandeck.resources.about_contact_link
import com.code7.fandeck.resources.about_dedication
import com.code7.fandeck.resources.about_description
import com.code7.fandeck.resources.about_legal_heading
import com.code7.fandeck.resources.about_link_open
import com.code7.fandeck.resources.about_more_heading
import com.code7.fandeck.resources.about_not_affiliated
import com.code7.fandeck.resources.about_privacy_link
import com.code7.fandeck.resources.about_sources_heading
import com.code7.fandeck.resources.about_stats_name
import com.code7.fandeck.resources.about_stats_note
import com.code7.fandeck.resources.about_title
import com.code7.fandeck.resources.about_version
import com.code7.fandeck.resources.about_wikidata_body
import com.code7.fandeck.resources.about_wikidata_link
import com.code7.fandeck.resources.about_wikidata_name
import com.code7.fandeck.resources.about_wikipedia_body
import com.code7.fandeck.resources.about_wikipedia_link
import com.code7.fandeck.resources.about_wikipedia_name
import com.code7.fandeck.resources.app_name
import com.code7.fandeck.ui.card.openSafely
import com.code7.fandeck.ui.layout.tabletWidth
import org.jetbrains.compose.resources.stringResource

/**
 * About & credits (task 917): the app's name and [versionName], where its data comes from and
 * under which licences, the not-affiliated notice (task 918), the privacy policy and the contact.
 * [onBack] returns to the table. Links open in the browser.
 */
@Composable
fun AboutScreen(
    versionName: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().tabletWidth(), verticalAlignment = Alignment.CenterVertically) {
            val back = stringResource(Res.string.about_back)
            Box(
                Modifier
                    .testTag("about-back-button")
                    .size(48.dp)
                    .clickable(role = Role.Button, onClick = onBack)
                    .semantics { contentDescription = back },
                contentAlignment = Alignment.Center,
            ) {
                Icon(BackIcon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(
                text = stringResource(Res.string.about_title),
                modifier = Modifier.padding(end = 16.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .tabletWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Header(versionName)
            DataSources()
            Heading(stringResource(Res.string.about_legal_heading))
            Body(stringResource(Res.string.about_not_affiliated), Modifier.testTag("about-not-affiliated"))
            Heading(stringResource(Res.string.about_more_heading))
            Link(stringResource(Res.string.about_privacy_link), AboutLinks.PRIVACY)
            Link(stringResource(Res.string.about_contact_link), AboutLinks.CONTACT)
        }
    }
}

/** The "Data sources" heading and its entries; emitted straight into the screen's spaced column. */
@Composable
private fun DataSources() {
    Heading(stringResource(Res.string.about_sources_heading))
    Source(
        Res.string.about_wikidata_name,
        Res.string.about_wikidata_body,
        Res.string.about_wikidata_link,
        AboutLinks.WIKIDATA,
    )
    Source(
        Res.string.about_wikipedia_name,
        Res.string.about_wikipedia_body,
        Res.string.about_wikipedia_link,
        AboutLinks.WIKIPEDIA,
    )
    Note(Res.string.about_stats_name, Res.string.about_stats_note)
    Source(
        Res.string.about_commons_name,
        Res.string.about_commons_body,
        Res.string.about_commons_link,
        AboutLinks.COMMONS,
    )
}

@Composable
private fun Header(versionName: String) {
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(Res.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = stringResource(Res.string.about_version, versionName),
            modifier = Modifier.testTag("about-version"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Body(stringResource(Res.string.about_description))
        Body(stringResource(Res.string.about_dedication))
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(top = 12.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun Body(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
}

@Composable
private fun Source(
    name: org.jetbrains.compose.resources.StringResource,
    body: org.jetbrains.compose.resources.StringResource,
    link: org.jetbrains.compose.resources.StringResource,
    url: String,
) {
    Column {
        Text(
            text = stringResource(name),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Body(stringResource(body))
        Link(stringResource(link), url)
    }
}

/** A titled paragraph without a link, styled like a [Source] entry (task 1201: what the card numbers count). */
@Composable
private fun Note(
    name: org.jetbrains.compose.resources.StringResource,
    body: org.jetbrains.compose.resources.StringResource,
) {
    Column {
        Text(
            text = stringResource(name),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Body(stringResource(body))
    }
}

/** A link at least 48dp tall; it opens in the browser, and says so to TalkBack. */
@Composable
private fun Link(
    text: String,
    url: String,
) {
    val uriHandler = LocalUriHandler.current
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clickable(onClickLabel = stringResource(Res.string.about_link_open), role = Role.Button) {
                uriHandler.openSafely(url)
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            textDecoration = TextDecoration.Underline,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** A chevron back, as search's. */
private val BackIcon: ImageVector by lazy {
    ImageVector
        .Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = PathParser().parsePathString("M15 5l-7 7 7 7").toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.4f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
}
