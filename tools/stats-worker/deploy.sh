#!/usr/bin/env bash
# Deploys the stats Worker (docs/STATS_JSON.md section 9). The host, zone and KV id are not in this repository:
# set STATS_HOST, STATS_ZONE and STATS_KV_ID, and CLOUDFLARE_API_TOKEN and CLOUDFLARE_ACCOUNT_ID for wrangler.
# Usage: deploy.sh [--dry-run]
set -euo pipefail
cd "$(dirname "$0")"
: "${STATS_HOST:?}" "${STATS_ZONE:?}" "${STATS_KV_ID:?}"
trap 'rm -f wrangler.live.json' EXIT
node - <<'JS'
const { readFileSync, writeFileSync } = require("node:fs");
const text = readFileSync("wrangler.jsonc", "utf8").replace(/^\s*\/\/.*$/gm, "");
const config = JSON.parse(text);
const { STATS_HOST, STATS_ZONE, STATS_KV_ID } = process.env;
config.kv_namespaces[0].id = STATS_KV_ID;
config.routes = [{ pattern: `${STATS_HOST}/fandeck/*`, zone_name: STATS_ZONE }];
// Only the route serves the files: no second address.
config.workers_dev = false;
config.preview_urls = false;
if (config.observability.logs.enabled || config.observability.logs.invocation_logs || config.logpush) {
  throw new Error("logs are on: the privacy policy says nobody's requests are logged (decision 14)");
}
writeFileSync("wrangler.live.json", JSON.stringify(config, null, 2));
JS
WRANGLER_SEND_METRICS=false npx --yes wrangler@4.177.0 deploy -c wrangler.live.json "$@"
