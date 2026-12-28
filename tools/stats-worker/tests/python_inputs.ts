// The inputs of the Python tests, copied unchanged (tools/content/tests/test_all_competitions.py, test_refresh_totals.py).

export const RONALDO = `==Career statistics==
===Club===
{{updated|match played 12 December 2026}}
{| class="wikitable nowrap" style="text-align:center"
!rowspan=2|Club
!rowspan=2|Season
!colspan=3|League
!colspan=2|National cup
!colspan=2|League cup
!colspan=2|Continental
!colspan=2|Other
!colspan=2|Total
|-
!Division||Apps||Goals||Apps||Goals||Apps||Goals||Apps||Goals||Apps||Goals||Apps||Goals
|-
|[[Al-Nassr FC|Al-Nassr]]||2026–27||Saudi Pro League||14||11||0||0||colspan="2"|—||4||2||0||0||18||13
|-
!colspan="3"|Career total
!774!!611!!78!!44!!12!!4!!220!!160!!33!!24!!1,117!!843
|}

===International===
{|class="wikitable" style="text-align:center"
!rowspan=2|Team
!rowspan=2|Year
!colspan=2|Competitive
!colspan=2|Friendly
!colspan=2|Total
|-
!Apps!!Goals!!Apps!!Goals!!Apps!!Goals
|-
|rowspan=2|[[Portugal national under-17 football team|Portugal U17]]
|2001||4||3||3||2||7||5
|-
!Total
!4
!3
!3
!2
!7
!5
|-
| rowspan="2" |[[Portugal national football team|Portugal]]
|2026||6||5||2||1||8||6
|-
!Total
!178
!124
!56
!22
!234
!146
|-
!colspan=2|Career total
!193
!131
!75
!33
!268
!164
|}
`;

export const KANE = `==Career statistics==
===Club===
{{updated|match played 20 November 2026}}
{| class="wikitable" style="text-align: center;"
!rowspan="2"|Club
!rowspan="2"|Season
!colspan="3"|League
!colspan="2"|National cup
!colspan="2"|League cup
!colspan="2"|Europe
!colspan="2"|Other
!colspan="2"|Total
|-
!Division!!Apps!!Goals!!Apps!!Goals!!Apps!!Goals!!Apps!!Goals!!Apps!!Goals!!Apps!!Goals
|-
|[[FC Bayern Munich|Bayern Munich]]||2026–27||Bundesliga||10||4||1||2||colspan="2"|—||4||4||1||0||16||10
|-
!colspan="3"|Career total
!477||329||36||30||22||7||118||82||10||4||663||452
|}

===International===
{{updated|match played 15 November 2026}}
{| class="wikitable" style="text-align: center;"
!National team!!Year!!Apps!!Goals
|-
|rowspan="2"|[[England national football team|England]]
|2026||15||15
|-
!colspan="2"|Total||127||93
|}
`;

export const MARADONA = `==Career statistics==
===Club===
{| class="wikitable" style="text-align:center"
!rowspan="2"|Club
!rowspan="2"|Season
!colspan="3"|League
!colspan="2"|National cup
!colspan="2"|Continental
!colspan="2"|Other
!colspan="2"|Total
|-
!Division!!Apps!!Goals!!Apps!!Goals!!Apps!!Goals!!Apps!!Goals!!Apps!!Goals
|-
|[[Boca Juniors]]||1997–98||Argentine Primera División||5||2||colspan="2"|–||colspan="2"|–||colspan="2"|–||5||2
|-
!colspan="3"|Career total
!491||259||58||35||32||13||8||4||589||311
|}

===International===
{| class="wikitable" style="text-align:center"
!rowspan="2"|Team
!rowspan="2"|Year
!colspan="2"|Competitive
!colspan="2"|Friendly
!colspan="2"|Total
|-
!Apps!!Goals!!Apps!!Goals!!Apps!!Goals
|-
|rowspan="2"|[[Argentina U20]]
|1977||3||0||0||0||3||0
|-
!Total||14||7||1||1||15||8
|-
|rowspan="2"|[[Argentina national football team|Argentina]]
|1994||2||1||5||1||7||2
|-
!Total||46||17||45||17||91||34
|-
!colspan="2"|Career total||60||24||46||18||106||42
|}
`;

