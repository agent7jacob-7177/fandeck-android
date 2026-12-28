// The cases of tools/content/tests/test_refresh_totals.py against screen(), and those of the live run of 2026-12-28.

import { describe, expect, it } from "vitest";
import { chooseCountry, infoboxCountry } from "../src/international";
import { parseArticle, type Entry, type Spell } from "../src/worker/entry";
import { screen, type Verdict } from "../src/worker/hold";
import { holdReason, sameTeam } from "../src/worker/rules";
import { newClubLink, type NewClub } from "../src/worker/spells";
import { INFOBOX, RESERVES, TABLE_WIKITEXT } from "./python_inputs";

const TODAY = "2026-12-28";
const NAMES = { Q1: "Old FC", Q2: "New FC", Q3: "FC Barcelona", Q9: "Spain men's national football team" };

function read(old: Entry, wikitext: string, club?: NewClub): Verdict {
  const article = { title: "X", revid: 7, timestamp: "2026-12-23T10:00:00Z", wikitext };
  return screen({ old, article, parsed: parseArticle(article, TODAY), teams: NAMES, today: TODAY, club });
}
const published = (verdict: Verdict) => ("publish" in verdict ? verdict.publish : null);
const held = (verdict: Verdict) => ("hold" in verdict ? verdict.hold : null);

const percent = (...values: (string | number)[]) => values.reduce<string>((text, v) => text.replace("%s", String(v)), INFOBOX);
const running = (a: number, g: number, s = "2023", revid = 6): Entry => ({ revid, teams: [{ i: "Q2", s, a, g }] });

describe("the plausibility gate", () => {
  it.each([
    [991, 1352, false], [989, 1352, false], [988, 1352, true], [998, 1353, true], [990, 1351, true],
    [990, undefined, true], [989, 1362, true],
  ])("%s goals in %s appearances: held %s", (goals, appearances, expected) => {
    expect(holdReason({ goals: 989, appearances: 1351 }, { goals, appearances }) !== null).toBe(expected);
  });

  it.each([["FK Buxoro", "Bukhara"], ["FC Maxline Viciebsk", "Maxline Vitebsk"], ["Al-Nasser SC", "Al-Nasr (LBY)"]])(
    "%s is %s", (name, team) => expect(sameTeam(name, false, { team })).toBe(true));

  it("does not shorten a national team", () => {
    expect(sameTeam("Spain", true, { team: "Spain U21" })).toBe(false);
  });
});

describe("the running spell", () => {
  it("follows the infobox", () => {
    expect(published(read(running(121, 113), percent(122, 115)))).toEqual(
      { revid: 7, teams: [{ i: "Q2", s: "2023", a: 122, g: 115 }] });
  });

  it("is held when implausible", () => {
    expect(held(read(running(121, 113), percent(122, 511)))).toBe("New FC: goals 113 -> 511");
  });

  it("is left alone when the row starts in another year", () => {
    expect(published(read(running(121, 113, "2021"), percent(122, 115)))?.teams).toEqual(running(121, 113, "2021").teams);
  });

  it.each([
    ["goals without a new appearance", running(122, 113), percent(122, 115), "New FC: goals 113 -> 115 without a new match"],
    ["more than 10 appearances", running(100, 113), percent(122, 113), "New FC: appearances 100 -> 122"],
    ["an appearance count that is gone", running(121, 113), percent("", 113), "New FC: appearances can't be read (was 121)"],
    ["Akram Afif", running(79, 63), percent(160, 137), "New FC: goals 63 -> 137"],
    ["Alan Franco", running(123, 0), percent(158, 0), "New FC: appearances 123 -> 158"],
    ["a national row of another team", { revid: 6, teams: [{ i: "Q9", n: 1 as const, s: "2023", a: 1, g: 0 }] },
      "{{Infobox football biography\n| nationalyears1 = 2023– | nationalteam1 = [[Catalonia national team|Catalonia]] | nationalcaps1 = 2 | nationalgoals1 = 0\n}}",
      "Spain men's national football team: the infobox row is Catalonia 2/0"],
    ["another club without a closed row of the old one", { revid: 6, teams: [{ i: "Q1", s: "2023", a: 1, g: 0 }] },
      percent(2, 0), "Old FC: the infobox row is New FC 2/0"],
  ])("is held for %s", (_, old, wikitext, reason) => {
    expect(held(read(old, wikitext))).toBe(reason);
  });

  it("says when the held reading is the first one", () => {
    const { revid: _, ...old } = running(79, 63);
    expect(held(read(old, percent(160, 137)))).toBe("first reading: New FC: goals 63 -> 137");
  });
});

