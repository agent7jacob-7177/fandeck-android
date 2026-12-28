// The running spells of a player against the open infobox rows: the row matching of refresh_spells
// (tools/content/refresh_totals.py), league_from_table, and a transfer (decision 6 of docs/STATS_JSON.md).

import { clubSpell, type ClubSpell } from "../career";
import { parseInfobox, type ClubEntry, type InfoboxResult } from "../infobox";
import { isSeniorTeam } from "../teams";
import type { Spell } from "./entry";
import { holdReason, MAX_APPS, sameTeam, type Numbers } from "./rules";

type Row = { years: string; team: string; link?: string | null; apps: number | null; goals: number | null };

/** The Wikidata item behind a new club row's link; `id` null when the article has none. */
export interface NewClub {
  id: string | null;
  /** Title of the club's article, after redirects. */
  title: string;
}

export interface Spells {
  /** With the new numbers, also the refused ones, so held.json can show them. */
  teams: Spell[];
  reason: string | null;
  /** {team QID: name} of a club the file did not name yet. */
  added: Record<string, string>;
}

const isOpen = (row: Row) => /[–-]$/.test(row.years.trimEnd());

/** The one open row ("2023–"). A row that starts after the revision's year is an announcement. */
function runningRow<T extends Row>(rows: T[], year: number): T | null {
  const open = rows.filter((row) => isOpen(row) && !(parseInt(row.years, 10) > year));
  return open.length === 1 ? open[0] : null;
}

/** The one running spell of the national teams or of the clubs, -1 unless there is exactly one with a start. */
function runningSpell(spells: Spell[], national: boolean): number {
  const open = spells.flatMap((spell, i) => (!spell.e && (spell.n === 1) === national ? [i] : []));
  return open.length === 1 && spells[open[0]].s ? open[0] : -1;
}

/**
 * The closed row of the old club, when the running row is a new club: it does not start before the old spell, and
 * an earlier row of the old club is closed. Without that, another name is more likely an unknown spelling.
 */
function leftRow(box: InfoboxResult, row: ClubEntry, spell: Spell, name: string): ClubEntry | null {
  const start = spell.s!.slice(0, 4);
  if (parseInt(row.years, 10) < Number(start)) return null;
  return box.clubs.find((c) => c.n < row.n && /\d{4}\s*$/.test(c.years) && c.years.startsWith(start) && sameTeam(name, false, c)) ?? null;
}

/** A club between the old and the new one that the file does not have: the card would jump over it. */
function skippedClub(box: InfoboxResult, from: ClubEntry, to: ClubEntry, spells: Spell[], names: Record<string, string>): ClubEntry | null {
  const known = (c: ClubEntry) => spells.some((spell) =>
    spell.n !== 1 && spell.s !== undefined && c.years.startsWith(spell.s.slice(0, 4)) && sameTeam(names[spell.i] ?? "", false, c));
  return box.clubs.find((c) => c.n > from.n && c.n < to.n && !c.loan && isSeniorTeam(c.team) && isSeniorTeam(c.link ?? "") && !known(c)) ?? null;
}

/** The link of a new club's row, which has to be looked up before the spells can be worked out. */
export function newClubLink(spells: Spell[], wikitext: string, year: number, names: Record<string, string>): string | null {
  const box = parseInfobox(wikitext);
  const row = runningRow(box.clubs, year);
  const i = runningSpell(spells, false);
  if (row === null || i < 0) return null;
  const name = names[spells[i].i] ?? "";
  if (sameTeam(name, false, row)) return null;
  const left = leftRow(box, row, spells[i], name);
  return left !== null && skippedClub(box, left, row, spells, names) === null ? row.link : null;
}

/**
 * The career table's row of the club, when the infobox row holds its all-competitions numbers by mistake.
 * Null when that is not what happened.
 */
export function leagueFromTable(row: Row, wikitext: string): ClubSpell | null {
  const table = row.link ? clubSpell(wikitext, row.link) : null;
  if (table === null || row.apps === null || row.goals === null || table.all_apps === table.apps) return null;
  const nearAll = Math.abs(row.apps - table.all_apps) <= MAX_APPS && Math.abs(row.goals - table.all_goals) <= 3;
  const nearer = Math.abs(row.apps - table.all_apps) < Math.abs(row.apps - table.apps);
  return nearAll && nearer ? table : null;
}

/** A spell with its keys in the order of stats_json.py. A number that is not known has no key. */
function spellOf({ i, n, s, e, l }: Spell, apps: number | null | undefined, goals: number | null | undefined): Spell {
  const all = { i, n, s, e, l, a: apps ?? undefined, g: goals ?? undefined };
  return Object.fromEntries(Object.entries(all).filter(([, value]) => value !== undefined)) as unknown as Spell;
}

const numbers = (spell: Spell): Numbers => ({ goals: spell.g, appearances: spell.a });

/** `club` is what newClubLink() led to. */
export function refreshSpells(
  old: Spell[], wikitext: string, year: number, names: Record<string, string>, club?: NewClub,
): Spells {
  const box = parseInfobox(wikitext);
  const out: Spells = { teams: [...old], reason: null, added: {} };
  const hold = (reason: string) => (out.reason ??= reason);
  let transfer: { at: number; spells: Spell[] } | null = null;
  for (const national of [false, true]) {
    const row: Row | null = runningRow<Row>(national ? box.national : box.clubs, year);
    const i = runningSpell(old, national);
    if (row === null || i < 0) continue;
    const spell = old[i];
    const name = names[spell.i] ?? "";
    const sameStart = row.years.startsWith(spell.s!.slice(0, 4));
    if (!sameTeam(name, national, row)) {
      const other = `${name}: the infobox row is ${row.team} ${row.apps ?? "?"}/${row.goals ?? "?"}`;
      if (national) {
        if (sameStart) hold(other);
        continue;
      }
      const clubRow = row as ClubEntry;
      const left = leftRow(box, clubRow, spell, name);
      const skipped = left && skippedClub(box, left, clubRow, old, names);
      if (left === null || club?.id === spell.i) hold(other);
      else if (skipped) hold(`new club ${row.team}: ${skipped.team} (${skipped.years}) before it is not in the file`);
      else if (!club?.id) hold(`new club ${row.team}: no Wikidata item`);
      else {
        // The new row's numbers never go onto the old spell, which only gets its end.
        const next = spellOf({ i: club.id, s: /^\d{4}/.exec(row.years)?.[0], l: clubRow.loan ? 1 : undefined }, row.apps, row.goals);
        transfer = { at: i, spells: [spellOf({ ...spell, e: /(\d{4})\s*$/.exec(left.years)![1] }, spell.a, spell.g), next] };
        // The title, unless the next reading would not know the row by it.
        if (!names[club.id]) out.added[club.id] = sameTeam(club.title, false, row) ? club.title : row.team;
      }
      continue;
    }
    // The start year ties the row to the spell.
    if (!sameStart) continue;
    let next = spellOf(spell, row.apps, row.goals);
    if (next.a === spell.a && next.g === spell.g) continue;
    let reason = holdReason(numbers(spell), numbers(next));
    const table = reason && !national ? leagueFromTable(row, wikitext) : null;
    if (table) {
      next = spellOf(spell, table.apps, table.goals);
      if (next.a === spell.a && next.g === spell.g) continue;
      reason = holdReason(numbers(spell), numbers(next));
    }
    if (reason) hold(`${name}: ${reason}`);
    out.teams[i] = next;
  }
  // Last, as it moves the places of the later spells.
  if (transfer) out.teams.splice(transfer.at, 1, ...transfer.spells);
  return out;
}
