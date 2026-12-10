package com.code7.fandeck.domain.table

import com.code7.fandeck.data.content.PackMerge
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.settings.DeckChoice

/** One extra pack the user can deal from, and its teams (task 534). */
data class DeckPack(
    val packId: String,
    val title: String,
    val teams: List<String>,
)

/** The decks on offer, and the one in use; [current] is always one of them (the featured deck at worst). */
data class DeckOptions(
    val current: DeckChoice,
    val packs: List<DeckPack>,
)

/** Which athletes a deck deals, and what the deck choice offers. Pure, so the rules are tested alone. */
object Decks {
    /** The featured deal's pool: reviewed featured athletes only (PLAN.md section 11, decision 3). */
    fun featured(packs: Collection<Pack>): List<Athlete> =
        packs.flatMap { it.athletes }.filter { it.reviewed }.distinctBy { it.id }

    /**
     * [choice] as it can be dealt now: the featured deck when its pack is not installed or [choice]
     * is the featured deck, and the whole pack when its team is not in it.
     */
    fun effective(
        choice: DeckChoice,
        extras: Map<String, Pack>,
    ): DeckChoice {
        val pack = choice.packId?.let(extras::get) ?: return DeckChoice()
        return DeckChoice(choice.packId, choice.team?.takeIf { team -> pack.athletes.any { it.team == team } })
    }

    /**
     * The pool [choice] deals from. An extra pack's athletes are dealt whether reviewed or not, each
     * QID once and as its featured card when there is one; an empty result falls back to [featured].
     */
    fun pool(
        choice: DeckChoice,
        featured: Collection<Pack>,
        extras: Map<String, Pack>,
    ): List<Athlete> {
        val deck = effective(choice, extras)
        val pack = deck.packId?.let(extras::get) ?: return featured(featured)
        return PackMerge.deck(pack, deck.team, featured).ifEmpty { featured(featured) }
    }

    /** The choice to show, or null when no extra pack is installed (the overflow then offers none). */
    fun options(
        choice: DeckChoice,
        extras: Map<String, Pack>,
    ): DeckOptions? {
        if (extras.isEmpty()) return null
        val packs =
            extras.entries.sortedBy { it.key }.map { (id, pack) ->
                DeckPack(id, pack.title?.takeIf { it.isNotBlank() } ?: id, PackMerge.teams(pack))
            }
        return DeckOptions(effective(choice, extras), packs)
    }
}
