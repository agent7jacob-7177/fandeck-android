// The senior country numbers: from the international table, checked against the infobox.
// Port of the international functions of tools/content/all_competitions.py.

import { cleanCell } from "./cells";
import { extractInfobox, parseInfobox } from "./infobox";
import { appsGoals, label, parseRows, trailingColumns, type Row } from "./rows";
import { isCountry, isYouthTeam } from "./teams";

export interface CountryTotal {
  apps: number | null;
  goals: number;
  raw: string;
}

/** The senior total rows of one table. */
function seniorTotals(rows: Row[], trailing: number): CountryTotal[] {
  let currentTeam = "";
  const totals: CountryTotal[] = [];
  let anyYouth = false;
  for (const row of rows) {
    const first = label(row.cells[0]);
    // "Career total" in a multi-team table includes youth teams; it is used only when no team has a total.
    if (first === "total" || first === "career total") {
      if (first === "career total" && (totals.length > 0 || anyYouth)) continue;
      const [apps, goals] = appsGoals(row.cells, trailing);
      if (goals === null) continue;
      if (first === "total" && currentTeam && isYouthTeam(currentTeam)) anyYouth = true;
      else totals.push({ apps, goals, raw: row.raw });
      continue;
    }
    // A data row that starts with a team cell (often with a rowspan) names the team of the rows below it.
    if (!row.cells[0].header) {
      const candidate = cleanCell(row.cells[0].content);
      if (candidate && !/^\d{4}[^\n]*$/.test(candidate) && !/^[\d,]+$/.test(candidate)) currentTeam = candidate;
    }
  }
  return totals;
}

/** The senior total row(s) of the first table that has any, added up. */
export function parseInternationalTables(tables: string[]): CountryTotal | null {
  for (const table of tables) {
    const rows = parseRows(table);
    const trailing = trailingColumns(rows);
    if (trailing === null) continue;
    const totals = seniorTotals(rows, trailing);
    if (totals.length === 0) continue;
    return {
      apps: totals.reduce<number | null>((sum, t) => (sum !== null && t.apps !== null ? sum + t.apps : null), 0),
      goals: totals.reduce((sum, t) => sum + t.goals, 0),
      raw: totals.map((t) => t.raw).join("\n---\n"),
    };
  }
  return null;
}

/**
 * Senior caps and goals from the infobox, for an article without an international table. 0 and 0 when the infobox
 * lists no senior national team; null without an infobox or when its numbers can't be read.
 */
export function infoboxCountry(wikitext: string): (CountryTotal & { apps: number }) | null {
  if (extractInfobox(wikitext) === null) return null;
  let apps = 0;
  let goals = 0;
  const raw: string[] = [];
  for (const row of parseInfobox(wikitext).national) {
    if (!isCountry(row.team)) continue;
    if (row.apps === null || row.goals === null) return null;
    apps += row.apps;
    goals += row.goals;
    raw.push(`infobox ${row.years} ${row.team} ${row.apps}/${row.goals}`);
  }
  return { apps, goals, raw: raw.join("; ") };
}

/**
 * The country numbers: the table's when the infobox agrees, else the infobox's. A table can lag behind, or hold a
 * second team in the next columns (Spain and Catalonia). Numbers the infobox does not know at all are not used.
 */
export function chooseCountry(table: CountryTotal | null, infobox: (CountryTotal & { apps: number }) | null): CountryTotal | null {
  if (table === null) return infobox;
  if (infobox === null || table.apps === null) return table;
  if (Math.abs(table.apps - infobox.apps) <= 3 && Math.abs(table.goals - infobox.goals) <= 2) return table;
  return infobox.apps ? infobox : null;
}
