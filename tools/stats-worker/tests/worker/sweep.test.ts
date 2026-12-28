import { createScheduledController, evictDurableObject, runInDurableObject } from "cloudflare:test";
import { env } from "cloudflare:workers";
import { beforeEach, describe, expect, it, vi } from "vitest";
import semenyo from "../../../content/fixtures/stats/antoine_semenyo.json";
import { MINUTE } from "../../src/worker/clock";
import worker from "../../src/worker/index";
import {
  alarmAt, ago, baseFile, drive, edit, entry, fakeFetch, fresh, held, HOUR, net, read, setBase, slept, START, status, step,
  stored, stub, sweep, time,
} from "./fakes";

beforeEach(fresh);

const perStep = (n: string) =>
  runInDurableObject(stub(), (instance) => {
    (instance as unknown as { env: { ARTICLES_PER_STEP: string } }).env.ARTICLES_PER_STEP = n;
  });
const line = async (qid: string) => (await stored())?.split("\n").find((l) => l.startsWith(`"${qid}"`))?.replace(/,$/, "");

describe("a sweep", () => {
  it("is started by the cron trigger and publishes the base as it is", async () => {
    const scheduled = worker.scheduled as (controller: ScheduledController, bindings: typeof env) => Promise<void>;
    await scheduled(createScheduledController(), env);
    await drive();
    expect(await stored()).toBe(net.base);
    expect(read()).toEqual([]);
    expect(new Set(net.log.map((r) => r.agent))).toEqual(
      new Set(["FanDeck/1.1.1 (https://github.com/agent7jacob-7177/fandeck-android)"]));
    expect(await status()).toMatchObject({ last_full_sweep: ago(0), changed: 0, held: 0, skipped: [], errors: [] });
  });

  it("replaces the line of a player with new numbers and no other", async () => {
    edit("P2", 200, 11, 3);
    await sweep();
    expect(await stored()).toBe(baseFile({ Q1: entry(100, 10, 2), Q2: entry(200, 11, 3), Q3: entry(100, 10, 2) }));
    expect(read()).toEqual(["P2"]);
    expect((await status()).changed).toBe(1);
  });

  it("writes nothing to KV when no number changed", async () => {
    await sweep();
    await env.FILES.delete("stats.json");
    time.now += 4 * HOUR;
    edit("P2", 200, 10, 2);
    await sweep();
    time.now += 4 * HOUR;
    await sweep();
    expect(await stored()).toBeNull();
    // The new revision was read once.
    expect(read()).toEqual(["P2"]);
  });

  it("writes at most every 30 minutes", async () => {
    await sweep();
    const first = time.now;
    edit("P1", 200, 11, 2);
    await sweep();
    expect(time.now).toBe(first + 30 * MINUTE);
    expect(await line("Q1")).toBe(`"Q1":${entry(200, 11, 2)}`);
  });

  it("goes on after a restart in the middle", async () => {
    await perStep("1");
    for (const title of ["P1", "P2", "P3"]) edit(title, 200, 11, 3);
    await stub().startSweep();
    for (let i = 0; i < 3; i++) await step(); // base, check, first article
    expect(read()).toEqual(["P1"]);
    await evictDurableObject(stub());
    await perStep("1");
    await drive();
    expect(read()).toEqual(["P1", "P2", "P3"]);
    expect(net.log.filter((r) => r.url.endsWith("base.json"))).toHaveLength(1);
    expect(await stored()).toBe(baseFile({ Q1: entry(200, 11, 3), Q2: entry(200, 11, 3), Q3: entry(200, 11, 3) }));
  });

  it("lets a young revision settle for 30 minutes", async () => {
    edit("P1", 200, 11, 2, 10 * MINUTE);
    await stub().startSweep();
    for (let i = 0; i < 3; i++) await step();
    expect(read()).toEqual([]);
    expect(await alarmAt()).toBe(START + 20 * MINUTE);
    await drive();
    expect(read()).toEqual(["P1"]);
    expect(await line("Q1")).toBe(`"Q1":${entry(200, 11, 2)}`);
  });

  it("reads an article that keeps being edited after 2 hours", async () => {
    let revid = 200;
    edit("P1", revid, 11, 2, MINUTE);
    await stub().startSweep();
    while ((await line("Q1")) !== `"Q1":${entry(revid, 11, 2)}`) {
      // Edited again a minute before each step.
      time.now = Math.max(time.now, (await alarmAt())!);
      edit("P1", ++revid, 11, 2, MINUTE);
      await step();
      expect(time.now).toBeLessThanOrEqual(START + 2 * HOUR);
    }
    expect(time.now).toBe(START + 2 * HOUR);
  });

  it("skips an article that always throws, until its next revision", async () => {
    net.articles.set("P1", { revid: 200, timestamp: ago(HOUR) });
    edit("P2", 200, 11, 2);
    await sweep();
    expect(read().filter((t) => t === "P1")).toHaveLength(2);
    expect(await line("Q2")).toBe(`"Q2":${entry(200, 11, 2)}`);
    expect((await status()).skipped).toEqual([{ player: "Q1", title: "P1", revid: 200 }]);
    time.now += 4 * HOUR;
    await sweep();
    expect(read().filter((t) => t === "P1")).toHaveLength(2);
    edit("P1", 201, 12, 2);
    await sweep();
    expect(await line("Q1")).toBe(`"Q1":${entry(201, 12, 2)}`);
    expect((await status()).skipped).toEqual([]);
  });

  it("does not parse an article that ended two steps", async () => {
    edit("P1", 200, 11, 2);
    await stub().startSweep();
    await step();
    await step(); // checked, P1 waits to be read
    await runInDurableObject(stub(), (_, state) => void state.storage.sql.exec("UPDATE todo SET attempts = 2"));
    await drive();
    expect(read()).toEqual([]);
    expect((await status()).skipped).toHaveLength(1);
  });

  // One of the 45 is kept for a retry.
  it("asks at most 45 times in one step", async () => {
    const qids = Array.from({ length: 2300 }, (_, i) => `Q${1000 + i}`);
    setBase(Object.fromEntries(qids.map((qid) => [qid, entry(100, 10, 2)])));
    for (const qid of qids) edit(`P${qid.slice(1)}`, 100, 10, 2);
    await stub().startSweep();
    const counts: number[] = [];
    for (let before = 0; await step(); before = net.log.length) counts.push(net.log.length - before);
    expect(Math.max(...counts)).toBe(44);
    expect(net.log.filter((r) => r.titles.length).flatMap((r) => r.titles)).toHaveLength(2300);
  });
});

