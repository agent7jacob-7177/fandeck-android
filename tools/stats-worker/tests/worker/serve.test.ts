import { createExecutionContext, waitOnExecutionContext } from "cloudflare:test";
import { env } from "cloudflare:workers";
import { beforeEach, describe, expect, it } from "vitest";
import config from "../../wrangler.jsonc?raw";
import worker from "../../src/worker/index";
import { sha256 } from "../../src/worker/publish";
import { edit, fresh, net, sweep } from "./fakes";

beforeEach(fresh);

/** Each test has its own host, so the cache of one does not answer another. */
async function get(host: string, path: string, headers: Record<string, string> = {}, method = "GET"): Promise<Response> {
  const ctx = createExecutionContext();
  const request = new Request(`https://${host}.test${path}`, { headers, method });
  const response = await worker.fetch!(request as Parameters<NonNullable<typeof worker.fetch>>[0], env, ctx);
  await waitOnExecutionContext(ctx);
  return response;
}

describe("serving", () => {
  it("answers with an error before the first file", async () => {
    expect((await get("early", "/fandeck/stats.json")).status).toBe(503);
  });

  it("gives the file with a strong ETag and answers If-None-Match with 304", async () => {
    await sweep();
    const response = await get("file", "/fandeck/stats.json");
    const etag = `"${await sha256(net.base)}"`;
    expect(response.headers.get("ETag")).toBe(etag);
    expect(response.headers.get("Cache-Control")).toBe("public, max-age=7200, s-maxage=600");
    expect(await response.text()).toBe(net.base);
    // From the cache: KV is not needed.
    await env.FILES.delete("stats.json");
    expect((await get("file", "/fandeck/stats.json?x=1")).status).toBe(200);
    expect((await get("file", "/fandeck/stats.json", { "If-None-Match": etag })).status).toBe(304);
    expect((await get("file", "/fandeck/stats.json", { "If-None-Match": `W/${etag}` })).status).toBe(304);
  });

  it("answers 304 also when the cache is empty", async () => {
    await sweep();
    const headers = { "If-None-Match": `W/"${await sha256(net.base)}"` };
    expect((await get("cold", "/fandeck/stats.json", headers)).status).toBe(304);
  });

  it("gives held.json and status.json", async () => {
    edit("P1", 200, 9, 2);
    await sweep();
    const held = await (await get("reports", "/fandeck/held.json")).json();
    expect(held).toMatchObject({ held: [{ player: "Q1", old: { revid: 100 }, new: { revid: 200 } }] });
    const status = await (await get("reports", "/fandeck/status.json")).json();
    expect(status).toMatchObject({ held: 1, changed: 0 });
  });

  it("is configured to keep no log of who asks", () => {
    const settings = JSON.parse(config.replace(/^\s*\/\/.*$/gm, ""));
    expect(settings.observability.logs).toEqual({ enabled: false, invocation_logs: false });
    expect(settings.logpush).toBe(false);
  });

  it("knows no other path and only reads", async () => {
    expect((await get("other", "/fandeck/")).status).toBe(404);
    expect((await get("other", "/fandeck/stats.json", {}, "POST")).status).toBe(405);
  });
});
