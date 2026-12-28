import { watcherOf, type Env } from "./env";
import { serve } from "./serve";

export { Watcher } from "./watcher";

export default {
  async scheduled(_controller, env) {
    await watcherOf(env).startSweep();
  },
  fetch: serve,
} satisfies ExportedHandler<Env>;
