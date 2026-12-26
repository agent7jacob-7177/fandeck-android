// The football infobox of a Wikipedia article: wikitext in, numbers out.
// Port of tools/content/career_stats.py:parse_infobox. Both must give the numbers in tools/content/fixtures/stats/,
// so a change here needs the same change there. The unparsed cell texts (raw_caps, raw_goals) are not carried.

export interface ClubEntry {
  n: number;
  years: string;
  team: string;
  link: string | null;
  loan: boolean;
  apps: number | null;
  goals: number | null;
}

export interface NationalEntry {
  n: number;
  years: string;
  team: string;
  apps: number | null;
  goals: number | null;
}

export interface InfoboxResult {
  clubs: ClubEntry[];
  national: NationalEntry[];
  club_update: string | null;
  national_update: string | null;
  totalcaps: number | null;
  totalgoals: number | null;
}

/** The infobox template with everything nested in it, null without one. */
export function extractInfobox(wikitext: string): string | null {
  const start = wikitext.search(/\{\{\s*Infobox (?:football biography|footballer)/i);
  if (start < 0) return null;

  let i = start;
  let depth = 0;

  while (i < wikitext.length) {
    const two = wikitext.slice(i, i + 2);
    if (two === "{{") {
      depth++;
      i += 2;
    } else if (two === "}}") {
      depth--;
      i += 2;
      if (depth === 0) {
        return wikitext.slice(start, i);
      }
    } else {
      i++;
    }
  }
  return null;
}

/** Top-level `| key = value` pairs; nested templates and links stay intact. */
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
      params.set(key, part.slice(eqIdx + 1).replace(/<!--.*?-->/gs, "").trim());
    }
  }

  return params;
}

/** A cell's number, null for blanks, '?' or anything that is not a plain integer. Null is not 0. */
function parseIntValue(value: string | null): number | null {
  if (value === null) return null;
  let v = value.replace(/<ref.*?(<\/ref>|\/>)/gs, "");
  v = v.replace(/\[\[(?:[^\]|]*\|)?([^\]]*)\]\]/g, "$1");
  v = v.replace(/\{\{[^}]*\}\}/g, "").replace(/,/g, "").trim();
  return /^\d+$/.test(v) ? parseInt(v, 10) : null;
}

/** The text of a cell without references, link targets, templates and tags. */
function extractText(value: string | null): string {
  if (value === null) return "";
  let v = value.replace(/<ref.*?(<\/ref>|\/>)/gs, "");
  v = v.replace(/\[\[(?:[^\]|]*\|)?([^\]]*)\]\]/g, "$1");
  v = v.replace(/\{\{[^}]*\}\}/g, "");
  v = v.replace(/<[^>]+>/g, "");
  return v.replace(/\s+/g, " ").trim();
}

/** Target page of the cell's first wikilink (the club's article). */
export function extractLink(value: string | null): string | null {
  if (!value) return null;
  const m = value.match(/\[\[([^\]|#]+)/);
  return m ? m[1].trim().replaceAll("_", " ") : null;
}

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
