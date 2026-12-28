// Reads the changed articles of one step, several per request (decisions 2 to 4).

import { dueAt, queue } from "./check";
import { clock } from "./clock";
import { parseArticle, propose, sameNumbers, type Article, type Entry } from "./entry";
import { screen } from "./hold";
import { noteError, type State, type Store } from "./store";
import { pagesByTitle, type Requests, type Revision } from "./wiki";

const MAX_ATTEMPTS = 2;

interface Item {
  qid: string;
  title: string;
  revid: number;
  since: number;
  attempts: number;
}

/** Given up until the article's next revision; the status file lists it. */
function skip(store: Store, qid: string, revid: number): void {
  store.sql.exec("UPDATE player SET skipped = ? WHERE qid = ?", revid, qid);
  store.sql.exec("DELETE FROM todo WHERE qid = ?", qid);
}

/** One article into its player's row. Synchronous, so all of it is stored or nothing. */
function apply(store: Store, state: State, qid: string, article: Article, teams: Record<string, string>): void {
  const [row] = store.rows<{ base: string; own: string | null }>("SELECT base, own FROM player WHERE qid = ?", qid);
  const old = JSON.parse(row.own ?? row.base) as Entry;
  const parsed = parseArticle(article, new Date(clock.now()).toISOString().slice(0, 10));
  const proposed = propose(old, article, parsed);
  const verdict = screen({ old, proposed, article, parsed, teams });
  store.sql.exec("UPDATE player SET checked = ? WHERE qid = ?", article.revid, qid);
  if ("hold" in verdict) {
    const report = { player: qid, revid: article.revid, reason: verdict.hold, old, new: proposed };
    store.sql.exec("INSERT OR REPLACE INTO held (qid, revid, report) VALUES (?, ?, ?)",
      qid, article.revid, JSON.stringify(report));
    return;
  }
  store.sql.exec("DELETE FROM held WHERE qid = ?", qid);
  // Unchanged numbers keep the old line, so the file's bytes and ETag stay.
  if (sameNumbers(old, verdict.publish)) return;
  store.sql.exec("UPDATE player SET own = ?, own_revid = ? WHERE qid = ?", JSON.stringify(verdict.publish), article.revid, qid);
  store.set("dirty", true);
  state.changed++;
}

async function fetchArticles(state: State, store: Store, requests: Requests, items: Item[]) {
  const titles = [...new Set(items.map((item) => item.title))];
  const found = new Map<string, Revision>();
  const params = { prop: "revisions", rvprop: "ids|timestamp|content", rvslots: "main", titles: titles.join("|") };
  let more: Record<string, string> | undefined = {};
  while (more && requests.room()) {
    const data = await requests.query({ ...params, ...more });
    for (const [title, page] of pagesByTitle(data, titles)) {
      if (page.revisions?.[0]) found.set(title, page.revisions[0]);
    }
    more = data.continue;
  }
  // Everything was delivered: a title without a revision is gone, and asking again would not end.
  for (const item of more ? [] : items.filter((i) => !found.has(i.title))) {
    noteError(state, `${item.qid}: no article "${item.title}"`);
    store.sql.exec("DELETE FROM todo WHERE qid = ?", item.qid);
  }
  return found;
}

export async function readArticles(store: Store, state: State, requests: Requests, limit: number): Promise<void> {
  const ready = store.rows<Item>(
    `SELECT todo.qid AS qid, title, revid, since, attempts FROM todo JOIN player ON player.qid = todo.qid
     WHERE due <= ? ORDER BY attempts, todo.qid LIMIT ?`, clock.now(), limit);
  // Two attempts that never ended: the article stopped the step itself.
  for (const item of ready.filter((i) => i.attempts >= MAX_ATTEMPTS)) skip(store, item.qid, item.revid);
  const items = ready.filter((i) => i.attempts < MAX_ATTEMPTS);
  if (items.length === 0) return;
  const found = await fetchArticles(state, store, requests, items);
  // The one other line of the file that is parsed, once a step.
  const { teams } = JSON.parse(`${store.get<string>("header")}}}`) as { teams: Record<string, string> };
  for (const item of items) {
    const revision = found.get(item.title);
    if (!revision) continue;
    // Edited since the check: the new revision has to settle too.
    if (dueAt(revision.timestamp, item.since) > clock.now()) {
      queue(store, item.qid, revision);
      continue;
    }
    const attempts = (revision.revid === item.revid ? item.attempts : 0) + 1;
    // Noted and written to disk before parsing, which may end the whole invocation.
    store.sql.exec("UPDATE todo SET revid = ?, attempts = ? WHERE qid = ?", revision.revid, attempts, item.qid);
    await store.storage.sync();
    try {
      const wikitext = revision.slots?.main.content;
      if (typeof wikitext !== "string") throw new Error("the revision has no text");
      const article = { title: item.title, revid: revision.revid, timestamp: revision.timestamp, wikitext };
      apply(store, state, item.qid, article, teams);
      store.sql.exec("DELETE FROM todo WHERE qid = ?", item.qid);
    } catch (error) {
      noteError(state, `${item.qid}: ${(error as Error).message}`);
      if (attempts >= MAX_ATTEMPTS) skip(store, item.qid, revision.revid);
    }
  }
}
