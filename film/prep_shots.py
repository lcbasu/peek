"""Copies the emulator captures the film uses into assets/shots/ (gitignored).
Sources (both gitignored): ../shots/film2/ for the live frames (capture/capture-live.sh: release build on the
Pixel_9_API_36 emulator against the deployed Worker, real CoinGecko data, 12 Dec 2026; plus the wallet sign-in frames)
and ../shots/film/ for the Quick Settings and Settings frames (capture.sh, fixture Worker, sample token FROG).
The chat shots are Chrome showing capture/chat.html, a sample group chat. Chrome's address bar (y 135-292)
is painted over with the bar's own colour so the chat reads as a chat; nothing else in any frame is changed.
    python3 prep_shots.py
"""
import os
from PIL import Image

SRC = os.path.join(os.path.dirname(__file__), "..", "shots", "film")
LIVE = os.path.join(os.path.dirname(__file__), "..", "shots", "film2")
DST = os.path.join(os.path.dirname(__file__), "assets", "shots")
CHROME = ["c01-chat", "c02-select", "c03-sheet-4", "c04-risky", "c05-why", "c06-select-kite", "c07-load-3", "c07-load-9", "c08-safe"]
WALLET = {"w03-welcome": "w03", "w05-wallet": "w05", "w06-signed-in": "w06"}
OTHER = ["c09-msgs", "c10-msg-selected", "c11-copied", "c13-qs", "c14-tile-1", "c14-tile-5", "c15-tile-sheet", "c17-settings"]
os.makedirs(DST, exist_ok=True)
for name in CHROME + list(WALLET) + OTHER:
    src = os.path.join(LIVE, name + ".png") if name in CHROME else os.path.join(LIVE, WALLET[name] + ".png") if name in WALLET else os.path.join(SRC, name + ".png")
    im = Image.open(src).convert("RGB")
    if name in CHROME:
        im.paste(im.getpixel((3, 200)), (0, 135, im.width, 292))
    im.save(os.path.join(DST, name + ".png"), optimize=True)
    print(name, im.size)
