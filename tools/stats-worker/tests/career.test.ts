import { readdirSync, readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { block, missingSeasons, parseCareerStats } from "../src/career";
import { isSeniorTeam } from "../src/teams";
import { KANE, MARADONA, MISSING_APPS, NO_CAREER_TOTAL, NO_INTL_TABLE, RESERVES, RONALDO } from "./python_inputs";

const GOLDEN = new URL("../../content/fixtures/stats/", import.meta.url);
const files = readdirSync(GOLDEN).filter((name) => name.endsWith(".json"));
const WIKI = "https://en.wikipedia.org/wiki/";

describe("golden articles", () => {
  it("are all there", () => {
    expect(files.length).toBeGreaterThanOrEqual(14);
  });

  // As expected() in tools/content/stats_fixtures.py: fetch date and today are the revision's date.
  it.each(files)("%s", (name) => {
    const article = JSON.parse(readFileSync(new URL(name, GOLDEN), "utf-8"));
    const day = article.timestamp.slice(0, 10);
    const url = WIKI + article.title.replaceAll(" ", "_");
    const start = performance.now();
    const parsed = parseCareerStats(article.wikitext, url, article.revid, day);
    const problem = parsed === null ? null : missingSeasons(parsed, article.wikitext, day);
    console.log(`${name}: ${(performance.now() - start).toFixed(2)} ms`);
    expect(parsed === null ? null : block(parsed)).toStrictEqual(article.expected.all_competitions);
    expect(problem).toBe(article.expected.table_problem);
  });
});

// tools/content/tests/test_all_competitions.py. Left out: test_card_goals_counts_club_and_national_only, which
// tests card_goals and select_athletes; neither is ported.
describe("test_all_competitions.py", () => {
  const parse = (wikitext: string, page: string, revid: number) => parseCareerStats(wikitext, WIKI + page, revid, "2026-12-15");

  it.each([
    ["Cristiano_Ronaldo", RONALDO, 1391448785, 989, 1351, "2026-12-12", "1,117!!843", "!234\n!146"],
    ["Harry_Kane", KANE, 1391549538, 545, 790, "2026-11-20", "663||452", "127||93"],
    // No {{updated}} line, so the fetch date; the U20 totals are left out.
    ["Diego_Maradona", MARADONA, 1388252469, 345, 680, "2026-12-15", "589||311", "91||34"],
  ])("%s", (page, wikitext, revid, goals, appearances, asOf, clubRow, countryRow) => {
    const res = parse(wikitext, page, revid);
    expect(res).toMatchObject({ goals, appearances, as_of: asOf, source_url: `${WIKI}${page}#Career_statistics`, revid });
    expect(res!.club_row).toContain(clubRow);
    expect(res!.international_row).toContain(countryRow);
  });

  it("gives no value for a page without a career total row", () => {
    expect(parse(NO_CAREER_TOTAL, "Pel%C3%A9", 1)).toBeNull();
    expect(parse(NO_INTL_TABLE, "Marta_(footballer)", 2)).toBeNull();
    expect(parse("== Biography ==\nNo career stats section.", "Example", 3)).toBeNull();
  });

  it("leaves appearances out when they are missing", () => {
    const res = parse(MISSING_APPS, "Example", 4);
    expect(res).toMatchObject({ goals: 210, as_of: "2026-05-10" });
    expect(res).not.toHaveProperty("appearances");
  });
});

// The cases of tools/content/tests/test_refresh_totals.py for the same functions. That file does not give a fetch
// date or a today; its article is of 20 December 2026.
describe("test_refresh_totals.py", () => {
  const DAY = "2026-12-20";
  const parse = (wikitext: string) => parseCareerStats(wikitext, `${WIKI}X`, 1, DAY);
  const career = (caps: number) =>
    `{{Infobox football biography\n| years1 = 2004– | clubs1 = [[FC Barcelona]] | caps1 = ${caps} | goals1 = 1\n}}\n${RESERVES}`;

  it("leaves the reserve rows out of the club total and of the league and country parts", () => {
    expect(parse(RESERVES)).toMatchObject({
      club_goals: 1, club_apps: 9, goals: 3, appearances: 12,
      league_goals: 1, league_appearances: 7, country_goals: 2, country_appearances: 3,
    });
  });

  it("gives no value when a reserve's goals can't be read", () => {
    expect(parse(RESERVES.replace("|17||6||17||6", "|17||6||17||?"))).toBeNull();
  });

  it.each(["FC Barcelona Atlètic", "Real Madrid Castilla", "Hamburger SV II", "Jong PSV", "Columbus Crew 2",
    "Portugal Olympic football team", "Juventus F.C. Next Gen", "Stanford Cardinal women's soccer",
    "→ FC Porto B (loan)", "Bilbao Athletic"])("%s is not a senior team", (name) => {
    expect(isSeniorTeam(name)).toBe(false);
  });

  it.each(["Willem II", "D.C. United", "R.C. Lens", "1. FC Köln", "Athletic Bilbao", "Hannover 96",
    "United States women's national soccer team"])("%s is a senior team", (name) => {
    expect(isSeniorTeam(name)).toBe(true);
  });

  it.each([
    [7, 0, false], // the table has every league match
    [20, 0, true], // seasons are missing
    [20, 7, false], // the reviewed card agrees with the table: the infobox is wrong
    [20, 8, false], // and so it does when the table's own sum is one match short
    [20, 20, true], // the reviewed card has more too
  ])("infobox %i, known %i: table missing seasons is %s", (caps, known, missing) => {
    const text = career(caps);
    expect(missingSeasons(parse(text)!, text, DAY, known) !== null).toBe(missing);
  });
});
