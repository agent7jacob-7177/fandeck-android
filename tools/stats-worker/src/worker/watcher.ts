// The sweep (decisions 1 to 4): one Durable Object, its alarm does one step at a time.

import { DurableObject } from "cloudflare:workers";
import { loadInputs } from "./base";
import { checkRevisions } from "./check";
import { clock, MINUTE } from "./clock";
import type { Env } from "./env";
import { publish } from "./publish";
import { readArticles } from "./read";
import { KNOWN, noteError, Store, type State } from "./store";
import { Later, Requests } from "./wiki";

/** Set before each step: a step that dies without an error is run again. */
const SAFETY = 5 * MINUTE;
/** A sweep older than this is started over by the next cron run. */
const STALE = 12 * 60 * MINUTE;
const MAX_FAILURES = 6;

export class Watcher extends DurableObject<Env> {
  private readonly store: Store;

  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
    this.store = new Store(ctx.storage);
  }

  /** From the cron trigger. A sweep that is still running goes on. */
  async startSweep(): Promise<void> {
    const state = this.store.state();
    const now = clock.now();
    if (state.phase !== "idle" && now - state.started < STALE) {
      if ((await this.ctx.storage.getAlarm()) === null) await this.ctx.storage.setAlarm(now);
      return;
    }
    this.store.save({ ...state, phase: "base", cursor: "", started: now, failures: 0, changed: 0, errors: [] });
    await this.ctx.storage.setAlarm(now);
  }

  override async alarm(): Promise<void> {
    const state = this.store.state();
    if (state.phase === "idle") return;
    await this.ctx.storage.setAlarm(clock.now() + SAFETY);
    let next: number | null;
    try {
      next = await this.step(state);
      state.failures = 0;
    } catch (error) {
      state.failures++;
      noteError(state, `${state.phase}: ${(error as Error).message}`);
      const wait = error instanceof Later ? error.ms : Math.min(MINUTE * 2 ** (state.failures - 1), 30 * MINUTE);
      next = clock.now() + wait;
      if (state.failures >= MAX_FAILURES) {
        state.phase = "idle";
        next = null;
      }
    }
    this.store.save(state);
    if (next === null) await this.ctx.storage.deleteAlarm();
    else await this.ctx.storage.setAlarm(next);
  }

  /** One step of the sweep. Returns when the next one is due, null when the sweep is done. */
  private async step(state: State): Promise<number | null> {
    const store = this.store;
    const requests = new Requests(`FanDeck/${this.env.APP_VERSION} (https://github.com/agent7jacob-7177/fandeck-android)`);
    switch (state.phase) {
      case "base":
        await loadInputs(store, state, requests, this.env.BASE_URL);
        state.phase = "check";
        break;
      case "check":
        if (await checkRevisions(store, state, requests)) state.phase = "read";
        break;
      case "read": {
        const limit = Math.min(50, Math.max(1, Math.trunc(Number(this.env.ARTICLES_PER_STEP)) || 10));
        await readArticles(store, state, requests, limit);
        const write = await publish(this.env.FILES, store, clock.now());
        const [{ due }] = store.rows<{ due: number | null }>("SELECT MIN(due) AS due FROM todo");
        if (due === null) state.phase = "publish";
        else if (due > clock.now()) return Math.min(due, write ?? due);
        break;
      }
      case "publish": {
        const write = await publish(this.env.FILES, store, clock.now());
        if (write !== null) return write;
        state.phase = "idle";
        state.last = { at: new Date(clock.now()).toISOString(), changed: state.changed };
        return null;
      }
    }
    return clock.now();
  }

  /** The bytes of held.json or status.json. */
  async report(name: "held" | "status"): Promise<string> {
    const held = this.store.rows<{ report: string }>("SELECT report FROM held ORDER BY qid").map((row) => row.report);
    if (name === "held") return `{"held":[${held.join(",\n")}]}\n`;
    const state = this.store.state();
    const skipped = this.store.rows(
      `SELECT qid AS player, title, skipped AS revid FROM player WHERE skipped > 0 AND skipped = ${KNOWN} ORDER BY qid`);
    return JSON.stringify({
      last_full_sweep: state.last?.at ?? null,
      changed: state.last?.changed ?? 0,
      held: held.length,
      skipped,
      errors: state.errors,
    }) + "\n";
  }
}
