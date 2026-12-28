// The revision check, 50 titles a request, and when a new revision may be read (decision 4).

import { clock, MINUTE } from "./clock";
import { KNOWN, noteError, type State, type Store } from "./store";
import { pagesByTitle, type Requests, type Revision } from "./wiki";

const TITLES_PER_REQUEST = 50;
const SETTLE = 30 * MINUTE;
const PATIENCE = 120 * MINUTE;

/** A revision may be read when it is 30 minutes old, or 2 hours after its article was first seen waiting. */
export function dueAt(timestamp: string, since: number): number {
  return Math.min(Date.parse(timestamp) + SETTLE, since + PATIENCE);
}

/** Notes a revision for reading. Failed attempts count for one revision only. */
export function queue(store: Store, qid: string, revision: Revision): number {
  const [old] = store.rows<{ revid: number; since: number; attempts: number }>(
    "SELECT revid, since, attempts FROM todo WHERE qid = ?", qid);
  const since = old?.since ?? clock.now();
  const due = dueAt(revision.timestamp, since);
  const attempts = old?.revid === revision.revid ? old.attempts : 0;
  store.sql.exec("INSERT OR REPLACE INTO todo (qid, revid, since, due, attempts) VALUES (?, ?, ?, ?, ?)",
    qid, revision.revid, since, due, attempts);
  return due;
}

/** Checks as many players as the step has requests for. True when all are checked. */
export async function checkRevisions(store: Store, state: State, requests: Requests): Promise<boolean> {
  while (requests.room()) {
    const players = store.rows<{ qid: string; title: string; known: number }>(
      `SELECT qid, title, ${KNOWN} AS known FROM player WHERE title IS NOT NULL AND qid > ? ORDER BY qid LIMIT ?`,
      state.cursor, TITLES_PER_REQUEST);
    if (players.length === 0) return true;
    const titles = [...new Set(players.map((p) => p.title))];
    const data = await requests.query({ prop: "revisions", rvprop: "ids|timestamp", titles: titles.join("|") });
    const pages = pagesByTitle(data, titles);
    for (const { qid, title, known } of players) {
      const revision = pages.get(title)?.revisions?.[0];
      if (!revision) noteError(state, `${qid}: no article "${title}"`);
      if (revision && revision.revid > known) queue(store, qid, revision);
      else store.sql.exec("DELETE FROM todo WHERE qid = ?", qid);
    }
    state.cursor = players[players.length - 1].qid;
  }
  return false;
}
