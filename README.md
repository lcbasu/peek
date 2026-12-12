<p align="center">
  <b>peek</b><br>
  Check any Solana token without leaving the chat.
</p>

<p align="center">
  <a href="https://github.com/lcbasu/peek/actions/workflows/ci.yml"><img alt="ci" src="https://github.com/lcbasu/peek/actions/workflows/ci.yml/badge.svg"></a>
  <img alt="android" src="https://img.shields.io/badge/android-10%2B-3D4A00">
  <img alt="data" src="https://img.shields.io/badge/data-CoinGecko%20API-3D4A00">
  <img alt="wallet" src="https://img.shields.io/badge/wallet-SIWS%20sign--in%20only-3D4A00">
  <img alt="license" src="https://img.shields.io/badge/license-MIT%20%2F%20Apache--2.0-lightgrey">
</p>

---

A stranger in a Telegram group says a token will do a hundred x, and pastes
the address. Checking it properly means four apps: a block explorer to see if
the issuer can freeze or print more, a DEX chart for the pool, a holder tool
for who owns the supply, and a trade feed for who is selling. Copy, switch,
paste, read, four times. So nobody does, and they buy on the caller's word.

Peek moves the check to where the address already is. Long-press it in
Telegram, X, Discord or Chrome, tap **Peek** in the text menu, and a sheet
slides up over the chat with five plain facts from CoinGecko's onchain API:

> **Thin pool: $9.4k.** Selling $200 drops the price 8%.
> **The issuer can freeze your tokens.**
> **The issuer can print more.**
> **10 wallets hold 61%.** One holds 22%.
> **Sellers outnumber buyers 3 to 1 this hour.**

Peek doesn't say buy or sell. It says what's true, and shows the CoinGecko
field behind every sentence. It is read-only: the only thing you ever sign is
sign-in.

Everything here was built from 12 Dec 2026, during the hackathon.

