package com.code7.fandeck.domain

// Reserve sides (Barcelona B, Monaco II, Jong Ajax, Castilla), club youth sides and Olympic teams.
// Same rule as `is_senior_team` in tools/content/wikidata_map.py.
private val notSenior =
    Regex(
        """ (B|C|II|III|2)$|^Jong |\bCastilla\b|\bBar(celona|ça) Atl[eè]tic$|\bReserves?\b|""" +
            """\bNext Gen$| Youth$|\bOlympic\b.*\bteam$|\bU-?\d{2}s?$|^Bilbao Athletic$|""" +
            """^Sevilla Atl[eé]tico$|^Atl[eé]tico Madrileño$|^Betis Deportivo|^Valencia( CF)? Mestalla$|""" +
            """^Celta Fortuna$|^Milan Futuro$|^RSCA Futures$|^Club NXT$| \(?NPL\)?$| (wo)?men's soccer$""",
    )

// First teams whose name looks like a reserve side's.
private val seniorClubs = setOf("Willem II")

/** False for a reserve, club youth or Olympic team, whose matches no career total counts. */
internal fun isSeniorTeam(name: String): Boolean =
    name.trim().let { it in seniorClubs || !notSenior.containsMatchIn(it) }
