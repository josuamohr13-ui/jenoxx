// Test fuer "Dev JenoXx", Sterne und Teilen gegen "wrangler dev ... --var ALLOW_OFFLINE:1 --var OWNER:PlusOwner":
//   node test/dev.mjs ws://127.0.0.1:8799
import { randomBytes } from "node:crypto";
const base = process.argv[2] || "ws://127.0.0.1:8799", http = base.replace(/^ws/, "http");
let failed = 0;
const ok = (c, l, x) => { console.log((c ? "  ok " : "FAIL ") + l + (c ? "" : " -> " + JSON.stringify(x))); if (!c) failed++; };
const sleep = (ms) => new Promise((r) => setTimeout(r, ms)), b64 = (s) => Buffer.from(s).toString("base64url"), un = (s) => Buffer.from(s, "base64url").toString();
const tag = randomBytes(2).toString("hex");
const join = (name, game = true) => new Promise((done) => { const got = [], ws = new WebSocket(base + "/friends"), me = { name, ws, got, send: (...a) => ws.send(a.join("\t")), last: (k) => got.filter((x) => x[0] === k).pop(), clear: () => (got.length = 0) };
	ws.onopen = () => ws.send("HELLO\t" + name + "\t\t2"); ws.onmessage = (e) => { const q = String(e.data).split("\t"); got.push(q); if (q[0] === "CHALLENGE") ws.send("AUTH_OFFLINE"); if (q[0] === "WELCOME") { if (game) ws.send("GAME\t1.0.0-beta.114+1.21.11\t1.21.11"); setTimeout(() => done(me), 120); } }; });
async function login(name) {
	const uuid = randomBytes(16).toString("hex"), h = () => ({ "x-jx-challenge": "cloud:" + Date.now() + ":" + randomBytes(12).toString("hex"), "x-jx-offline": uuid, "x-jx-offline-name": name });
	const t = await (await fetch(http + "/web/ticket", { method: "POST", headers: h(), body: "{}" })).json();
	return (await (await fetch(http + "/web/use", { method: "POST", body: JSON.stringify(t) })).json()).session;
}
const api = async (s, op, b = {}) => { const r = await fetch(http + "/dev/api/" + op, { method: "POST", headers: s ? { authorization: "Bearer " + s } : {}, body: JSON.stringify(b) }); return { status: r.status, ...(await r.json()) }; };

