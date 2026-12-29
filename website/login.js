"use strict";
/* Anmeldung auf der Website (Startseite und Shop). Drei Wege, siehe friend-server/src/weblogin.js:
   1. Name eintippen -> Minecraft oder der Launcher fragt nach, dort auf denselben Code klicken (geht auch am Handy)
   2. Launcher auf diesem PC oeffnen (jenoxx://login)   3. genauso, aber mit einem anderen Microsoft-Konto */
const JXL = (() => {
  const css = `
.nav #acct{padding:0 16px;gap:9px}.nav #acct canvas{width:24px;height:24px;border-radius:7px;image-rendering:pixelated;margin-left:-6px;flex:none}.nav #acct span{overflow:hidden;text-overflow:ellipsis;max-width:130px}
.jl{border:0;padding:0;background:none;color:inherit;margin:auto;width:min(420px,100% - 28px);max-height:calc(100dvh - 24px)}
.jl::backdrop{background:rgba(4,5,10,.62);-webkit-backdrop-filter:blur(10px);backdrop-filter:blur(10px)}
.jl[open]{animation:jlin .32s cubic-bezier(.2,1,.3,1)}@keyframes jlin{from{opacity:0;transform:translateY(16px) scale(.97)}}
.jl .in{position:relative;padding:34px 28px 26px;border-radius:var(--r-xl);background:var(--bg);box-shadow:inset 0 0 0 1px var(--line-2),0 40px 100px rgba(0,0,0,.5);text-align:center}
.jl .x{position:absolute;right:14px;top:14px;width:34px;height:34px;border-radius:50%;background:var(--fill);display:grid;place-items:center;color:var(--ink-2)}.jl .x:hover{color:var(--ink);background:var(--fill-2)}.jl .x svg{width:14px;height:14px}
.jl .pic{height:72px;display:grid;place-items:center;margin-bottom:16px}.jl .pic img{width:72px}.jl .pic canvas{width:64px;height:64px;border-radius:17px;image-rendering:pixelated;box-shadow:0 10px 30px rgba(0,0,0,.35);animation:jlin .3s}
.jl h3{font-size:27px}.jl p{color:var(--ink-2);font-size:15px;margin:9px auto 0;max-width:34ch}
.jl form{margin-top:22px;display:grid;gap:10px}.jl .txt{height:54px;width:100%;text-align:center;font-weight:600;font-size:17px}.jl form .btn{height:54px;font-size:16px}
.jl .err{color:var(--ink);font-size:14px;font-weight:600;min-height:0;margin:2px 0 0;max-width:none}.jl .err:empty{display:none}
.jl .or{display:flex;align-items:center;gap:14px;margin:20px 0 14px;color:var(--ink-3);font-size:13px}.jl .or::before,.jl .or::after{content:"";flex:1;height:1px;background:var(--line-2)}
.jl .two{display:grid;grid-template-columns:1fr 1fr;gap:10px}.jl .two .btn{padding:0 10px}.jl .two img,.jl .two svg{width:20px;height:20px}
.jl .code{display:flex;justify-content:center;gap:9px;margin:22px 0 18px}.jl .code span{width:62px;height:76px;border-radius:18px;display:grid;place-items:center;font:700 36px/1 "JX",sans-serif;background:var(--fill);box-shadow:inset 0 0 0 1px var(--line-2),inset 0 1px 0 var(--hi2)}
.jl .waits{display:inline-flex;align-items:center;gap:10px;font-weight:600;font-size:14.5px}.jl .waits::before{content:"";width:15px;height:15px;border-radius:50%;border:2.3px solid var(--line-2);border-top-color:var(--ink);animation:jlrot .8s linear infinite}@keyframes jlrot{to{transform:rotate(1turn)}}
.jl .tip{font-size:13.5px;margin-top:16px;max-width:none}.jl .tip a{color:var(--ink);font-weight:600;text-decoration:underline;text-underline-offset:3px}
.jl .acts{display:flex;gap:10px;margin-top:20px}.jl .acts .btn{flex:1}
.jl .ok{width:72px;height:72px;border-radius:50%;background:var(--accent);color:var(--on-accent);display:grid;place-items:center}.jl .ok svg{width:34px;height:34px;stroke-width:2.6;stroke-dasharray:30;animation:jlok .5s .1s both}@keyframes jlok{from{stroke-dashoffset:30}to{stroke-dashoffset:0}}
.jm{position:fixed;z-index:60;width:270px;padding:18px;border-radius:24px;background:var(--bg);box-shadow:inset 0 0 0 1px var(--line-2),0 26px 70px rgba(0,0,0,.45);animation:jlin .22s cubic-bezier(.2,1,.3,1)}
.jm .who{display:flex;align-items:center;gap:13px;margin-bottom:14px}.jm .who canvas{width:44px;height:44px;border-radius:12px;image-rendering:pixelated}.jm b{display:block;font-size:17px;overflow-wrap:anywhere}.jm small{color:var(--ink-2);font-size:13px;display:block;line-height:1.4}
.jm .btn{width:100%;margin-top:8px}
@media(max-width:480px){.nav #acct{padding:0 13px}.nav #acct span{max-width:84px}.jl .in{padding:30px 20px 22px}.jl .code span{width:56px;height:70px}}
@media(prefers-reduced-motion:reduce){.jl[open],.jl .pic canvas,.jl .ok svg,.jm{animation:none}}`;
  document.head.append(Object.assign(document.createElement("style"), { textContent: css }));
  const el = (html) => { const t = document.createElement("template"); t.innerHTML = html.trim(); return t.content.firstElementChild; };
  const X = '<svg class="i" viewBox="0 0 24 24" style="stroke-width:2.6"><path d="M18 6 6 18M6 6l12 12"/></svg>', OK = '<svg class="i" viewBox="0 0 24 24"><path d="M20 6 9 17l-5-5"/></svg>';
  const MS = '<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="#f25022" d="M2 2h9.5v9.5H2z"/><path fill="#7fba00" d="M12.5 2H22v9.5h-9.5z"/><path fill="#00a4ef" d="M2 12.5h9.5V22H2z"/><path fill="#ffb900" d="M12.5 12.5H22V22h-9.5z"/></svg>';
  let ses = "", me = null, ask = null, after = null, change = () => {}, dlg = null, menu = null;
  try { ses = localStorage.getItem("jxSession") || ""; } catch (e) {}
  const okName = (n) => /^[A-Za-z0-9_]{3,16}$/.test(n);
  const last = () => { try { return localStorage.getItem("jxName") || ""; } catch (e) { return ""; } };
  const keep = (s) => { ses = s || ""; if (!ses) me = null; try { ses ? localStorage.setItem("jxSession", ses) : localStorage.removeItem("jxSession"); } catch (e) {} };
  async function web(path, body) {
    const r = await fetch("web/" + path, { method: body ? "POST" : "GET", headers: ses ? { authorization: "Bearer " + ses } : {}, body: body && JSON.stringify(body) });
    const j = await r.json().catch(() => ({})); if (!r.ok) throw Object.assign(new Error(j.error || "Fehler " + r.status), { status: r.status }); return j;
  }

  /* Kopf eines Spielers (Skin kommt ueber unseren Server) */
  const skins = new Map();
  function skin(name) {
    const k = name.toLowerCase();
    if (!skins.has(k)) skins.set(k, new Promise((done) => { const i = new Image(); i.onload = () => done(i); i.onerror = () => done(null); i.src = "shop/skin?name=" + encodeURIComponent(name); }));
    return skins.get(k);
  }
  function face(name) {
    const c = document.createElement("canvas"), g = c.getContext("2d"); c.width = c.height = 8; g.fillStyle = "#8a8f9a"; g.fillRect(0, 0, 8, 8);
    skin(name).then((s) => { if (!s) return; const k = s.width / 64; g.imageSmoothingEnabled = false; g.clearRect(0, 0, 8, 8); g.drawImage(s, 8 * k, 8 * k, 8 * k, 8 * k, 0, 0, 8, 8); g.drawImage(s, 40 * k, 8 * k, 8 * k, 8 * k, 0, 0, 8, 8); });
    return c;
  }

  /* ---- Fenster ---- */
  const q = (s) => dlg.querySelector(s);
  function page(html) {
    if (!dlg) {
      dlg = el('<dialog class="jl" aria-label="Anmelden"><div class="in"></div></dialog>'); document.body.append(dlg);
      dlg.addEventListener("close", () => { ask = null; }); dlg.addEventListener("click", (e) => { if (e.target === dlg) dlg.close(); });
    }
    q(".in").innerHTML = '<button class="x" type="button" aria-label="Schließen">' + X + "</button>" + html; q(".x").onclick = () => dlg.close();
    if (!dlg.open) dlg.showModal();
  }
  function pic(name) { const p = q(".pic"); p.textContent = ""; p.append(name ? face(name) : el('<img src="img/icon.png" alt="">')); }
  function start(msg) {
    ask = null;
    page(`<div class="pic"></div><h3>Anmelden</h3><p>Mit deinem Minecraft-Namen. Bestätigen kannst du im Spiel oder im Launcher.</p>
      <form novalidate><input class="txt" maxlength="16" placeholder="Minecraft-Name" aria-label="Minecraft-Name" autocomplete="username" autocapitalize="off" spellcheck="false"><div class="err" role="alert"></div><button class="btn solid">Weiter</button></form>
      <div class="or">oder auf diesem PC</div><div class="two"><button class="btn clear" type="button" data-l><img src="img/icon.png" alt="">Launcher</button><button class="btn clear" type="button" data-m>${MS}Microsoft</button></div>`);
    const i = q(".txt"), err = q(".err"); let t = 0, shown = "";
    const look = () => { const n = i.value.trim(); if (!okName(n)) { if (shown) pic(shown = ""); return; } skin(n).then((s) => { if (s && i.isConnected && i.value.trim() === n && shown !== n) pic(shown = n); }); };
    i.value = last(); pic(""); look(); err.textContent = msg || "";
    i.oninput = () => { err.textContent = ""; clearTimeout(t); t = setTimeout(look, 450); };
    q("form").onsubmit = (e) => { e.preventDefault(); const n = i.value.trim(); if (!okName(n)) { err.textContent = "Ein Minecraft-Name hat 3 bis 16 Zeichen: Buchstaben, Zahlen und _."; i.focus(); return; } run(n, 0); };
    q("[data-l]").onclick = () => run("", 1); q("[data-m]").onclick = () => run("", 2);
    if (matchMedia("(pointer:fine)").matches) { i.focus(); i.select(); }
  }
  /** how: 0 = im Spiel fragen, 1 = Launcher oeffnen, 2 = Launcher mit Microsoft */
  async function run(name, how) {
    const w = (ask = {});
    page(`<div class="pic"></div><h3>${how ? "Im Launcher bestätigen" : "Klick auf diesen Code"}</h3><p>${how ? "Der Launcher zeigt denselben Code. Klick dort auf Anmelden." : "In Minecraft oder im JenoXx Launcher stehen drei Codes zur Auswahl."}</p>
      <div class="code" aria-live="polite"></div><div class="waits">Wartet auf dich</div>
      <p class="tip">${how ? 'Der Launcher geht nicht auf? Öffne ihn selbst und klick links auf <b>Shop</b>. Noch kein Launcher? <a href="./#laden">Hier laden</a>.' : "Nichts zu sehen? Starte Minecraft mit JenoXx oder den Launcher, dann kommt die Frage. Bist du gerade im Spiel, drück <b>Esc</b>."}</p>
      <div class="acts"><button class="btn clear" type="button" data-b>Zurück</button>${how ? '<button class="btn solid" type="button" data-o>Launcher öffnen</button>' : ""}</div>`);
    pic(name); q("[data-b]").onclick = () => start();
    const code = (c) => { const d = q(".code"); d.textContent = ""; for (const x of c) d.append(Object.assign(document.createElement("span"), { textContent: x })); }; code("····");
    try { Object.assign(w, await web("start", name ? { name } : {})); } catch (e) { if (ask === w) start(e.status ? e.message : "Keine Verbindung. Versuch es gleich nochmal."); return; }
    if (ask !== w) return;
    if (name) try { localStorage.setItem("jxName", name); } catch (e) {}
    code(w.code);
    if (how) { const go = () => { location.href = "jenoxx://login?id=" + w.id + (how === 2 ? "&ms=1" : ""); }; q("[data-o]").onclick = go; go(); }
    while (ask === w) {
      await new Promise((r) => setTimeout(r, 1400)); if (ask !== w) return;
      let r; try { r = await web("poll", { id: w.id, key: w.key }); } catch (e) { if (ask !== w) return; if (e.status) { start("Die Anmeldung wurde abgebrochen oder ist abgelaufen."); return; } continue; }
      if (ask !== w || !r.session) continue;
      keep(r.session); ask = null; try { localStorage.setItem("jxName", r.name); } catch (e) {}
      page(`<div class="pic"><div class="ok">${OK}</div></div><h3></h3><p>Du bist angemeldet.</p>`); q("h3").textContent = "Hallo " + r.name + "!";
      const f = after; after = null; await load(); setTimeout(() => { if (dlg.open && !ask) dlg.close(); if (f) f(); }, 1100);
    }
  }

  /* ---- Konto oben rechts ---- */
  const btn = () => document.getElementById("acct");
  function show() { const a = btn(); if (!a) return; a.textContent = ses && me ? "" : "Anmelden"; if (ses && me) a.append(face(me.name), Object.assign(document.createElement("span"), { textContent: me.name })); }
  function shut() { if (menu) { menu.remove(); menu = null; } }
  function toggle() {
    if (menu) { shut(); return; }
    const until = me.plusUntil > Date.now() ? " bis " + new Date(me.plusUntil).toLocaleDateString("de") : "", n = (me.items || []).length;
    menu = el('<div class="jm" role="dialog" aria-label="Dein Konto"><div class="who"><div><b></b><small></small></div></div><a class="btn solid" href="shop.html"></a><button class="btn clear" type="button">Abmelden</button></div>');
    menu.querySelector(".who").prepend(face(me.name)); menu.querySelector("b").textContent = me.name;
    menu.querySelector("small").textContent = (me.plus ? "JenoXx+" + until : !n ? "Noch nichts gekauft" : n === 1 ? "1 gekauftes Teil" : n + " gekaufte Teile") + (me.plus && me.discord ? " · Discord: " + me.discord : "");
    const go = menu.querySelector("a"); if (/shop/.test(location.pathname)) go.remove(); else go.textContent = "Zum Shop";
    menu.querySelector("button").onclick = signOut; document.body.append(menu);
    const r = btn().getBoundingClientRect(); menu.style.top = r.bottom + 14 + "px"; menu.style.left = Math.max(12, Math.min(innerWidth - 282, r.right - 270)) + "px";
  }
  async function load() {
    if (ses) try { me = await web("me"); } catch (e) { if (e.status === 401) keep(""); }
    show(); await change(me); return me;
  }
  async function signOut() { shut(); web("logout", {}).catch(() => {}); keep(""); show(); await change(null); }
  function open(then) { after = typeof then === "function" ? then : null; shut(); start(); }
  document.addEventListener("click", (e) => {
    if (btn() && btn().contains(e.target)) { ses && me ? toggle() : open(); return; }
    if (menu && !menu.contains(e.target)) shut();
  });
  document.addEventListener("keydown", (e) => { if (e.key === "Escape") shut(); });
  addEventListener("scroll", shut, { passive: true }); addEventListener("resize", shut);
  return { web, keep, open, load, signOut, face, on: (f) => { change = f; }, get ses() { return ses; }, get me() { return me; } };
})();
