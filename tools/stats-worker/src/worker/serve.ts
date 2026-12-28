// /fandeck/stats.json, held.json and status.json through the Cache API (decisions 12 and 13).

import { watcherOf, type Env } from "./env";
import { FILE_KEY, sha256 } from "./publish";

const PATHS = ["/fandeck/stats.json", "/fandeck/held.json", "/fandeck/status.json"];

async function build(path: string, env: Env): Promise<Response> {
  let body: string;
  let etag: string;
  if (path === PATHS[0]) {
    const file = await env.FILES.getWithMetadata<{ etag: string }>(FILE_KEY, "text");
    // Before the first write: an error, never a page that looks like a file.
    if (file.value === null || !file.metadata) return new Response("no file yet", { status: 503 });
    body = file.value;
    etag = file.metadata.etag;
  } else {
    body = await watcherOf(env).report(path === PATHS[1] ? "held" : "status");
    etag = await sha256(body);
  }
  return new Response(body, {
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "public, max-age=7200, s-maxage=600",
      ETag: `"${etag}"`,
    },
  });
}

/** If-None-Match compares weakly: compression may have made the client's tag weak. */
function matches(request: Request, etag: string | null): boolean {
  const tags = request.headers.get("If-None-Match")?.split(",") ?? [];
  return tags.some((tag) => tag.trim().replace(/^W\//, "") === etag);
}

export async function serve(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
  const url = new URL(request.url);
  if (!PATHS.includes(url.pathname)) return new Response("not found", { status: 404 });
  if (request.method !== "GET" && request.method !== "HEAD") {
    return new Response("method not allowed", { status: 405, headers: { Allow: "GET, HEAD" } });
  }
  // The key has no query string, so one cannot be used to get around the cache.
  const key = url.origin + url.pathname;
  let response = await caches.default.match(new Request(key, { headers: request.headers }));
  if (!response) {
    response = await build(url.pathname, env);
    if (response.ok) {
      ctx.waitUntil(caches.default.put(key, response.clone()));
      if (matches(request, response.headers.get("ETag"))) response = new Response(null, { status: 304, headers: response.headers });
    }
  }
  return request.method === "HEAD" ? new Response(null, response) : response;
}
