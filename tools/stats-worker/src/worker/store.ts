// The object's SQLite tables. `player` holds one row per line of the file: the base's entry and, when the
// watcher read something newer, its own. So the file is put together line by line and never parsed as a whole.

export type Phase = "idle" | "base" | "check" | "read" | "publish";

export interface State {
  phase: Phase;
  /** Last player of the revision check. */
  cursor: string;
  started: number;
  failures: number;
  changed: number;
  errors: string[];
  last: { at: string; changed: number } | null;
  baseEtag: string | null;
  watchEtag: string | null;
}

const IDLE: State = {
  phase: "idle", cursor: "", started: 0, failures: 0, changed: 0, errors: [], last: null, baseEtag: null, watchEtag: null,
};
const MAX_ERRORS = 20;

/** Newest revision of a player that needs no further reading. */
export const KNOWN = "MAX(base_revid, own_revid, checked, skipped)";

export function noteError(state: State, message: string): void {
  state.errors = [...state.errors, message].slice(-MAX_ERRORS);
}

export class Store {
  readonly sql: SqlStorage;

  constructor(readonly storage: DurableObjectStorage) {
    this.sql = storage.sql;
    this.sql.exec(`
      CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value TEXT NOT NULL) WITHOUT ROWID;
      CREATE TABLE IF NOT EXISTS player (
        qid TEXT PRIMARY KEY, base TEXT NOT NULL, base_revid INTEGER NOT NULL, title TEXT,
        own TEXT, own_revid INTEGER NOT NULL DEFAULT 0, checked INTEGER NOT NULL DEFAULT 0,
        skipped INTEGER NOT NULL DEFAULT 0) WITHOUT ROWID;
      CREATE INDEX IF NOT EXISTS player_skipped ON player (qid) WHERE skipped > 0;
      CREATE TABLE IF NOT EXISTS todo (
        qid TEXT PRIMARY KEY, revid INTEGER NOT NULL, since INTEGER NOT NULL, due INTEGER NOT NULL,
        attempts INTEGER NOT NULL DEFAULT 0) WITHOUT ROWID;
      CREATE TABLE IF NOT EXISTS team (qid TEXT PRIMARY KEY, name TEXT NOT NULL) WITHOUT ROWID;
      CREATE TABLE IF NOT EXISTS held (qid TEXT PRIMARY KEY, revid INTEGER NOT NULL, report TEXT NOT NULL) WITHOUT ROWID;
    `);
  }

  rows<T>(query: string, ...values: (string | number | null)[]): T[] {
    return this.sql.exec(query, ...values).toArray() as T[];
  }

  get<T>(key: string): T | null {
    const [row] = this.rows<{ value: string }>("SELECT value FROM meta WHERE key = ?", key);
    return row ? (JSON.parse(row.value) as T) : null;
  }

  set(key: string, value: unknown): void {
    this.sql.exec("INSERT OR REPLACE INTO meta (key, value) VALUES (?, ?)", key, JSON.stringify(value));
  }

  /** {team QID: name}: the base's, and those of clubs a transfer brought. The one line besides a player's that is parsed. */
  teams(): Record<string, string> {
    const added = this.rows<{ qid: string; name: string }>("SELECT qid, name FROM team").map((t) => [t.qid, t.name]);
    const base = JSON.parse(`${this.get<string>("header")}}}`) as { teams: Record<string, string> };
    return { ...Object.fromEntries(added), ...base.teams };
  }

  state(): State {
    return { ...IDLE, ...this.get<State>("state") };
  }

  save(state: State): void {
    this.set("state", state);
  }
}
