package com.code7.fandeck.data.content

import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.stats.StatsFile
import com.code7.fandeck.data.stats.withStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Installed packs, published with the numbers of `stats.json` merged into their athletes
 * ([withStats]). Every reader of [published] so gets the merged athlete, and merging happens only here:
 * when a pack goes in (that pack) and when a new file is stored (all of them).
 *
 * Not thread safe: the caller serialises the writes.
 */
internal class MergedPacks {
    /** As installed; each merge starts from these, so what a file no longer carries goes back to the pack's. */
    private var installed = emptyMap<String, Pack>()
    private val _published = MutableStateFlow<Map<String, Pack>>(emptyMap())
    val published: StateFlow<Map<String, Pack>> = _published

    fun replace(
        packs: Map<String, Pack>,
        stats: StatsFile?,
    ) {
        installed = packs
        _published.value = packs.mapValues { it.value.merged(stats) }
    }

    fun put(
        key: String,
        pack: Pack,
        stats: StatsFile?,
    ) {
        installed = installed + (key to pack)
        _published.value = _published.value + (key to pack.merged(stats))
    }

    fun remerge(stats: StatsFile?) = replace(installed, stats)

    private fun Pack.merged(stats: StatsFile?): Pack {
        if (stats == null) return this
        var changed = false
        val merged = athletes.map { athlete -> athlete.withStats(stats).also { changed = changed || it !== athlete } }
        return if (changed) copy(athletes = merged) else this
    }
}
