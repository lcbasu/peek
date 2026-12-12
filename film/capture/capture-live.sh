#!/bin/bash
# Live re-capture (12 Dec 2026): release build of dev d2c1374 (holder fix) built with PEEK_WORKER_URL set to the
# deployed Worker, so every number is real CoinGecko data. Tokens: WDOG (2j4a...r2nQ) and wrapped SOL.
# Same steps as capture.sh's Chrome part, on chat-live.html (real token addresses). Writes ../../shots/film2/.
# The wallet frames (w03 welcome, w05 Fake Wallet sheet, w06 signed in) were taken by hand: pm clear, launch,
# tap Connect wallet (540,2002), tap SIGN IN in Solana Mobile's fake wallet (152,1514).
set -e
cd "$(dirname "$0")"
A=${ADB:-~/Library/Android/sdk/platform-tools/adb}
OUT=../../shots/film2; mkdir -p "$OUT"
shot() { "$A" exec-out screencap -p > "$OUT/$1.png"; }
python3 -m http.server 8090 --bind 127.0.0.1 >/dev/null 2>&1 & SRV=$!
trap 'kill $SRV; "$A" shell rm -f /data/local/tmp/chrome-command-line; "$A" shell am clear-debug-app' EXIT
"$A" shell 'echo "_ --disable-fre --no-default-browser-check --no-first-run" > /data/local/tmp/chrome-command-line'
"$A" shell am set-debug-app --persistent com.android.chrome; "$A" shell am force-stop com.android.chrome
"$A" reverse tcp:8090 tcp:8090
"$A" shell am start -a android.intent.action.VIEW -d http://localhost:8090/chat-live.html com.android.chrome; sleep 10
shot c01-chat
"$A" shell input swipe 500 1345 500 1345 900; sleep 2; shot c02-select
"$A" shell input tap 870 1236; for i in 1 2 3 4 5 6 7 8 9 10; do shot c03-sheet-$i; done
sleep 4; shot c04-risky
"$A" shell input tap 471 2238; sleep 4; shot c05-why
"$A" shell input keyevent BACK; sleep 1.5; "$A" shell input tap 970 2230; sleep 2
"$A" shell input swipe 800 1990 800 1990 900; sleep 2; shot c06-select-kite
"$A" shell input tap 953 1850; for i in 1 2 3 4 5 6 7 8 9 10; do shot c07-load-$i; done
sleep 4; shot c08-safe
