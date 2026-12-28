// The plausibility gate and the team names of tools/content/refresh_totals.py; a change there needs the same change here.

export const MAX_GOALS = 8;
export const MAX_APPS = 10;

export interface Numbers {
  goals?: number;
  appearances?: number;
}

/** Why `next` must not replace `old`, or null when it is a plausible update. */
export function holdReason(old: Numbers, next: Numbers): string | null {
  for (const [key, limit] of [["goals", MAX_GOALS], ["appearances", MAX_APPS]] as const) {
    const before = old[key];
    if (before === undefined) continue;
    const after = next[key];
    if (after === undefined) return `${key} can't be read (was ${before})`;
    if (after < before || after - before > limit) return `${key} ${before} -> ${after}`;
  }
  if (old.goals !== undefined && (next.goals ?? 0) > old.goals &&
      old.appearances !== undefined && next.appearances === old.appearances) {
    return `goals ${old.goals} -> ${next.goals} without a new match`;
  }
  return null;
}

// Words that do not tell one team from another, and names Wikidata and Wikipedia write differently.
const TEAM_WORDS = new Set(
  ("ac afc as bc bk ca cd cf cfc club clube de del do fc ff fk fsv if la ld national football futbol calcio soccer rc sc " +
    "sco sd sk ssc sv team the tsg ud vfb vfl men mens women womens association").split(" "));
const TEAM_ALIASES: [string, string][] = [
  ["canadian", "canada"], ["czechia", "czech republic"], ["crvena zvezda", "red star belgrade"],
  ["buxoro", "bukhara"], ["viciebsk", "vitebsk"], ["al-nasser", "al-nasr"],
];
const LETTERS: Record<string, string> = { "ø": "o", "Ø": "O", "ı": "i", "ł": "l", "Ł": "L", "đ": "d", "ß": "ss", "æ": "ae", "’": "'" };

/** The words that identify a team: "Crystal Palace F.C." -> {crystal, palace}. */
function teamWords(name: string): Set<string> {
  let text = name.replace(/[øØıłŁđßæ’]/g, (letter) => LETTERS[letter])
    .normalize("NFKD").replace(/[^\x00-\x7f]/g, "").toLowerCase();
  text = text.replace(/\b(?:[a-z]\.){2,}/g, (short) => short.replaceAll(".", "")).replaceAll("'s", "");
  for (const [alias, usual] of TEAM_ALIASES) text = text.replace(new RegExp(`\\b${alias}\\b`, "g"), usual);
  const words = (text.match(/[a-z0-9]+/g) ?? []).filter((word) => !TEAM_WORDS.has(word));
  return new Set(words.map((word) => (word.length > 4 && word.endsWith("s") ? word.slice(0, -1) : word)));
}

const within = (a: Set<string>, b: Set<string>) => [...a].every((word) => b.has(word));

/**
 * The infobox row's team is the spell's. A club may be named shorter on one side (Betis, Real Betis Balompié); a
 * national team may not, else "Spain U21" is Spain. An unknown spelling is no match.
 */
export function sameTeam(name: string, national: boolean, row: { team: string; link?: string | null }): boolean {
  const team = teamWords(name);
  const names = [teamWords(row.team), teamWords(row.link ?? "")].filter((words) => words.size > 0);
  if (national) return names.some((n) => n.size === team.size && within(n, team));
  return team.size > 0 && names.some((n) => within(team, n) || within(n, team));
}
