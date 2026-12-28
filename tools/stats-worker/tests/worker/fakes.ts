// A fake network and clock around the real Worker and Durable Object.

import { reset, runDurableObjectAlarm, runInDurableObject } from "cloudflare:test";
import { env } from "cloudflare:workers";
import { vi } from "vitest";
import { clock, MINUTE } from "../../src/worker/clock";
import { watcherOf } from "../../src/worker/env";

export const HOUR = 60 * MINUTE;
export const START = Date.parse("2030-01-05T12:00:00Z");
export const time = { now: START };
export const slept: number[] = [];

export interface Fake {
  revid: number;
  timestamp: string;
  /** Left out: the revision has no text, which makes reading it throw. */
  wikitext?: string;
}

export const net = {
  base: "",
  watch: {} as Record<string, string>,
  version: 1,
  articles: new Map<string, Fake>(),
  /** Wikidata items by article title. */
  items: new Map<string, string>(),
  /** Answers to give before the normal ones, by URL. */
  failures: [] as { match: string; response: () => Response }[],
  log: [] as { url: string; titles: string[]; content: boolean; agent: string | null }[],
};

export const ago = (ms: number) => new Date(time.now - ms).toISOString();

export const wikitext = (apps: number, goals: number) =>
  `{{Infobox football biography\n| years1 = 2023–\n| clubs1 = [[Test FC]]\n| caps1 = ${apps}\n| goals1 = ${goals}\n}}\n`;

export const entry = (revid: number, apps: number, goals: number) =>
  `{"revid":${revid},"teams":[{"i":"Q100","s":"2023","a":${apps},"g":${goals}}]}`;

export function baseFile(players: Record<string, string>): string {
  const lines = Object.entries(players).map(([qid, value]) => `"${qid}":${value}`).join(",\n");
  return `{"v":1,"teams":{"Q100":"Test FC"},"players":{\n${lines}\n}}\n`;
}

/** Publishes a base file; players are titled P1 for Q1 and so on. */
export function setBase(players: Record<string, string>): void {
  net.base = baseFile(players);
  net.watch = Object.fromEntries(Object.keys(players).map((qid) => [qid, `P${qid.slice(1)}`]));
  net.version++;
}

export const edit = (title: string, revid: number, apps: number, goals: number, age = HOUR) =>
  net.articles.set(title, { revid, timestamp: ago(age), wikitext: wikitext(apps, goals) });

/** Q1, Q2, Q3 with 10 apps and 2 goals at revision 100, their articles still at that revision. */
export async function fresh(): Promise<void> {
  await reset();
  vi.restoreAllMocks();
  time.now = START;
  clock.now = () => time.now;
  clock.sleep = async (ms) => void slept.push(ms);
  slept.length = 0;
  net.articles.clear();
  net.items.clear();
  net.failures.length = 0;
  net.log.length = 0;
  setBase({ Q1: entry(100, 10, 2), Q2: entry(100, 10, 2), Q3: entry(100, 10, 2) });
  for (const title of ["P1", "P2", "P3"]) edit(title, 100, 10, 2, 24 * HOUR);
  vi.spyOn(globalThis, "fetch").mockImplementation(fakeFetch);
}

export async function fakeFetch(input: RequestInfo | URL, init?: RequestInit): Promise<Response> {
  const url = String(input);
  const headers = new Headers(init?.headers);
  const params = new URLSearchParams(typeof init?.body === "string" ? init.body : "");
  const titles = params.get("titles")?.split("|") ?? [];
  const content = params.get("rvprop")?.includes("content") ?? false;
  net.log.push({ url, titles, content, agent: headers.get("User-Agent") });
  const failure = net.failures.findIndex((f) => url.includes(f.match));
  if (failure >= 0) return net.failures.splice(failure, 1)[0].response();
  if (url.endsWith(".json")) {
    const etag = `"${url.slice(url.lastIndexOf("/") + 1)}-${net.version}"`;
    if (headers.get("If-None-Match") === etag) return new Response(null, { status: 304 });
    const body = url.endsWith("base.json") ? net.base : JSON.stringify(net.watch);
    return new Response(body, { headers: { ETag: etag } });
  }
  if (params.get("prop") === "pageprops") {
    const found = titles.map((title) => ({ title, pageprops: { wikibase_item: net.items.get(title) } }));
    return Response.json({ query: { pages: found } });
  }
  const pages = titles.map((title) => {
    const article = net.articles.get(title);
    if (!article) return { title, missing: true };
    const { revid, timestamp, wikitext: text } = article;
    return { title, revisions: [{ revid, timestamp, ...(content ? { slots: { main: { content: text } } } : {}) }] };
  });
  return Response.json({ query: { pages } });
}

/** The titles whose text was asked for, one item per request that had them. */
export const read = () => net.log.filter((r) => r.content).flatMap((r) => r.titles);

export const stub = () => watcherOf(env);
export const alarmAt = () => runInDurableObject(stub(), (_, state) => state.storage.getAlarm());
export const stored = () => env.FILES.get("stats.json");

/** Runs the next alarm, moving the clock to it. False when none is set. */
export async function step(): Promise<boolean> {
  const at = await alarmAt();
  if (at === null) return false;
  time.now = Math.max(time.now, at);
  return runDurableObjectAlarm(stub());
}

export async function drive(limit = 100): Promise<void> {
  for (let steps = 0; await step(); steps++) if (steps > limit) throw new Error("the sweep does not end");
}

export async function sweep(): Promise<void> {
  await stub().startSweep();
  await drive();
}

export const status = async () => JSON.parse(await stub().report("status"));
export const held = async () => JSON.parse(await stub().report("held")).held;