export const NO_CAREER_TOTAL = `==Career statistics==
===Club===
{| class="wikitable"
!rowspan="2"|Club!!rowspan="2"|Season!!colspan="2"|League!!colspan="2"|Total
|-
!Apps!!Goals!!Apps!!Goals
|-
|[[Santos FC|Santos]]||1974||10||1||27||10
|-
!Total
!410!!468!!659!!643
|}

===International===
{| class="wikitable"
!Team!!Year!!Apps!!Goals
|-
|[[Brazil national football team|Brazil]]||1971||2||1
|-
!colspan="2"|Total||92||77
|}
`;

export const NO_INTL_TABLE = `==Career statistics==
===Club===
{{updated|2 October 2026}}
{| class="wikitable"
!rowspan="2"|Club!!rowspan="2"|Season!!colspan="3"|League!!colspan="2"|Total
|-
!Division!!Apps!!Goals!!Apps!!Goals
|-
!colspan="3"|Career total
!364!!234!!462!!323
|}

===International===
As of 2 August 2025, she has scored 122 goals in 213 appearances.
`;

export const MISSING_APPS = `==Career statistics==
===Club===
{{updated|10 May 2026}}
{| class="wikitable"
!rowspan="2"|Club!!rowspan="2"|Season!!colspan="3"|League!!colspan="2"|Total
|-
!Division!!Apps!!Goals!!Apps!!Goals
|-
!colspan="3"|Career total
!200!!150!!—!!180
|}

===International===
{| class="wikitable"
!National team!!Year!!Apps!!Goals
|-
|[[Team]]||2020||50||30
|-
!colspan="2"|Total||50||30
|}
`;

export const RESERVES = `==Career statistics==
===Club===
{{updated|20 December 2026}}
{| class="wikitable"
!rowspan="2"|Club!!rowspan="2"|Season!!colspan="3"|League!!colspan="2"|Total
|-
!Division!!Apps!!Goals!!Apps!!Goals
|-
|[[FC Barcelona C|Barcelona C]]
|[[2003-04 Tercera|2003-04]]
|Tercera
|10||5||10||5
|-
|rowspan="3"|[[FC Barcelona B|Barcelona B]]
|2003-04
|Segunda B
|5||0||5||0
|-
|2004-05
|Segunda B
|17||6||17||6
|-
!colspan="2"|Total
!22!!6!!22!!6
|-
|[[FC Barcelona|Barcelona]]
|2004-05
|La Liga
|7||1||9||1
|-
!colspan="3"|Career total
!39!!12!!41!!12
|}

===International===
{| class="wikitable"
!National team!!Year!!Apps!!Goals
|-
|Argentina||2005||3||2
|-
!colspan="2"|Total||3||2
|}
`;

export const INFOBOX = `{{Infobox football biography
| years1 = 2003-2004 | clubs1 = [[Old FC]] | caps1 = 5 | goals1 = 1
| years2 = 2023– | clubs2 = [[New FC]] | caps2 = %s | goals2 = %s
| club_update = 20 December 2026
}}
`;

export const TABLE_WIKITEXT = `{{Infobox football biography
| years1 = 2015–2018 | clubs1 = [[Old FC]] | caps1 = 48 | goals1 = 22
| years2 = 2018– | clubs2 = [[New FC]] | caps2 = %s | goals2 = %s
| club_update = 18 December 2026
}}
==Career statistics==
===Club===
{{updated|22 December 2026}}
{| class="wikitable"
!rowspan="2"|Club!!rowspan="2"|Season!!colspan="3"|League!!colspan="2"|Cup!!colspan="2"|Total
|-
!Division!!Apps!!Goals!!Apps!!Goals!!Apps!!Goals
|-
|rowspan="2"|[[Old FC]]
|2015
|Liga
|48||22||14||5||62||27
|-
!colspan="2"|Total
!48!!22!!14!!5!!62!!27
|-
|rowspan="3"|[[New FC]]
|2018
|Serie A
|267||132||111||46||378||178
|-
|2026
|Serie A
|10||7||4||0||14||7
|-
!colspan="2"|Total
!277!!139!!115!!46!!392!!185
|-
!colspan="3"|Career total
!325!!161!!129!!51!!454!!212
|}
`;
