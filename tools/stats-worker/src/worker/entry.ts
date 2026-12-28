// A player's entry of stats.json (docs/STATS_JSON.md section 1) and what an article says it should be now.

import { block, parseCareerStats, type ParsedCareer } from "../career";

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

/** The all-competitions block; the old one, with its date, when no number changed or the table can't be read. */
export function totals(old: Totals | undefined, parsed: ParsedCareer | null): Totals | undefined {
  if (parsed === null || parsed.appearances === undefined) return old;
  const { source_url: _url, revid: _revid, ...next } = block(parsed);
  return old && TOTAL_NUMBERS.every((key) => old[key] === next[key]) ? old : next;
}

export function parseArticle(article: Article, today: string): ParsedCareer | null {
  const url = `https://en.wikipedia.org/wiki/${article.title.replaceAll(" ", "_")}`;
  return parseCareerStats(article.wikitext, url, article.revid, today);
}

export const sameNumbers = (a: Entry, b: Entry): boolean =>
  JSON.stringify([a.teams, a.all_competitions]) === JSON.stringify([b.teams, b.all_competitions]);
