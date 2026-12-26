import { describe, expect, it } from "vitest";
import { cleanCell, parseCount, splitAttrContent, splitOutsideMarkup } from "../src/cells";
import { extractAsOfDates, latestDate, parseDateText } from "../src/dates";
import { KANE, NO_INTL_TABLE, RONALDO } from "./python_inputs";

// Every line here is taken from an input of the Python tests.
describe("cells", () => {
  it("splits a line only outside links and templates", () => {
    const line = '[[Al-Nassr FC|Al-Nassr]]||2026–27||colspan="2"|—||1,117';
    expect(splitOutsideMarkup(line, ["||"])).toEqual(["[[Al-Nassr FC|Al-Nassr]]", "2026–27", 'colspan="2"|—', "1,117"]);
    expect(splitAttrContent("[[Al-Nassr FC|Al-Nassr]]")).toEqual(["", "[[Al-Nassr FC|Al-Nassr]]"]);
    expect(splitAttrContent('colspan="2"|—')).toEqual(['colspan="2"', "—"]);
  });

  it("reads a link's text and a number with a thousands separator", () => {
    expect(cleanCell("[[Al-Nassr FC|Al-Nassr]]")).toBe("Al-Nassr");
    expect(parseCount("1,117")).toBe(1117);
    expect(parseCount("—")).toBeNull();
  });
});

describe("dates", () => {
  it("reads {{updated}} and 'As of' lines", () => {
    expect(extractAsOfDates(RONALDO)).toEqual(["2026-12-12"]);
    expect(extractAsOfDates(NO_INTL_TABLE)).toEqual(["2026-10-02", "2025-08-02"]);
    expect(latestDate(extractAsOfDates(KANE))).toBe("2026-11-20");
    expect(latestDate([])).toBeNull();
  });

  it("gives null without a date", () => {
    expect(parseDateText("!Division!!Apps!!Goals")).toBeNull();
  });
});