describe("a transfer", () => {
  const box = (row: string) => `{{Infobox football biography
| years1 = 2023–2026 | clubs1 = [[Old FC]] | caps1 = 60 | goals1 = 9
| years2 = 2026– | clubs2 = ${row} | caps2 = 2 | goals2 = 1
}}`;
  const old: Entry = { revid: 6, teams: [{ i: "Q1", s: "2023", a: 55, g: 8 }] };
  const wikitext = box("[[Real Sample|Sample]]");
  const club = { id: "Q50", title: "Real Sample" };

  it("asks for the new club's item", () => {
    expect(newClubLink(old.teams!, wikitext, 2026, NAMES)).toBe("Real Sample");
  });

  it("closes the old spell, which keeps its numbers, and adds the new one", () => {
    const verdict = read(old, wikitext, club);
    expect(published(verdict)?.teams).toEqual(
      [{ i: "Q1", s: "2023", e: "2026", a: 55, g: 8 }, { i: "Q50", s: "2026", a: 2, g: 1 }]);
    expect("added" in verdict && verdict.added).toEqual({ Q50: "Real Sample" });
  });

  it("marks a loan", () => {
    expect(published(read(old, box("→ [[Real Sample]] (loan)"), club))?.teams?.[1]).toMatchObject({ l: 1 });
  });

  it("is held for a club without a Wikidata item", () => {
    expect(held(read(old, wikitext, { id: null, title: "Real Sample" }))).toBe("new club Sample: no Wikidata item");
    expect(held(read(old, box("Sample")))).toBe("new club Sample: no Wikidata item");
  });

  // John Egan, whose open spell in the file ended in 2016: two clubs lie between it and the open row.
  const later = (between: string) => `{{Infobox football biography
| years1 = 2023–2024 | clubs1 = [[Old FC]] | caps1 = 60 | goals1 = 9
| years2 = 2024–2026 | clubs2 = ${between} | caps2 = 30 | goals2 = 3
| years3 = 2026– | clubs3 = [[Real Sample|Sample]] | caps3 = 2 | goals3 = 1
}}`;

  it("is held, without a lookup, when a club in between is not in the file", () => {
    const text = later("[[Middle Town F.C.|Middle Town]]");
    expect(newClubLink(old.teams!, text, 2026, NAMES)).toBeNull();
    expect(held(read(old, text))).toBe("new club Sample: Middle Town (2024–2026) before it is not in the file");
  });

  it("is taken when the row in between is a loan, a reserve side or already in the file", () => {
    const known: Entry = { revid: 6, teams: [...old.teams!, { i: "Q2", s: "2024", e: "2026", a: 30, g: 3 }] };
    for (const [entry, between] of [[old, "→ [[Middle Town F.C.]] (loan)"], [old, "[[Old FC B]]"], [known, "[[New FC]]"]] as const) {
      expect(published(read(entry, later(between), club))?.teams?.slice(0, 2)).toEqual(
        [{ i: "Q1", s: "2023", e: "2024", a: 55, g: 8 }, { i: "Q50", s: "2026", a: 2, g: 1 }]);
    }
  });

  it("is none when the link leads to the old club", () => {
    expect(held(read(old, wikitext, { id: "Q1", title: "Old FC" }))).toBe("Old FC: the infobox row is Sample 2/1");
  });
});

/** The infobox of test_refresh_totals.py's _career() with the reserve table. */
const career = (caps: number, updated = "20 December 2026") =>
  `{{Infobox football biography\n| years1 = 2004– | clubs1 = [[FC Barcelona]] | caps1 = ${caps} | goals1 = 1\n}}\n` +
  RESERVES.replace("20 December 2026", updated);

