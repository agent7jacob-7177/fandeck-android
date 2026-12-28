// Outside requests of one step, with the rules of docs/DATA_FORMAT.md section 8. They are sent one at a time.

import { clock } from "./clock";

export const MAX_REQUESTS_PER_STEP = 45;
const API = "https://en.wikipedia.org/w/api.php";
/** A longer Retry-After ends the step; the alarm comes back when it is over. */
const MAX_WAIT_IN_STEP_S = 30;

export class Later extends Error {
  constructor(readonly ms: number, message: string) {
    super(message);
  }
}

export interface Revision {
  revid: number;
  timestamp: string;
  slots?: { main: { content?: string } };
}

export interface Page {
  title: string;
  missing?: boolean;
  revisions?: Revision[];
  pageprops?: { wikibase_item?: string };
}

interface Step {
  from: string;
  to: string;
}

export interface QueryResponse {
  query: { pages: Page[]; normalized?: Step[]; redirects?: Step[] };
  continue?: Record<string, string>;
  error?: { code: string };
}

/** Seconds of a Retry-After header, which is a number or a date; 5 without one. */
function retryAfter(header: string | null): number {
  if (header === null) return 5;
  const seconds = Number.isFinite(Number(header)) ? Number(header) : (Date.parse(header) - clock.now()) / 1000;
  return Number.isFinite(seconds) ? Math.max(0, Math.ceil(seconds)) : 5;
}

export class Requests {
  used = 0;

  constructor(private readonly userAgent: string) {}

  /** Room for one more request and its retry. */
  room(): boolean {
    return this.used + 2 <= MAX_REQUESTS_PER_STEP;
  }

  /** On 429 or 503: wait for Retry-After (5 seconds without one) and retry once. */
  async send(url: string, init: { method?: string; body?: string; headers?: Record<string, string> } = {}): Promise<Response> {
    const once = () => {
      this.used++;
      return fetch(url, { ...init, headers: { ...init.headers, "User-Agent": this.userAgent } });
    };
    const response = await once();
    if (response.status !== 429 && response.status !== 503) return response;
    const seconds = retryAfter(response.headers.get("Retry-After"));
    if (seconds > MAX_WAIT_IN_STEP_S) throw new Later(seconds * 1000, `${response.status} from ${new URL(url).host}`);
    await clock.sleep(seconds * 1000);
    return once();
  }

  async query(params: Record<string, string>): Promise<QueryResponse> {
    const body = new URLSearchParams({ action: "query", format: "json", formatversion: "2", redirects: "1", ...params });
    const response = await this.send(API, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: body.toString(),
    });
    if (!response.ok) throw new Error(`Wikipedia answered ${response.status}`);
    const data = (await response.json()) as QueryResponse;
    if (!data.query) throw new Error(`Wikipedia sent no result: ${data.error?.code ?? "unknown"}`);
    return data;
  }
}

/** The page of each asked title, through normalisation and redirects. */
export function pagesByTitle(data: QueryResponse, asked: string[]): Map<string, Page> {
  const next = new Map([...(data.query.normalized ?? []), ...(data.query.redirects ?? [])].map((s) => [s.from, s.to]));
  const pages = new Map(data.query.pages.map((page) => [page.title, page]));
  const found = new Map<string, Page>();
  for (const title of asked) {
    let to = title;
    for (let hop = 0; hop < 3 && next.has(to); hop++) to = next.get(to)!;
    const page = pages.get(to);
    if (page) found.set(title, page);
  }
  return found;
}
