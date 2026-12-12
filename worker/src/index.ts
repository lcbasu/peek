// Peek's API proxy. The CoinGecko key lives here as a Worker secret and never reaches the APK or
// the repo. Only the onchain endpoints the app calls are allowed; each answer is cached for 60 s
// so a token checked by many people in the same minute costs one API call.

export interface Env {
  CG_API_KEY: string;
  CG_API_BASE: string;
  CG_KEY_HEADER: string;
  RPC_URL: string;
}

/** The subset of the Workers Cache API this file uses, so tests can pass a Map-backed fake. */
export interface CacheLike {
  match(request: Request): Promise<Response | undefined>;
  put(request: Request, response: Response): Promise<void>;
}

export interface Deps {
  fetch: (input: Request | string, init?: RequestInit) => Promise<Response>;
  cache: CacheLike;
  now: () => number;
}

export const FRESH_SECONDS = 60;
/** How long a cached answer is kept at the edge at all. */
export const KEEP_SECONDS = 1800;
export const UPSTREAM_TIMEOUT_MS = 8000;
export const MAX_RPC_BODY_BYTES = 8192;

const ADDRESS = "[1-9A-HJ-NP-Za-km-z]{32,44}";

/** Every path the app calls (app/.../CoinGeckoClient.kt). Anything else is refused. */
export const ALLOWED_PATHS: RegExp[] = [
  new RegExp(`^/onchain/networks/solana/tokens/${ADDRESS}/(info|pools|top_holders)$`),
  new RegExp(`^/onchain/networks/solana/pools/${ADDRESS}$`),
  new RegExp(`^/onchain/networks/solana/pools/${ADDRESS}/trades$`),
  new RegExp(`^/onchain/networks/solana/pools/${ADDRESS}/ohlcv/(minute|hour|day)$`),
  /^\/onchain\/search\/pools$/,
  new RegExp(`^/onchain/simple/networks/solana/token_price/${ADDRESS}(,${ADDRESS}){0,29}$`),
];

/** Read-only JSON-RPC methods the app uses (SolanaRpcClient.kt). No send, no simulate. */
export const ALLOWED_RPC_METHODS = new Set([
  "getAccountInfo",
  "getBalance",
  "getTokenAccountsByOwner",
  "getMultipleAccounts",
]);

const FETCHED_AT = "x-peek-fetched-at";

function json(status: number, body: unknown, headers: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json", ...headers },
  });
}

export function isAllowedPath(path: string): boolean {
  return ALLOWED_PATHS.some((pattern) => pattern.test(path));
}

/** The upstream URL for an app request; key-bearing query parameters are dropped. */
export function upstreamUrl(request: URL, base: string): string {
  const target = new URL(base.replace(/\/$/, "") + request.pathname);
  for (const [name, value] of request.searchParams) {
    if (!name.toLowerCase().startsWith("x_cg_")) target.searchParams.append(name, value);
  }
  target.searchParams.sort();
  return target.toString();
}

async function fetchWithTimeout(deps: Deps, request: Request): Promise<Response> {
  return deps.fetch(request, { signal: AbortSignal.timeout(UPSTREAM_TIMEOUT_MS) });
}

async function handleCoinGecko(url: URL, env: Env, deps: Deps): Promise<Response> {
  if (!isAllowedPath(url.pathname)) return json(404, { error: "Not an endpoint Peek uses." });
  if (!env.CG_API_KEY) return json(500, { error: "CG_API_KEY is not set on this Worker." });

  const target = upstreamUrl(url, env.CG_API_BASE);
  const cacheKey = new Request(target, { method: "GET" });
  const cached = await deps.cache.match(cacheKey);
  const fetchedAt = Number(cached?.headers.get(FETCHED_AT) ?? 0);
  const ageSeconds = Math.floor((deps.now() - fetchedAt) / 1000);
  if (cached && ageSeconds < FRESH_SECONDS) {
    return withHeaders(cached, { "x-peek-cache": "hit", age: String(Math.max(ageSeconds, 0)) });
  }

  let upstream: Response;
  try {
    upstream = await fetchWithTimeout(
      deps,
      new Request(target, { headers: { accept: "application/json", [env.CG_KEY_HEADER]: env.CG_API_KEY } }),
    );
  } catch {
    return json(504, { error: "CoinGecko did not answer in time." });
  }

  if (upstream.status !== 200) {
    // 429 keeps its Retry-After so the app can count down; the app holds the stale copy.
    const headers: Record<string, string> = { "x-peek-cache": "miss" };
    const retryAfter = upstream.headers.get("retry-after");
    if (retryAfter) headers["retry-after"] = retryAfter;
    return new Response(await upstream.text(), {
      status: upstream.status,
      headers: { "content-type": "application/json", ...headers },
    });
  }

  const body = await upstream.text();
  const fresh = new Response(body, {
    status: 200,
    headers: {
      "content-type": "application/json",
      "cache-control": `public, s-maxage=${KEEP_SECONDS}`,
      [FETCHED_AT]: String(deps.now()),
    },
  });
  await deps.cache.put(cacheKey, fresh.clone());
  return withHeaders(fresh, { "x-peek-cache": "miss", age: "0" });
}

async function handleRpc(request: Request, env: Env, deps: Deps): Promise<Response> {
  if (request.method !== "POST") return json(405, { error: "Use POST for JSON-RPC." });
  const text = await request.text();
  if (text.length > MAX_RPC_BODY_BYTES) return json(413, { error: "Request too large." });
  let payload: { method?: unknown };
  try {
    payload = JSON.parse(text);
  } catch {
    return json(400, { error: "Body is not JSON." });
  }
  if (typeof payload.method !== "string" || !ALLOWED_RPC_METHODS.has(payload.method)) {
    return json(403, { error: "Only read-only methods are allowed." });
  }
  try {
    const upstream = await fetchWithTimeout(
      deps,
      new Request(env.RPC_URL, { method: "POST", headers: { "content-type": "application/json" }, body: text }),
    );
    return new Response(await upstream.text(), {
      status: upstream.status,
      headers: { "content-type": "application/json" },
    });
  } catch {
    return json(504, { error: "Solana RPC did not answer in time." });
  }
}

function withHeaders(response: Response, extra: Record<string, string>): Response {
  const copy = new Response(response.body, response);
  for (const [name, value] of Object.entries(extra)) copy.headers.set(name, value);
  copy.headers.delete(FETCHED_AT);
  return copy;
}

export async function handle(request: Request, env: Env, deps: Deps): Promise<Response> {
  const url = new URL(request.url);
  if (url.pathname === "/rpc") return handleRpc(request, env, deps);
  if (request.method !== "GET") return json(405, { error: "Use GET." });
  return handleCoinGecko(url, env, deps);
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    // `caches.default` exists only on Cloudflare; tests call handle() with a fake.
    const cache = (globalThis as unknown as { caches: { default: CacheLike } }).caches.default;
    return handle(request, env, { fetch: (input, init) => fetch(input, init), cache, now: Date.now });
  },
};