const t0 = Date.now(), A = await join("Dev_a" + tag), B = await join("Dev_b" + tag), O = await join("PlusOwner"), C = await join("Dev_c" + tag, false);
const so = await login("PlusOwner"), sa = await login(A.name);
ok((await api("", "me")).status === 401, "ohne Anmeldung kein Zugang");
ok((await api(sa, "me")).status === 403 && (await api(sa, "players")).status === 403, "normaler Spieler hat keinen Zugang");
let r = await api(so, "me"); ok(r.level === 3, "Besitzer kommt hinein", r);
// Team
ok((await api(so, "teamset", { name: A.name, level: 1 })).ok, "Moderator eingetragen");
r = await api(sa, "overview"); ok(r.status === 200 && r.playing === 3 && r.online === 4 && !r.money && r.days.length === 30, "Moderator sieht Zahlen, aber kein Geld", r);
r = await api(sa, "players", { q: "dev_" }); ok(r.total === 3 && r.list[0].spent === undefined && r.list.find((p) => p.n === C.name).on === 1 && r.list.find((p) => p.n === B.name).v.startsWith("1.0.0-beta.114"), "Spielerliste", r);
ok((await api(sa, "act", { cmd: "ROLE", name: B.name, value: "vip" })).status === 403 && (await api(sa, "teamset", { name: B.name, level: 2 })).status === 403, "Moderator kann nichts vergeben");
await api(so, "teamset", { name: A.name, level: 2 });
r = await api(sa, "overview"); ok(r.money && r.money.sum >= 0, "Developer sieht Geld", r);
r = await api(so, "act", { cmd: "ROLE", name: B.name, value: "vip" }); ok(r.ok && /VIP/.test(r.said), "Besitzer vergibt eine Rolle", r);
ok((await api(so, "act", { cmd: "ROLE", name: B.name, value: "quatsch" })).status === 400, "falsche Rolle abgelehnt");
// Sterne
const star = async (n) => { A.clear(); A.send("WHO", n); await sleep(150); return (JSON.parse(A.last("JXEXTRA")[1])[n] || {}); };
ok((await star(B.name)).r === "vip", "andere sehen die Rolle");
B.send("STAR", "white"); await sleep(80); ok((await star(B.name)).r === "white" && JSON.parse(B.last("PERKS")[1]).ownRole === "vip", "normaler Stern gewaehlt");
B.send("STAR", "plus"); await sleep(80); ok((await star(B.name)).r === "vip", "schwarzer Stern nur mit JenoXx+");
await api(so, "act", { cmd: "PLUS", name: B.name, value: "3" }); let e = await star(B.name); ok(e.r === "plus" && e.p === 1, "mit JenoXx+ geht der schwarze", e);
B.send("STAR", "auto"); await sleep(80); ok((await star(B.name)).r === "vip", "zurueck zur Rolle");
await api(so, "act", { cmd: "ROLE", name: B.name, value: "none" }); e = await star(B.name); ok(!e.r && e.p === 1, "nur JenoXx+: schwarzer Stern bei anderen", e);
C.send("STAR", "plus"); await sleep(80); ok(!(await star(C.name)).r, "ohne Rolle und Plus nichts zu waehlen");
// Teilen
A.clear(); B.clear(); const keys = b64(JSON.stringify({ k: { "mc:key.jump": "key.keyboard.space" } }));
A.send("SHARE", B.name, "keys", keys); await sleep(200); ok(A.last("ERROR") && /friends or players/.test(un(A.last("ERROR")[1])) && !B.last("SHARED"), "Fremde weit weg: nein");
for (const x of [A, B]) x.send("STATUS", b64("test.de"), "", "0"); await sleep(200);
A.send("SHARE", B.name, "keys", keys); await sleep(200); let sh = B.last("SHARED"); ok(sh && sh[2] === A.name && sh[3] === "keys" && sh[5] === keys, "Tasten kommen an", sh);
B.send("SHAREANS", sh[1], "done"); await sleep(100); ok(A.last("SHAREANS")[2] === "done" && A.last("SHAREANS")[3] === B.name, "Antwort kommt zurueck");
A.clear(); C.send("SHAREANS", sh[1], "no"); await sleep(100); ok(!A.last("SHAREANS"), "Fremde koennen nicht antworten");
A.send("SHARE", C.name, "keys", keys); await sleep(150); ok(A.last("ERROR"), "zu schnell oder nur im Launcher: Meldung");
await sleep(2100); A.send("SHARE", B.name, "pack", b64(JSON.stringify({ n: "Mein Pack" }))); await sleep(200); const id = A.last("SHAREID"), pk = B.last("SHARED");
ok(id && /^[a-f0-9]{24}$/.test(id[3]) && pk[4] === id[3], "Pack: beide haben den Tunnel-Code", [id, pk]);
{ const open = (u, bin) => new Promise((f, x) => { const w = new WebSocket(base + u); w.binaryType = "arraybuffer"; w.q = []; w.onmessage = (m) => w.q.push(m.data); w.onopen = () => f(w); w.onerror = () => x(new Error(u)); });
	const host = await open("/relay/host?code=" + id[3]), got = await open("/relay/join?code=" + id[3]); await sleep(150); const n = String(host.q[0]).split("\t")[1], data = await open("/relay/data?code=" + id[3] + "&id=" + n);
	data.send(new Uint8Array(200000)); got.send("ok"); await sleep(250); ok(got.q[0].byteLength === 200000 && data.q[0] === "ok", "Pack: Daten gehen durch den Tunnel"); for (const w of [data, got, host]) w.close(); }
