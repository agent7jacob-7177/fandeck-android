package com.code7.fandeck.domain

import com.code7.fandeck.data.model.StatKey

/**
 * One card stat: [career] is club + senior international. A side with no numbers is null, never a made-up 0.
 * Youth spells, reserve and Olympic teams ([isSeniorTeam]) and any other kind are left out.
 */
data class CareerStat(
    val key: StatKey,
    val career: Int,
    val club: Int?,
    val country: Int?,
)
