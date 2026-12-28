// Which team names are no senior side. Port of is_senior_team (tools/content/wikidata_map.py) and of the two
// patterns of tools/content/all_competitions.py; a change there needs the same change here.

import { SPACE, WORD_END as END, WORD_START as START, strip } from "./py";

const NOT_SENIOR = new RegExp(
  [
    " (B|C|II|III|2)$",
    "^Jong ",
    `${START}Castilla${END}`,
    `${START}Bar(celona|ça) Atl[eè]tic$`,
    `${START}Reserves?${END}`,
    `${START}Next Gen$`,
    " Youth$",
    `${START}Olympic${END}[^\\n]*${START}team$`,
    `${START}U-?\\d{2}s?$`,
    "^Bilbao Athletic$",
    "^Sevilla Atl[eé]tico$",
    "^Atl[eé]tico Madrileño$",
    "^Betis Deportivo",
    "^Valencia( CF)? Mestalla$",
    "^Celta Fortuna$",
    "^Milan Futuro$",
    "^RSCA Futures$",
    "^Club NXT$",
    " \\(?NPL\\)?$",
    " (wo)?men's soccer$", // US college teams
  ].join("|"),
  "u",
);
const SENIOR_CLUBS = ["Willem II"]; // first teams whose name looks like a reserve side's
export const LOAN_MARKS = new RegExp(`^→${SPACE}*|${SPACE}*\\(loan\\)$`, "gu"); // how Wikipedia tables mark a loan

/** False for a reserve, club youth or Olympic team, whose matches no career total counts. */
export function isSeniorTeam(name: string): boolean {
  const plain = strip(name).replace(LOAN_MARKS, "");
  return SENIOR_CLUBS.includes(plain) || !NOT_SENIOR.test(plain);
}

const YOUTH = [`under-\\d+`, `${START}u-?\\d{2}${END}`, `${START}olympic`, `${START}B$`];
const YOUTH_TEAM = new RegExp(YOUTH.join("|"), "iu");
// National rows that are no senior FIFA team: youth, B and Olympic sides, regional selections.
const NOT_COUNTRY = new RegExp(
  [
    ...YOUTH,
    `${START}youth${END}`,
    "universiade",
    `${START}A['\\u2019]`,
    `${START}futsal${END}`,
    `${START}beach${END}`,
    "^great britain",
    `^(catalonia|basque country|galicia|andalusia|brittany|corsica|occitania|canary islands|community of madrid)${END}`,
  ].join("|"),
  "iu",
);

/** A team of an international table whose totals are not senior ones. */
export function isYouthTeam(name: string): boolean {
  return YOUTH_TEAM.test(name);
}

/** A national team of the infobox whose caps count for the country. */
export function isCountry(team: string): boolean {
  return team !== "" && !NOT_COUNTRY.test(team);
}