// Fehler
const crash = "Rendering screen\n\njava.lang.NullPointerException: Cannot invoke x\n\tat knot//dev.jenoxx.client.Waypoints.renderWorld(Waypoints.java:12)\n\tat knot//net.minecraft.class_757.method_1(class_757.java:5)";
B.clear(); B.send("BUG", "crash", b64(JSON.stringify({ t: crash, v: "1.0.0-beta.114", mc: "1.21.11", mods: "sodium 0.6" }))); await sleep(400); ok(/reached/.test(un(B.last("NOTICE")[1])), "Bericht angekommen");
A.send("BUG", "crash", b64(JSON.stringify({ t: crash.replace(":12)", ":99)"), v: "1.0.0-beta.113", mc: "1.21.4" }))); await sleep(150);
r = await api(sa, "bugs", { status: "open" }); const g = r.list.find((x) => /Waypoints/.test(x.title)); ok(g && g.count === 2 && g.users === 2, "gleiche Fehler zusammengefasst", r);
r = await api(sa, "bug", { sig: g.sig }); ok(r.ours && r.dev && r.player && Object.keys(r.versions).length === 2 && r.spot === "dev.jenoxx.client.Waypoints.renderWorld", "Fehler mit Loesung", r);
await api(sa, "bugset", { sig: g.sig, status: "fixed", note: "erledigt" }); ok(!(await api(sa, "bugs", { status: "open" })).list.some((x) => x.sig === g.sig), "als behoben markiert");
A.send("BUG", "crash", b64(JSON.stringify({ t: crash, v: "x", mc: "y" }))); await sleep(150); r = await api(sa, "bug", { sig: g.sig }); ok(r.status === "back" || r.count === 3, "taucht er wieder auf, steht er wieder da", r);
A.send("BUG", "report", b64(JSON.stringify({ t: "Die Karte ist weg", v: "x", mc: "y" }))); await sleep(150); ok((await api(sa, "bugs", { status: "open" })).list.some((x) => x.title === "Die Karte ist weg"), "Meldung von Hand");
// Log und Mods zum Bericht
{ const { gzipSync } = await import("node:zlib"), rid = randomBytes(8).toString("hex"), pack = gzipSync(JSON.stringify({ log: "a\nb", mods: [["sodium", "Sodium", "0.8", "s.jar"]] })).toString("base64url");
	A.clear(); A.send("BUG", "error", b64(JSON.stringify({ t: crash.replace("Waypoints.render", "Lyrics.render"), v: "x", mc: "y", r: rid }))); A.send("BUGLOG", rid, "0", pack.slice(0, 40)); A.send("BUGLOG", rid, "1", pack.slice(40)); B.send("BUGLOG", rid, "2", "xxxx"); await sleep(250);
	ok(!A.last("NOTICE"), "automatischer Fehler: keine Meldung im Spiel"); const l = (await api(sa, "bugs", { status: "open" })).list.find((x) => x.kind === "error"); r = await api(sa, "bug", { sig: l.sig });
	ok(l.log && r.reports.length === 1 && r.reports[0].log && r.reports[0].n === A.name, "Bericht mit Log", r.reports); ok((await api(sa, "buglog", { rid })).data === pack, "Log kommt ganz an, Fremde haengen nichts an"); A.send("BUG", "error", b64(JSON.stringify({ t: crash.replace("Waypoints.render", "Lyrics.render"), v: "x", mc: "y", r: rid }))); await sleep(150); ok((await api(sa, "bug", { sig: l.sig })).count === 1, "derselbe Bericht zaehlt nur einmal"); ok((await api(sa, "buglog", { rid: "0" })).status === 404, "ohne Log"); }
