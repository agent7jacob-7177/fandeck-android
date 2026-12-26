# Golden articles for the stats.json parsers

One real article per file, trimmed to its football infobox and its `== Career statistics ==` section (nothing inside them is changed).
`career_stats.py`, `all_competitions.py` and the TypeScript parser of the watcher must all give the numbers in `expected` for this text.

## Source and licence

The `wikitext` of every file is text from the English Wikipedia, by its contributors, licensed under
[Creative Commons Attribution-ShareAlike 4.0](https://creativecommons.org/licenses/by-sa/4.0/) (CC BY-SA 4.0).
Changes: the rest of each article was removed. The exact revision and its authors are at
`https://en.wikipedia.org/w/index.php?oldid=<revid>` (and `?title=<title>&action=history`). These files stay under CC BY-SA 4.0;
the licence of the repository's code does not apply to them.

## Format

| Key | Content |
|---|---|
| `title`, `revid`, `timestamp`, `wikitext` | what `career_stats.py` reads (MediaWiki wikitext, not HTML) |
| `expected.infobox` | `career_stats.parse_infobox(wikitext)` without the `raw_caps` and `raw_goals` strings |
| `expected.all_competitions` | `all_competitions.block(parse_career_stats(...))`, fetch date = the revision's date; `null` when there is no readable total |
| `expected.table_problem` | `all_competitions.missing_seasons(...)` with today = the revision's date; a text means the table is not used |

## Cases

| File | Covers |
|---|---|
| `manuel_neuer.json` | goalkeeper, 0 goals, dashes in the table |
| `gianluigi_buffon.json` | goalkeeper, retired (no running spell) |
| `mary_earps.json` | woman, goalkeeper, transfer this season |
| `aitana_bonmati.json` | woman, diacritics, footnote in a number, reserve team without numbers |
| `marta_footballer.json` | woman, career table that lacks seasons (`table_problem`) |
| `antoine_semenyo.json` | transfer this season |
| `robert_lewandowski.json` | transfer this season (other country and league) |
| `ilkay_gundogan.json` | dotted capital I and breve in the name |
| `martin_odegaard.json` | Ø in the name and the title |
| `son_heung_min.json` | Korean text inside the infobox, footnote in a number |
| `lionel_messi.json` | footnotes in numbers, large table |
| `neymar.json` | Brazil: state championship columns count as league |
| `pele.json` | retired, footnotes, career table with no readable total |
| `timothy_fayulu.json` | no career statistics section, blank number |

## Changing them

`python3 tools/content/stats_fixtures.py record "<title>" ...` fetches the current revision, trims it and writes the parsers' numbers
(this changes the text too). A parser change that changes a number must change `expected` in the same pull request, so the
TypeScript parser fails until it follows.
