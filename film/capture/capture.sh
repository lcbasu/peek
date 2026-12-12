#!/bin/bash
# How the film's product frames were captured (12 Dec 2026), on the Pixel_9_API_36 emulator, debug APK, fixture Worker.
# Every product frame in the film is one of these screenshots; the film only moves the camera and draws touches.
# Tap coordinates are for the 1080 x 2424 Pixel 9 screen; check each step with a screenshot if the layout differs.
#   1. cd worker && npm run dev:fixtures         (sample tokens MOON, KITE, FROG from app/src/test/resources/fixtures)
#   2. emulator -avd Pixel_9_API_36, debug build of the app installed, Peek tile added in Quick Settings
#   3. ./film/capture/capture.sh                 (writes ../../shots/film/*.png; shots/ is gitignored)
set -e
cd "$(dirname "$0")"
A=${ADB:-~/Library/Android/sdk/platform-tools/adb}
OUT=../../shots/film; mkdir -p "$OUT"
shot() { "$A" exec-out screencap -p > "$OUT/$1.png"; }

# --- the sample group chat: capture/chat.html in Chrome (Chrome's first-run skipped with the debug command-line flag) ---
python3 -m http.server 8090 --bind 127.0.0.1 >/dev/null 2>&1 & SRV=$!
trap 'kill $SRV; "$A" shell rm -f /data/local/tmp/chrome-command-line; "$A" shell am clear-debug-app' EXIT

"$A" shell 'echo "_ --disable-fre --no-default-browser-check --no-first-run" > /data/local/tmp/chrome-command-line'
"$A" shell am set-debug-app --persistent com.android.chrome; "$A" shell am force-stop com.android.chrome
"$A" reverse tcp:8090 tcp:8090
"$A" shell am start -a android.intent.action.VIEW -d http://localhost:8090/chat.html com.android.chrome; sleep 10
shot c01-chat
"$A" shell input swipe 500 1345 500 1345 900; sleep 2; shot c02-select          # long-press the MOON address
"$A" shell input tap 870 1236; for i in 1 2 3 4 5 6; do shot c03-sheet-$i; done   # tap Peek in the text menu
sleep 4; shot c04-risky
"$A" shell input tap 471 2238; sleep 4; shot c05-why                            # Why
"$A" shell input keyevent BACK; sleep 1.5; "$A" shell input tap 970 2230; sleep 2  # back, close
"$A" shell input swipe 800 1990 800 1990 900; sleep 2; shot c06-select-kite     # long-press the KITE address
"$A" shell input tap 953 1850; for i in 1 2 3 4 5 6 7 8; do shot c07-load-$i; done
sleep 4; shot c08-safe

# --- Google Messages: an SMS with the FROG address, Copy, Quick Settings, the Peek tile ---
"$A" emu sms send 5550142 'new one: Fdzx2Y334eHhLeqTunsfi1h4sGGdhdjsQQnh4HDcdZsd'; sleep 3
"$A" shell am start -n com.google.android.apps.messaging/.ui.ConversationListActivity; sleep 4
echo "Open the 555-0142 conversation, then press Enter"; read
shot c09-msgs
"$A" shell input swipe 400 1850 400 1850 900; sleep 2; shot c10-msg-selected     # long-press the bubble
"$A" shell input tap 626 226; sleep 1.5; shot c11-copied                         # Copy
"$A" shell cmd statusbar expand-settings; sleep 2
"$A" shell input swipe 1000 1100 100 1100 800; sleep 1.5; "$A" shell input swipe 1000 1100 100 1100 800; sleep 1.5
shot c13-qs                                                                      # the page with the Peek tile
"$A" shell input tap 760 646; for i in 1 2 3 4 5 6; do shot c14-tile-$i; done; sleep 4; shot c15-tile-sheet

# --- the app's own Settings screen ---
"$A" shell input keyevent BACK; "$A" shell monkey -p io.github.lcbasu.peek 1; sleep 4
"$A" shell input tap 897 2283; sleep 2.5; shot c17-settings
# c18-welcome is shots/01-launch.png from the first-run capture.
echo done
