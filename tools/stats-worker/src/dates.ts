// Dates in an article, as ISO "YYYY-MM-DD" texts. Nothing here reads the clock.
// Port of the date functions of tools/content/all_competitions.py.

import { SPACE, WORD_END, WORD_START } from "./py";

const MONTHS = [
  "january", "february", "march", "april", "may", "june",
  "july", "august", "september", "october", "november", "december",
];

const ISO = new RegExp(`${WORD_START}(\\d{4})-(\\d{2})-(\\d{2})${WORD_END}`, "u");
const DAY_FIRST = new RegExp(`${WORD_START}(\\d{1,2})${SPACE}+([A-Za-z]+)${SPACE}+(\\d{4})${WORD_END}`, "u");
const MONTH_FIRST = new RegExp(`${WORD_START}([A-Za-z]+)${SPACE}+(\\d{1,2}),${SPACE}*(\\d{4})${WORD_END}`, "u");
const UPDATED = new RegExp(`\\{\\{${SPACE}*updated${SPACE}*\\|([^}]+)\\}\\}`, "giu");
const AS_OF = new RegExp(`${WORD_START}As of${WORD_END}[^\\n.<]*`, "giu");

/** The date as ISO text, null when there is no such day. */
function isoDate(year: number, month: number, day: number): string | null {
  const leap = year % 4 === 0 && (year % 100 !== 0 || year % 400 === 0);
  const days = [31, leap ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31];
  if (year < 1 || month < 1 || month > 12 || day < 1 || day > days[month - 1]) return null;
  const pad = (n: number, width: number) => String(n).padStart(width, "0");
  return `${pad(year, 4)}-${pad(month, 2)}-${pad(day, 2)}`;
}

/** The first 'YYYY-MM-DD', 'D Month YYYY' or 'Month D, YYYY' of a text. */
export function parseDateText(text: string): string | null {
  const iso = ISO.exec(text);
  if (iso) return isoDate(Number(iso[1]), Number(iso[2]), Number(iso[3]));
  const dayFirst = DAY_FIRST.exec(text);
  if (dayFirst) {
    const month = MONTHS.indexOf(dayFirst[2].toLowerCase()) + 1;
    if (month) return isoDate(Number(dayFirst[3]), month, Number(dayFirst[1]));
  }
  const monthFirst = MONTH_FIRST.exec(text);
  if (monthFirst) {
    const month = MONTHS.indexOf(monthFirst[1].toLowerCase()) + 1;
    if (month) return isoDate(Number(monthFirst[3]), month, Number(monthFirst[2]));
  }
  return null;
}

/** The dates of {{updated|...}} templates and 'As of ...' lines. */
export function extractAsOfDates(text: string): string[] {
  const found = [
    ...Array.from(text.matchAll(UPDATED), (m) => parseDateText(m[1])),
    ...Array.from(text.matchAll(AS_OF), (m) => parseDateText(m[0])),
  ];
  return found.filter((date): date is string => date !== null);
}

/** The latest of ISO dates, null for none. */
export function latestDate(dates: string[]): string | null {
  return dates.reduce<string | null>((latest, date) => (latest === null || date > latest ? date : latest), null);
}

/** Whole days from one ISO date to another; throws for a text that is no date, as Python does. */
export function daysBetween(from: string, to: string): number {
  const time = (date: string) => {
    const ms = /^\d{4}-\d{2}-\d{2}$/.test(date) ? Date.parse(date) : NaN;
    if (Number.isNaN(ms) || new Date(ms).toISOString().slice(0, 10) !== date) throw new RangeError(`not a date: ${date}`);
    return ms;
  };
  return (time(to) - time(from)) / 86_400_000;
}