// Analyse ohne Server
{ const { analyze, cleanSteps, codeOf } = await import("../src/devfix.js"), mods = [["sodium", "Sodium", "0.8"], ["badmod", "Bad Mod", "1"], ["iris", "Iris", "1"]], an = (x) => analyze({ kind: "crash", v: "1.0.0-beta.110+1.21.11", mc: "1.21.11", mods, ...x }, 114);
	let a = an({ text: "java.lang.OutOfMemoryError: Java heap space\n\tat java.util.Arrays.copyOf(Arrays.java:1)" }); ok(a.rule === "ram" && a.sure === 3 && a.steps.map((s) => s.do).join() === "ram,view", "zu wenig RAM: sicher, mit Schritten", a);
	a = an({ text: "Initializing game\n\njava.lang.RuntimeException: Mixin transformation of net.minecraft.class_1 failed\n\tat x.y(Z.java:1)", crash: "Mixin apply for mod badmod failed badmod.mixins.json" }); ok(a.sure === 3 && a.suspects[0].id === "badmod" && a.steps[0].do === "modoff" && a.steps[0].id === "badmod", "Mod als Ursache gefunden", a);
	a = an({ text: "java.lang.NullPointerException: x\n\tat knot//net.irisshaders.iris.Iris.a(Iris.java:3)" }); ok(a.sure === 2 && a.suspects[0].id === "iris", "Mod aus dem Bericht", a);
	a = an({ text: "java.lang.NullPointerException: x\n\tat knot//net.irisshaders.iris.Iris.a(Iris.java:3)", mods: [["sodium", "Sodium", "1"]] }); ok(!a.suspects.length && a.sure < 2, "nicht installierte Mod wird nicht verdaechtigt", a);
	a = an({ text: crash }); ok(a.ours && a.steps.length === 1 && a.steps[0].do === "update" && a.code.line === 12 && a.code.url.includes("client-mod-versions/1.21.11/src/main/java/dev/jenoxx/client/Waypoints.java#L12"), "unser Fehler: Stelle im Code und Update", a);
	a = analyze({ kind: "report", text: "geht nicht", log: "[12:00:00] [Render thread/ERROR]: Failed to compile shader", mods }, 114); ok(a.rule === "shader" && a.steps[0].do === "shaderoff", "Meldung: das Log verraet es", a);
	ok(codeOf("at dev.jenoxx.client.mixin.WindowMixin.x(WindowMixin.java:9)", "1.21.4").url.includes("client-mod/src/main/java/dev/jenoxx/client/mixin/WindowMixin.java#L9"), "Link fuer 1.21.4");
	ok(JSON.stringify(cleanSteps([{ do: "ram", x: 1 }, { do: "ram" }, { do: "rm -rf" }, { do: "modoff", id: "../x" }, { do: "modoff", id: "minecraft" }, { do: "modoff", id: "Sodium", name: "<b>S" }, { do: "constructor" }])) === '[{"do":"ram"},{"do":"modoff","id":"sodium","name":"bS"}]', "nur bekannte Schritte"); }
