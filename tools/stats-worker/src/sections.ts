// The Career statistics section of an article, its subsections and their wikitables.
// Port of the section functions of tools/content/all_competitions.py.

import { LINE_END, LINE_START, SPACE, strip } from "./py";

const SECTION = new RegExp(`${LINE_START}==${SPACE}*Career statistics${SPACE}*==${SPACE}*${LINE_END}`, "iu");
const NEXT_SECTION = new RegExp(`${LINE_START}==[^=]`, "u");
const SUBSECTION = new RegExp(`${LINE_START}===${SPACE}*([^\\n]*?)${SPACE}*===${SPACE}*${LINE_END}`, "gu");

const CLUB_HEADINGS = ["club", "club career", "club statistics"];
const INTERNATIONAL_HEADINGS = ["international", "international career", "international statistics"];

export interface CareerTexts {
  club: string[];
  international: string[];
}

/** The text of '== Career statistics ==', null without one. */
export function careerStatisticsSection(wikitext: string): string | null {
  const heading = SECTION.exec(wikitext);
  if (!heading) return null;
  const rest = wikitext.slice(heading.index + heading[0].length);
  const next = rest.search(NEXT_SECTION);
  return next < 0 ? rest : rest.slice(0, next);
}

/** A level-2 section as [lower-case heading, body] pairs; the text before the first heading has heading "". */
function splitSubsections(section: string): [string, string][] {
  const headings = Array.from(section.matchAll(SUBSECTION));
  if (headings.length === 0) return [["", section]];
  const parts: [string, string][] = [];
  if (headings[0].index > 0) parts.push(["", section.slice(0, headings[0].index)]);
  headings.forEach((heading, i) => {
    const end = i + 1 < headings.length ? headings[i + 1].index : section.length;
    parts.push([strip(heading[1]).toLowerCase(), section.slice(heading.index + heading[0].length, end)]);
  });
  return parts;
}

/** The bodies of the club and the international subsections. */
export function careerTexts(section: string): CareerTexts {
  const texts: CareerTexts = { club: [], international: [] };
  for (const [heading, body] of splitSubsections(section)) {
    if (CLUB_HEADINGS.includes(heading)) texts.club.push(body);
    else if (INTERNATIONAL_HEADINGS.includes(heading)) texts.international.push(body);
  }
  return texts;
}

/** All top-level {| ... |} blocks of a text. */
export function extractTables(text: string): string[] {
  const tables: string[] = [];
  let i = 0;
  while (i < text.length) {
    const start = text.indexOf("{|", i);
    if (start < 0) break;
    let depth = 1;
    let j = start + 2;
    while (j < text.length && depth > 0) {
      if (text.startsWith("{|", j)) {
        depth++;
        j += 2;
      } else if (text.startsWith("|}", j)) {
        depth--;
        j += 2;
      } else {
        j++;
      }
    }
    if (depth !== 0) break;
    tables.push(text.slice(start, j));
    i = j;
  }
  return tables;
}
