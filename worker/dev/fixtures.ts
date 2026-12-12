// Fixture mode: runs the real Worker handler (allowlist, 60 s cache, 429 pass-through) with its
// upstream fetch answered from the app's recorded responses (app/src/test/resources/fixtures).
// No CoinGecko key, no network. For running the app end to end on an emulator; never deployed.

import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

export const FIXTURE_DIR = join(
  dirname(fileURLToPath(import.meta.url)),
  "../../app/src/test/resources/fixtures",
);

/** Sample addresses; the first five match app/src/test/.../testing/Fixtures.kt. */
export const SAMPLES = {
  MOON: "7xKpVktaS8Mrnxy3cSUydcMViYCkHjDS23pDZH9Rpump",
  KITE: "AbT9GUPfMcU3QdHUTWynZCa2Qn9zpMzHjoBdhm3ALxLz",
  FROG: "Fdzx2Y334eHhLeqTunsfi1h4sGGdhdjsQQnh4HDcdZsd",
  WALLET: "6oBoNwR8PYw3FekNrxYYKaGCjzBq2fFfcNxxD4cNAjo5",
  MOON_POOL: "6eB1XTGANeVyhRUbRgC6jcy34ujTGauuWNksbZSFzUu8",
  FROG_POOL: "7FW6F9MUmWnocAbMApHMTYNcFRTovwRFMFLuKxesuJCp",
  KITE_POOL: "Dvz9evHokb4ryuRLN8G7JZdjF2aTyYcJG8yXnagGGs7c",
  /** The app's "Try it on a sample address" mint (SetupScreen.SAMPLE_ADDRESS); served as KITE, renamed. */
  SKR: "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3",
  /** A mint CoinGecko has not indexed: info 404, no pools. */
  TOO_NEW: "5kL3ptEKFvzG59xerwKo2f3sF1UuchJAuY485Uhe9Knq",
  /** Every CoinGecko call for this mint answers 429. */
  RATE_LIMITED: "5qSLkTTLgqJhjrMiNMiVgrUdJmEiJdxHMYBqy83ofs2K",
} as const;

/** When the fixtures were recorded (2026-12-15T09:12:44Z, Fixtures.NOW_MILLIS). */
export const RECORDED_AT_MS = 1_797_325_964_000;
export const RETRY_AFTER_SECONDS = 30;

const ISO_TIME = /"(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d+)?Z)"/g;

export interface FixtureState {
  /** When true every CoinGecko call answers 429, as on a spent plan. */
  rateLimited: boolean;
}

function read(path: string): string {
  return readFileSync(join(FIXTURE_DIR, path), "utf8");
}

/**
 * Moves every timestamp in a recorded body by the same amount so the recording reads as if it
 * was taken at [nowMs]: pool ages, "this hour" trades and candles stay meaningful on any date.
 */
