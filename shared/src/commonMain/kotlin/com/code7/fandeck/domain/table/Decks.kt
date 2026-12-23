package com.code7.fandeck.domain.table

import com.code7.fandeck.data.content.PackMerge
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ClubDeckRef
import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.settings.DeckChoice

/** One deck besides the featured one (an extra pack or a club deck), and its teams (task 534). */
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
    /**
     * The featured deal's pool: reviewed featured athletes only (PLAN.md section 11, decision 3), those
     * of the featured sport packs [sportPacks] after the soccer ones. A person is one card per sport.
     */
    fun featured(
        packs: Collection<Pack>,
        sportPacks: Collection<Pack> = emptyList(),
    ): List<Athlete> = (packs + sportPacks).flatMap { it.athletes }.filter { it.reviewed }.distinctBy { it.key }

    /**
     * Everything that can be chosen besides the featured deck, by id: the installed extra packs, and
     * each of [clubDecks] as a pack of its own, holding the
     * athletes of the same sport's extra packs whose `team` is one of its clubs, each QID once. A club
     * deck with no such athlete, or whose id a pack or an earlier deck already has, is left out.
     */
    fun available(
        extras: Map<String, Pack>,
        clubDecks: List<ClubDeckRef>,
    ): Map<String, Pack> {
        val decks = LinkedHashMap(extras)
        clubDecks.filter { it.usable && it.deckId !in extras }.distinctBy { it.deckId }.forEach { ref ->
            val clubs = ref.clubs.toSet()
            val athletes =
                PackMerge
                    .byPackId(extras)
                    .filter { it.sport == ref.sport }
                    .flatMap { it.athletes }
                    .filter { it.team in clubs }
                    .distinctBy { it.id }
            if (athletes.isNotEmpty()) {
                decks[ref.deckId] =
                    Pack(
                        packVersion = 0,
                        sport = ref.sport,
                        athletes = athletes,
                        packId = ref.deckId,
                        title = ref.title,
                    )
            }
        }
        return decks
    }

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
        featuredSportPacks: Collection<Pack> = emptyList(),
    ): List<Athlete> {
        val deck = effective(choice, extras)
        val pack = deck.packId?.let(extras::get) ?: return featured(featured, featuredSportPacks)
        return PackMerge.deck(pack, deck.team, featured).ifEmpty { featured(featured, featuredSportPacks) }
    }

    /**
     * The choice to show, or null when no extra pack is installed (the overflow then offers none).
     * [extras] may be [available]'s result, club decks included; the choice lists them all by id.
     */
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
