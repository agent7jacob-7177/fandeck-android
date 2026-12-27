package com.code7.fandeck.data.stats

import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.model.StatKey
import kotlinx.serialization.json.Json

/*
 * Real players of this repository's soccer packs, frozen. Written from content/v1 by tools/content/stats_json.py:
 *
 *     athletes = {qid: stats_json.load_athletes()[qid] for qid in (MBAPPE, HAKIMI, SINCLAIR)}
 *     stats_json.dumps(stats_json.build(athletes))     # STATS_TEXT
 *
 * and each athlete's id, name, sport, reviewed, teams, awards and all_competitions as the pack has them.
 * Mbappe and Hakimi have youth spells, a loan, national spells and a block; Sinclair has no block.
 */
@Suppress("MaxLineLength", "ktlint:standard:max-line-length")
internal object StatsFixtures {
    const val MBAPPE = "Q21621995"
    const val HAKIMI = "Q26932598"
    const val SINCLAIR = "Q262802"

    /** The file as the generator writes it. */
    val STATS_TEXT =
        """
{"v":1,"teams":{"Q109500422":"AS Monaco FC II","Q12217":"Real Madrid Castilla","Q1446672":"Portland Thorns FC","Q180305":"AS Monaco FC","Q18343317":"Portland Pilots women's soccer","Q20204840":"Vancouver Angels","Q207337":"Morocco men's national football team","Q2117747":"Western New York Flash","Q3567798":"Vancouver Whitecaps","Q41420":"Borussia Dortmund","Q47774":"France men's national association football team","Q483020":"Paris Saint-Germain FC","Q499946":"Canada women's national soccer team","Q612387":"FC Gold Pride","Q631":"Inter Milan","Q8682":"Real Madrid Club de Fútbol"},"players":{
"Q21621995":{"revid":1392576842,"teams":[{"i":"Q109500422","s":"2015","e":"2016","a":12,"g":4},{"i":"Q180305","s":"2015","e":"2018","a":41,"g":16},{"i":"Q483020","s":"2017","e":"2018","l":1,"a":27,"g":13},{"i":"Q47774","n":1,"s":"2017","a":108,"g":67},{"i":"Q483020","s":"2018","e":"2024","a":178,"g":162},{"i":"Q8682","s":"2024","a":83,"g":73}],"all_competitions":{"goals":461,"appearances":603,"league_goals":264,"league_appearances":329,"country_goals":67,"country_appearances":108,"as_of":"2026-12-20"}},
"Q262802":{"teams":[{"i":"Q499946","n":1,"s":"2000","e":"2023","a":319,"g":190},{"i":"Q20204840","s":"2000","e":"2000","a":19,"g":11},{"i":"Q18343317","s":"2001","e":"2005","a":94,"g":110},{"i":"Q3567798","s":"2001","e":"2002","a":10,"g":9},{"i":"Q3567798","s":"2006","e":"2008","a":21,"g":10},{"i":"Q612387","s":"2009","e":"2010","a":40,"g":16},{"i":"Q2117747","s":"2011","e":"2012","a":15,"g":10},{"i":"Q1446672","s":"2013-01-11","e":"2024","a":204,"g":82}]},
"Q26932598":{"revid":1392299273,"teams":[{"i":"Q12217","s":"2016","e":"2017","a":28,"g":1},{"i":"Q207337","n":1,"s":"2016-10","a":105,"g":14},{"i":"Q8682","s":"2017","e":"2020","a":9,"g":2},{"i":"Q41420","s":"2018","e":"2020","l":1,"a":54,"g":7},{"i":"Q631","s":"2020","e":"2021","a":37,"g":7},{"i":"Q483020","s":"2021","a":139,"g":22}],"all_competitions":{"goals":66,"appearances":467,"league_goals":38,"league_appearances":239,"country_goals":14,"country_appearances":105,"as_of":"2026-12-16"}}
}}
        """.trimIndent()

    /** The pack athlete. */
    val MBAPPE_PACK =
        """
{"id":"Q21621995","name":"Kylian Mbappé","sport":"soccer","reviewed":true,"teams":[{"team_id":"Q1450568","team_name":"France national under-17 association football team","kind":"youth","start":"2014","end":"2014","loan":false,"stats":{"appearances":2,"goals":0}},{"team_id":"Q109500422","team_name":"AS Monaco FC II","kind":"club","start":"2015","end":"2016","loan":false,"stats":{"appearances":12,"goals":4}},{"team_id":"Q180305","team_name":"AS Monaco FC","kind":"club","start":"2015","end":"2018","loan":false,"stats":{"appearances":41,"goals":16}},{"team_id":"Q2701714","team_name":"France national under-19 association football team","kind":"youth","start":"2016","end":"2016","loan":false,"stats":{"appearances":11,"goals":7}},{"team_id":"Q483020","team_name":"Paris Saint-Germain FC","kind":"club","start":"2017","end":"2018","loan":true,"stats":{"appearances":27,"goals":13}},{"team_id":"Q47774","team_name":"France men's national association football team","kind":"national","start":"2017","loan":false,"stats":{"appearances":108,"goals":67}},{"team_id":"Q483020","team_name":"Paris Saint-Germain FC","kind":"club","start":"2018","end":"2024","loan":false,"stats":{"appearances":178,"goals":162}},{"team_id":"Q8682","team_name":"Real Madrid Club de Fútbol","kind":"club","start":"2024","loan":false,"stats":{"appearances":83,"goals":73}}],"awards":[{"name":"Knight of the Legion of Honour","year":"2018-12-31"},{"name":"Golden Boy","year":"2017"},{"name":"Kopa Trophy"},{"name":"European Golden Shoe","year":"2025"},{"name":"World Cup Golden Boot","year":"2022"},{"name":"World Cup Golden Boot","year":"2026"},{"name":"Pichichi Trophy","year":"2025"},{"name":"Pichichi Trophy","year":"2026"}],"all_competitions":{"goals":461,"appearances":603,"league_goals":264,"league_appearances":329,"country_goals":67,"country_appearances":108,"as_of":"2026-12-20","source_url":"https://en.wikipedia.org/wiki/Kylian_Mbapp%C3%A9#Career_statistics","revid":1392576842}}
        """.trimIndent()

