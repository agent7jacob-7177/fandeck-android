import { cloudflareTest } from "@cloudflare/vitest-pool-workers";
import { defineConfig } from "vitest/config";

export default defineConfig({
  test: {
    projects: [
      // The readers read fixtures from disk, so they run in Node.
      { test: { name: "readers", include: ["tests/*.test.ts"] } },
      // The Worker and its Durable Object run in workerd.
      {
        plugins: [cloudflareTest({ wrangler: { configPath: "./wrangler.jsonc" } })],
        test: { name: "worker", include: ["tests/worker/*.test.ts"] },
      },
    ],
  },
});
