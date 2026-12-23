package com.code7.fandeck.domain.table

import com.code7.fandeck.data.content.PackMerge
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.ClubDeckRef
import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.model.SportPackRef
import com.code7.fandeck.data.settings.DeckChoice
import com.code7.fandeck.data.settings.Sports

/** One deck besides the featured one (an extra pack, club deck or sport pack), and its teams (task 534). */
data class DeckPack(
    val packId: String,
    val title: String,
    val teams: List<String>,
    val installed: Boolean = true,
)

/** One sport's section of the deck sheet (`screens.html` screen 4, task 2043). */
data class DeckGroup(
    val sport: String,
    val packs: List<DeckPack>,
)

/**
 * The decks on offer, and the one in use; [current] is always one of them (the featured deck at worst).
 * When [groups] is empty, the sheet shows the flat soccer list [packs] as before multi-sport.
 */
data class DeckOptions(
    val current: DeckChoice,
    val packs: List<DeckPack>,
    val groups: List<DeckGroup> = emptyList(),
)

/** Which athletes a deck deals, and what the deck choice offers. Pure, so the rules are tested alone. */
object Decks {
    /** Synthetic deck id for soccer's featured pack when the deck list is grouped by sport. */
    const val SOCCER_FEATURED_ID = "soccer"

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
     * The pool [choice] deals from. An extra or sport pack's athletes are dealt whether reviewed or not,
     * each QID once and as its same-sport featured card when there is one; an empty result falls back
     * to [featured].
     */
    fun pool(
        choice: DeckChoice,
        featured: Collection<Pack>,
        extras: Map<String, Pack>,
        featuredSportPacks: Collection<Pack> = emptyList(),
    ): List<Athlete> {
        val deck = effective(choice, extras)
        val pack = deck.packId?.let(extras::get) ?: return featured(featured, featuredSportPacks)
        val sameSportFeatured = (featured + featuredSportPacks).filter { it.sport == pack.sport }
        return PackMerge.deck(pack, deck.team, sameSportFeatured).ifEmpty { featured(featured, featuredSportPacks) }
    }

    /**
     * Installed decks that can be dealt as a deck choice: followed extra/club decks, followed
     * installed sport packs listed in [sportPackRefs], and (when grouped by sport) soccer's featured pack.
     */
    fun installedDecks(
        extras: Map<String, Pack>,
        sportPackRefs: List<SportPackRef>,
        sportPacks: Map<String, Pack>,
        featuredSoccer: Pack?,
        followed: Set<String>,
    ): Map<String, Pack> {
        val followedExtras = extras.filterValues { it.sport in followed }
        val refs = usableSportRefs(sportPackRefs, followed)
        if (refs.isEmpty()) return followedExtras
        val decks = LinkedHashMap(followedExtras)
        if (Sports.SOCCER in followed && featuredSoccer != null && SOCCER_FEATURED_ID !in decks) {
            decks[SOCCER_FEATURED_ID] =
                Pack(
                    packVersion = featuredSoccer.packVersion,
                    sport = Sports.SOCCER,
                    athletes = featuredSoccer.athletes.filter { it.reviewed },
                    packId = SOCCER_FEATURED_ID,
                    title = featuredSoccer.title,
                )
        }
        refs.forEach { ref ->
            sportPacks[ref.packId]?.let { pack -> decks[ref.packId] = pack }
        }
        return decks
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

    /**
     * The deck choice to show: flat [options] when no usable sport pack exists for [followed] sports,
     * or grouped by sport in [Sports.ALL] order (`screens.html` screen 4, task 2043).
     */
    fun groupedOptions(
        choice: DeckChoice,
        extras: Map<String, Pack>,
        sportPackRefs: List<SportPackRef>,
        sportPacks: Map<String, Pack>,
        featuredSoccer: Pack?,
        followed: Set<String> = Sports.ALL.toSet(),
    ): DeckOptions? {
        val followedExtras = extras.filterValues { it.sport in followed }
        val refs = usableSportRefs(sportPackRefs, followed)
        if (refs.isEmpty()) return options(choice, followedExtras)
        val installed = installedDecks(extras, sportPackRefs, sportPacks, featuredSoccer, followed)
        val groups =
            Sports.ALL
                .filter { it in followed }
                .mapNotNull { sport ->
                    val packs = groupPacks(sport, followedExtras, refs, sportPacks, featuredSoccer)
                    if (packs.isEmpty()) null else DeckGroup(sport, packs)
                }
        return groups.takeIf { it.isNotEmpty() }?.let {
            DeckOptions(effective(choice, installed), it.flatMap { g -> g.packs }, it)
        }
    }

    private fun usableSportRefs(
        refs: List<SportPackRef>,
        followed: Set<String>,
    ): List<SportPackRef> =
        refs
            .filter { it.usable && it.sport != Sports.SOCCER && it.sport in followed }
            .distinctBy { it.packId }

    private fun groupPacks(
        sport: String,
        followedExtras: Map<String, Pack>,
        refs: List<SportPackRef>,
        sportPacks: Map<String, Pack>,
        featuredSoccer: Pack?,
    ): List<DeckPack> {
        if (sport == Sports.SOCCER) {
            val list = mutableListOf<DeckPack>()
            if (featuredSoccer != null && SOCCER_FEATURED_ID !in followedExtras) {
                list +=
                    DeckPack(
                        packId = SOCCER_FEATURED_ID,
                        title = featuredSoccer.title?.takeIf { it.isNotBlank() } ?: "",
                        teams = emptyList(),
                        installed = true,
                    )
            }
            followedExtras.entries
                .filter { it.value.sport == Sports.SOCCER }
                .sortedBy { it.key }
                .forEach { (id, pack) ->
                    list += DeckPack(id, pack.title?.takeIf { it.isNotBlank() } ?: id, PackMerge.teams(pack))
                }
            return list
        }
        return refs
            .filter { it.sport == sport }
            .sortedWith(compareBy({ !it.featured }, { it.packId }))
            .map { ref ->
                val installed = sportPacks[ref.packId]
                DeckPack(
                    packId = ref.packId,
                    title = ref.title,
                    teams = installed?.let(PackMerge::teams).orEmpty(),
                    installed = installed != null,
                )
            }
    }
}
