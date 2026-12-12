#!/bin/bash
# Full build: shots -> voice (cached) -> word times -> timeline -> picture -> score + effects -> mix -> captions -> thumbnail.
#   ./build.sh preview [workers]   1080p30 picture -> out/peek-demo-1080p.mp4
#   ./build.sh 4k [workers]        2160p60 picture -> out/peek-demo-4k.mp4 (+ a 1080p downscale)
# Voice key: read by tts11.py from ~/Developer/sundial-film/.env at runtime, never copied here.
set -e
cd "$(dirname "$0")"
PY=~/.demo-video-tts/.venv/bin/python
MODE=${1:-preview}; WK=${2:-4}
python3 prep_shots.py
$PY tts11.py
$PY whisper_check.py
mkdir -p out stills
node -e "
const { chromium } = require('playwright'); const fs = require('fs'); const path = require('path');
(async () => { const b = await chromium.launch({ channel: 'chrome', headless: true }); const p = await b.newPage({ viewport: { width: 1920, height: 1080 } });
await p.goto('file://' + path.resolve('film.html')); await p.evaluate(() => window.READY);
for (const [k, f] of [['TIMELINE','timeline'],['EVENTS','events'],['DIEGETIC','diegetic']]) fs.writeFileSync('out/'+f+'.json', JSON.stringify(await p.evaluate((k) => window[k], k), null, 1));
await b.close(); })();"
$PY audio.py
if [ "$MODE" = 4k ]; then
  node render4k.mjs $WK 2
  python3 mix.py out/video-4k.mp4 out/peek-demo-4k.mp4
  ffmpeg -y -loglevel error -i out/peek-demo-4k.mp4 -vf scale=1920:1080:flags=lanczos -c:v libx264 -pix_fmt yuv420p -crf 17 -preset slow -r 30 -c:a copy -movflags +faststart out/peek-demo-1080p.mp4
else
  node render4k.mjs $WK 1
  python3 mix.py out/video-1080p.mp4 out/peek-demo-1080p.mp4
fi
python3 srt.py
node thumbnail.mjs
echo BUILD-DONE