    /** The pack athlete. */
    val HAKIMI_PACK =
        """
{"id":"Q26932598","name":"Achraf Hakimi","sport":"soccer","reviewed":true,"teams":[{"team_id":"Q12217","team_name":"Real Madrid Castilla","kind":"club","start":"2016","end":"2017","loan":false,"stats":{"appearances":28,"goals":1}},{"team_id":"Q2686567","team_name":"Morocco national under-21 football team","kind":"youth","start":"2016-06","end":"2024","loan":false,"stats":{"appearances":8,"goals":2}},{"team_id":"Q207337","team_name":"Morocco men's national football team","kind":"national","start":"2016-10","loan":false,"stats":{"appearances":105,"goals":14}},{"team_id":"Q8682","team_name":"Real Madrid Club de Fútbol","kind":"club","start":"2017","end":"2020","loan":false,"stats":{"appearances":9,"goals":2}},{"team_id":"Q41420","team_name":"Borussia Dortmund","kind":"club","start":"2018","end":"2020","loan":true,"stats":{"appearances":54,"goals":7}},{"team_id":"Q631","team_name":"Inter Milan","kind":"club","start":"2020","end":"2021","loan":false,"stats":{"appearances":37,"goals":7}},{"team_id":"Q483020","team_name":"Paris Saint-Germain FC","kind":"club","start":"2021","loan":false,"stats":{"appearances":139,"goals":22}}],"awards":[{"name":"Officer of the Order of the Throne","year":"2022-12-20"}],"all_competitions":{"goals":66,"appearances":467,"league_goals":38,"league_appearances":239,"country_goals":14,"country_appearances":105,"as_of":"2026-12-16","source_url":"https://en.wikipedia.org/wiki/Achraf_Hakimi#Career_statistics","revid":1392299273}}
        """.trimIndent()

    /** The pack athlete. */
    val SINCLAIR_PACK =
        """
{"id":"Q262802","name":"Christine Sinclair","sport":"soccer","reviewed":true,"teams":[{"team_id":"Q499946","team_name":"Canada women's national soccer team","kind":"national","start":"2000","end":"2023","loan":false,"stats":{"appearances":319,"goals":190}},{"team_id":"Q20204840","team_name":"Vancouver Angels","kind":"club","start":"2000","loan":false,"stats":{"appearances":19,"goals":11},"end":"2000"},{"team_id":"Q18343317","team_name":"Portland Pilots women's soccer","kind":"club","start":"2001","end":"2005","loan":false,"stats":{"appearances":94,"goals":110}},{"team_id":"Q3567798","team_name":"Vancouver Whitecaps","kind":"club","start":"2001","end":"2002","loan":false,"stats":{"appearances":10,"goals":9}},{"team_id":"Q5029539","team_name":"Canada women's national under-20 soccer team","kind":"youth","start":"2001","end":"2002","loan":false,"stats":{"appearances":19,"goals":27}},{"team_id":"Q3567798","team_name":"Vancouver Whitecaps","kind":"club","start":"2006","end":"2008","loan":false,"stats":{"appearances":21,"goals":10}},{"team_id":"Q612387","team_name":"FC Gold Pride","kind":"club","start":"2009","end":"2010","loan":false,"stats":{"appearances":40,"goals":16}},{"team_id":"Q2117747","team_name":"Western New York Flash","kind":"club","start":"2011","end":"2012","loan":false,"stats":{"appearances":15,"goals":10}},{"team_id":"Q1446672","team_name":"Portland Thorns FC","kind":"club","start":"2013-01-11","end":"2024","loan":false,"stats":{"appearances":204,"goals":82}}],"awards":[{"name":"National Women's Soccer League Player of the Month","year":"2013-04"},{"name":"Canada's Walk of Fame","year":"2013"},{"name":"Bobbie Rosenfeld Award"},{"name":"Honda Sports Award for Soccer","year":"2006"},{"name":"Officer of the Order of Canada"}]}
        """.trimIndent()

    val json = Json { ignoreUnknownKeys = true }

    /** Soccer's card keys, as content/v1/index.json has them. */
    val soccer =
        SportConfig(
            id = "soccer",
            name = "Soccer",
            positionLabel = "Position",
            teamStatKeys = listOf(StatKey("appearances", "Appearances"), StatKey("goals", "Goals")),
            cardStatKeys = listOf("appearances", "goals"),
        )

    fun file(): StatsFile = checkNotNull(StatsFile.parse(STATS_TEXT, json))

    fun athlete(text: String): Athlete = json.decodeFromString(Athlete.serializer(), text)

    fun mbappe() = athlete(MBAPPE_PACK)

    fun hakimi() = athlete(HAKIMI_PACK)

    fun sinclair() = athlete(SINCLAIR_PACK)
}
