// The rows of one career table and the numbers in them.
// Port of the row functions of tools/content/all_competitions.py.

import { cleanCell, parseCount, splitAttrContent, splitOutsideMarkup } from "./cells";
import { lstrip, splitLines, strip } from "./py";

export interface Cell {
  header: boolean;
  attrs: string;
  content: string;
}

/** A table row: its wikitext and its cells, at least one. */
export interface Row {
  raw: string;
  cells: Cell[];
}

export type Pair = [apps: number | null, goals: number | null];

/** The lines of each row of a {| ... |} block. */
function rowLines(table: string): string[][] {
  const rows: string[][] = [];
  let current: string[] = [];
  let started = false;
  for (const line of splitLines(table)) {
    const s = strip(line);
    if (!started) {
      started = s.startsWith("{|");
      continue;
    }
    if (s.startsWith("|}")) break;
    if (s.startsWith("|+")) continue;
    if (s.startsWith("|-")) {
      if (current.length) rows.push(current);
      current = [];
      continue;
    }
    current.push(line);
  }
  if (current.length) rows.push(current);
  return rows;
}

export function parseRows(table: string): Row[] {
  const rows: Row[] = [];
  for (const lines of rowLines(table)) {
    const cells: Cell[] = [];
    for (const line of lines) {
      const s = lstrip(line);
      const header = s.startsWith("!");
      if (header || s.startsWith("|")) {
        for (const chunk of splitOutsideMarkup(s.slice(1), header ? ["!!", "||"] : ["||"])) {
          const [attrs, content] = splitAttrContent(chunk);
          cells.push({ header, attrs, content });
        }
      } else if (cells.length) {
        const last = cells[cells.length - 1];
        last.content = strip(`${last.content} ${s}`);
      }
    }
    if (cells.length) rows.push({ raw: strip(lines.join("\n")), cells });
  }
  return rows;
}

/** A cell's text in lower case, for headings and row labels. */
export function label(cell: Cell): string {
  return cleanCell(cell.content).toLowerCase();
}

/** The rows a cell covers by its rowspan attribute, null without one. */
export function rowSpan(cell: Cell): number | null {
  const span = /rowspan\s*=\s*"?(\d+)/i.exec(cell.attrs);
  return span ? Number(span[1]) : null;
}

/** For a table with Apps and Goals headings: the columns after the last Goals. Null for any other table. */
export function trailingColumns(rows: Row[]): number | null {
  const isApps = (l: string | undefined) => l === "apps" || l === "app";
  for (const row of rows.slice(0, 4)) {
    const labels = row.cells.map(label);
    if (labels.some(isApps) && labels.includes("goals")) {
      const lastGoals = labels.lastIndexOf("goals");
      if (lastGoals >= 1 && isApps(labels[lastGoals - 1])) return labels.length - 1 - lastGoals;
    }
  }
  return null;
}

/** (appearances, goals) of a total row, given its trailing non-stat columns. */
export function appsGoals(cells: Cell[], trailing: number): Pair {
  const end = cells.length - trailing;
  if (end < 3) return [null, null];
  return [parseCount(cells[end - 2].content), parseCount(cells[end - 1].content)];
}

/**
 * (appearances, goals) of the League columns: the first two numbers side by side in a row. A bare season ("2015")
 * in front of them is not a number of games. With `stateLeague` (Brazil) the next two columns are the state
 * championship, which infoboxes count as league matches too; a dash adds nothing.
 */
export function leaguePair(cells: Cell[], stateLeague = false): Pair {
  const values = cells.map((c) => parseCount(c.content));
  for (let i = 0; i + 1 < values.length; i++) {
    const apps = values[i];
    const goals = values[i + 1];
    if (apps === null || goals === null || (i < 2 && apps >= 1850)) continue;
    if (stateLeague) {
      const [stateApps, stateGoals] = values.slice(i + 2, i + 4);
      if (stateApps != null && stateGoals != null) return [apps + stateApps, goals + stateGoals];
    }
    return [apps, goals];
  }
  return [null, null];
}

/** Whether the column right after League is the (Brazilian) state championship. */
export function hasStateLeague(rows: Row[]): boolean {
  for (const row of rows.slice(0, 3)) {
    const labels = row.cells.map(label);
    const league = labels.indexOf("league");
    if (league >= 0) return labels[league + 1]?.includes("state") ?? false;
  }
  return false;
}
