// `npm run dev:fixtures`: the Worker on http://127.0.0.1:8787 in fixture mode (see fixtures.ts).
// The Android emulator reaches it at http://10.0.2.2:8787 (local.properties: peek.workerUrl).
//
//   GET  /__fixtures                 sample addresses and the current mode
//   POST /__fixtures/rate-limit?on=1 every CoinGecko call answers 429 (on=0 turns it off)

import { createServer } from "node:http";
import { type CacheLike, handle } from "../src/index.ts";
import { FIXTURE_ENV, type FixtureState, SAMPLES, fixtureFetch } from "./fixtures.ts";

class MapCache implements CacheLike {
  store = new Map<string, Response>();
  async match(request: Request) {
    return this.store.get(request.url)?.clone();
  }
  async put(request: Request, response: Response) {
    this.store.set(request.url, response);
  }
}

const port = Number(process.env.PORT ?? 8787);
const host = process.env.HOST ?? "127.0.0.1";
const state: FixtureState = { rateLimited: false };
const cache = new MapCache();
const deps = { fetch: fixtureFetch(state, Date.now), cache, now: Date.now };

/** A chat-like page to long-press addresses in, in the emulator's browser. */
function chatPage(): Response {
  const lines: Array<[string, string]> = [
    ["caller", `next 100x, get in early ${SAMPLES.MOON}`],
    ["sam", `boring but solid: ${SAMPLES.KITE}`],
    ["caller", "$MOON is sending"],
    ["alex", `send it here ${SAMPLES.WALLET}`],
    ["dev", `stealth launch, just minted ${SAMPLES.TOO_NEW}`],
    ["bot", `hot right now ${SAMPLES.RATE_LIMITED}`],
    ["sam", `chart: https://dexscreener.com/solana/${SAMPLES.FROG_POOL.toLowerCase()}`],
  ];
  const rows = lines
    .map(([who, text]) => `<div class="m"><b>${who}</b><p>${text}</p></div>`)
    .join("");
  const html = `<!doctype html><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Alpha calls</title><style>body{font:16px/1.45 sans-serif;margin:0;background:#e9eef3}
h1{font-size:18px;margin:0;padding:14px 16px;background:#2f6ea5;color:#fff}.m{background:#fff;margin:10px;
padding:8px 12px;border-radius:14px 14px 14px 4px;word-break:break-all}.m b{color:#2f6ea5;font-size:13px}
.m p{margin:2px 0 0}</style><h1>Alpha calls</h1>${rows}`;
  return new Response(html, { headers: { "content-type": "text/html; charset=utf-8" } });
}

function control(url: URL, method: string): Response | null {
  if (url.pathname === "/__fixtures") return Response.json({ mode: state, samples: SAMPLES });
  if (url.pathname === "/__fixtures/chat") return chatPage();
  if (url.pathname === "/__fixtures/rate-limit" && method === "POST") {
    state.rateLimited = url.searchParams.get("on") !== "0";
    cache.store.clear(); // so the next call reaches the (now limited) upstream
    return Response.json({ mode: state });
  }
  return null;
}

createServer(async (req, res) => {
  const url = new URL(req.url ?? "/", `http://${req.headers.host ?? "localhost"}`);
  const chunks: Buffer[] = [];
  for await (const chunk of req) chunks.push(chunk as Buffer);
  const body = chunks.length ? Buffer.concat(chunks) : undefined;
  const response =
    control(url, req.method ?? "GET") ??
    (await handle(new Request(url, { method: req.method, body, headers: { "content-type": String(req.headers["content-type"] ?? "application/json") } }), FIXTURE_ENV, deps));
  res.writeHead(response.status, Object.fromEntries(response.headers));
  res.end(Buffer.from(await response.arrayBuffer()));
  console.log(`${req.method} ${url.pathname}${url.search} -> ${response.status} ${response.headers.get("x-peek-cache") ?? ""}`);
}).listen(port, host, () => {
  console.log(`Peek Worker (fixture mode) on http://${host}:${port}; emulator: http://10.0.2.2:${port}`);
});
