import { readdirSync, readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { parseInfobox } from "../src/infobox";

// The articles the Python parsers are tested with; see the README there.
const GOLDEN = new URL("../../content/fixtures/stats/", import.meta.url);
const files = readdirSync(GOLDEN).filter((name) => name.endsWith(".json"));

describe("golden articles", () => {
  it("are all there", () => {
    expect(files.length).toBeGreaterThanOrEqual(14);
  });

  it.each(files)("%s", (name) => {
    const article = JSON.parse(readFileSync(new URL(name, GOLDEN), "utf-8"));
    const start = performance.now();
    const result = parseInfobox(article.wikitext);
    console.log(`${name}: ${(performance.now() - start).toFixed(2)} ms`);
    expect(result).toEqual(article.expected.infobox);
  });
});

describe("cells the golden articles do not have", () => {
  const box = (cells: string) => parseInfobox(`{{infobox footballer\n${cells}\n}}`);

  it("reads the template name in any case, and underscores in a link as spaces", () => {
    expect(box("| clubs1 = [[Test_Club|Test]]").clubs[0]).toMatchObject({ team: "Test", link: "Test Club" });
  });

  it("strips file links with several pipes as the Python parser does", () => {
    expect(box("| clubs1 = [[A|b|c]]").clubs[0].team).toBe("b|c");
  });

  it("keeps an unknown number apart from 0", () => {
    const { clubs } = box("| clubs1 = A | caps1 = ? | goals1 = 0 | clubs2 = B | caps2 = 1,024<!-- x --> | goals2 =");
    expect(clubs.map((c) => [c.apps, c.goals])).toEqual([[null, 0], [1024, null]]);
  });

  it("gives empty lists without an infobox", () => {
    expect(parseInfobox("Plain text.")).toMatchObject({ clubs: [], national: [], totalgoals: null });
  });
});
