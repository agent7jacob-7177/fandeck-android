import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { clubSpell } from "../src/career";

// Numbers as tools/content/all_competitions.py:club_spell gives them for the golden articles.
const wikitext = (name: string): string =>
  JSON.parse(readFileSync(new URL(`../../content/fixtures/stats/${name}.json`, import.meta.url), "utf-8")).wikitext;

describe("clubSpell", () => {
  it.each([
    ["lionel_messi", "FC Barcelona", { apps: 520, goals: 474, all_apps: 778, all_goals: 672, as_of: "2026-11-27" }],
    // State championship columns count as league.
    ["neymar", "FC Barcelona", { apps: 123, goals: 68, all_apps: 186, all_goals: 105, as_of: "2026-12-02" }],
    // A table that does not say when it was updated.
    ["pele", "Santos FC", { apps: 410, goals: 468, all_apps: 659, all_goals: 643, as_of: null }],
    // A reserve side with a block of its own.
    ["martin_odegaard", "Real Madrid Castilla", { apps: 58, goals: 5, all_apps: 62, all_goals: 5, as_of: "2026-12-20" }],
  ])("%s at %s", (name, club, expected) => {
    expect(clubSpell(wikitext(name), club)).toEqual(expected);
  });

  it.each([
    ["lionel_messi", "FC Barcelona C"], // no "Total" row
    ["pele", "New York Cosmos (1971–1985)"],
    ["timothy_fayulu", "FC Sion"], // no career statistics section
  ])("gives null for %s at %s", (name, club) => {
    expect(clubSpell(wikitext(name), club)).toBeNull();
  });

  // A second spell the table does not link is still a second spell.
  it.each([["neymar", "Santos FC"], ["gianluigi_buffon", "Juventus FC"], ["gianluigi_buffon", "Parma Calcio 1913"]])(
    "gives null for the two spells of %s at %s", (name, club) => {
      expect(clubSpell(wikitext(name), club)).toBeNull();
    });
});