describe("the career table", () => {
  it("gives a new player a total, and a drop of it is held", () => {
    const first = published(read({}, career(7)))!;
    expect(first.all_competitions).toMatchObject({ league_goals: 1 });
    expect(published(read(first, career(7)))).toEqual(first);
    const more = { ...first.all_competitions!, goals: first.all_competitions!.goals! + 1 };
    expect(held(read({ ...first, all_competitions: more }, career(7)))).toBe("all competitions goals 4 -> 3");
  });

  const block = { goals: 3, appearances: 12, as_of: "2026-01-01" };

  it.each([
    // Adrian Zendejas: a table that stops years ago.
    ["stops years ago", career(9, "25 August 2019"), "table is from 2019-08-25 and has 7 league matches, infobox 9"],
    // Magomed-Shapi Suleymanov: seasons are missing.
    ["misses seasons", career(20, "13 November 2022"), "table has 7 league matches, infobox 20"],
    ["is not there", career(7).split("==Career statistics==")[0], "no readable career total"],
  ])("leaves the block when the table %s, and the spells still move", (_, wikitext, reason) => {
    const caps = Number(/caps1 = (\d+)/.exec(wikitext)![1]);
    const behind: Spell[] = [{ i: "Q3", s: "2004", a: caps - 1, g: 1 }];
    const verdict = read({ revid: 6, teams: behind, all_competitions: block }, wikitext);
    expect(published(verdict)?.all_competitions).toEqual(block);
    expect(published(verdict)?.teams?.[0].a).toBe(caps);
    expect("note" in verdict && verdict.note).toBe(`all competitions: ${reason}`);
  });

  it("holds the whole entry when the block jumps past the limits", () => {
    const old = { revid: 6, all_competitions: { ...block, appearances: 1 } };
    expect(held(read(old, career(7)))).toBe("all competitions appearances 1 -> 12");
  });

  it("gives no block from such a table to a player without one", () => {
    const verdict = read({}, career(20, "13 November 2022"));
    expect(published(verdict)?.all_competitions).toBeUndefined();
    expect("note" in verdict && verdict.note).toBeNull();
  });

  it("is not used when it is below the card's own goals", () => {
    const verdict = read({ revid: 6, teams: [{ i: "Q9", n: 1, s: "2005", a: 9, g: 4 }], all_competitions: block }, career(7));
    expect("note" in verdict && verdict.note).toBe("all competitions: total 3/12 is below the card's own goals or games");
  });
});

describe("country numbers", () => {
  it.each([
    [[133, 13], [133, 13], [133, 13]],
    [[66, 33], [65, 32], [66, 33]], // one match apart: the table is fresher
    [[3, 1], [150, 43], [150, 43]], // the table's last columns are Catalonia
    [[19, 5], [0, 0], null], // youth caps in the table
    [null, [12, 1], [12, 1]],
    [[12, 1], null, [12, 1]],
  ])("table %j, infobox %j", (table, infobox, expected) => {
    const row = (pair: number[] | null) => (pair ? { apps: pair[0], goals: pair[1], raw: "" } : null);
    const chosen = chooseCountry(row(table), row(infobox));
    expect(chosen && [chosen.apps, chosen.goals]).toEqual(expected);
  });

  it("leaves regional and youth sides out", () => {
    const text = `{{Infobox football biography
| nationalyears1 = 2013– | nationalteam1 = [[Spain national team|Spain]] | nationalcaps1 = 150 | nationalgoals1 = 43
| nationalyears2 = 2014 | nationalteam2 = [[Catalonia national team|Catalonia]] | nationalcaps2 = 3 | nationalgoals2 = 1
| nationalyears3 = 2011 | nationalteam3 = [[Spain U19]] | nationalcaps3 = 20 | nationalgoals3 = 13
}}`;
    expect(infoboxCountry(text)).toMatchObject({ apps: 150, goals: 43 });
  });
});

describe("an infobox row with all competitions", () => {
  const read2 = (caps: number, goals: number, a: number, g: number, text = TABLE_WIKITEXT) =>
    read({ revid: 6, teams: [{ i: "Q2", s: "2018", a, g }] }, text.replace("%s", String(caps)).replace("%s", String(goals)));

  it("gives way to the career table", () => {
    expect(published(read2(386, 185, 275, 137))?.teams).toEqual([{ i: "Q2", s: "2018", a: 277, g: 139 }]);
    expect(published(read2(386, 185, 277, 139))?.teams).toEqual([{ i: "Q2", s: "2018", a: 277, g: 139 }]);
  });

  it("stays held for other jumps and a second spell at the club", () => {
    expect(held(read2(330, 160, 275, 137))).not.toBeNull(); // neither the league nor all competitions
    expect(held(read2(386, 185, 240, 110))).not.toBeNull(); // the table jumps too far as well
    const twice = TABLE_WIKITEXT.replace("[[Old FC]]\n|2015", "[[New FC]]\n|2015");
    expect(held(read2(386, 185, 275, 137, twice))).not.toBeNull();
  });
});
