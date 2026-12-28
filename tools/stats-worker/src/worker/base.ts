// Start of a sweep: base.json and watch.json with their ETag (docs/STATS_JSON.md decisions 8 and 9).

import { noteError, type State, type Store } from "./store";
import type { Requests } from "./wiki";

const LINE = /^"(Q\d+)":(\{.*\}),?$/;

async function fetchIfNew(requests: Requests, url: string, etag: string | null) {
  const response = await requests.send(url, { headers: etag ? { "If-None-Match": etag } : {} });
  if (response.status === 304) return null;
  if (!response.ok) throw new Error(`${url.slice(url.lastIndexOf("/") + 1)}: answered ${response.status}`);
  return { text: await response.text(), etag: response.headers.get("ETag") };
}

/** The header line and {qid: entry text} of a file with one player per line; throws for anything else. */
export function splitFile(text: string): { header: string; entries: Map<string, string> } {
  const lines = text.split("\n");
  const header = lines[0];
  const end = lines.indexOf("}}");
  if (!header.startsWith('{"v":1,') || !header.endsWith('"players":{') || end < 2) throw new Error("base.json: not a v1 file");
  const entries = new Map<string, string>();
  for (const line of lines.slice(1, end)) {
    const match = LINE.exec(line);
    if (!match) throw new Error("base.json: not one player per line");
    entries.set(match[1], match[2]);
  }
  return { header, entries };
}

const revidOf = (entry: string): number => Number(/"revid":(\d+)/.exec(entry)?.[1] ?? 0);

function applyBase(store: Store, text: string): void {
  const { header, entries } = splitFile(text);
  const before = new Map(store.rows<{ qid: string; base: string }>("SELECT qid, base FROM player").map((r) => [r.qid, r.base]));
  let dirty = header !== store.get("header");
  for (const [qid, entry] of entries) {
    const old = before.get(qid);
    before.delete(qid);
    if (old === entry) continue;
    dirty = true;
    const revid = revidOf(entry);
    // A changed line: the own entry stays only with a higher revid, and the article may be read again.
    store.sql.exec(
      `INSERT INTO player (qid, base, base_revid) VALUES (?, ?, ?) ON CONFLICT (qid) DO UPDATE SET
         base = excluded.base, base_revid = excluded.base_revid, checked = 0,
         own = IIF(own_revid > excluded.base_revid, own, NULL),
         own_revid = IIF(own_revid > excluded.base_revid, own_revid, 0)`,
      qid, entry, revid);
    store.sql.exec("DELETE FROM held WHERE qid = ? AND revid <= ?", qid, revid);
  }
  for (const qid of before.keys()) {
    dirty = true;
    for (const table of ["player", "todo", "held"]) store.sql.exec(`DELETE FROM ${table} WHERE qid = ?`, qid);
  }
  store.set("header", header);
  if (dirty) store.set("dirty", true);
}

function applyTitles(store: Store): void {
  const titles = new Map(Object.entries(store.get<Record<string, string>>("watch") ?? {}));
  for (const { qid, title } of store.rows<{ qid: string; title: string | null }>("SELECT qid, title FROM player")) {
    const next = titles.get(qid) ?? null;
    if (next === title) continue;
    store.sql.exec("UPDATE player SET title = ? WHERE qid = ?", next, qid);
    // Without a title there is nothing to read.
    if (next === null) store.sql.exec("DELETE FROM todo WHERE qid = ?", qid);
  }
}

/** Without a new file the stored one is used; only a first sweep without any fails. */
export async function loadInputs(store: Store, state: State, requests: Requests, folder: string): Promise<void> {
  let changed = false;
  try {
    const watch = await fetchIfNew(requests, `${folder}watch.json`, state.watchEtag);
    if (watch) {
      store.set("watch", JSON.parse(watch.text));
      state.watchEtag = watch.etag;
      changed = true;
    }
    const base = await fetchIfNew(requests, `${folder}base.json`, state.baseEtag);
    if (base) {
      applyBase(store, base.text);
      state.baseEtag = base.etag;
      changed = true;
    }
  } catch (error) {
    if (store.get("header") === null || store.get("watch") === null) throw error;
    noteError(state, `stored base used: ${(error as Error).message}`);
  }
  if (changed) applyTitles(store);
}
