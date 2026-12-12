// Thumbnail from the risky-facts frame, with the headline: node thumbnail.mjs -> out/thumbnail-1920.png, out/thumbnail-youtube.jpg
import { chromium } from "playwright";
import { execFileSync } from "node:child_process";
import path from "node:path";
const dir = path.dirname(new URL(import.meta.url).pathname);
const b = await chromium.launch({ channel: "chrome", headless: true });
const p = await b.newPage({ viewport: { width: 1920, height: 1080 } });
await p.goto("file://" + path.join(dir, "film.html")); await p.evaluate(() => window.READY); await p.waitForTimeout(200);
await p.evaluate(() => {
  const T = window.TIMELINE.T; window.seek(T.risky.voice + 12);   // zoomed in on the sheet, a row lit
  for (const id of ["pm-b", "pm-pill"]) document.getElementById(id).style.opacity = 0;
  const h = document.createElement("div");
  h.innerHTML = '<div style="position:absolute;left:150px;top:200px;display:flex;align-items:center;gap:20px;font:400 70px/1 \'Instrument Serif\'"><svg width="72" height="72"><use href="#mark"/></svg>peek</div>' +
    '<div style="position:absolute;left:150px;top:330px;width:860px;font:400 108px/1.0 \'Instrument Serif\';letter-spacing:-0.015em">Check any token <mark>without leaving the chat.</mark></div>' +
    '<div style="position:absolute;left:150px;top:860px;font:500 30px Inter;color:#73776E">Android · read-only · Data by CoinGecko API · sample data</div>';
  document.getElementById("s-phone").appendChild(h);
});
await p.waitForTimeout(150); await p.screenshot({ path: path.join(dir, "out/thumbnail-1920.png") }); await b.close();
execFileSync("ffmpeg", ["-y", "-loglevel", "error", "-i", path.join(dir, "out/thumbnail-1920.png"), "-vf", "scale=1280:720:flags=lanczos", "-q:v", "2", path.join(dir, "out/thumbnail-youtube.jpg")]);
console.log("thumbnail done");
