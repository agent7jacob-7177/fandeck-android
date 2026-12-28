import type { Watcher } from "./watcher";

export interface Env {
  WATCHER: DurableObjectNamespace<Watcher>;
  FILES: KVNamespace;
  /** Folder of base.json and watch.json, with the closing slash. */
  BASE_URL: string;
  /** versionName of the User-Agent (DATA_FORMAT section 8). */
  APP_VERSION: string;
  ARTICLES_PER_STEP?: string;
}

/** The one Durable Object that runs the sweeps. */
export const watcherOf = (env: Env) => env.WATCHER.get(env.WATCHER.idFromName("sweep"));
