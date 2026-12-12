import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { type CacheLike, handle } from "../src/index.ts";
import { FIXTURE_ENV, RECORDED_AT_MS, RETRY_AFTER_SECONDS, SAMPLES, fixtureFetch, shiftTimes } from "../dev/fixtures.ts";

class MapCache implements CacheLike {
  store = new Map<string, Response>();
  async match(request: Request) {
    return this.store.get(request.url)?.clone();
  }
  async put(request: Request, response: Response) {
    this.store.set(request.url, response);
  }
}

const DAY = 86_400_000;

function worker(rateLimited = false, now = RECORDED_AT_MS) {
  const state = { rateLimited };
  const deps = { fetch: fixtureFetch(state, () => now), cache: new MapCache(), now: () => now };
  const call = (path: string, init?: RequestInit) => handle(new Request(`http://10.0.2.2:8787${path}`, init), FIXTURE_ENV, deps);
  return { state, call };
}

const tokens = "/onchain/networks/solana/tokens";
const rpc = (method: string, address: string) =>
  ({ method: "POST", body: JSON.stringify({ jsonrpc: "2.0", id: 1, method, params: [address] }) }) as RequestInit;

describe("fixture mode", () => {
  it("serves the risky and the safe token through the real handler", async () => {
    const { call } = worker();
    for (const token of [SAMPLES.MOON, SAMPLES.KITE]) {
      const info = await call(`${tokens}/${token}/info`);
      assert.equal(info.status, 200);
      assert.equal((await info.json()).data.attributes.address, token);
      const pools = await call(`${tokens}/${token}/pools?include=base_token,quote_token,dex`);
      assert.ok((await pools.json()).data.length > 0);
    }
  });

  it("serves the app's sample mint, so 'Try it on a sample address' shows a report", async () => {
    const { call } = worker();
    const info = await (await call(`${tokens}/${SAMPLES.SKR}/info`)).json();
    assert.equal(info.data.attributes.address, SAMPLES.SKR);
    assert.equal(info.data.attributes.symbol, "SKR");
    const pools = await (await call(`${tokens}/${SAMPLES.SKR}/pools`)).json();
    assert.ok(JSON.stringify(pools).includes(SAMPLES.SKR));
    assert.equal(pools.data[0].attributes.token_price_usd, "0.018");
    const mint = await (await call("/rpc", rpc("getAccountInfo", SAMPLES.SKR))).json();
    assert.equal(mint.result.value.data.parsed.type, "mint");
  });

  it("answers a brand-new mint with 404 info and no pools", async () => {
    const { call } = worker();
    assert.equal((await call(`${tokens}/${SAMPLES.TOO_NEW}/info`)).status, 404);
    assert.deepEqual((await (await call(`${tokens}/${SAMPLES.TOO_NEW}/pools`)).json()).data, []);
  });

  it("rate-limits one sample mint, or everything when switched on, keeping Retry-After", async () => {
    const one = await worker().call(`${tokens}/${SAMPLES.RATE_LIMITED}/info`);
    assert.equal(one.status, 429);
    assert.equal(one.headers.get("retry-after"), String(RETRY_AFTER_SECONDS));
    const all = await worker(true).call(`${tokens}/${SAMPLES.MOON}/info`);
    assert.equal(all.status, 429);
  });

  it("tells a wallet from a mint over /rpc", async () => {
    const { call } = worker();
    const wallet = await (await call("/rpc", rpc("getAccountInfo", SAMPLES.WALLET))).json();
    assert.equal(wallet.result.value.owner, "11111111111111111111111111111111");
    const mint = await (await call("/rpc", rpc("getAccountInfo", SAMPLES.MOON))).json();
    assert.equal(mint.result.value.data.parsed.type, "mint");
  });

  it("resolves a DexScreener pool link and a $ticker", async () => {
    const { call } = worker();
    assert.equal((await call(`/onchain/networks/solana/pools/${SAMPLES.FROG_POOL}?include=base_token`)).status, 200);
    const search = await (await call("/onchain/search/pools?query=MOON&network=solana")).json();
    assert.ok(search.data.length > 1);
  });

  it("shifts recorded times so the recording reads as taken now", () => {
    const body = '{"t":"2026-12-15T09:12:44Z","ohlcv_list":[[1797325200, 1.0]]}';
    const shifted = JSON.parse(shiftTimes(body, RECORDED_AT_MS - 3 * DAY));
    assert.equal(shifted.t, "2026-12-12T09:12:44Z");
    assert.equal(shifted.ohlcv_list[0][0], 1797325200 - 3 * 86_400);
    assert.equal(shiftTimes(body, RECORDED_AT_MS), body);
  });
});
