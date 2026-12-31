package com.code7.fandeck.data.content

import com.code7.fandeck.data.englishCollator
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.model.Signature
import com.code7.fandeck.domain.table.CardKey

/**
 * Merges the featured packs with the extra packs (DATA_FORMAT section 3, `extra_packs`): each QID
 * once, the featured (reviewed) athlete winning over the same QID in an extra pack, and between two
 * extra packs the one whose `pack_id` sorts first.
 */
object PackMerge {
    /** Every athlete once: featured packs first, in pack order, then the extra packs' others. */
    fun athletes(
        featured: Collection<Pack>,
        extras: Map<String, Pack>,
        sportPacks: List<Pack> = emptyList(),
    ): List<Athlete> {
        val merged = LinkedHashMap<String, Athlete>()
        featured.flatMap { it.athletes }.forEach { merged.getOrPut(it.id) { it } }
        byPackId(extras)
            .flatMap { it.athletes }
            .forEach { merged.getOrPut(it.id) { it } }
        val bySport = LinkedHashMap<Pair<String, String>, Athlete>()
        sportPacks.flatMap { it.athletes }.forEach { bySport.getOrPut(it.sport to it.id) { it } }
        val signatures = signatures(featured + byPackId(extras) + sportPacks)
        // The same QID in two sports stays two cards; a soccer card above is never replaced.
        return (merged.values.toList() + bySport.values).map { it.signed(signatures) }
    }

    /**
     * The athlete named by [key] (a [CardKey], so a bare QID is the soccer card, or the first of any
     * sport when no soccer card has it), featured first, then the extra packs by `pack_id`, then the
     * sport packs; null when none has it.
     */
    fun athlete(
        key: String,
        featured: Collection<Pack>,
        extras: Map<String, Pack>,
        sportPacks: List<Pack> = emptyList(),
    ): Athlete? {
        val id = CardKey.idOf(key)
        val sport = CardKey.sportOf(key)
        val packs = featured + byPackId(extras) + sportPacks
        val shown =
            packs.firstNotNullOfOrNull { pack -> pack.athletes.firstOrNull { it.id == id && it.sport == sport } }
                ?: packs
                    .takeIf { CardKey.SEPARATOR !in key }
                    ?.firstNotNullOfOrNull { pack -> pack.athletes.firstOrNull { it.id == id } }
        return shown?.signed(signatures(packs))
    }

    /**
     * The athletes of extra pack [pack] whose `team` is [team] (all of them for null), each QID once,
     * as the merged list shows them: a featured athlete stands in for its extra-pack copy.
     */
    fun deck(
        pack: Pack,
        team: String?,
        featured: Collection<Pack>,
    ): List<Athlete> {
        val featuredById = featured.flatMap { it.athletes }.associateBy { it.id }
        val signatures = signatures(featured + pack)
        return pack.athletes
            .filter { team == null || it.team == team }
            .distinctBy { it.id }
            .map { (featuredById[it.id] ?: it).signed(signatures) }
    }

    /** The signature of each player of [packs], by sport and QID; the earliest pack that has one wins. */
    private fun signatures(packs: Collection<Pack>): Map<Pair<String, String>, Signature> {
        val found = HashMap<Pair<String, String>, Signature>()
        packs.forEach { pack ->
            pack.athletes.forEach { athlete ->
                athlete.signature?.let { found.getOrPut(athlete.sport to athlete.id) { it } }
            }
        }
        return found
    }

    /** This copy of the player, with the signature another copy carries when it has none of its own. */
    private fun Athlete.signed(signatures: Map<Pair<String, String>, Signature>): Athlete =
        if (signature != null) this else signatures[sport to id]?.let { copy(signature = it) } ?: this

    /** The teams of [pack], each once, in alphabetical order; athletes with no team are left out. */
    fun teams(pack: Pack): List<String> =
        pack.athletes
            .mapNotNull { it.team?.takeIf(String::isNotBlank) }
            .distinct()
            .sortedWith(englishCollator())

    /** The extra packs in `pack_id` order (as a sorted map gave them). */
    fun byPackId(extras: Map<String, Pack>): List<Pack> = extras.entries.sortedBy { it.key }.map { it.value }

    /** The sport packs with the featured ones ([featuredIds]) first, each group in `pack_id` order. */
    fun sportPacksInOrder(
        packs: Map<String, Pack>,
        featuredIds: Set<String>,
    ): List<Pack> =
        packs.entries
            .sortedWith(compareBy({ it.key !in featuredIds }, { it.key }))
            .map { it.value }
}