// Loesungen: von selbst, von Hand, Antworten
{ const { gzipSync } = await import("node:zlib"), list = (w) => { const x = w.last("FIXES"); return x ? JSON.parse(un(x[1])) : []; }, L = await join(A.name, false); L.send("FIXES"); await sleep(200); ok(!L.last("FIXES"), "nichts da: keine Antwort");
	const oom = "Tick\n\njava.lang.OutOfMemoryError: Java heap space\n\tat java.util.Arrays.copyOf(Arrays.java:1)", rid = randomBytes(8).toString("hex"), pack = gzipSync(JSON.stringify({ log: "x", mods: [["sodium", "Sodium", "0.8"]] })).toString("base64url");
	L.send("BUG", "crash", b64(JSON.stringify({ t: oom, v: "1.0.0-beta.114", mc: "1.21.11", r: rid }))); L.send("BUGLOG", rid, "0", pack); await sleep(3200); let f = list(L)[0];
	ok(f && f.kind === "fix" && f.why === "ram" && f.steps[0].do === "ram" && f.mc === "1.21.11" && !f.title, "eindeutiger Absturz: Loesung kommt von selbst", f);
	r = await api(sa, "bugs", { status: "open" }); const x = r.list.find((z) => /Arbeitsspeicher/.test(z.title)); ok(r.autofix && x.fix && x.sure === 3 && x.fixes === 1 && x.week === 1 && x.prio >= 2, "Liste zeigt Loesung und Wichtigkeit", x);
	r = await api(sa, "bug", { sig: x.sig }); ok(r.ana.sure === 3 && r.fixes[0].auto && r.fixes[0].state === "sent" && r.days[29].n === 1 && r.people === 1 && r.facts.length >= 2, "Fehler mit Verlauf und geschickter Loesung", r);
	B.send("FIXANS", String(f.id), "done"); await sleep(100); ok((await api(sa, "bug", { sig: x.sig })).fixes[0].state === "sent", "Fremde koennen nicht antworten");
	L.send("FIXANS", String(f.id), "seen"); L.send("FIXANS", String(f.id), "done"); await sleep(150); ok((await api(sa, "bug", { sig: x.sig })).fixes[0].state === "done", "angewendet");
	L.send("BUG", "crash", b64(JSON.stringify({ t: oom, v: "1.0.0-beta.114", mc: "1.21.11", r: randomBytes(8).toString("hex") }))); L.clear(); await sleep(3200); r = await api(sa, "bug", { sig: x.sig }); ok(r.fixes.length === 1 && r.fixes[0].state === "again" && r.record.again === 1 && !L.last("FIXES"), "kam wieder, nicht noch einmal dasselbe schicken", r.fixes);
	r = await api(sa, "send", { kind: "fixed", sig: x.sig, v: "beta.120", text: "Danke <3" }); await sleep(150); f = list(L).pop(); ok(r.ok && r.n === 1 && f.kind === "fixed" && f.v === "beta.120" && f.text === "Danke <3", "behoben: alle Betroffenen bekommen Bescheid", [r, f]);
	await api(sa, "bugset", { sig: x.sig, status: "fixed", v: "beta.120" }); L.send("BUG", "crash", b64(JSON.stringify({ t: oom, v: "1.0.0-beta.119", mc: "1.21.11", r: randomBytes(8).toString("hex") }))); await sleep(200); ok((await api(sa, "bug", { sig: x.sig })).status === "fixed", "alte Version: bleibt behoben");
	L.send("BUG", "crash", b64(JSON.stringify({ t: oom, v: "1.0.0-beta.120", mc: "1.21.11", r: randomBytes(8).toString("hex") }))); await sleep(200); ok((await api(sa, "bug", { sig: x.sig })).status === "back", "neue Version: wieder da");
	ok((await api(sa, "send", { kind: "fix", name: B.name, steps: [{ do: "format c:" }] })).status === 400 && (await api(sa, "send", { kind: "msg", name: B.name, text: "" })).status === 400 && (await api(sa, "send", { kind: "msg", name: "gibtsnicht", text: "hallo" })).status === 404, "Unsinn wird abgelehnt");
	B.clear(); r = await api(sa, "send", { kind: "msg", name: B.name, text: "Hallo" }); await sleep(100); ok(r.ok && /launcher/.test(un(B.last("NOTICE")[1])) && (await api(sa, "player", { name: B.name })).fixes[0].text === "Hallo", "nur im Spiel: Hinweis auf den Launcher");
	ok((await api(sa, "autofix", { on: false })).status === 403 && (await api(so, "autofix", { on: false })).ok && !(await api(sa, "bugs", { status: "open" })).autofix, "automatisch: schaltet nur der Besitzer"); await api(so, "autofix", { on: true });
	// Technik und Statistik
	L.send("TECH", b64(JSON.stringify({ os: "Windows 11", ram: 32, pram: 6, gpu: "AMD Radeon RX 7800 XT", lv: "1.0.0-beta.119", mods: [["sodium", "Sodium"], ["../x", "y"]], geheim: "x" }))); A.send("COS", "wings:angel,cape:galaxy"); await sleep(200);
	r = await api(sa, "stats", { days: 7 }); ok(r.tech.n === 1 && r.tech.brand[0].k === "AMD" && r.tech.list.length === 1 && r.tech.ram[0].k === "32 GB" && r.worn.length === 2 && r.shop && r.line.length === 7, "Technik und Cosmetics", [r.tech, r.worn]);
	ok(r.crashes >= 6 && r.line[6].c === r.crashes && r.line[6].p >= 2 && r.crashUsers >= 2, "Abstuerze und gleichzeitige Spieler", [r.crashes, r.line[6]]);
	L.send("TECH", "-"); await sleep(100); ok((await api(sa, "stats", {})).tech.n === 0, "Technik wieder geloescht"); r = await api(sa, "overview"); ok(r.notes.length && r.notes.every((n) => n.text && n.go), "das faellt auf", r.notes); L.ws.close(); await sleep(200); }
