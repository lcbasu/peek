import assert from "node:assert/strict";
import { describe, it } from "node:test";
import {
  type CacheLike,
  type Deps,
  type Env,
  FRESH_SECONDS,
  handle,
  isAllowedPath,
  upstreamUrl,
} from "../src/index.ts";

const MOON = "7xKpVktaS8Mrnxy3cSUydcMViYCkHjDS23pDZH9Rpump";
const POOL = "6eB1XTGANeVyhRUbRgC6jcy34ujTGauuWNksbZSFzUu8";
const env: Env = {
  CG_API_KEY: "test-key",
  CG_API_BASE: "https://pro-api.coingecko.com/api/v3",
  CG_KEY_HEADER: "x-cg-pro-api-key",
  RPC_URL: "https://rpc.invalid/",
};

class MapCache implements CacheLike {
  store = new Map<string, Response>();
  async match(request: Request) {
    return this.store.get(request.url)?.clone();
  }
  async put(request: Request, response: Response) {
    this.store.set(request.url, response);
  }
}

function harness(responses: Array<() => Response>) {
  const seen: Request[] = [];
  let clock = 1_000_000;
  const deps: Deps = {
    cache: new MapCache(),
    now: () => clock,
    fetch: async (input) => {
      seen.push(input as Request);
      const next = responses.shift();
      if (!next) throw new Error("unexpected upstream call");
      return next();
    },
  };
  return { deps, seen, advance: (ms: number) => (clock += ms) };
}

const get = (path: string) => new Request(`https://peek-worker.test${path}`);

describe("path allowlist", () => {
  it("allows exactly the endpoints the app calls", () => {
    assert.ok(isAllowedPath(`/onchain/networks/solana/tokens/${MOON}/info`));
    assert.ok(isAllowedPath(`/onchain/networks/solana/tokens/${MOON}/pools`));
    assert.ok(isAllowedPath(`/onchain/networks/solana/tokens/${MOON}/top_holders`));
    assert.ok(isAllowedPath(`/onchain/networks/solana/pools/${POOL}`));
    assert.ok(isAllowedPath(`/onchain/networks/solana/pools/${POOL}/trades`));
    assert.ok(isAllowedPath(`/onchain/networks/solana/pools/${POOL}/ohlcv/hour`));
    assert.ok(isAllowedPath("/onchain/search/pools"));
    assert.ok(isAllowedPath(`/onchain/simple/networks/solana/token_price/${MOON},${POOL}`));
  });

  it("refuses everything else", () => {
    assert.ok(!isAllowedPath("/coins/markets"));
    assert.ok(!isAllowedPath(`/onchain/networks/eth/tokens/${MOON}/info`));
    assert.ok(!isAllowedPath(`/onchain/networks/solana/tokens/${MOON}/info/../../key`));
    assert.ok(!isAllowedPath("/key"));
  });
});

describe("upstream url", () => {
  it("keeps the query, drops key parameters, sorts for a stable cache key", () => {
    const url = new URL(`https://w.test/onchain/search/pools?query=MOON&x_cg_pro_api_key=evil&network=solana`);
    assert.equal(
      upstreamUrl(url, env.CG_API_BASE),
      "https://pro-api.coingecko.com/api/v3/onchain/search/pools?network=solana&query=MOON",
    );
  });
});

describe("coingecko proxy", () => {
  it("adds the key upstream and never returns it", async () => {
    const h = harness([() => new Response('{"data":{}}', { status: 200 })]);
    const response = await handle(get(`/onchain/networks/solana/tokens/${MOON}/info`), env, h.deps);
    assert.equal(response.status, 200);
    assert.equal(h.seen[0].headers.get("x-cg-pro-api-key"), "test-key");
    assert.equal(response.headers.get("x-cg-pro-api-key"), null);
    assert.ok(!(await response.text()).includes("test-key"));
  });

  it("serves a token from cache within a minute, then refetches", async () => {
    const h = harness([
      () => new Response('{"n":1}', { status: 200 }),
      () => new Response('{"n":2}', { status: 200 }),
    ]);
    const path = `/onchain/networks/solana/tokens/${MOON}/pools`;
    assert.equal(await (await handle(get(path), env, h.deps)).text(), '{"n":1}');
    h.advance(30_000);
    const hit = await handle(get(path), env, h.deps);
    assert.equal(hit.headers.get("x-peek-cache"), "hit");
    assert.equal(await hit.text(), '{"n":1}');
    h.advance(FRESH_SECONDS * 1000);
    assert.equal(await (await handle(get(path), env, h.deps)).text(), '{"n":2}');
    assert.equal(h.seen.length, 2);
  });

  it("passes 429 through with its Retry-After", async () => {
    const h = harness([() => new Response("{}", { status: 429, headers: { "retry-after": "19" } })]);
    const response = await handle(get(`/onchain/networks/solana/tokens/${MOON}/info`), env, h.deps);
    assert.equal(response.status, 429);
    assert.equal(response.headers.get("retry-after"), "19");
  });

  it("refuses unknown paths without calling upstream", async () => {
    const h = harness([]);
    const response = await handle(get("/coins/list"), env, h.deps);
    assert.equal(response.status, 404);
    assert.equal(h.seen.length, 0);
  });

  it("says when the key is missing", async () => {
    const h = harness([]);
    const response = await handle(get(`/onchain/networks/solana/tokens/${MOON}/info`), { ...env, CG_API_KEY: "" }, h.deps);
    assert.equal(response.status, 500);
  });

  it("maps an upstream timeout to 504", async () => {
    const h = harness([
      () => {
        throw new DOMException("timed out", "TimeoutError");
      },
    ]);
    const response = await handle(get(`/onchain/networks/solana/tokens/${MOON}/info`), env, h.deps);
    assert.equal(response.status, 504);
  });
});

describe("rpc proxy", () => {
  const rpc = (method: string) =>
    new Request("https://peek-worker.test/rpc", {
      method: "POST",
      body: JSON.stringify({ jsonrpc: "2.0", id: 1, method, params: [] }),
    });

  it("forwards read-only methods", async () => {
    const h = harness([() => new Response('{"result":1}', { status: 200 })]);
    const response = await handle(rpc("getAccountInfo"), env, h.deps);
    assert.equal(response.status, 200);
    assert.equal(h.seen[0].url, env.RPC_URL);
  });

  it("refuses anything that could send or sign", async () => {
    for (const method of ["sendTransaction", "simulateTransaction", "requestAirdrop"]) {
      const h = harness([]);
      const response = await handle(rpc(method), env, h.deps);
      assert.equal(response.status, 403, method);
      assert.equal(h.seen.length, 0);
    }
  });

  it("refuses GET, bad JSON and oversized bodies", async () => {
    const h = harness([]);
    assert.equal((await handle(new Request("https://w.test/rpc"), env, h.deps)).status, 405);
    const bad = new Request("https://w.test/rpc", { method: "POST", body: "{nope" });
    assert.equal((await handle(bad, env, h.deps)).status, 400);
    const big = new Request("https://w.test/rpc", { method: "POST", body: "x".repeat(9000) });
    assert.equal((await handle(big, env, h.deps)).status, 413);
  });
});
