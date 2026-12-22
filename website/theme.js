"use strict";
/* JenoXx Theme-Engine (gleich in Webseite, Launcher und - als Java - im Spiel).
   Zustand: { mode: "dark"|"light"|"system", preset: "<id>"|"custom", accent: "#rrggbb", bg: "#rrggbb", corners: "round"|"square" } */
const JX_PRESETS = [
  { id: "mono",      name: "Mono",      dark: "#ffffff", light: "#0b0b0c" },
  { id: "zitrone",   name: "Zitrone",   dark: "#ffd60a", light: "#a88600" },
  { id: "smaragd",   name: "Smaragd",   dark: "#30d158", light: "#1a9a45" },
  { id: "minze",     name: "Minze",     dark: "#66e3c4", light: "#0f9b78" },
  { id: "lavendel",  name: "Lavendel",  dark: "#bf5af2", light: "#9233c7" },
  { id: "pink",      name: "Pink",      dark: "#ff6fb5", light: "#d9318a" },
  { id: "kirsche",   name: "Kirsche",   dark: "#ff453a", light: "#d3261c" },
  { id: "mandarine", name: "Mandarine", dark: "#ff9f0a", light: "#c86f00" },
  { id: "sand",      name: "Sand",      dark: "#e6c79a", light: "#99733d" },
  { id: "rose",      name: "Rosé",      dark: "#f7b4c6", light: "#b9587a" }
];
const JX_DEFAULT = { mode: "dark", preset: "mono", accent: "#ffffff", bg: "#000000", corners: "round" };

function jxRgb(h) { h = String(h || "").replace("#", ""); if (h.length === 3) h = h.replace(/./g, c => c + c); const n = parseInt(h, 16); return isNaN(n) || h.length !== 6 ? [0, 0, 0] : [n >> 16 & 255, n >> 8 & 255, n & 255]; }
function jxLum(h) { const [r, g, b] = jxRgb(h).map(v => { v /= 255; return v <= .03928 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4); }); return .2126 * r + .7152 * g + .0722 * b; }
function jxA(h, a) { const [r, g, b] = jxRgb(h); return `rgba(${r},${g},${b},${a})`; }
function jxMix(a, b, t) { const x = jxRgb(a), y = jxRgb(b); return "#" + x.map((v, i) => Math.round(v + (y[i] - v) * t).toString(16).padStart(2, "0")).join(""); }

