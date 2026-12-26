package com.code7.fandeck.ui.card

import androidx.compose.runtime.Composable
import com.code7.fandeck.data.model.AllCompetitions
import com.code7.fandeck.domain.CareerTotal
import com.code7.fandeck.resources.Res
import com.code7.fandeck.resources.card_photo_separator
import com.code7.fandeck.resources.card_total_as_of
import com.code7.fandeck.resources.card_total_description
import com.code7.fandeck.resources.card_total_description_no_cups
import com.code7.fandeck.resources.card_total_part_country
import com.code7.fandeck.resources.card_total_part_cups
import com.code7.fandeck.resources.card_total_part_league
import com.code7.fandeck.resources.card_total_source
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val GROUP = 3
private val INVARIANT_LABELS = setOf("World Series")
private val ES_ENDINGS = listOf("ches", "shes", "xes", "sses", "zes")

/** Singularizes [label] when [count] is 1, leaving invariant labels and other counts unchanged. */
internal fun statLabel(
    label: String,
    count: Int,
): String {
    if (count != 1 || label in INVARIANT_LABELS) return label
    return when {
        ES_ENDINGS.any { label.endsWith(it) } -> label.removeSuffix("es")
        label.endsWith("ies") -> "${label.removeSuffix("ies")}y"
        label.endsWith("s") && !label.endsWith("ss") -> label.removeSuffix("s")
        else -> label
    }
}

/** Singularizes [label] when [value] is `"1"`. */
internal fun statLabel(
    label: String,
    value: String,
): String = if (value == "1") statLabel(label, 1) else label

/** "1,351": the app's text is English, so the separator is too. */
internal fun grouped(value: Int): String =
    value
        .toString()
        .reversed()
        .chunked(GROUP)
        .joinToString(",")
        .reversed()

/** Where a total comes from. */
internal enum class Part(
    val label: StringResource,
) {
    LEAGUE(Res.string.card_total_part_league),
    CUPS(Res.string.card_total_part_cups),
    COUNTRY(Res.string.card_total_part_country),
}

/** The parts to show, in order. A part that is 0 says nothing and is left out. */
internal fun parts(total: CareerTotal): List<Pair<Part, Int>> =
    listOf(Part.LEAGUE to total.league, Part.CUPS to total.cups, Part.COUNTRY to total.country)
        .mapNotNull { (part, value) -> value?.takeIf { it > 0 }?.let { part to it } }

/** "League 613". */
@Composable
internal fun partText(part: Pair<Part, Int>): String = stringResource(part.first.label, grouped(part.second))

/** "Goals in all competitions 991: League 613, Cups 232, Country 146". */
@Composable
internal fun totalDescription(total: CareerTotal): String {
    val text =
        if (total.cups == null) Res.string.card_total_description_no_cups else Res.string.card_total_description
    val sum = stringResource(text, statLabel(total.key.label, total.total), grouped(total.total))
    val split = parts(total).map { partText(it) }
    return if (split.isEmpty()) sum else split.joinToString(", ", prefix = "$sum: ")
}

/** "As of 20 Dec 2026 · Wikipedia", or null without a date. */
@Composable
internal fun totalSource(allCompetitions: AllCompetitions): String? =
    allCompetitions.asOf?.let {
        val date = stringResource(Res.string.card_total_as_of, formatDate(it, currentLocale()))
        val separator = stringResource(Res.string.card_photo_separator)
        "$date $separator ${stringResource(Res.string.card_total_source)}"
    }