export function shiftTimes(body: string, nowMs: number): string {
  const shiftMs = nowMs - RECORDED_AT_MS;
  const shiftSeconds = Math.round(shiftMs / 1000);
  const shifted = body.replace(ISO_TIME, (_, iso: string) => {
    const moved = new Date(Date.parse(iso) + shiftMs).toISOString().replace(/\.\d{3}Z$/, "Z");
    return `"${moved}"`;
  });
  // OHLCV rows lead with unix seconds.
  return shifted.replace(/\[\s*(1[7-9]\d{8})\s*,/g, (_, seconds: string) => `[${Number(seconds) + shiftSeconds},`);
}

function respond(status: number, body: string, nowMs: number, headers: Record<string, string> = {}): Response {
  return new Response(shiftTimes(body, nowMs), {
    status,
    headers: { "content-type": "application/json", ...headers },
  });
}

const notFound = () => JSON.stringify({ status: { error_code: 404, error_message: "Not found" } });

/** A one-pool answer reshaped as a pool list, for tokens recorded only through their pool. */
function poolAsList(file: string): string {
  const one = JSON.parse(read(file));
  return JSON.stringify({ data: [one.data], included: one.included ?? [] });
}

/** The safe KITE recording under the sample mint's address and name (no SKR recording exists). */
function asSkr(body: string): string {
  return body
    .replaceAll(SAMPLES.KITE, SAMPLES.SKR)
    .replaceAll("KITE", "SKR")
    .replaceAll("Kite", "Seeker")
    .replaceAll('"0.8312"', '"0.018"'); // simple_price.json's SKR price, so Home and the sheet agree
}

function coinGecko(url: URL): [number, string] {
  const path = url.pathname.replace(/^.*?\/onchain\//, "/onchain/");
  if (path.includes(SAMPLES.SKR)) {
    const [status, body] = coinGecko(new URL(url.href.replaceAll(SAMPLES.SKR, SAMPLES.KITE)));
    return [status, asSkr(body)];
  }
  const token = path.match(/^\/onchain\/networks\/solana\/tokens\/([^/]+)\/(info|pools|top_holders)$/);
  if (token) {
    const [, address, what] = token;
    const files: Record<string, Record<string, string | (() => string)>> = {
      info: { [SAMPLES.MOON]: "token_info_moon.json", [SAMPLES.KITE]: "token_info_kite.json", [SAMPLES.FROG]: "token_info_sparse.json" },
      pools: {
        [SAMPLES.MOON]: "pools_moon.json",
        [SAMPLES.KITE]: "pools_kite.json",
        [SAMPLES.FROG]: () => poolAsList("coingecko/pool_frog.json"),
        [SAMPLES.TOO_NEW]: "pools_empty.json",
      },
      top_holders: { [SAMPLES.MOON]: "top_holders_moon.json" },
    };
    const hit = files[what][address];
    if (hit === undefined) return [404, notFound()];
    return [200, typeof hit === "function" ? hit() : read(`coingecko/${hit}`)];
  }
  const pool = path.match(/^\/onchain\/networks\/solana\/pools\/([^/]+)(\/trades|\/ohlcv\/hour)?$/);
  if (pool) {
    const [, address, sub] = pool;
    if (!sub && address === SAMPLES.FROG_POOL) return [200, read("coingecko/pool_frog.json")];
    if (sub === "/trades" && address === SAMPLES.MOON_POOL) return [200, read("coingecko/trades_moon.json")];
    if (sub === "/ohlcv/hour" && address === SAMPLES.MOON_POOL) return [200, read("coingecko/ohlcv_moon.json")];
    return [404, notFound()];
  }
  if (path === "/onchain/search/pools") {
    const query = (url.searchParams.get("query") ?? "").toLowerCase();
    if (query === "moon") return [200, read("coingecko/search_moon.json")];
    if (query === SAMPLES.FROG_POOL.toLowerCase() || query === SAMPLES.FROG.toLowerCase()) {
      return [200, read("coingecko/search_frog_folded.json")];
    }
    return [200, read("coingecko/pools_empty.json")];
  }
  if (path.startsWith("/onchain/simple/networks/solana/token_price/")) return [200, read("coingecko/simple_price.json")];
  return [404, notFound()];
}

const MINTS = new Set<string>([SAMPLES.SKR, SAMPLES.MOON, SAMPLES.KITE, SAMPLES.FROG, SAMPLES.TOO_NEW, SAMPLES.RATE_LIMITED]);
const POOLS = new Set<string>([SAMPLES.MOON_POOL, SAMPLES.FROG_POOL, SAMPLES.KITE_POOL]);

function rpc(body: string): string {
  const payload = JSON.parse(body) as { method: string; params?: unknown[] };
  const first = String(payload.params?.[0] ?? "");
  switch (payload.method) {
    case "getAccountInfo":
      if (first === SAMPLES.WALLET) return read("rpc/account_wallet.json");
      if (MINTS.has(first)) return read("rpc/account_mint.json");
      if (POOLS.has(first)) return read("rpc/account_pool.json");
      return read("rpc/account_missing.json");
    case "getBalance":
      return read("rpc/balance.json");
    case "getTokenAccountsByOwner":
      return body.includes("TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb")
        ? read("rpc/token_accounts_2022.json")
        : read("rpc/token_accounts_spl.json");
    case "getMultipleAccounts":
      return read("rpc/multiple_accounts_sgt.json");
    default:
      return read("rpc/rpc_error.json");
  }
}

/** The Worker's upstream fetch, answered from fixtures. CoinGecko and RPC are told apart by host. */
export function fixtureFetch(state: FixtureState, now: () => number) {
  return async (input: Request | string): Promise<Response> => {
    const request = typeof input === "string" ? new Request(input) : input;
    const url = new URL(request.url);
    if (url.hostname === "rpc.fixtures.invalid") return respond(200, rpc(await request.text()), now());
    const limited = state.rateLimited || url.pathname.includes(SAMPLES.RATE_LIMITED);
    if (limited) {
      return respond(429, read("coingecko/error_rate_limited.json"), now(), {
        "retry-after": String(RETRY_AFTER_SECONDS),
      });
    }
    const [status, body] = coinGecko(url);
    return respond(status, body, now());
  };
}

export const FIXTURE_ENV = {
  CG_API_KEY: "fixture-mode-no-key",
  CG_API_BASE: "https://cg.fixtures.invalid/api/v3",
  CG_KEY_HEADER: "x-cg-pro-api-key",
  RPC_URL: "https://rpc.fixtures.invalid/",
};
