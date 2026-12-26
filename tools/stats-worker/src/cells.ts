// One cell of a wikitable: where it ends, its attributes, its text and its number.
// Port of the cell functions of tools/content/all_competitions.py.

import { SPACE, WORD_END, strip } from "./py";

const COMMENT = /<!--.*?-->/gs;
const REF_PAIR = new RegExp(`<ref${WORD_END}[^>]*>.*?</ref>`, "gisu");
const REF_EMPTY = new RegExp(`<ref${WORD_END}[^>]*/${SPACE}*>`, "giu");
const WIKILINK = /\[\[(?:[^\]|]*\|)?([^\]]*)\]\]/g;
const TAG = /<[^>]+>/g;
const SPACES = new RegExp(`${SPACE}+`, "g");

/** Removes {{...}} templates, including nested ones. */
function stripBalancedTemplates(text: string): string {
  let out = "";
  let depth = 0;
  let i = 0;
  while (i < text.length) {
    if (text.startsWith("{{", i)) {
      depth++;
      i += 2;
    } else if (text.startsWith("}}", i) && depth > 0) {
      depth--;
      i += 2;
    } else {
      if (depth === 0) out += text[i];
      i++;
    }
  }
  return out;
}

/** A cell without references, comments, templates and HTML tags, with [[wikilinks]] unwrapped. */
export function cleanCell(value: string): string {
  let v = value.replace(COMMENT, "").replace(REF_PAIR, "").replace(REF_EMPTY, "");
  v = stripBalancedTemplates(v).replace(WIKILINK, "$1").replace(TAG, "");
  return strip(v.replace(SPACES, " "));
}

/** A plain integer cell, thousands separators allowed; null for anything else. Null is not 0. */
export function parseCount(value: string): number | null {
  const cleaned = strip(cleanCell(value).replaceAll(",", ""));
  return /^\d+$/.test(cleaned) ? Number(cleaned) : null;
}

/** Walks `text` and calls `at` for every position outside [[...]], {{...}} and <...>, until it returns false. */
function scanOutsideMarkup(text: string, at: (i: number) => number | false): void {
  let brackets = 0;
  let braces = 0;
  let inTag = false;
  let i = 0;
  while (i < text.length) {
    const two = text.slice(i, i + 2);
    const ch = text[i];
    if (two === "[[" || two === "{{") {
      if (two === "[[") brackets++;
      else braces++;
      i += 2;
      continue;
    }
    if (two === "]]" && brackets > 0) {
      brackets--;
      i += 2;
      continue;
    }
    if (two === "}}" && braces > 0) {
      braces--;
      i += 2;
      continue;
    }
    if (brackets === 0 && braces === 0) {
      if (ch === "<") inTag = true;
      else if (ch === ">" && inTag) inTag = false;
      else if (!inTag) {
        const next = at(i);
        if (next === false) return;
        i += next;
        continue;
      }
    }
    i++;
  }
}

/** Splits a table line on `delimiters`, only outside markup. */
export function splitOutsideMarkup(line: string, delimiters: string[]): string[] {
  const parts: string[] = [];
  let start = 0;
  scanOutsideMarkup(line, (i) => {
    const matched = delimiters.find((d) => line.startsWith(d, i));
    if (!matched) return 1;
    parts.push(line.slice(start, i));
    start = i + matched.length;
    return matched.length;
  });
  parts.push(line.slice(start));
  return parts;
}

/** A cell's optional `attrs|content`, split on the first `|` outside markup and quotes. */
export function splitAttrContent(cell: string): [attrs: string, content: string] {
  let inQuote = false;
  let bar = -1;
  scanOutsideMarkup(cell, (i) => {
    if (cell[i] === '"') inQuote = !inQuote;
    else if (cell[i] === "|" && !inQuote) {
      bar = i;
      return false;
    }
    return 1;
  });
  return bar < 0 ? ["", strip(cell)] : [strip(cell.slice(0, bar)), strip(cell.slice(bar + 1))];
}
