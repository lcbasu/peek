"""Copies the emulator captures the film uses into assets/shots/ (gitignored).
Sources: ../shots/film/ (gitignored; made by capture.sh on the Pixel_9_API_36 emulator with the fixture Worker).
The chat shots are Chrome showing capture/chat.html, a sample group chat. Chrome's address bar (y 135-292)
is painted over with the bar's own colour so the chat reads as a chat; nothing else in any frame is changed.
    python3 prep_shots.py
"""
import os
from PIL import Image

SRC = os.path.join(os.path.dirname(__file__), "..", "shots", "film")
DST = os.path.join(os.path.dirname(__file__), "assets", "shots")
CHROME = ["c01-chat", "c02-select", "c03-sheet-6", "c04-risky", "c05-why", "c06-select-kite", "c07-load-3", "c08-safe"]
OTHER = ["c09-msgs", "c10-msg-selected", "c11-copied", "c13-qs", "c14-tile-1", "c14-tile-5", "c15-tile-sheet", "c17-settings", "c18-welcome"]
os.makedirs(DST, exist_ok=True)
for name in CHROME + OTHER:
    im = Image.open(os.path.join(SRC, name + ".png")).convert("RGB")
    if name in CHROME:
        im.paste(im.getpixel((3, 200)), (0, 135, im.width, 292))
    im.save(os.path.join(DST, name + ".png"), optimize=True)
    print(name, im.size)
