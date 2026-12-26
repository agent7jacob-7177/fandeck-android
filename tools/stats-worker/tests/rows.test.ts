import { describe, expect, it } from "vitest";
import { appsGoals, hasStateLeague, leaguePair, parseRows, trailingColumns } from "../src/rows";
import { careerStatisticsSection, careerTexts, extractTables } from "../src/sections";
import { KANE, RESERVES, RONALDO } from "./python_inputs";

const clubTable = (wikitext: string) => extractTables(careerTexts(careerStatisticsSection(wikitext)!).club[0])[0];

describe("sections", () => {
  it("finds the club and the international tables", () => {
    const texts = careerTexts(careerStatisticsSection(KANE)!);
    expect(texts.club.flatMap(extractTables)).toHaveLength(1);
    expect(texts.international.flatMap(extractTables)).toHaveLength(1);
  });

  it("gives null without the section", () => {
    expect(careerStatisticsSection("== Biography ==\nNo career stats section.")).toBeNull();
  });
});

describe("rows", () => {
  it("reads the Career total row", () => {
    const rows = parseRows(clubTable(RONALDO));
    expect(trailingColumns(rows)).toBe(0);
    const total = rows[rows.length - 1];
    expect(total.raw).toBe('!colspan="3"|Career total\n!774!!611!!78!!44!!12!!4!!220!!160!!33!!24!!1,117!!843');
    expect(appsGoals(total.cells, 0)).toEqual([1117, 843]);
    expect(leaguePair(total.cells.slice(1))).toEqual([774, 611]);
    expect(hasStateLeague(rows)).toBe(false);
  });

  it("joins a cell on its own line to the row", () => {
    const rows = parseRows(clubTable(RESERVES));
    expect(rows[2].cells.map((c) => c.content)).toEqual([
      "[[FC Barcelona C|Barcelona C]]", "[[2003-04 Tercera|2003-04]]", "Tercera", "10", "5", "10", "5",
    ]);
  });
});
