// The club tables: the career total less the reserve sides, and one club's own total.
// Port of the club functions of tools/content/all_competitions.py.

import { cleanCell } from "./cells";
import { extractAsOfDates, latestDate } from "./dates";
import { extractLink } from "./infobox";
import { appsGoals, hasStateLeague, label, leaguePair, parseRows, rowSpan, trailingColumns, type Row } from "./rows";
import { careerStatisticsSection, careerTexts, extractTables } from "./sections";
import { isSeniorTeam, LOAN_MARKS } from "./teams";

const CAREER_TOTAL_LABELS = ["career total", "career totals", "total career"];

export interface ClubTotal {
  apps: number | null;
  goals: number;
  league_apps: number | null;
  league_goals: number | null;
  raw: string;
}

export interface ClubSpell {
  apps: number;
  goals: number;
  all_apps: number;
  all_goals: number;
  as_of: string | null;
}

type Sums = [apps: number | null, goals: number | null, leagueApps: number | null, leagueGoals: number | null];

/**
 * The numbers of the club table's reserve-team season rows. Wikipedia's "Career total" includes reserve sides
 * (Barcelona B, Monaco II); published career totals do not. A club cell covers `rowspan` rows. Its own "Total"
 * header row is skipped, the season rows add up. Null for a number that can't be read.
 */
function reserveTotals(rows: Row[], trailing: number, state: boolean): Sums {
  const sums: Sums = [0, 0, 0, 0];
  let left = 0;
  for (const row of rows) {
    const first = row.cells[0];
    if (left === 0) {
      if (first.header || isSeniorTeam(cleanCell(first.content))) continue;
      left = rowSpan(first) ?? 1;
    }
    left--;
    if (first.header) continue;
    const values = [...appsGoals(row.cells, trailing), ...leaguePair(row.cells, state)];
    values.forEach((value, i) => {
      const sum = sums[i];
      sums[i] = sum !== null && value !== null ? sum + value : null;
    });
  }
  return sums;
}

const minus = (value: number | null, part: number | null) => (value !== null && part !== null ? value - part : null);

/** The 'Career total' row less the reserve-team rows, null without a readable one. */
export function parseClubTables(tables: string[]): ClubTotal | null {
  for (const table of tables) {
    const rows = parseRows(table);
    const trailing = trailingColumns(rows);
    if (trailing === null) continue;
    for (const row of rows) {
      if (!CAREER_TOTAL_LABELS.includes(label(row.cells[0]))) continue;
      const [apps, goals] = appsGoals(row.cells, trailing);
      const state = hasStateLeague(rows);
      const [leagueApps, leagueGoals] = leaguePair(row.cells.slice(1), state);
      const [rApps, rGoals, rLeagueApps, rLeagueGoals] = reserveTotals(rows, trailing, state);
      if (goals === null || rGoals === null) return null;
      return {
        apps: minus(apps, rApps),
        goals: goals - rGoals,
        league_apps: minus(leagueApps, rLeagueApps),
        league_goals: minus(leagueGoals, rLeagueGoals),
        raw: row.raw,
      };
    }
  }
  return null;
}

/**
 * The career table's "Total" row of `club` (its article title): league and all-competitions numbers. Null unless
 * the club has exactly one block of season rows with a readable total. Two spells at one club are two blocks, so
 * they give null as well, also when the table links only one of them.
 */
export function clubSpell(wikitext: string, club: string): ClubSpell | null {
  const texts = careerTexts(careerStatisticsSection(wikitext) ?? "").club;
  const dates = extractAsOfDates(texts.join("\n"));
  for (const table of texts.flatMap(extractTables)) {
    const rows = parseRows(table);
    const trailing = trailingColumns(rows);
    if (trailing === null) continue;
    const links = rows.map((row) => extractLink(row.cells[0].content));
    const labels = rows.map((row) => cleanCell(row.cells[0].content).replace(LOAN_MARKS, "").toLowerCase());
    const named = new Set(labels.filter((_, i) => links[i] === club));
    const starts = rows.flatMap((_, i) => (links[i] === club || (links[i] === null && named.has(labels[i])) ? [i] : []));
    if (starts.length !== 1) return null;
    const span = rowSpan(rows[starts[0]].cells[0]) ?? 0;
    const total = rows.slice(starts[0], starts[0] + span).find((r) => label(r.cells[0]) === "total")?.cells;
    if (!total) return null;
    const [apps, goals] = leaguePair(total.slice(1), hasStateLeague(rows));
    const [allApps, allGoals] = appsGoals(total, trailing);
    if (apps === null || goals === null || allApps === null || allGoals === null) return null;
    return { apps, goals, all_apps: allApps, all_goals: allGoals, as_of: latestDate(dates) };
  }
  return null;
}