/** Rechnet einen Theme-Zustand in CSS-Variablen um und setzt sie auf root. Gibt den aufgeloesten Modus zurueck. */
function jxApply(root, t) {
  t = Object.assign({}, JX_DEFAULT, t || {});
  let mode = t.mode === "system" ? (matchMedia("(prefers-color-scheme: light)").matches ? "light" : "dark") : t.mode;
  const custom = t.preset === "custom";
  let bg = mode === "dark" ? "#060607" : "#f4f4f6";
  if (custom) { bg = t.bg; mode = jxLum(bg) < .3 ? "dark" : "light"; }
  const p = JX_PRESETS.find(x => x.id === t.preset) || JX_PRESETS[0], dark = mode === "dark";
  const accent = custom ? t.accent : dark ? p.dark : p.light, ink = dark ? "#f6f6f8" : "#0b0b0c", s = root.style;
  const v = {
    "--bg": bg, "--ink": ink, "--ink-2": jxA(ink, .68), "--ink-3": jxA(ink, dark ? .46 : .52), "--ink-4": jxA(ink, .22),
    "--card": dark ? "rgba(255,255,255,.055)" : "#ffffff", "--card-2": dark ? "rgba(255,255,255,.095)" : "#ffffff",
    "--fill": jxA(ink, dark ? .09 : .06), "--fill-2": jxA(ink, dark ? .15 : .1), "--fill-3": jxA(ink, dark ? .22 : .17),
    "--line": jxA(ink, dark ? .09 : .07), "--line-2": jxA(ink, dark ? .17 : .13), "--hi2": dark ? "rgba(255,255,255,.1)" : "rgba(255,255,255,1)",
    "--g-bg": dark ? "linear-gradient(170deg,rgba(28,30,36,.40),rgba(12,13,16,.62))" : "linear-gradient(170deg,rgba(255,255,255,.62),rgba(248,248,250,.80))",
    "--g-edge": dark ? "rgba(255,255,255,.95)" : "rgba(255,255,255,1)", "--g-edge2": dark ? "rgba(255,255,255,.42)" : "rgba(255,255,255,.95)", "--g-edge3": dark ? "rgba(255,255,255,.12)" : "rgba(10,10,20,.10)",
    "--g-shadow": dark ? "0 30px 80px rgba(0,0,0,.45),inset 0 0 26px rgba(255,255,255,.07)" : "0 30px 80px rgba(20,20,50,.16),inset 0 0 26px rgba(255,255,255,.7)",
    "--accent": accent, "--on-accent": jxLum(accent) > .42 ? "#0b0b0c" : "#ffffff",
    "--gold": dark ? "#ffcf6b" : "#96690a", "--green": dark ? "#4be07f" : "#137a38", "--red": dark ? "#ff6961" : "#c3271d"
  };
  const sq = t.corners === "square";
  Object.assign(v, sq ? { "--r-xs": "3px", "--r-sm": "4px", "--r-md": "5px", "--r-lg": "6px", "--r-xl": "8px", "--r-pill": "5px" }
    : { "--r-xs": "9px", "--r-sm": "13px", "--r-md": "18px", "--r-lg": "26px", "--r-xl": "36px", "--r-pill": "999px" });
  for (const k in v) s.setProperty(k, v[k]);
  root.dataset.mode = mode; root.dataset.corners = sq ? "square" : "round";
  return mode;
}
const JX_THEME = Object.assign({}, JX_DEFAULT);
try { Object.assign(JX_THEME, JSON.parse(localStorage.getItem("jenoxx-theme") || "{}")); } catch (e) {}
jxApply(document.documentElement, JX_THEME); // sofort, damit nichts aufblitzt

/** Theme aendern, merken und anwenden; danach laeuft jxOnTheme (Startseite: Knoepfe markieren). */
let jxOnTheme = () => {};
function jxSet(o) {
  Object.assign(JX_THEME, o);
  try { localStorage.setItem("jenoxx-theme", JSON.stringify(JX_THEME)); } catch (e) {}
  jxRender();
}
function jxRender() {
  const mode = jxApply(document.documentElement, JX_THEME), b = document.getElementById("modeBtn"), m = document.querySelector('meta[name="theme-color"]');
  if (b) b.innerHTML = '<svg class="i"><use href="#i-' + (mode === "dark" ? "moon" : "sun") + '"/></svg>';
  if (m) m.content = mode === "dark" ? "#060607" : "#f4f4f6";
  jxOnTheme(mode);
}
addEventListener("DOMContentLoaded", () => {
  const b = document.getElementById("modeBtn");
  if (b) b.onclick = () => jxSet({ mode: document.documentElement.dataset.mode === "dark" ? "light" : "dark", preset: JX_THEME.preset === "custom" ? "mono" : JX_THEME.preset });
  matchMedia("(prefers-color-scheme: light)").addEventListener("change", () => JX_THEME.mode === "system" && jxRender());
  jxRender();
  // helle Glaskante folgt der Maus (hoechstens einmal je Bild)
  let ev = null;
  addEventListener("pointermove", (e) => {
    if (!ev) requestAnimationFrame(() => { for (const g of document.querySelectorAll(".glass")) { const r = g.getBoundingClientRect(); if (r.bottom < -200 || r.top > innerHeight + 200) continue; g.style.setProperty("--mx", ev.clientX - r.left + "px"); g.style.setProperty("--my", ev.clientY - r.top + "px"); } ev = null; });
    ev = e;
  }, { passive: true });
});
/** Emote-Streifen: setzt Bild und Aufteilung. */
function jxStrip(el, e) {
  const cols = e.cols || 24, rows = Math.round((e.frames || 24) / cols);
  el.classList.add("strip"); el.classList.toggle("one", rows < 2);
  el.style.cssText += `;--cols:${cols};--rows:${rows};--ms:${e.ms || 2400};background-image:url("cosmetics/emotes/${encodeURIComponent(e.id)}.jpg")`;
}