describe("the base file", () => {
  beforeEach(async () => {
    edit("P1", 200, 11, 3);
    await sweep();
    time.now += 4 * HOUR;
  });

  it("does not replace an own entry with a higher revid", async () => {
    setBase({ Q1: entry(150, 10, 2), Q2: entry(100, 10, 2), Q3: entry(100, 10, 2) });
    await sweep();
    expect(await line("Q1")).toBe(`"Q1":${entry(200, 11, 3)}`);
  });

  it("counts when its revid is higher than the own entry's", async () => {
    setBase({ Q1: entry(300, 10, 2), Q2: entry(100, 10, 2), Q3: entry(100, 10, 2) });
    await sweep();
    expect(await stored()).toBe(net.base);
  });

  it("removes a player who left", async () => {
    setBase({ Q2: entry(100, 10, 2), Q3: entry(100, 10, 2) });
    net.log.length = 0;
    await sweep();
    expect(await stored()).toBe(net.base);
    expect(net.log.flatMap((r) => r.titles)).not.toContain("P1");
  });

  it("is not read under another name when a player leaves the watch list", async () => {
    edit("P2", 200, 11, 2, 10 * MINUTE);
    await stub().startSweep();
    await step();
    await step(); // P2 waits to settle
    delete net.watch.Q2;
    net.version++;
    time.now = START + 24 * HOUR;
    await sweep();
    expect(read()).toEqual(["P1"]);
    expect((await status()).errors).toEqual([]);
  });

  it("is the stored one when it cannot be fetched", async () => {
    net.failures.push({ match: "watch.json", response: () => new Response("no", { status: 500 }) });
    edit("P2", 200, 11, 2);
    await sweep();
    expect(await line("Q2")).toBe(`"Q2":${entry(200, 11, 2)}`);
    expect((await status()).errors).toEqual(["stored base used: watch.json: answered 500"]);
  });
});