// Spielzeit
B.ws.close(); await sleep(400); r = await api(so, "player", { name: B.name }); ok(r.secs >= 2 && r.starts === 1 && r.on === 0 && r.days[29].h >= 0 && Array.isArray(r.pay) && r.bugs.length === 1, "Spielzeit gezaehlt", r);
ok(r.total >= r.secs && r.total <= (Date.now() - t0) / 1000 + 2, "Gesamtzeit mindestens so lang wie die Spielzeit", [r.total, r.secs]);
{ const p = () => api(so, "player", { name: C.name }), a = await p(); ok(a.total >= 2 && a.secs === 0, "nur Launcher zaehlt zur Gesamtzeit", a);
	const c2 = await join(C.name), t = Date.now(), b = (await p()).total; await sleep(3000); C.ws.close(); await sleep(1500); c2.ws.close(); await sleep(400);
	const e2 = await p(), d = e2.total - b, real = (Date.now() - t) / 1000; ok(d >= 3 && d <= real + 1.5 && e2.on === 0 && e2.secs >= 3, "Launcher und Spiel gleichzeitig zaehlen einmal", [d, real, e2.secs]);
	await sleep(1500); ok((await p()).total === e2.total, "offline laeuft nichts weiter"); r = await api(so, "players", { q: C.name.toLowerCase(), sort: "total" }); ok(r.list[0].total === e2.total, "Liste zeigt die Gesamtzeit", r.list[0]);
	ok((await api(so, "overview")).total >= 0, "Uebersicht mit Gesamtzeit"); }
{ const p = () => api(so, "player", { name: C.name }), a = await p(), c = await join(C.name, false), T = 237188; c.send("TIME", String(T)); await sleep(300); let b = await p();
	ok(b.secs === T && b.total >= T + a.total - a.secs && b.total <= T + a.total - a.secs + 3, "komplette Spielzeit aus dem Launcher", [a.secs, a.total, b.secs, b.total]);
	c.send("TIME", "100"); c.send("TIME", "abc"); c.send("TIME", "9e15"); await sleep(200); ok((await p()).secs === T, "kleinere und falsche Werte zaehlen nicht");
	r = await api(so, "players", { q: C.name.toLowerCase(), sort: "play" }); ok(r.list[0].secs === T, "Liste zeigt die komplette Spielzeit", r.list[0]); const o = await api(so, "overview"); r = await api(so, "stats", { days: 30 }); ok(r.mc.some((v) => v.k === "1.21.11" && v.n >= 1) && r.mod.some((v) => v.k === "beta.114") && r.hoursOf.length >= 1 && r.active >= 1 && r.newest === 114, "Versionen und Uhrzeiten", [r.mc, r.mod, r.hoursOf, r.newest]);
	ok(o.hours >= 65 && o.total >= o.hours && o.pay === null, "Uebersicht mit kompletter Spielzeit", [o.hours, o.total]);
	c.send("TIME", "-1"); await sleep(200); ok((await p()).secs === a.secs, "ausgeschaltet: wieder nur die eigene Zaehlung"); c.ws.close(); }
{ const { payStates, accountState } = await import("../src/shop.js"), m = (v, available = true) => ({ available, display_preference: { value: v } }), s = payStates([{ active: true, is_default: false }, { active: true, is_default: true, card: m("on"), paypal: m("on", false), google_pay: m("off") }]);
	ok(s.card === "on" && s.paypal === "wait" && s.google_pay === "off" && s.klarna === "off" && payStates([]) === null, "Bezahlarten gelesen", s);
	ok(accountState({ charges_enabled: true }) === "ok" && accountState({}) === "setup" && accountState({ details_submitted: true, requirements: { currently_due: ["x"] } }) === "due" && accountState({ details_submitted: true, requirements: { disabled_reason: "under_review" } }) === "review" && accountState({ details_submitted: true, requirements: { disabled_reason: "rejected.other" } }) === "blocked", "Stand des Stripe-Kontos"); }
{ const { advise, clues } = await import("../src/devbot.js"), { analyze } = await import("../src/devfix.js"), run = (d, o = {}) => { const a = analyze(d, 120); a.clues = clues(d); return advise({ kind: d.kind, text: d.text, people: 1, status: "open", newest: 120, last: 120, log: !!d.log, record: { helped: 0, again: 0 }, sent: false, ...o }, a); };
	const log = "[12:00:00] [main/INFO]: Starting\n[12:00:05] [Render thread/INFO]: Sound engine started\n[12:01:00] [Render thread/INFO]: Connecting to <server>, 25565\n[12:02:00] [Render thread/ERROR]: Couldn't load tag a:b as it is missing following references\n[12:11:00] [Render thread/ERROR]: Kaputt 17\n[12:11:01] [Render thread/ERROR]: Kaputt 18", mods = [["sodium", "Sodium", "1"], ["vulkanmod", "VulkanMod", "1"]];
	let c = clues({ log, mods, info: { RAM: "15000 MB / 16000 MB", "Game settings": "renderDistance 32, maxFps 260" } }).map((x) => x.k + ":" + x.t).join("|");
	ok(/clash:sodium/.test(c) && /ramhigh:/.test(c) && /Sichtweite steht auf 32/.test(c) && /auf einem Server und spielte schon 11 Minuten/.test(c) && /2× im Log: Kaputt 17/.test(c) && !/load tag/.test(c), "Bot findet die Spuren", c);
	let x = run({ kind: "crash", text: "java.lang.NullPointerException: x\n\tat dev.jenoxx.client.Zoom.tick(Zoom.java:12)", mods: [], v: "1.0.0-beta.120", mc: "1.21.11" }); ok(/unserem eigenen Code/.test(x.say.join()) && x.plan[0].go === "code" && /Zoom\.java bei Zeile 12/.test(x.plan[0].t) && /our mistake/.test(x.text.en), "Bot: unser Fehler", x);
	x = run({ kind: "crash", text: "Mixin apply for mod sodium failed\njava.lang.RuntimeException: Mixin apply", mods, v: "1.0.0-beta.120" }); ok(x.plan.some((p) => p.go === "fix") && /Sodium/.test(x.text.de) && /Sodium/.test(x.text.en), "Bot: andere Mod", x);
	x = run({ kind: "report", text: "My fps are so low", mods: [] }); ok(/FPS/.test(x.say[0]) && /render distance/.test(x.text.en), "Bot: Meldung nach Thema", x);
	x = run({ kind: "report", text: "asdf", mods: [] }); ok(x.plan.some((p) => /Ohne Log/.test(p.t)) && /jedes Mal/.test(x.text.de), "Bot: fragt nach", x);
	x = run({ kind: "crash", text: "java.lang.OutOfMemoryError: Java heap space", mods: [] }, { sent: true, record: { helped: 0, again: 2 } }); ok(/schon unterwegs/.test(x.plan[0].t) && x.plan.some((p) => /nicht geholfen/.test(p.t)), "Bot: nicht doppelt schicken", x);
	const e = (await api(so, "bugs", { status: "all" })).list[0]; r = await api(so, "bug", { sig: e.sig }); ok(r.bot.say.length && r.bot.plan.length && r.bot.text.de && r.bot.text.en, "Seite bekommt den Rat vom Bot", r.bot); }
ok((await api(so, "player", { name: "gibtsnicht" })).status === 404, "unbekannter Spieler");
await api(so, "teamset", { name: A.name, level: 1 }); r = await api(sa, "stats", {}); ok(r.mc && !r.shop, "Moderator sieht in der Statistik kein Geld");
await api(so, "teamset", { name: A.name, level: 0 }); ok((await api(sa, "me")).status === 403, "Zugang wieder weg");
console.log(failed ? failed + " Fehler" : "Alles gut"); process.exit(failed ? 1 : 0);
