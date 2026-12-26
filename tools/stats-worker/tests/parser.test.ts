import { readFileSync } from "fs";
import { resolve } from "path";
import { describe, it, expect } from "vitest";
import { parseInfobox, InfoboxResult } from "../src/parser";

// ── Fixtures ──────────────────────────────────────────────────────────────────

type Fixture = { name: string; wikitext: string; expected: InfoboxResult };

const fixtures: Fixture[] = [
  {
    name: "messi",
    wikitext: readFileSync(resolve(__dirname, "fixtures/messi.wikitext"), "utf-8"),
    expected: JSON.parse(readFileSync(resolve(__dirname, "fixtures/messi.expected.json"), "utf-8")),
  },
  {
    name: "ronaldo",
    wikitext: readFileSync(resolve(__dirname, "fixtures/ronaldo.wikitext"), "utf-8"),
    expected: JSON.parse(readFileSync(resolve(__dirname, "fixtures/ronaldo.expected.json"), "utf-8")),
  },
  {
    name: "hegerberg",
    wikitext: readFileSync(resolve(__dirname, "fixtures/hegerberg.wikitext"), "utf-8"),
    expected: JSON.parse(readFileSync(resolve(__dirname, "fixtures/hegerberg.expected.json"), "utf-8")),
  },
];

// ── Tests ─────────────────────────────────────────────────────────────────────

describe("parseInfobox", () => {
  for (const f of fixtures) {
    it(`parses ${f.name}`, () => {
      const start = performance.now();
      const result = parseInfobox(f.wikitext);
      const elapsed = performance.now() - start;

      // Deep-compare with the expected output
      expect(result).toEqual(f.expected);

      // Print CPU time per fixture
      console.log(`  ${f.name}: ${elapsed.toFixed(1)}ms CPU`);
    });
  }

  it("returns empty result for text without an infobox", () => {
    const result = parseInfobox("This is just plain text with no infobox.");
    expect(result).toEqual({
      clubs: [],
      national: [],
      club_update: null,
      national_update: null,
      totalcaps: null,
      totalgoals: null,
    });
  });

  it("handles Infobox footballer (alternate name)", () => {
    const wikitext = `{{Infobox footballer
| name = Test Player
| years1 = 2020–2023
| clubs1 = [[Test Club]]
| caps1 = 100
| goals1 = 50
| totalcaps = 100
| totalgoals = 50
}}`;
    const result = parseInfobox(wikitext);
    expect(result.clubs).toHaveLength(1);
    expect(result.clubs[0].n).toBe(1);
    expect(result.clubs[0].team).toBe("Test Club");
    expect(result.clubs[0].apps).toBe(100);
    expect(result.clubs[0].goals).toBe(50);
  });
});