describe("numbers", () => {
  it("that go down are held, with the old entry kept whole", async () => {
    edit("P1", 200, 9, 3);
    await sweep();
    expect(await line("Q1")).toBe(`"Q1":${entry(100, 10, 2)}`);
    expect(await held()).toMatchObject([{ player: "Q1", revid: 200, reason: "Test FC: appearances 10 -> 9" }]);
    expect((await status()).held).toBe(1);
    time.now += 4 * HOUR;
    await sweep();
    expect(read()).toEqual(["P1"]);
    edit("P1", 201, 11, 3);
    await sweep();
    expect(await held()).toEqual([]);
  });

  it("of two spells with the same team and year are not mixed up", async () => {
    const spell = (apps: number) => `{"i":"Q100","s":"2025","e":"2026","a":${apps}}`;
    setBase({ Q1: `{"revid":100,"teams":[${spell(14)},${spell(22)}]}` });
    edit("P1", 200, 30, 0);
    await sweep();
    expect(await held()).toEqual([]);
  });

  it("of the career table become all_competitions", async () => {
    setBase({ Q1: "{}" });
    net.articles.set("P1", { revid: semenyo.revid, timestamp: ago(HOUR), wikitext: semenyo.wikitext });
    await sweep();
    const { source_url: _url, revid, ...block } = semenyo.expected.all_competitions;
    expect(await line("Q1")).toBe(`"Q1":${JSON.stringify({ revid, all_competitions: block })}`);
  });
});

describe("a server that asks to wait", () => {
  const busy = (seconds: string) => ({
    match: "api.php",
    response: () => new Response("busy", { status: 429, headers: { "Retry-After": seconds } }),
  });

  it("gets one retry after Retry-After", async () => {
    net.failures.push(busy("7"));
    await sweep();
    expect(slept).toEqual([7000]);
    expect((await status()).errors).toEqual([]);
  });

  it("for long ends the step until then", async () => {
    net.failures.push(busy("600"));
    await stub().startSweep();
    await step();
    await step();
    expect(await alarmAt()).toBe(time.now + 600_000);
    await drive();
    expect((await status()).last_full_sweep).not.toBeNull();
  });
});

describe("holding and transfers", () => {
  const moved = `{{Infobox football biography
| years1 = 2023–2030 | clubs1 = [[Test FC]] | caps1 = 10 | goals1 = 2
| years2 = 2030– | clubs2 = [[Real Sample|Sample]] | caps2 = 1 | goals2 = 0
}}`;

  it("holds one player, moves another and leaves the third", async () => {
    edit("P1", 200, 40, 30);
    net.articles.set("P2", { revid: 200, timestamp: ago(HOUR), wikitext: moved });
    net.items.set("Real Sample", "Q50");
    await sweep();
    const q2 = `{"revid":200,"teams":[{"i":"Q100","s":"2023","e":"2030","a":10,"g":2},{"i":"Q50","s":"2030","a":1,"g":0}]}`;
    const file = baseFile({ Q1: entry(100, 10, 2), Q2: q2, Q3: entry(100, 10, 2) })
      .replace('"Q100":"Test FC"', '"Q100":"Test FC","Q50":"Real Sample"');
    expect(await stored()).toBe(file);
    expect(await held()).toEqual([{
      player: "Q1", revid: 200, reason: "Test FC: goals 2 -> 30",
      old: JSON.parse(entry(100, 10, 2)), new: JSON.parse(entry(200, 40, 30)),
    }]);
    expect(await status()).toMatchObject({ changed: 1, held: 1, skipped: [], errors: [] });

    // The new club's name is in the file's header, so the next reading of the player knows it.
    time.now += 4 * HOUR;
    net.articles.set("P2", { revid: 300, timestamp: ago(HOUR), wikitext: moved.replace("caps2 = 1", "caps2 = 2") });
    await sweep();
    expect(await line("Q2")).toBe(`"Q2":${q2.replace("200", "300").replace('"a":1,', '"a":2,')}`);
    expect((await status()).held).toBe(1);
  });

  it("does not count a failed lookup against the article", async () => {
    net.articles.set("P2", { revid: 200, timestamp: ago(HOUR), wikitext: moved });
    net.items.set("Real Sample", "Q50");
    let failed = 0;
    vi.mocked(fetch).mockImplementation(async (input, init) =>
      String(init?.body).includes("pageprops") && failed++ < 3 ? new Response("", { status: 500 }) : fakeFetch(input, init));
    await stub().startSweep();
    await drive();
    expect(failed).toBeGreaterThan(2);
    expect(await line("Q2")).toContain('"i":"Q50"');
    expect((await status()).skipped).toEqual([]);
  });
});