**Download:** [Peek v1.0.1 APK](https://github.com/lcbasu/peek/releases/download/v1.0.1/peek-v1.0.1.apk)
from the [GitHub Release](https://github.com/lcbasu/peek/releases/tag/v1.0.1)
(Android 10+, [verify its SHA-256](#verify-the-apk) first).

<p align="center">
  <img alt="Peek's sheet over a chat: Wrapped Dog, 1 thing to know, thin pool" src="docs/sheet-risky-live.png" width="200">
  <img alt="Why: 24 h price, sell impact curve, who holds it, buys vs sells" src="docs/why-live.png" width="200">
  <img alt="Wrapped SOL: nothing unusual, deep pool" src="docs/sheet-safe-live.png" width="200">
  <img alt="Signed in with a wallet: three ways to Peek" src="docs/signed-in.png" width="200">
</p>

Live CoinGecko data through the deployed Worker, on the Pixel 9 emulator, 12 Dec
2026: a thin-pool token, its Why page, wrapped SOL, and setup after wallet
sign-in. The chat behind the sheet is a local sample page.

## Demo

<!-- Video link added at release: upload film/out/peek-demo-1080p.mp4 to the v1.0.0 GitHub Release (or YouTube) and point both links here at it. -->
<a href="https://github.com/lcbasu/peek/releases/latest"><img alt="Peek demo video (1 min 48 s)" src="docs/demo-thumbnail.jpg" width="640"></a>

A 108-second film: long-press an address in a chat, read the facts, tap Why,
compare a healthy token, sign in with a wallet (Solana Mobile's Fake Wallet on
the emulator), use the Quick Settings tile. **Video link added at release.** The
token screens are live CoinGecko data; frames from test fixtures are labelled
as samples. The film is code: [`film/`](film) rebuilds it from emulator captures.

## Install

1. On your phone (Android 10+), open the [latest Release](https://github.com/lcbasu/peek/releases/latest)
   and download `peek-vX.Y.Z.apk`.
2. Open the file. When Android asks, allow your browser to install unknown apps.
3. Open Peek. Sign-in is optional: on a Seeker, Seeker Connect opens the Seeker
   Wallet directly; elsewhere any [Mobile Wallet Adapter](https://docs.solanamobile.com)
   wallet works. Without it Peek still checks
   tokens; it just can't tell you what you hold.

Each Release is debug-signed with a key made fresh for that build, so to move
to a newer Release, uninstall the old one first.

### Verify the APK

Every Release lists the APK's SHA-256 in its notes and in `SHA256SUMS`. Check it
before installing:

```sh
sha256sum -c SHA256SUMS          # Linux; prints "peek-vX.Y.Z.apk: OK"
shasum -a 256 peek-vX.Y.Z.apk    # macOS; compare with SHA256SUMS
```

A mismatch means the file is not the one CI built: delete it. The
[release workflow](.github/workflows/release.yml) builds each APK from its tag
in public CI; the run's log shows the same hash.

## Three ways in

| Where you are | What you do | Android API |
|---|---|---|
| Any chat or feed | Select an address or `$ticker`, tap **Peek** | `ACTION_PROCESS_TEXT` |
| Chrome, DexScreener, pump.fun | Share the page to **Peek** | `ACTION_SEND` (text/plain) |
| Anywhere, address copied | Pull down Quick Settings, tap the **Peek** tile | `TileService`; the sheet reads the clipboard once it has focus |

Peek asks for one permission, internet. It has no accessibility service and
cannot read your screen or your chats: it only sees the text you send it.

## How CoinGecko API is used

Every fact on the sheet is a CoinGecko onchain (GeckoTerminal) field, read on demand
when you send Peek an address; nothing polls.

- **Endpoints:** token info, token pools, pool trades, hourly OHLCV, pool search
  and onchain token price (table below for which line uses which).
- **Analyst plan only:** `/onchain/networks/solana/tokens/{address}/top_holders`
  ("only available to Analyst, Lite, Pro, and Enterprise plan", CoinGecko docs),
  which tells pools and exchanges apart from people in the top 10. The rest also
  work on a Demo key.
- **No key in the APK:** the app calls a Cloudflare Worker ([`worker/`](worker))
  that adds the key (a Worker secret, `CG_API_KEY`) on the server, allows only
  these paths and caches each answer for 60 s. A release build has no key and
  refuses to build without `PEEK_WORKER_URL`; CI fails on any `CG-` key in code.
- **Attribution:** "Data by CoinGecko API" sits under every sheet, Why page and
  Home, and in the [landing page](landing/index.html) footer.

## What each line comes from

| Line on the sheet | CoinGecko endpoint | Field |
|---|---|---|
| Can freeze / can print more | `/onchain/networks/solana/tokens/{address}/info` | `freeze_authority`, `mint_authority`, `is_honeypot`, `gt_score` |
| Who holds it | same, plus `/tokens/{address}/top_holders` | `holders.distribution_percentage`, largest holder |
| Pool depth, age, buys vs sells | `/onchain/networks/solana/tokens/{address}/pools` | `reserve_in_usd`, `pool_created_at`, `transactions.h1` |
| Why: trades, price | `/pools/{pool}/trades`, `/pools/{pool}/ohlcv/hour` | `kind`, `volume_in_usd`, candles |
| `$ticker` and DexScreener links | `/onchain/search/pools` | `base_token`, `reserve_in_usd` |
| Home: what your tokens are worth | `/onchain/simple/networks/solana/token_price/{addresses}` | `token_prices` |

"Selling $200 drops the price 8%" is computed, not fetched: the deepest pool's
`reserve_in_usd` is split evenly per side and run through the constant-product
rule (x·y = k), fees excluded. Selling `x` dollars into a side of `R` dollars
leaves the price at `(R / (R + x))²` of today's and returns `R·x / (R + x)`.
That is how "worth $492 on paper" becomes "about $445 if you sold it all now".

| Flag | When it shows | Constant |
|---|---|---|
| Thin pool | the quoted sell moves the price 2% or more | `RiskAssessor.THIN_POOL_DROP` |
| Can freeze / can print | the authority is live (`yes`); unknown is flagged too, never assumed safe | `ReportMapper.authority` |
| Concentrated holders | top 10 wallets hold 40% or more (80%+ is red) | `CONCENTRATED_TOP10_PERCENT` |
| Heavy selling | more than 2 sells per buy in the last hour, with at least 10 trades | `SELL_PRESSURE_RATIO` |
| Honeypot | CoinGecko reports `is_honeypot: true` | `FactKind.HONEYPOT` |

## How Solana Mobile is used

Peek started from Solana Mobile's official Kotlin template (see
[Started from the official template](#started-from-the-official-template)) and
keeps its wallet layer, Seeker Connect over Mobile Wallet Adapter.

- **Sign In With Solana:** Seeker Connect `signIn` (MWA `authorize` with a SIWS
  payload) on mainnet, for `peek-sol.pages.dev`: statement, URI, version, chain,
  a fresh 16-letter nonce and the time. Peek accepts the answer only if the key
  is a Solana address, the reported address is that key, and the signed text is
  its message for that address and nonce. On a Seeker the Seeker Wallet opens
  directly; elsewhere any MWA wallet does.
- **Read-only:** Peek never calls `signTransactions` or
  `signAndSendTransactions`; there is no code path that could. The only thing a
  wallet ever signs is the sign-in message (for a wallet without SIWS, Seeker
  Connect asks it to sign that same text as a message).
- **Text menu:** `ACTION_PROCESS_TEXT` puts **Peek** in the selection menu of any
  app, so the check starts where the address is.
- **Share target:** `ACTION_SEND` (text/plain) takes DexScreener and pump.fun
  links from Chrome or any app.
- **Quick Settings tile:** a `TileService` checks the copied address from
  anywhere, without opening an app first.
- **Your position:** after sign-in, `getTokenAccountsByOwner` reads your
  balance so the sheet can say "You hold 1.2M MOON, about $445 if sold now",
  and Home rates every token you hold with the same checks.
- **Wallet or token?** `getAccountInfo` tells a person's wallet (owned by the
  System Program) from a mint, a token account, a program or a pool, so a
  pasted wallet address gets "That's a wallet, not a token" instead of an error.
- **Seeker Genesis Token:** a read-only check of your Token-2022 NFTs for the
  Genesis group adds a badge. Nothing is signed.

## When things go wrong

Every state has its own screen, not a spinner: a brand-new mint ("CoinGecko
hasn't seen a pool yet", with a 30 s countdown), a rate limit (the last answer,
marked with its age, and an automatic retry when `Retry-After` runs out), no
connection (the last check of that token from history), a ticker shared by
several tokens (a pick list, deepest pool first), and text with no address
(what to select instead). Network calls have timeouts and retry transient
failures with capped, jittered backoff; a 429 is never retried in a loop.

## Privacy

- The CoinGecko key lives only in a Cloudflare Worker (`worker/`). It is not in
  the APK and not in this repo. The Worker allows exactly the endpoints above
  and caches each answer for 60 s.
- History stays on the phone, in app-private storage. Nothing runs in the
  background and Peek never sends notifications.

## Run it yourself

Needs JDK 17+, the Android SDK (API 37) and Node 24 for the Worker.
[`.env.example`](.env.example) lists every variable the app build, the Worker and
CI read (`PEEK_WORKER_URL`, `PEEK_RPC_URL`, `CG_API_KEY`, `RPC_URL`, ...), with
placeholders only.

```sh
git clone https://github.com/lcbasu/peek && cd peek

# The Worker that holds the key (needs a Cloudflare account and a CoinGecko key).
cd worker && npm test && npx wrangler secret put CG_API_KEY && npx wrangler deploy && cd ..

# The app. Point it at your Worker, then build.
cp local.properties.example local.properties   # set peek.workerUrl
./gradlew assembleDebug                         # app/build/outputs/apk/debug/
```

For local development without a Worker, a debug build can call CoinGecko
directly with your own key: set `coingecko.demoKey` (or `coingecko.proKey`) in
`local.properties`. Release builds never embed a key and refuse to build
without `peek.workerUrl`.

### Without any key: fixture mode on an emulator

```sh
cd worker && npm run dev:fixtures      # the real Worker code on :8787, upstream answered from fixtures
# local.properties: peek.workerUrl=http://10.0.2.2:8787   (debug builds allow plain HTTP to it)
./gradlew installDebug
```

Open `http://10.0.2.2:8787/__fixtures/chat` in the emulator's browser for a chat
full of addresses to long-press, or `/__fixtures` for the list. Each sample hits
one state: MOON is risky, KITE (and the app's SKR sample) safe, `$MOON` a ticker
pick list, the DexScreener link FROG, `6oBo…Ajo5` a wallet, `5kL3…9Knq` too new,
`5qSL…fs2K` rate-limited. `curl -XPOST localhost:8787/__fixtures/rate-limit?on=1`
rate-limits everything (`on=0` to stop); recorded times shift to "now".

### Started from the official template

The project began from Solana Mobile's `kotlin-compose-minimal` template
(native Android: Kotlin, Jetpack Compose, Seeker Connect), generated with:

```sh
npx solana-mobile@0.7.0 create peek --template kotlin-compose-minimal --skip-git --skip-install
```

| | |
|---|---|
| CLI | `solana-mobile` 0.7.0 |
| Template | `kotlin-compose-minimal` 1.0.0, [solana-mobile/templates](https://github.com/solana-mobile/templates/tree/2818bb5fe76bdac628b325e3b2c6c457d7d3449e/mobile/kotlin-compose-minimal) at `2818bb5` |
| In history | root commit `dbcd840`, the template exactly as the CLI emits it, then merged into Peek |
| Kept | Gradle layout and version catalog, compileSdk 37, R8 release, `package.json` scripts, Seeker Connect for wallet sign-in |
| Replaced | the sample screen and theme (by Peek's app under `io.github.lcbasu.peek`), newer catalog pins |

Peek's first commits that morning were scaffolded by hand; the template came in
the same day as a merged root commit, so history is merged, not rewritten.

### Wallet sign-in on an emulator

Solana Mobile's open-source [fake wallet](https://github.com/solana-mobile/mobile-wallet-adapter/tree/main/android/fakewallet)
(Apache-2.0) answers Mobile Wallet Adapter requests with a throwaway key. Build
it into the gitignored `.fakewallet/`:

```sh
git clone --depth 1 https://github.com/solana-mobile/mobile-wallet-adapter .fakewallet/mobile-wallet-adapter
cd .fakewallet/mobile-wallet-adapter/android && ./gradlew :fakewallet:assembleDebug
adb install fakewallet/build/outputs/apk/v1/debug/fakewallet-v1-debug.apk
```

Then tap **Connect wallet** in Peek; with no certified Seeker Wallet installed,
Seeker Connect falls back to this MWA wallet. Each button on the wallet's screen hits one
state:

| Fake wallet button | What Peek shows |
|---|---|
| Sign in | "Signed in as …", setup |
| Decline, or Back | "Sign-in cancelled in your wallet." with Try again |
| Simulate internal error | "Sign-in didn't finish." with plain copy and Try again |
| Simulate sign in not supported | Seeker Connect falls back to authorize + sign message (the same SIWS text, never a transaction); Peek checks it the same way |

The wallet's "Verification failed" line is expected: it checks
`peek-sol.pages.dev/.well-known/assetlinks.json`, which needs the release
signing key's fingerprint.

## Development

```sh
./gradlew ktlintCheck detekt testDebugUnitTest   # lint and unit tests (fixtures only, no network)
cd worker && npm test                            # Worker tests (node:test, no dependencies)
```

| Path | What lives there |
|---|---|
| `app/.../core` | Base58, address validation, reading links, addresses and `$tickers` out of text |
| `app/.../net` | HTTP with timeouts, backoff and typed errors; the TTL cache |
| `app/.../data` | CoinGecko and Solana RPC clients |
| `app/.../domain` | Pool math, plain-language facts, formatting |
| `app/.../check` | One check end to end, with a single outcome per check |
| `app/.../ui` | The sheet, onboarding, Home, Check, History, Settings |
| `worker/` | The Cloudflare Worker that holds the key |
| `landing/` | The static page for peek-sol.pages.dev |

Tests read byte-exact fixtures shaped like CoinGecko's documented responses
(`app/src/test/resources/fixtures`). The tokens in them (MOON, KITE, FROG) are
samples, not real tokens.

## Credits

Data by [CoinGecko API](https://www.coingecko.com/en/api). Started from Solana
Mobile's [kotlin-compose-minimal template](https://github.com/solana-mobile/templates/tree/main/mobile/kotlin-compose-minimal);
wallet sign-in through [Seeker Connect](https://github.com/solana-mobile/seeker-connect)
over [Mobile Wallet Adapter](https://github.com/solana-mobile/mobile-wallet-adapter).
Fonts: Instrument Serif and Inter, both under the SIL Open Font License
(`licenses/`). Built for the Long Tail hackathon, Seeker track.

Peek shows facts, not advice. It never trades or moves funds.

## License

Dual-licensed under [MIT](LICENSE-MIT) or [Apache-2.0](LICENSE-APACHE), at your option.
