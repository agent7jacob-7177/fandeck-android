// All-competitions career totals of an article: wikitext in, numbers out. No clock: the dates are parameters.
// Port of parse_career_stats, missing_seasons and block of tools/content/all_competitions.py. Both must give the
// numbers in tools/content/fixtures/stats/, so a change here needs the same change there.

import { parseClubTables } from "./club";
import { daysBetween, extractAsOfDates, latestDate } from "./dates";
import { parseInfobox } from "./infobox";
import { chooseCountry, infoboxCountry, parseInternationalTables } from "./international";
import { careerStatisticsSection, careerTexts, extractTables } from "./sections";
import { isSeniorTeam } from "./teams";

export { clubSpell, type ClubSpell } from "./club";

/** The keys an athlete's `all_competitions` block carries (DATA_FORMAT section 4). */
const BLOCK_KEYS = [
  "goals", "appearances", "league_goals", "league_appearances", "country_goals", "country_appearances",
  "as_of", "source_url", "revid",
] as const;

/** A number that is not known has no key. */
export interface CareerBlock {
  goals: number;
  appearances?: number;
  league_goals?: number;
  league_appearances?: number;
  country_goals?: number;
  country_appearances?: number;
  as_of: string;
  source_url: string;
  revid: number;
}

export interface ParsedCareer extends CareerBlock {
  club_goals: number;
  club_apps: number | null;
  international_goals: number;
  international_apps: number | null;
  club_row: string;
  international_row: string;
}

/**
 * The club career total plus the senior international total, null when either is missing.
 * `fetchDate` (ISO) is the `as_of` of an article that does not say when its table was updated.
 */
export function parseCareerStats(wikitext: string, sourceUrl: string, revid: number, fetchDate: string): ParsedCareer | null {
  const section = careerStatisticsSection(wikitext);
  if (section === null) return null;
  const texts = careerTexts(section);
  if (texts.club.length === 0) return null;

  const club = parseClubTables(texts.club.flatMap(extractTables));
  const table = parseInternationalTables(texts.international.flatMap(extractTables));
  const country = chooseCountry(table, infoboxCountry(wikitext));
  if (club === null || country === null) return null;

  const out: ParsedCareer = {
    goals: club.goals + country.goals,
    as_of: latestDate(extractAsOfDates([...texts.club, ...texts.international].join("\n"))) ?? fetchDate,
    source_url: `${sourceUrl.split("#", 1)[0]}#Career_statistics`,
    revid,
    club_goals: club.goals,
    club_apps: club.apps,
    international_goals: country.goals,
    international_apps: country.apps,
    club_row: club.raw,
    international_row: country.raw,
  };
  if (club.apps === null || country.apps === null) return out;
  out.appearances = club.apps + country.apps;
  const { league_apps: leagueApps, league_goals: leagueGoals } = club;
  if (
    leagueApps !== null && leagueGoals !== null && leagueApps >= 0 && leagueGoals >= 0 &&
    country.apps >= 0 && country.goals >= 0 && club.goals >= leagueGoals && club.apps >= leagueApps
  ) {
    out.league_goals = leagueGoals;
    out.league_appearances = leagueApps;
    out.country_goals = country.goals;
    out.country_appearances = country.apps;
  }
  return out;
}

/** An older table that also has fewer matches than the infobox was not kept up to date. */
const MAX_TABLE_AGE_DAYS = 200;

/**
 * Why the career table looks incomplete, or null. Some tables lack whole seasons or clubs, so their total is too
 * low. The infobox lists the league matches and goals of every club: a table that differs by more than 5% (or 3)
 * is not used, unless it covers `knownLeague`, the league matches of a reviewed card (an infobox can be wrong too).
 */
export function missingSeasons(parsed: ParsedCareer, wikitext: string, today: string, knownLeague = 0): string | null {
  const league = parsed.league_appearances;
  const leagueGoals = parsed.league_goals;
  if (league === undefined || leagueGoals === undefined) return "no league and country split";
  let infobox = 0;
  let goals = 0;
  for (const club of parseInfobox(wikitext).clubs) {
    if (!isSeniorTeam(club.team) || !isSeniorTeam(club.link ?? "")) continue;
    infobox += club.apps ?? 0;
    goals += club.goals ?? 0;
  }
  // A table's sum can be one match off.
  if (knownLeague && knownLeague - 1 <= league && league <= 1.05 * knownLeague + 3) return null;
  if (Math.abs(league - infobox) > Math.max(3, 0.05 * infobox)) {
    return `table has ${league} league matches, infobox ${infobox}`;
  }
  if (Math.abs(leagueGoals - goals) > Math.max(3, 0.05 * goals)) {
    return `table has ${leagueGoals} league goals, infobox ${goals}`;
  }
  if (daysBetween(parsed.as_of, today) > MAX_TABLE_AGE_DAYS && league < infobox) {
    return `table is from ${parsed.as_of} and has ${league} league matches, infobox ${infobox}`;
  }
  return null;
}

/** The `all_competitions` block of a parsed article. */
export function block(parsed: ParsedCareer): CareerBlock {
  return Object.fromEntries(BLOCK_KEYS.filter((key) => key in parsed).map((key) => [key, parsed[key]])) as unknown as CareerBlock;
}
