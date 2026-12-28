// The one place that decides whether a reading goes into the file. #938 replaces the body of screen() with
// section 4 of docs/STATS_JSON.md (limits, team names, missing seasons, transfers). Until then it holds only
// numbers that go down or can't be read any more, so nothing may go live before #938.

import type { ParsedCareer } from "../career";
import { TOTAL_NUMBERS, type Article, type Entry } from "./entry";

export interface Reading {
  old: Entry;
  proposed: Entry;
  article: Article;
  parsed: ParsedCareer | null;
  /** {team QID: name} of the base file. */
  teams: Record<string, string>;
}

/** `publish` may differ from the proposal (#938: career table row, new club). `hold` keeps the old entry. */
export type Verdict = { publish: Entry } | { hold: string };

function down(label: string, before: number | undefined, after: number | undefined): string | null {
  if (before === undefined || (after !== undefined && after >= before)) return null;
  return after === undefined ? `${label} can't be read (was ${before})` : `${label} ${before} -> ${after}`;
}

export function screen({ old, proposed }: Reading): Verdict {
  const reasons = TOTAL_NUMBERS.map((key) =>
    down(`all competitions ${key}`, old.all_competitions?.[key], proposed.all_competitions?.[key]));
  // By position: propose() keeps the spells and their order, and two can share team and start year.
  for (const [i, spell] of (old.teams ?? []).entries()) {
    const next = proposed.teams?.[i];
    reasons.push(down(`${spell.i} goals`, spell.g, next?.g), down(`${spell.i} appearances`, spell.a, next?.a));
  }
  const reason = reasons.find((found) => found !== null);
  return reason ? { hold: reason } : { publish: proposed };
}
