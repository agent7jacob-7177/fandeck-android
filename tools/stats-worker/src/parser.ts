/**
 * Parse Wikipedia `{{Infobox football biography}}` or `{{Infobox footballer}}` wikitext
 * into structured club/national team stats.
 *
 * Mirrors tools/content/career_stats.py:parse_infobox so the TypeScript and Python
 * parsers cannot drift apart.
 *
 * @param wikitext - full page wikitext (or just the infobox block)
 * @returns parsed stats object
 */

export interface ClubEntry {
  n: number;
  years: string;
  team: string;
  link: string | null;
  loan: boolean;
  apps: number | null;
  goals: number | null;
  raw_caps: string;
  raw_goals: string;
}

export interface NationalEntry {
  n: number;
  years: string;
  team: string;
  apps: number | null;
  goals: number | null;
  raw_caps: string;
  raw_goals: string;
}

export interface InfoboxResult {
  clubs: ClubEntry[];
  national: NationalEntry[];
  club_update: string | null;
  national_update: string | null;
  totalcaps: number | null;
  totalgoals: number | null;
}

/**
 * Extract the infobox block from wikitext.
 * Looks for `{{Infobox football biography}}` or `{{Infobox footballer}}`.
 */
function extractInfobox(wikitext: string): string | null {
  const match = wikitext.match(
    /\{\{\s*(?:Infobox\s+football\s+biography|Infobox\s+footballer)\b/
  );
  if (!match) return null;

  const depth = 0;
  let i = match.index!;
  let currentDepth = 0;

  while (i < wikitext.length) {
    const two = wikitext.slice(i, i + 2);
    if (two === "{{") {
      currentDepth++;
      i += 2;
    } else if (two === "}}") {
      currentDepth--;
      i += 2;
      if (currentDepth === 0) {
        return wikitext.slice(match.index!, i);
      }
    } else {
      i++;
    }
  }
  return null;
}

/**
 * Extract top-level `| key = value` pairs from an infobox block.
 * Respects nesting (templates {{}}, wikilinks [[]]).
 */
function extractParams(box: string): Map<string, string> {
  const params = new Map<string, string>();
  const body = box.slice(2, -2); // strip outer {{ }}
  let depth = 0;
  let cur: string[] = [];
  const parts: string[] = [];

  for (let i = 0; i < body.length; i++) {
    const two = body.slice(i, i + 2);
    if (two === "{{" || two === "[[") {
      depth++;
      cur.push(two);
      i += 1; // skip second char
    } else if (two === "}}" || two === "]]") {
      depth--;
      cur.push(two);
      i += 1;
    } else if (body[i] === "|" && depth === 0) {
      parts.push(cur.join(""));
      cur = [];
    } else {
      cur.push(body[i]);
    }
  }
  parts.push(cur.join(""));

  for (const part of parts.slice(1)) {
    const eqIdx = part.indexOf("=");
    if (eqIdx > -1) {
      const key = part.slice(0, eqIdx).trim().toLowerCase();
      let value = part.slice(eqIdx + 1).trim();
      // Remove HTML comments
      value = value.replace(/<!--.*?-->/gs, "");
      params.set(key, value);
    }
  }

  return params;
}

/**
 * Extract an integer from an infobox cell value.
 * Returns null for blanks, '?', or anything not a plain integer.
 */
function parseIntValue(value: string | null): number | null {
  if (value === null) return null;
  let v = value.replace(/<ref.*?(<\/ref>|\/>)/gs, "");
  v = v.replace(/\[\[(?:[^\]]*\|)?([^\]]*)\]\]/g, "$1");
  v = v.replace(/\{\{[^}]*\}\}/g, "").replace(/,/g, "").trim();
  return /^\d+$/.test(v) ? parseInt(v, 10) : null;
}

/**
 * Extract plain text from an infobox cell (strip refs, links, templates).
 */
function extractText(value: string | null): string {
  if (value === null) return "";
  let v = value.replace(/<ref.*?(<\/ref>|\/>)/gs, "");
  v = v.replace(/\[\[(?:[^\]]*\|)?([^\]]*)\]\]/g, "$1");
  v = v.replace(/\{\{[^}]*\}\}/g, "");
  v = v.replace(/<[^>]+>/g, "");
  return v.replace(/\s+/g, " ").trim();
}

/**
 * Extract the target page of the first wikilink in a cell.
 */
function extractLink(value: string | null): string | null {
  if (!value) return null;
  const m = value.match(/\[\[([^\]|#]+)/);
  return m ? m[1].trim() : null;
}

/**
 * Parse the infobox and return structured club/national team stats.
 */
export function parseInfobox(wikitext: string): InfoboxResult {
  const box = extractInfobox(wikitext);
  if (!box) {
    return { clubs: [], national: [], club_update: null, national_update: null, totalcaps: null, totalgoals: null };
  }

  const params = extractParams(box);

  function get(...names: string[]): string | null {
    for (const name of names) {
      const val = params.get(name);
      if (val !== undefined) return val;
    }
    return null;
  }

  const clubs: ClubEntry[] = [];
  const national: NationalEntry[] = [];

  for (let n = 1; n < 60; n++) {
    const clubsKey = `clubs${n}`;
    if (params.has(clubsKey)) {
      const rawClubs = params.get(clubsKey)!;
      clubs.push({
        n,
        years: extractText(params.get(`years${n}`) ?? null),
        team: extractText(rawClubs),
        link: extractLink(rawClubs),
        loan: rawClubs.toLowerCase().includes("loan") || rawClubs.includes("→"),
        apps: parseIntValue(params.get(`caps${n}`) ?? null),
        goals: parseIntValue(params.get(`goals${n}`) ?? null),
        raw_caps: params.get(`caps${n}`) ?? "",
        raw_goals: params.get(`goals${n}`) ?? "",
      });
    }

    const nationalTeam = get(`national_team${n}`, `nationalteam${n}`);
    if (nationalTeam !== null) {
      const years = get(`national_years${n}`, `nationalyears${n}`);
      const caps = get(`national_caps${n}`, `nationalcaps${n}`);
      const goals = get(`national_goals${n}`, `nationalgoals${n}`);
      national.push({
        n,
        years: extractText(years ?? null),
        team: extractText(nationalTeam),
        apps: caps !== null ? parseIntValue(caps) : null,
        goals: goals !== null ? parseIntValue(goals) : null,
        raw_caps: caps ?? "",
        raw_goals: goals ?? "",
      });
    }
  }

  return {
    clubs,
    national,
    club_update: extractText(get("club_update", "pcupdate")),
    national_update: extractText(get("national_team_update", "ntupdate")),
    totalcaps: parseIntValue(get("total_caps", "totalcaps")),
    totalgoals: parseIntValue(get("total_goals", "totalgoals")),
  };
}
