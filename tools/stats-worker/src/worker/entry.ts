// A player's entry of stats.json (docs/STATS_JSON.md section 1) and what an article says it should be now.

import { block, parseCareerStats, type ParsedCareer } from "../career";
import { parseInfobox } from "../infobox";

export interface Spell {
  i: string;
  n?: 1;
  s?: string;
  e?: string;
  l?: 1;
  a?: number;
  g?: number;
}

export const TOTAL_NUMBERS = [
  "goals", "appearances", "league_goals", "league_appearances", "country_goals", "country_appearances",
] as const;

export type Totals = Partial<Record<(typeof TOTAL_NUMBERS)[number], number>> & { as_of?: string };

export interface Entry {
  revid?: number;
  teams?: Spell[];
  all_competitions?: Totals;
}

export interface Article {
  title: string;
  revid: number;
  timestamp: string;
  wikitext: string;
}

type Row = { years: string; apps: number | null; goals: number | null };

/** The one open row ("2023–"). A row that starts after the revision's year is an announcement. */
function runningRow(rows: Row[], year: number): Row | null {
  const open = rows.filter((row) => /[–-]$/.test(row.years.trimEnd()) && !(parseInt(row.years, 10) > year));
  return open.length === 1 ? open[0] : null;
}

/** The running spell takes the numbers of the open infobox row that starts in the same year. */
function spells(old: Spell[], article: Article): Spell[] {
  const box = parseInfobox(article.wikitext);
  const year = Number(article.timestamp.slice(0, 4));
  return old.map((spell) => {
    const national = spell.n === 1;
    if (spell.e || !spell.s) return spell;
    if (old.filter((other) => !other.e && (other.n === 1) === national).length !== 1) return spell;
    const row = runningRow(national ? box.national : box.clubs, year);
    if (row === null || !row.years.startsWith(spell.s.slice(0, 4))) return spell;
    // A number the article does not give has no key.
    return { ...spell, a: row.apps ?? undefined, g: row.goals ?? undefined };
  });
}

/** The all-competitions block; the old one, with its date, when no number changed or the table can't be read. */
function totals(old: Totals | undefined, parsed: ParsedCareer | null): Totals | undefined {
  if (parsed === null || parsed.appearances === undefined) return old;
  const { source_url: _url, revid: _revid, ...next } = block(parsed);
  return old && TOTAL_NUMBERS.every((key) => old[key] === next[key]) ? old : next;
}

export function parseArticle(article: Article, today: string): ParsedCareer | null {
  const url = `https://en.wikipedia.org/wiki/${article.title.replaceAll(" ", "_")}`;
  return parseCareerStats(article.wikitext, url, article.revid, today);
}

/** What the entry would be with the article's numbers. Keys keep the order of stats_json.py. */
export function propose(old: Entry, article: Article, parsed: ParsedCareer | null): Entry {
  return {
    revid: article.revid,
    teams: old.teams && spells(old.teams, article),
    all_competitions: totals(old.all_competitions, parsed),
  };
}

export const sameNumbers = (a: Entry, b: Entry): boolean =>
  JSON.stringify([a.teams, a.all_competitions]) === JSON.stringify([b.teams, b.all_competitions]);
