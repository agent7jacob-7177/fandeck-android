package com.code7.fandeck.data.content

import com.code7.fandeck.data.englishCollator
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Pack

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
    ): List<Athlete> {
        val merged = LinkedHashMap<String, Athlete>()
        featured.flatMap { it.athletes }.forEach { merged.getOrPut(it.id) { it } }
        byPackId(extras)
            .flatMap { it.athletes }
            .forEach { merged.getOrPut(it.id) { it } }
        return merged.values.toList()
    }

    /** The athlete with [id], featured first, then the extra packs by `pack_id`; null when none has it. */
    fun athlete(
        id: String,
        featured: Collection<Pack>,
        extras: Map<String, Pack>,
    ): Athlete? =
        featured.firstNotNullOfOrNull { pack -> pack.athletes.firstOrNull { it.id == id } }
            ?: byPackId(extras).firstNotNullOfOrNull { pack -> pack.athletes.firstOrNull { it.id == id } }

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
        return pack.athletes
            .filter { team == null || it.team == team }
            .distinctBy { it.id }
            .map { featuredById[it.id] ?: it }
    }

    /** The teams of [pack], each once, in alphabetical order; athletes with no team are left out. */
    fun teams(pack: Pack): List<String> =
        pack.athletes
            .mapNotNull { it.team?.takeIf(String::isNotBlank) }
            .distinct()
            .sortedWith(englishCollator())

    /** The extra packs in `pack_id` order (as a sorted map gave them). */
    fun byPackId(extras: Map<String, Pack>): List<Pack> = extras.entries.sortedBy { it.key }.map { it.value }
}
