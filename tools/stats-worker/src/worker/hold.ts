// The one place that decides whether a reading goes into the file: section 4 of docs/STATS_JSON.md.

import { missingSeasons, type ParsedCareer } from "../career";
import { isSeniorTeam } from "../teams";
import { TOTAL_NUMBERS, totals, type Article, type Entry, type Spell } from "./entry";
import { holdReason } from "./rules";
import { refreshSpells, type NewClub } from "./spells";

export interface Reading {
  old: Entry;
  article: Article;
  parsed: ParsedCareer | null;
  /** {team QID: name} of the file. */
  teams: Record<string, string>;
  /** ISO date of the reading. */
  today: string;
  /** The club behind newClubLink(), when the reading has one. */
  club?: NewClub;
}

/**
 * `hold` keeps the old entry as a whole; `proposed` is what was refused. `note` says why only the block was not
 * taken. `added` names the clubs the file did not have yet.
 */
export type Verdict =
  | { publish: Entry; proposed: Entry; note: string | null; added: Record<string, string> }
  | { hold: string; proposed: Entry };

/** A part of the block that goes down or can't be read any more. */
function blockDown(old: Entry, next: Entry): string | null {
  for (const key of TOTAL_NUMBERS) {
    const before = old.all_competitions?.[key];
    const after = next.all_competitions?.[key];
    if (before === undefined || (after !== undefined && after >= before)) continue;
    return after === undefined ? `${key} can't be read (was ${before})` : `${key} ${before} -> ${after}`;
  }
  return null;
}

/** League and country goals of the senior teams on the card. */
const cardGoals = (spells: Spell[], names: Record<string, string>) =>
  spells.reduce((sum, spell) => sum + (isSeniorTeam(names[spell.i] ?? "") ? spell.g ?? 0 : 0), 0);

/** Why the career table can't be the block, or null. */
function tableProblem({ article, parsed, today }: Reading, card: number): string | null {
  if (parsed === null) return "no readable career total";
  const missing = missingSeasons(parsed, article.wikitext, today);
  if (missing) return missing;
  if (!parsed.appearances || parsed.goals < card) {
    return `total ${parsed.goals}/${parsed.appearances} is below the card's own goals or games`;
  }
  return null;
}

export function screen(reading: Reading): Verdict {
  const { old, article, parsed, teams, club } = reading;
  const year = Number(article.timestamp.slice(0, 4));
  const spells = refreshSpells(old.teams ?? [], article.wikitext, year, teams, club);
  const proposed: Entry = {
    revid: article.revid,
    teams: old.teams && spells.teams,
    all_competitions: totals(old.all_competitions, parsed),
  };
  // A first reading follows the same limits; it is settled by correcting the base file (decision 10).
  const first = old.revid === undefined ? "first reading: " : "";
  if (spells.reason) return { hold: first + spells.reason, proposed };

  const problem = tableProblem(reading, cardGoals(spells.teams, { ...teams, ...spells.added }));
  if (problem) {
    const note = old.all_competitions ? `${first}all competitions: ${problem}` : null;
    return { publish: { ...proposed, all_competitions: old.all_competitions }, proposed, note, added: spells.added };
  }
  const before = old.all_competitions;
  const after = proposed.all_competitions;
  const reason = before && after !== before ? blockDown(old, proposed) ?? holdReason(before, after!) : null;
  if (reason) return { hold: `${first}all competitions ${reason}`, proposed };
  return { publish: proposed, proposed, note: null, added: spells.added };
}
