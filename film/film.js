// Peek film. Every frame is a pure function of t (seconds): window.seek(t) sets the whole stage.
// Product frames are exact emulator captures (assets/shots, see capture.sh); only the camera, touches and highlights move.
// Beats are timed from the measured voice (vo/durations.js) and its word times (vo/words.js).
// window.TIMELINE and window.EVENTS (sound cues) drive audio.py and mix.py.
(function () {
  const $ = (id) => document.getElementById(id);
  const clamp = (x, a = 0, b = 1) => Math.max(a, Math.min(b, x));
  const ease = (x) => { x = clamp(x); return x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2; };
  const out = (x) => 1 - Math.pow(1 - clamp(x), 3);
  const seg = (u, a, b) => ease((u - a) / (b - a));
  const segO = (u, a, b) => out((u - a) / (b - a));
  const lerp = (a, b, p) => a + (b - a) * p;
  const css = (el, o) => { for (const k in o) el.style[k] = o[k]; };
  const spr = (x) => (x <= 0 ? 0 : x >= 1.2 ? 1 : 1 - Math.exp(-6.5 * x) * Math.cos(11 * x));
  const show = (el, p, dy = 18) => css(el, { opacity: p, transform: `translateY(${(1 - p) * dy}px)` });
  const pop = (el, u, a, dur = 0.6, from = 0.72) => { const p = spr((u - a) / dur); css(el, { opacity: clamp((u - a) / 0.15), transform: `scale(${from + (1 - from) * p})` }); };
  // piecewise keyframes: kf(t, [[t0, v0], [t1, v1], ...]) eased between keys
  const kf = (t, keys) => { if (t <= keys[0][0]) return keys[0][1]; for (let i = 0; i < keys.length - 1; i++) { const [a, va] = keys[i], [b, vb] = keys[i + 1]; if (t < b) return lerp(va, vb, ease((t - a) / (b - a))); } return keys[keys.length - 1][1]; };

  // ---------- timeline ----------
  const W = window.WORDS, D = window.DUR;
  const ORDER = ["hook", "problem", "brand", "wallet", "press", "risky", "why", "safe", "tile", "trust", "close"];
  const GAP = 0.7, LEAD = 0.35;
  const TAIL = { hook: 0.6, problem: 1.4, brand: 0.6, wallet: 2.2, press: 1.5, risky: 0.6, why: 0.5, safe: 1.6, tile: 2.6, trust: 0.9, close: 3.6 };
  const HEAD = { wallet: 0.3, press: 0.4, safe: 1.6, tile: 0.2 };  // silent lead-in before the line, for the action to start
  const T = {}; let acc = 0.3;
  for (const id of ORDER) { const h = HEAD[id] || 0, len = h + D[id] + GAP + (TAIL[id] || 0); T[id] = { start: acc, voice: acc + LEAD + h, len }; acc += len; }
  const TOTAL = +acc.toFixed(3);
  const EVENTS = [];
  const ev = (t, type, o = {}) => EVENTS.push({ t: +t.toFixed(3), type, ...o });
  // absolute time of word k of line id (its end with end = true); negative k counts from the end
  const w = (id, k, end = false) => { const ws = W[id]; const x = ws[k < 0 ? ws.length + k : k]; return T[id].voice + (end ? x[2] : x[1]); };

  window.TIMELINE = { order: ORDER, beats: ORDER, T, total: TOTAL, duck: [] };
  window.EVENTS = EVENTS; window.DIEGETIC = [];

  const FADE = 0.55;
  const WIN = {
    "s-hook": [-1, T.problem.start + FADE + 0.05], "s-problem": [T.problem.start, T.brand.start + FADE + 0.05],
    "s-brand": [T.brand.start, T.wallet.start + FADE + 0.05], "s-wallet": [T.wallet.start, T.press.start + FADE + 0.05], "s-phone": [T.press.start, T.safe.start + FADE + 0.05],
    "s-safe": [T.safe.start, T.tile.start + FADE + 0.05], "s-tile": [T.tile.start, T.trust.start + FADE + 0.05],
    "s-trust": [T.trust.start, T.close.start + FADE + 0.05], "s-close": [T.close.start, TOTAL + 2],
  };
  for (const id in WIN) if (id !== "s-hook") ev(WIN[id][0] - 0.05, "whoosh", { v: 0.4 });

  // ---------- phones ----------
  // A phone shows 1080 x 2424 captures. set() sets each layer's opacity; crop layers (data-crops "name:y") hold the part of
  // a capture below y (a bottom sheet) and slide up from the bottom edge; touch/ring/highlight live in screen pixels.
  function Phone(id, H, left, top) {
    const el = $(id), s = (H - 22) / 2424, vw = Math.round(1080 * s), vh = H - 22;
    css(el, { left: left + "px", top: top + "px", width: vw + 22 + "px", height: H + "px" });
    const shots = (el.dataset.shots || "").split(" ").filter(Boolean), crops = (el.dataset.crops || "").split(" ").filter(Boolean);
    let html = `<div class="vp" style="width:${vw}px;height:${vh}px"><div class="scr" style="transform:scale(${s})">`;
    for (const n of shots) html += `<img data-k="${n}" src="assets/shots/${n}.png">`;
    for (const c of crops) { const [n, y] = c.split(":"); html += `<div class="crop" data-k="${n}" data-y="${y}" style="top:${y}px;height:${2424 - y}px"><img src="assets/shots/${n}.png" style="top:${-y}px"></div>`; }
    html += `<div class="rowhl"></div><div class="ring"></div><div class="touch"></div></div></div>`;
    el.innerHTML = html;
    const L = {}; el.querySelectorAll("[data-k]").forEach((x) => (L[x.dataset.k] = x));
    const touch = el.querySelector(".touch"), ring = el.querySelector(".ring"), hl = el.querySelector(".rowhl");
    const P = {
      el, s, w: vw + 22, h: H, cx: left + (vw + 22) / 2, cy: top + H / 2,
      set(map) { for (const k in L) { const o = map[k] || 0; L[k].style.opacity = o; } },
      slide(k, p) { const c = L[k], y = +c.dataset.y; c.style.transform = `translateY(${(1 - p) * (2424 - y + 40)}px)`; },
      // a finger: vis 0..1, hold 0..1 grows the long-press ring, tap (seconds since a tap) draws a ripple
      touch(x, y, vis, hold = 0, tap = null) {
        css(touch, { left: x + "px", top: y + "px", opacity: vis * 0.95, transform: `scale(${tap != null && tap < 0.15 ? 0.82 : 1})` });
        const r = tap != null && tap >= 0 && tap < 0.6 ? tap / 0.6 : null;
        if (r != null) css(ring, { left: x + "px", top: y + "px", opacity: (1 - r) * vis, transform: `scale(${1 + r * 1.4})` });
        else css(ring, { left: x + "px", top: y + "px", opacity: hold > 0 && hold < 1 ? vis * 0.9 : 0, transform: `scale(${1 + hold * 0.9})` });
      },
      hl(y0, y1, o) { css(hl, { top: y0 + "px", height: y1 - y0 + "px", opacity: o }); },
    };
    return P;
  }
  // simple camera: translate + scale with an origin at a screen point; the focus lands on (tx, ty)
  function cam(P, z, fy, tx, ty) {
    const ox = P.w / 2, oy = 11 + fy * P.s;             // origin inside the phone box
    const left = parseFloat(P.el.style.left), top = parseFloat(P.el.style.top);
    const dx = tx - (left + ox), dy = ty - (top + oy);
    css(P.el, { transformOrigin: `${ox}px ${oy}px`, transform: `translate(${dx}px, ${dy}px) scale(${z})` });
  }

  const PH = {
    hook: Phone("ph-hook", 960, 960 - 220, 60),
    main: Phone("ph-main", 960, 1240, 60),
    wallet: Phone("ph-wallet", 960, 1240, 60),
    moon: Phone("ph-moon", 780, 438, 185),
    kite: Phone("ph-kite", 780, 1098, 185),
    tile: Phone("ph-tile", 960, 380, 60),
    trust: Phone("ph-trust", 960, 260, 60),
  };
  // the kite phone starts on the plain chat
  { const img = document.createElement("img"); img.src = "assets/shots/c01-chat.png"; img.dataset.k = "c01-chat"; PH.kite.el.querySelector(".scr").prepend(img); }
  const KL = {}; PH.kite.el.querySelectorAll("[data-k]").forEach((x) => (KL[x.dataset.k] = x));
  PH.kite.set = (map) => { for (const k in KL) { const o = map[k] || 0; KL[k].style.opacity = o; } };

  // ======================= scenes =======================
  // 1 · hook: the chat, the camera leans in on the CA message
  const HK = { zoom: w("hook", 6), hl: w("hook", 13) };
  ev(HK.hl, "pop", { v: 0.5 });
  function hook(t) {
    const u = t - T.hook.start, P = PH.hook;
    P.set({ "c01-chat": 1 });
    const z = kf(t, [[0, 1], [HK.zoom, 1], [HK.zoom + 2.2, 1.55]]), fy = kf(t, [[0, 1212], [HK.zoom, 1212], [HK.zoom + 2.2, 1370]]);
    cam(P, z, fy, P.cx, lerp(60 + 11 + 1212 * P.s, 560, seg(t, HK.zoom, HK.zoom + 2.2)));
    P.hl(1250, 1488, seg(t, HK.hl - 0.1, HK.hl + 0.3));
    show($("hk-pill"), seg(u, 0.6, 1.2), 10);
  }

  // 2 · problem: 700 dots, 10 stay lit (97,000 of 7 million, each dot 10,000 tokens)
  const grid = $("pb-grid"); grid.innerHTML = Array.from({ length: 700 }, () => "<i></i>").join("");
  const DOTS = [...grid.children];
  const LIT = new Set([33, 81, 140, 177, 262, 309, 371, 455, 512, 618]);
  const PB = { fade: w("problem", 12), num: w("problem", 14), src: w("problem", 22) };
  ev(PB.fade, "thud", { v: 0.6 }); ev(PB.num, "pop", { v: 0.5 });
  function problem(t) {
    const u = t - T.problem.start;
    const f = seg(t, PB.fade - 0.2, PB.fade + 1.4);
    DOTS.forEach((d, i) => {
      const a = seg(u, 0.1 + (i % 50) * 0.012, 0.5 + (i % 50) * 0.012);
      const lit = LIT.has(i);
      d.style.opacity = a * (lit ? 1 : 1 - 0.85 * f);
      d.style.background = lit ? (f > 0.05 ? "#3D4A00" : "#121411") : "#121411";
      d.style.boxShadow = lit && f > 0.05 ? `0 0 0 ${6 * f}px #DCEF5E` : "none";
    });
    show($("pb-num"), seg(t, PB.num - 0.2, PB.num + 0.5), 24);
    show($("pb-src"), seg(t, PB.num + 0.4, PB.num + 1.0), 10);
  }

  // 3 · brand
  const BR = { hl: w("brand", 6) };
  ev(T.brand.start + 0.15, "chime");
  function brand(t) {
    const u = t - T.brand.start;
    pop($("br-mark"), u, 0.1, 0.8, 0.5);
    const m = segO(u, 0.35, 1.0); css($("br-wm"), { opacity: m, transform: `translateX(${(1 - m) * -40}px)` });
    show($("br-tag"), seg(t, w("brand", 2) - 0.2, w("brand", 2) + 0.4), 16);
    $("br-hl").style.setProperty("--hl", `${100 * seg(t, BR.hl - 0.05, BR.hl + 0.7)}%`);
  }

  // 3b · wallet sign-in: Connect wallet -> the Fake Wallet's sheet -> SIGN IN -> signed in (frames w03, w05, w06)
  const WL = { tap1: w("wallet", 6) + 0.1, sheet: 0, hd: w("wallet", 9) - 0.1, pay: w("wallet", 17) - 0.1, tap2: w("wallet", -1, true) + 0.25 };
  WL.sheet = WL.tap1 + 0.45; WL.done = WL.tap2 + 0.6;
  ev(WL.tap1, "click"); ev(WL.sheet, "flip"); ev(WL.tap2, "click"); ev(WL.done, "verdict");
  function wallet(t) {
    const u = t - T.wallet.start, P = PH.wallet;
    const a = seg(t, WL.sheet, WL.sheet + 0.3), b = seg(t, WL.done, WL.done + 0.3);
    P.set({ "w03-welcome": 1 - a, "w05-wallet": a * (1 - b), "w06-signed-in": b });
    if (t < WL.tap1 + 0.7) P.touch(540, 2002, seg(t, WL.tap1 - 0.5, WL.tap1 - 0.25) * (1 - seg(t, WL.tap1 + 0.3, WL.tap1 + 0.7)), 0, t >= WL.tap1 ? t - WL.tap1 : null);
    else if (t > WL.tap2 - 0.6 && t < WL.tap2 + 0.8) P.touch(152, 1514, seg(t, WL.tap2 - 0.6, WL.tap2 - 0.35) * (1 - seg(t, WL.tap2 + 0.4, WL.tap2 + 0.8)), 0, t >= WL.tap2 ? t - WL.tap2 : null);
    else P.touch(0, 0, 0);
    // highlight: the wallet's own header, then the sign-in text Peek sent, then "Signed in as"
    if (t < WL.pay - 0.1) P.hl(300, 530, seg(t, WL.hd - 0.1, WL.hd + 0.3));
    else if (t < WL.done) P.hl(985, 1140, seg(t, WL.pay - 0.1, WL.pay + 0.3) * (1 - seg(t, WL.tap2 - 0.5, WL.tap2 - 0.2)));
    else P.hl(195, 285, seg(t, WL.done + 0.2, WL.done + 0.5));
    css(P.el, { opacity: segO(u, 0, 0.5) });
    show($("wl-txt"), seg(u, 0.2, 0.8), 18); show($("wl-pill"), seg(u, 0.8, 1.3), 10);
    [...$("wl-steps").children].forEach((li, i) => li.classList.toggle("on", t >= [WL.tap1, WL.sheet + 0.2, WL.done][i]));
  }

  // 4 · press · risky · why --------------------------------
  const PR = { lp: w("press", 0) - 0.1, menu: w("press", 0) + 0.75, tap: w("press", -1) + 0.05 };
  // the live check took 1.0 s (the sheet's own timer): the loading sheet stays up that long
  PR.scrim = PR.tap + 0.18; PR.sheet = PR.tap + 1.0;
  const RK = { zoom: T.risky.voice - 0.1, rows: [w("risky", 13), w("risky", 25), w("risky", 27), w("risky", 29), w("risky", 35)], end: w("risky", -1, true) };
  const ROWS = [[1120, 1315], [1315, 1463], [1463, 1611], [1611, 1854], [1854, 2023]];
  const WY = { tap: T.why.voice + 0.05, items: [w("why", 6), w("why", 8), w("why", 13), w("why", 17)] };
  const WHY_CARDS = [[715, 1080], [1108, 1507], [1536, 1868], [1896, 2235]];
  ev(PR.lp, "tick"); ev(PR.menu, "pop", { v: 0.45 }); ev(PR.tap, "click"); ev(PR.scrim, "flip"); ev(PR.sheet + 0.3, "verdict");
  RK.rows.forEach((x, i) => ev(x, "pop", { v: 0.45, k: i }));
  ev(WY.tap, "click"); ev(WY.tap + 0.2, "flip"); WY.items.forEach((x, i) => ev(x, "check", { k: i }));
  function phone(t) {
    const P = PH.main, u = t - T.press.start;
    // screens
    const why = seg(t, WY.tap + 0.15, WY.tap + 0.5);
    const ld = seg(t, PR.scrim, PR.scrim + 0.25), rs = seg(t, PR.sheet, PR.sheet + 0.25);
    P.set({ "c01-chat": t < PR.menu ? 1 : 0, "c02-select": t >= PR.menu && t < PR.scrim + 0.25 ? 1 : 0, "c03-sheet-4": ld * (1 - rs), "c04-risky": rs * (1 - why), "c05-why": why });
    // finger: long-press the address, then tap Peek, then Why
    if (t < PR.tap + 0.7) {
      const onMenu = t > PR.menu + 0.25;
      const x = onMenu ? lerp(500, 870, seg(t, PR.menu + 0.25, PR.tap - 0.1)) : 500, y = onMenu ? lerp(1345, 1236, seg(t, PR.menu + 0.25, PR.tap - 0.1)) : 1345;
      P.touch(x, y, seg(t, PR.lp - 0.3, PR.lp) * (1 - seg(t, PR.tap + 0.3, PR.tap + 0.7)), t < PR.menu ? clamp((t - PR.lp) / 0.85) : 0, t >= PR.tap ? t - PR.tap : null);
    } else if (t > WY.tap - 0.6 && t < WY.tap + 0.8) P.touch(471, 2238, seg(t, WY.tap - 0.6, WY.tap - 0.3) * (1 - seg(t, WY.tap + 0.4, WY.tap + 0.8)), 0, t >= WY.tap ? t - WY.tap : null);
    else P.touch(0, 0, 0);
    // camera: a slight lean during the press; in on the facts; down through the Why cards
    const z = kf(t, [[T.press.start, 1], [PR.sheet + 0.6, 1], [RK.zoom + 0.9, 1.7], [RK.end, 1.7], [WY.tap - 0.7, 1.15], [WY.tap + 0.6, 1.3], [WY.items[3] + 0.8, 1.3]]);
    const fy = kf(t, [[T.press.start, 1212], [PR.sheet + 0.6, 1212], [RK.zoom + 0.9, 1560], [RK.rows[0] - 0.2, 1560], [RK.rows[4] + 0.6, 1700], [RK.end, 1700],
      [WY.tap - 0.7, 2000], [WY.tap + 0.6, 1000], [WY.items[0], 1000], [WY.items[3] + 0.4, 1950]]);
    const tx = kf(t, [[T.press.start, P.cx], [PR.sheet + 0.6, P.cx], [RK.zoom + 0.9, 1420], [RK.end, 1420], [WY.tap - 0.7, 1420]]);
    cam(P, z, fy, tx, kf(t, [[T.press.start, 71 + 1212 * P.s], [PR.sheet + 0.6, 71 + 1212 * P.s], [RK.zoom + 0.9, 540]]));
    // highlight the row being read
    let hl = 0, hy = ROWS[0];
    RK.rows.forEach((x, i) => { if (t >= x - 0.15) { hy = ROWS[i]; hl = 1; } });
    hl *= seg(t, RK.rows[0] - 0.15, RK.rows[0] + 0.15) * (1 - seg(t, RK.end + 0.2, RK.end + 0.6));
    let wy = WHY_CARDS[0], wo = 0;
    WY.items.forEach((x, i) => { if (t >= x - 0.15) { wy = WHY_CARDS[i]; wo = 1; } });
    wo *= seg(t, WY.items[0] - 0.15, WY.items[0] + 0.15) * (1 - seg(t, T.safe.start - 0.3, T.safe.start));
    if (t < WY.tap) P.hl(hy[0], hy[1], hl); else P.hl(wy[0], wy[1], wo);
    // left column
    const a = seg(u, 0.2, 0.8) * (1 - seg(t, RK.zoom - 0.2, RK.zoom + 0.3));
    const b = seg(t, RK.zoom, RK.zoom + 0.6) * (1 - seg(t, WY.tap - 0.4, WY.tap));
    const c = seg(t, WY.tap, WY.tap + 0.6);
    show($("pm-a"), a, 20); show($("pm-b"), b, 20); show($("pm-c"), c, 20);
    [...$("pm-chips").children].forEach((li, i) => li.classList.toggle("on", t >= RK.rows[i] - 0.15 && (i === 4 || t < RK.rows[i + 1] - 0.15)));
    [...$("pm-why").children].forEach((li, i) => li.classList.toggle("on", t >= WY.items[i] - 0.15 && (i === 3 || t < WY.items[i + 1] - 0.15)));
    show($("pm-pill"), seg(u, 0.6, 1.2), 10);
  }

  // 5 · safe vs risky ---------------------------------------
  // live: the check took 2.4 s (the sheet's own timer), shown at that speed; the line starts once the tap is done
  const SF = { lp: T.safe.start + 0.2, lbl: w("safe", 18) };
  SF.menu = SF.lp + 0.85; SF.tap = SF.menu + 0.5; SF.load = SF.tap + 0.2; SF.mid = SF.tap + 1.3; SF.done = SF.tap + 2.4;
  ev(SF.lp, "tick"); ev(SF.menu, "pop", { v: 0.4 }); ev(SF.tap, "click"); ev(SF.load, "flip"); ev(SF.done, "check", { k: 2 }); ev(SF.lbl, "chime", { v: 0.6 });
  function safe(t) {
    const u = t - T.safe.start, K = PH.kite, M = PH.moon;
    M.set({ "c04-risky": 1 }); M.touch(0, 0, 0); M.hl(0, 0, 0);
    css(M.el, { opacity: segO(u, 0.0, 0.6), transform: `translateX(${(1 - segO(u, 0, 0.6)) * -40}px)` });
    css(K.el, { opacity: segO(u, 0.1, 0.7), transform: `translateX(${(1 - segO(u, 0.1, 0.7)) * 40}px)` });
    const ld = seg(t, SF.load, SF.load + 0.25), dn = seg(t, SF.done, SF.done + 0.3);
    K.set({ "c01-chat": t < SF.menu ? 1 : 0, "c06-select-kite": t >= SF.menu && t < SF.load + 0.25 ? 1 : 0, "c07-load-3": t < SF.mid ? ld : 0, "c07-load-9": t >= SF.mid ? 1 - dn : 0, "c08-safe": dn });
    const onMenu = t > SF.menu + 0.2;
    const x = onMenu ? lerp(800, 953, seg(t, SF.menu + 0.2, SF.tap - 0.1)) : 800, y = onMenu ? lerp(1990, 1850, seg(t, SF.menu + 0.2, SF.tap - 0.1)) : 1990;
    K.touch(x, y, seg(t, SF.lp - 0.3, SF.lp) * (1 - seg(t, SF.tap + 0.3, SF.tap + 0.7)), t < SF.menu ? clamp((t - SF.lp) / 0.85) : 0, t >= SF.tap ? t - SF.tap : null);
    K.hl(0, 0, 0);
    show($("sf-h"), seg(u, 0.3, 0.9), 14);
    const l = seg(t, SF.lbl - 0.2, SF.lbl + 0.4);
    css($("sf-l1"), { left: M.el.offsetLeft - 60 + "px", width: M.w + 120 + "px", top: "985px" }); show($("sf-l1"), l, 10);
    css($("sf-l2"), { left: K.el.offsetLeft - 60 + "px", width: K.w + 120 + "px", top: "985px" }); show($("sf-l2"), l, 10);
  }

  // 6 · tile ------------------------------------------------
  const TL = { lp: T.tile.start + 0.3, copy: w("tile", 3), pull: w("tile", 5), tap: w("tile", 10) + 0.1 };
  TL.sel = TL.lp + 0.85; TL.copied = TL.copy + 0.15; TL.load = TL.tap + 0.25; TL.done = TL.tap + 1.3;
  ev(TL.lp, "tick"); ev(TL.copy, "click"); ev(TL.pull, "whoosh", { v: 0.5 }); ev(TL.tap, "click"); ev(TL.load, "flip"); ev(TL.done, "verdict");
  [TL.copy, TL.pull, TL.tap].forEach((x, i) => ev(x + 0.05, "pop", { v: 0.35, k: i }));
  function tile(t) {
    const u = t - T.tile.start, P = PH.tile;
    const qs = seg(t, TL.pull, TL.pull + 0.55);
    P.set({ "c09-msgs": t < TL.sel ? 1 : 0, "c10-msg-selected": t >= TL.sel && t < TL.copied ? 1 : 0, "c11-copied": t >= TL.copied && t < TL.load ? 1 : 0,
      "c13-qs": t >= TL.pull && t < TL.load + 0.2 ? 1 : 0, "c14-tile-5": t >= TL.load ? 1 : 0, "c15-tile-sheet": seg(t, TL.done, TL.done + 0.3) });
    const q = P.el.querySelector('[data-k="c13-qs"]'); q.style.transform = `translateY(${-(1 - qs) * 2424}px)`;
    if (t < TL.copied + 0.5) {
      const onCopy = t > TL.sel + 0.15, x = onCopy ? lerp(400, 626, seg(t, TL.sel + 0.15, TL.copy - 0.1)) : 400, y = onCopy ? lerp(1850, 226, seg(t, TL.sel + 0.15, TL.copy - 0.1)) : 1850;
      P.touch(x, y, seg(t, TL.lp - 0.3, TL.lp) * (1 - seg(t, TL.copy + 0.25, TL.copy + 0.5)), t < TL.sel ? clamp((t - TL.lp) / 0.85) : 0, t >= TL.copy ? t - TL.copy : null);
    } else if (t > TL.pull - 0.4 && t < TL.pull + 0.7) {
      P.touch(540, lerp(40, 1300, seg(t, TL.pull - 0.1, TL.pull + 0.55)), seg(t, TL.pull - 0.4, TL.pull - 0.15) * (1 - seg(t, TL.pull + 0.45, TL.pull + 0.7)));
    } else if (t > TL.tap - 0.6) P.touch(760, 646, seg(t, TL.tap - 0.6, TL.tap - 0.35) * (1 - seg(t, TL.tap + 0.35, TL.tap + 0.7)), 0, t >= TL.tap ? t - TL.tap : null);
    else P.touch(0, 0, 0);
    P.hl(0, 0, 0);
    css(P.el, { opacity: segO(u, 0, 0.5) });
    show($("tl-txt"), seg(u, 0.2, 0.8), 18); show($("tl-pill"), seg(u, 0.8, 1.3), 10);
    [...$("tl-steps").children].forEach((li, i) => li.classList.toggle("on", t >= [TL.copy, TL.pull, TL.tap][i]));
  }

  // 7 · trust -----------------------------------------------
  const TR = [w("trust", 5), w("trust", 13), w("trust", 21)];
  TR.forEach((x, i) => ev(x, "check", { k: i }));
  function trust(t) {
    const u = t - T.trust.start, P = PH.trust;
    P.set({ "c17-settings": 1 }); P.touch(0, 0, 0);
    css(P.el, { opacity: segO(u, 0, 0.6) });
    // the app's own words: the footer ("It never trades or moves funds") and "Screen reading · Never"
    const o = seg(t, TR[0] - 0.1, TR[0] + 0.3) * (1 - seg(t, TR[2] - 0.2, TR[2] + 0.2));
    P.hl(t < TR[1] - 0.1 ? 1955 : 1185, t < TR[1] - 0.1 ? 2065 : 1345, o);
    show($("tr-h"), seg(u, 0.1, 0.7), 14);
    TR.forEach((x, i) => show($("tr" + i), seg(t, x - 0.2, x + 0.35), 22));
  }

  // 8 · close -----------------------------------------------
  const CL = { line: T.close.voice - 0.1, cta: w("close", 4) - 0.1 };
  ev(T.close.start + 0.15, "chime"); ev(CL.cta, "final");
  function close(t) {
    const u = t - T.close.start;
    pop($("cl-mark"), u, 0.1, 0.8, 0.5);
    const m = segO(u, 0.35, 1.0); css($("cl-wm"), { opacity: m, transform: `translateX(${(1 - m) * -40}px)` });
    show($("cl-line"), seg(t, CL.line, CL.line + 0.6), 16);
    show($("cl-cta"), seg(t, CL.cta, CL.cta + 0.6), 16);
    show($("cl-small"), seg(t, CL.cta + 0.5, CL.cta + 1.1), 10);
  }

  const RUN = { "s-hook": hook, "s-problem": problem, "s-brand": brand, "s-wallet": wallet, "s-phone": phone, "s-safe": safe, "s-tile": tile, "s-trust": trust, "s-close": close };
  window.seek = function (t) {
    for (const id in WIN) {
      const [a, b] = WIN[id], el = $(id);
      const on = t > a - 0.01 && t < b + 0.01;
      el.style.visibility = on ? "visible" : "hidden";
      if (!on) { el.style.opacity = 0; continue; }
      // the incoming scene fades in over the outgoing one, which stays solid until it is covered
      const o = id === "s-hook" ? 1 : seg(t, a, a + FADE);
      el.style.opacity = o;
      const u = t - a, s = 1.015 - 0.015 * segO(u, 0, 1.4) + 0.008 * clamp(u / 14);
      css(el, { transformOrigin: "960px 540px", transform: `scale(${s})` });
      RUN[id](t);
    }
  };
  EVENTS.sort((a, b) => a.t - b.t);
  window.READY = Promise.all([document.fonts.ready, ...[...document.images].map((i) => (i.complete ? 1 : new Promise((r) => (i.onload = i.onerror = r))))]).then(() => window.seek(0));
})();
