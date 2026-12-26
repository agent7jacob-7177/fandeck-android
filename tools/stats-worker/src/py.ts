// Where Python's string functions and regular expressions differ from JavaScript's. The parsers ported from
// tools/content/ must read a text as the Python ones do, so they build their patterns from these.

/** What Python's `\s` and `str.strip` take as white space. */
export const SPACE = "[\\t-\\r\\x1c-\\x20\\x85\\xa0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000]";

/** Python's `\b` before a word character. JavaScript's `\b` knows ASCII letters only, so "öB" would end in a word "B". */
export const WORD_START = "(?<![\\p{L}\\p{N}_])";
/** Python's `\b` after a word character. */
export const WORD_END = "(?![\\p{L}\\p{N}_])";

/** `^` and `$` with re.M: only `\n` ends a line, while JavaScript's `m` flag also stops at `\r`, U+2028 and U+2029. */
export const LINE_START = "(?<![^\\n])";
export const LINE_END = "(?![^\\n])";

const LEADING = new RegExp(`^${SPACE}+`);
const TRAILING = new RegExp(`${SPACE}+$`);

/** `str.lstrip()`. */
export function lstrip(text: string): string {
  return text.replace(LEADING, "");
}

/** `str.strip()`. */
export function strip(text: string): string {
  return lstrip(text).replace(TRAILING, "");
}

/** `str.splitlines()`. */
export function splitLines(text: string): string[] {
  const lines = text.split(/\r\n|[\n\r\v\f\x1c-\x1e\x85\u2028\u2029]/);
  if (lines[lines.length - 1] === "") lines.pop();
  return lines;
}
