// Reads the changed articles of one step, several per request (decisions 2 to 4).

import { dueAt, queue } from "./check";
import { clock } from "./clock";
import { parseArticle, sameNumbers, type Article, type Entry } from "./entry";
import { screen } from "./hold";
import { newClubLink, type NewClub } from "./spells";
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

function entryOf(store: Store, qid: string): Entry {
  const [row] = store.rows<{ base: string; own: string | null }>("SELECT base, own FROM player WHERE qid = ?", qid);
  return JSON.parse(row.own ?? row.base) as Entry;
}

/** The Wikidata item of a new club's article. */
async function lookUp(requests: Requests, link: string): Promise<NewClub> {
  const data = await requests.query({ prop: "pageprops", ppprop: "wikibase_item", titles: link });
  const page = pagesByTitle(data, [link]).get(link);
  return { id: page?.pageprops?.wikibase_item ?? null, title: page?.title ?? link };
}

/** One article into its player's row. Synchronous, so all of it is stored or nothing. */
function apply(store: Store, state: State, qid: string, article: Article, club: NewClub | undefined): void {
  const old = entryOf(store, qid);
  const today = new Date(clock.now()).toISOString().slice(0, 10);
  const parsed = parseArticle(article, today);
  const verdict = screen({ old, article, parsed, teams: store.teams(), today, club });
  store.sql.exec("UPDATE player SET checked = ? WHERE qid = ?", article.revid, qid);
  const reason = "hold" in verdict ? verdict.hold : verdict.note;
  if (reason) {
    const report = { player: qid, revid: article.revid, reason, old, new: verdict.proposed };
    store.sql.exec("INSERT OR REPLACE INTO held (qid, revid, report) VALUES (?, ?, ?)",
      qid, article.revid, JSON.stringify(report));
  } else {
    store.sql.exec("DELETE FROM held WHERE qid = ?", qid);
  }
  // Unchanged numbers keep the old line, so the file's bytes and ETag stay.
  if ("hold" in verdict || sameNumbers(old, verdict.publish)) return;
  for (const [id, name] of Object.entries(verdict.added)) {
    store.sql.exec("INSERT OR REPLACE INTO team (qid, name) VALUES (?, ?)", id, name);
  }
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
    let looking = false;
    try {
      const wikitext = revision.slots?.main.content;
      if (typeof wikitext !== "string") throw new Error("the revision has no text");
      const article = { title: item.title, revid: revision.revid, timestamp: revision.timestamp, wikitext };
      const year = Number(article.timestamp.slice(0, 4));
      const link = newClubLink(entryOf(store, item.qid).teams ?? [], wikitext, year, store.teams());
      // No request left: the article waits for the next step, and this was no attempt.
      if (link !== null && !requests.room()) {
        store.sql.exec("UPDATE todo SET attempts = ? WHERE qid = ?", attempts - 1, item.qid);
        continue;
      }
      looking = link !== null;
      const club = link === null ? undefined : await lookUp(requests, link);
      looking = false;
      apply(store, state, item.qid, article, club);
      store.sql.exec("DELETE FROM todo WHERE qid = ?", item.qid);
    } catch (error) {
      // A failed lookup is the network's fault, not the article's: the step is tried again later.
      if (looking) {
        store.sql.exec("UPDATE todo SET attempts = ? WHERE qid = ?", attempts - 1, item.qid);
        throw error;
      }
      noteError(state, `${item.qid}: ${(error as Error).message}`);
      if (attempts >= MAX_ATTEMPTS) skip(store, item.qid, revision.revid);
    }
  }
}
