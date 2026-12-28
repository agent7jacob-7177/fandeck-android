// The finished file goes to KV only when its bytes changed, and at most every 30 minutes (decision 11).

import { MINUTE } from "./clock";
import type { Store } from "./store";

export const FILE_KEY = "stats.json";
export const WRITE_GAP = 30 * MINUTE;

export async function sha256(text: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return Array.from(new Uint8Array(digest), (byte) => byte.toString(16).padStart(2, "0")).join("");
}

/** The base's header line, with the names of the clubs that only the watcher's own lines have (ids sorted). */
function headerLine(store: Store, used: Set<string>): string {
  const header = store.get<string>("header")!;
  if (used.size === 0) return header;
  const { teams } = JSON.parse(`${header}}}`) as { teams: Record<string, string> };
  const all = store.teams();
  const missing = [...used].filter((qid) => !(qid in teams) && qid in all);
  if (missing.length === 0) return header;
  const ids = [...Object.keys(teams), ...missing].sort();
  return `{"v":1,"teams":${JSON.stringify(Object.fromEntries(ids.map((id) => [id, all[id]])))},"players":{`;
}

/** The layout of stats_json.py's dumps(): one player per line, in the order of the ids. */
export function assemble(store: Store): string {
  const lines = store.rows<{ qid: string; entry: string; mine: number }>(
    "SELECT qid, COALESCE(own, base) AS entry, own IS NOT NULL AS mine FROM player ORDER BY qid");
  const used = new Set(lines.filter((l) => l.mine).flatMap((l) => [...l.entry.matchAll(/"i":"(Q\d+)"/g)].map((m) => m[1])));
  const players = lines.map(({ qid, entry }) => `"${qid}":${entry}`).join(",\n");
  return `${headerLine(store, used)}\n${players}\n}}\n`;
}

/** Writes the file when it is due. Returns when to try again if a change has to wait, else null. */
export async function publish(files: KVNamespace, store: Store, now: number): Promise<number | null> {
  if (!store.get("dirty")) return null;
  const next = (store.get<number>("written") ?? 0) + WRITE_GAP;
  if (now < next) return next;
  const text = assemble(store);
  const etag = await sha256(text);
  if (etag !== store.get("etag")) {
    await files.put(FILE_KEY, text, { metadata: { etag } });
    store.set("etag", etag);
    store.set("written", now);
  }
  store.set("dirty", false);
  return null;
}
