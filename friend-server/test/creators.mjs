// Test: Creator Codes und zusammen schauen.
// npx wrangler dev --var ALLOW_OFFLINE:1 --var OWNER:PlusOwner   dann: node test/creators.mjs
import { safeUrl, cleanState } from "../src/together.js";
import { Creators, MADE } from "../src/creators.js";
const BASE = process.argv[2] || "ws://127.0.0.1:8787";
let failed = 0;
const ok = (cond, msg) => { console.log((cond ? "  ok   " : "  FAIL ") + msg); if (!cond) failed++; };
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const b64 = (s) => Buffer.from(s).toString("base64url"), un = (s) => JSON.parse(Buffer.from(s, "base64url").toString());
class Player {
	constructor(name) { this.name = name; this.inbox = []; }
	async connect(game = true) {
		this.ws = new WebSocket(BASE + "/friends");
		this.ws.onmessage = (e) => { const p = String(e.data).split("\t"); this.inbox.push(p); if (p[0] === "CHALLENGE") this.send("AUTH_OFFLINE"); };
		await new Promise((r, j) => { this.ws.onopen = r; this.ws.onerror = j; });
		this.send("HELLO", this.name, "00000000-0000-0000-0000-000000000000", "2");
		await this.wait((p) => p[0] === "WELCOME");
		if (game) this.send("GAME", "1.0.0-beta.124", "1.21.11");
	}
	send(...p) { this.ws.send(p.join("\t")); }
	async wait(pred, ms = 3000) { const t = Date.now(); while (Date.now() - t < ms) { const i = this.inbox.findIndex(pred); if (i >= 0) return this.inbox.splice(i, 1)[0]; await sleep(15); } return null; }
	async perks() { this.inbox = this.inbox.filter((p) => p[0] !== "PERKS"); this.send("PERKS"); const p = await this.wait((x) => x[0] === "PERKS"); return p ? JSON.parse(p[1]) : null; }
	clear() { this.inbox = []; }
}
const n = Date.now() % 10000, o = new Player("PlusOwner"), c = new Player("Crea" + n), f = new Player("Fan" + n), g = new Player("Guest" + n);
for (const p of [o, c, f, g]) await p.connect();
const un2 = (s) => Buffer.from(s, "base64").toString("utf8");
// ---------- Creator Codes ----------
f.send("ADMIN", "CREATOR", c.name, "test"); ok(!!(await f.wait((p) => p[0] === "ERROR")), "nur der Besitzer macht Creator");
o.send("ADMIN", "CREATOR", c.name, "x"); ok(!!(await o.wait((p) => p[0] === "ERROR")), "zu kurzer Code abgelehnt");
const code = "crea" + n;
o.send("ADMIN", "CREATOR", c.name, code.toUpperCase());
const list = JSON.parse((await o.wait((p) => p[0] === "CREATORS"))[1]);
ok(list.some((x) => x.name === c.name && x.code === code && x.fans === 0), "Creator angelegt, Code klein geschrieben");
let pc = await c.perks(); ok(pc.creator && pc.creator.code === code && pc.creator.icon === 0 && pc.creator.last.length === 0, "Creator sieht seinen Code, der erste traegt den Stern mit Sonnenbrille");
c.send("ADMIN", "CREATORICON", c.name, "0"); ok(!!(await c.wait((p) => p[0] === "ERROR")), "Symbole verteilt nur der Besitzer");
o.send("ADMIN", "CREATORICON", c.name, "99"); ok(!!(await o.wait((p) => p[0] === "ERROR")), "unbekanntes Symbol abgelehnt");
o.send("ADMIN", "CREATORICON", c.name, "none"); await sleep(100); ok((await c.perks()).creator.icon === -1, "Symbol weggenommen");
// Wunsch fuer ein eigenes Symbol
f.send("CWISH", b64("Ein Drache"), "1"); ok(!!(await f.wait((p) => p[0] === "ERROR")), "nur Creator wuenschen sich ein Symbol");
c.send("CWISH", b64(" "), "1"); ok(!!(await c.wait((p) => p[0] === "ERROR")), "leerer Wunsch abgelehnt");
c.send("CWISH", b64("  Ein \u00a7cblauer\n Wolf mit \u00c4pfeln \ud83d\udc3a " + "x".repeat(300)), String(0x3366ff)); await sleep(120); pc = await c.perks();
ok(pc.creator.wish.state === "open" && pc.creator.wish.text.startsWith("Ein blauer Wolf mit \u00c4pfeln \ud83d\udc3a x") && [...pc.creator.wish.text].length === 160 && pc.creator.wish.rgb === 0x3366ff, "Wunsch gespeichert und bereinigt");
f.send("ADMIN", "WISHES"); ok(!!(await f.wait((p) => p[0] === "ERROR")), "Wuensche sieht nur das Team");
o.clear(); o.send("ADMIN", "WISHES"); let wl = JSON.parse((await o.wait((p) => p[0] === "WISHES"))[1]); ok(wl.some((w) => w.name === c.name && w.state === "open" && !w.uid), "Besitzer sieht den Wunsch");
o.send("ADMIN", "WISH", c.name, "work"); await o.wait((p) => p[0] === "WISHES"); c.clear(); c.send("CWISH", b64("Doch ein Hai"), "1"); ok(!!(await c.wait((p) => p[0] === "ERROR")) && (await c.perks()).creator.wish.state === "work", "in Arbeit: nicht mehr aenderbar");
o.send("ADMIN", "WISH", c.name, "no"); wl = JSON.parse((await o.wait((p) => p[0] === "WISHES"))[1]); ok(!wl.some((w) => w.name === c.name) && (await c.perks()).creator.wish.state === "no", "abgelehnt: aus der Liste");
c.send("CWISH", b64("Ein Hai"), "1"); await sleep(100); ok((await c.perks()).creator.wish.state === "open", "danach neuer Wunsch"); c.send("CWISH", "-"); await sleep(100); ok(!(await c.perks()).creator.wish, "Wunsch zurueckgezogen");
c.send("CWISH", b64("Noch ein Hai"), "1"); await sleep(100); c.clear();
f.send("CODE", "gibtsnicht"); ok(!!(await f.wait((p) => p[0] === "ERROR")), "unbekannter Code");
c.send("CODE", code); ok(!!(await c.wait((p) => p[0] === "ERROR")), "eigener Code geht nicht");
f.send("CODE", " " + code.toUpperCase() + " "); await f.wait((p) => p[0] === "NOTICE"); let pf = await f.perks(); ok(pf.fan && pf.fan.code === code && pf.fan.name === c.name && !pf.creator, "Fan benutzt den Code");
g.send("WHO", c.name + "," + f.name + "," + o.name); let ex = JSON.parse((await g.wait((p) => p[0] === "JXEXTRA"))[1]);
ok(![c, f, o].some((p) => (ex[p.name] || {}).c), "ohne Symbol steht nichts am Namen");
o.send("ADMIN", "CREATORICON", c.name, "0"); await sleep(100); g.clear(); g.send("WHO", c.name + "," + f.name + "," + o.name); ex = JSON.parse((await g.wait((p) => p[0] === "JXEXTRA"))[1]);
ok(ex[c.name].c[0] === 0 && ex[f.name].c[0] === 0 && !(ex[o.name] || {}).c, "Symbol ausgesucht: Creator und Fan tragen es");
o.send("ADMIN", "CREATORICON", c.name, "none"); await sleep(100);
{ // sobald eins gezeichnet ist (MADE), haben es Creator und Fan, und der Wunsch ist erfuellt
	const row = { uid: "x", name: "X", code: "x", state: "work", had: -1, told: 0 }, seen = [];
	const t = new Creators({ all: () => [], one: (q, u) => (/creator_icons|ORDER BY since/.test(q) ? null : /creator_wishes/.test(q) || !/creator_fans/.test(q) && u !== "x" ? /creator_wishes/.test(q) ? { ...row } : null : /COUNT/.test(q) ? { n: 1 } : { ...row }), sql: { exec() {} }, notice: (u, m) => seen.push(m) });
	ok(t.iconOf("x") === null && t.perks("x").creator.wish.state === "work" && !seen.length, "noch nicht gezeichnet");
	MADE.x = [3, 0xff8800];
	const p = t.perks("x"); ok(t.iconOf("x").join() === "3," + 0xff8800 && t.iconOf("fan").join() === "3," + 0xff8800 && p.creator.icon === 3 && p.creator.wish.state === "done" && seen.length === 1, "gezeichnet: Creator und Fan haben es, der Creator erfaehrt es");
}
pc = await c.perks(); ok(pc.creator.fans === 1 && pc.creator.week === 1 && pc.creator.last.length === 1 && pc.creator.last[0][0] === f.name && Date.now() - pc.creator.last[0][1] < 60000, "Creator sieht die Zahl und wer es war");
ok(c.inbox.some((p) => p[0] === "NOTICE" && un2(p[1]) === "1 person uses your creator code now."), "Creator erfaehrt vom neuen Fan, ohne Namen");
c.clear(); f.send("CODE", code); await sleep(120); ok(!c.inbox.some((p) => p[0] === "NOTICE" || p[0] === "PERKS") && (await c.perks()).creator.fans === 1, "derselbe Code nochmal zaehlt nicht doppelt");
c.clear(); g.send("CODE", code); await sleep(120); ok(c.inbox.some((p) => p[0] === "PERKS" && JSON.parse(p[1]).creator.fans === 2) && !c.inbox.some((p) => p[0] === "NOTICE"), "zweiter Fan: Zahl sofort neu, Meldung nicht staendig");
c.clear(); g.send("CODE", "-"); await sleep(120); ok(c.inbox.some((p) => p[0] === "PERKS" && JSON.parse(p[1]).creator.fans === 1), "Code abgelegt: Zahl sinkt sofort");
o.send("ADMIN", "CREATOR", g.name, code); ok(!!(await o.wait((p) => p[0] === "ERROR")), "Code gibt es nur einmal");
o.send("ADMIN", "CREATOR", c.name, code + "b"); await sleep(120); ok((await f.perks()).fan.code === code + "b", "Code geaendert, Fans bleiben");
f.send("CODE", "-"); await sleep(80); ok(!(await f.perks()).fan, "Code ablegen"); f.send("CODE", code + "b"); await sleep(80);
o.send("ADMIN", "CREATOR", c.name, "none"); await sleep(120); ok(!(await c.perks()).creator && !(await f.perks()).fan, "Creator weg, Fans auch"); o.clear(); o.send("ADMIN", "WISHES"); ok(!JSON.parse((await o.wait((p) => p[0] === "WISHES"))[1]).some((w) => w.name === c.name), "Wunsch mit weg");
ok(/^\d*$/.test((await (await fetch(BASE.replace("ws", "http") + "/discord/app")).json()).app), "Nummer der Discord-App abrufbar");
// ---------- zusammen ----------
ok(safeUrl("https://www.youtube.com/watch?v=abc") && !safeUrl("http://youtube.com") && !safeUrl("https://192.168.0.1/x") && !safeUrl("https://router.local/") && !safeUrl("https://a:b@youtube.com/") && !safeUrl("javascript:alert(1)") && !safeUrl("https://localhost/") && !safeUrl("https://x.com:8443/"), "nur echte https-Seiten");
ok(cleanState({ u: "file:///c:/x", p: -5, t: "a\u00a7b\n" }).u === "" && cleanState({ p: -5 }).p === 0 && cleanState({ t: "a\u00a7b\n" }).t === "ab", "Zustand wird bereinigt");
for (const p of [o, c, f, g]) p.clear();
const yt = "https://www.youtube.com/watch?v=abc";
c.send("TOG", "open", b64(JSON.stringify({ u: yt, t: "Video", p: 3, on: 1 })));
let room = un((await c.wait((p) => p[0] === "TOGROOM"))[1]); ok(room.mine && room.host === c.name && room.who.length === 1, "Raum offen");
c.send("TOG", "invite", f.name); ok(!!(await c.wait((p) => p[0] === "ERROR")), "Fremde kann man nicht einladen");
f.send("WHO", c.name); g.send("WHO", c.name); await sleep(1700);
c.send("TOG", "invite", f.name); let inv = await f.wait((p) => p[0] === "TOGINV"); ok(inv && inv[2] === c.name && un(inv[3]).u === yt, "Einladung kommt an");
g.send("TOG", "join", inv[1]); ok(!!(await g.wait((p) => p[0] === "ERROR")), "ohne Einladung kein Beitritt");
f.send("TOG", "join", inv[1]); let st = await f.wait((p) => p[0] === "TOGSTATE"); ok(st && un(st[1]).u === yt, "Beitritt: Seite kommt mit"); ok(!!(await c.wait((p) => p[0] === "TOGHI")), "Gastgeber erfaehrt es");
f.send("TOG", "state", b64(JSON.stringify({ u: "https://evil.com", p: 1 }))); ok(!!(await f.wait((p) => p[0] === "ERROR")), "Gast darf nicht steuern");
f.clear(); c.send("TOG", "state", b64(JSON.stringify({ u: yt, p: 77.3, d: 200, on: 0 }))); st = await f.wait((p) => p[0] === "TOGSTATE"); ok(un(st[1]).p === 77.3 && un(st[1]).on === 0, "Gastgeber: Stelle und Pause kommen an");
f.send("TOG", "ask", b64(JSON.stringify({ u: yt, p: 5 }))); ok(!(await c.wait((p) => p[0] === "TOGASK", 400)), "Wunsch nur, wenn erlaubt");
c.send("TOG", "free", "1"); await sleep(500); f.send("TOG", "ask", b64(JSON.stringify({ u: yt, p: 5 }))); ok(!!(await c.wait((p) => p[0] === "TOGASK")), "Mitsteuern erlaubt");
{ // klare Antworten, warum eine Einladung nicht geht; Gaeste laden mit ein, wenn alle steuern duerfen
	const text = (p) => Buffer.from(p[1], "base64url").toString(), alt = new Player("Alt" + n), nur = new Player("Nur" + n);
	await alt.connect(false); alt.send("GAME", "1.0.0-beta.123", "1.21.11"); await nur.connect(false); await sleep(150);
	c.clear(); await sleep(1600); c.send("TOG", "invite", alt.name); ok(text(await c.wait((p) => p[0] === "ERROR")).includes("old JenoXx version"), "alte Version wird erklaert");
	await sleep(1600); c.send("TOG", "invite", nur.name); ok(text(await c.wait((p) => p[0] === "ERROR")).includes("only has the launcher open"), "nur der Launcher offen wird erklaert");
	await sleep(1600); c.send("TOG", "invite", "Weg" + n); ok(text(await c.wait((p) => p[0] === "ERROR")).includes("not online"), "nicht online wird erklaert");
	g.clear(); f.send("WHO", g.name); g.send("WHO", f.name); await sleep(100); f.send("TOG", "invite", g.name); ok(!!(await g.wait((p) => p[0] === "TOGINV")), "Gast laedt mit ein, wenn alle steuern duerfen");
	c.send("TOG", "free", "0"); await sleep(1700); f.clear(); f.send("TOG", "invite", g.name); ok(text(await f.wait((p) => p[0] === "ERROR")).includes("can invite more players"), "sonst nur der Gastgeber");
	alt.ws.close(); nur.ws.close();
}
c.send("TOG", "host", f.name); await sleep(100); f.clear(); f.send("TOG", "state", b64(JSON.stringify({ u: yt, p: 9 }))); ok(!!(await c.wait((p) => p[0] === "TOGSTATE")), "Gastgeber weitergeben");
f.ws.close(); await sleep(300); const last = c.inbox.filter((p) => p[0] === "TOGROOM").pop(); ok(last && un(last[1]).mine && un(last[1]).who.length === 1, "Gastgeber weg: der naechste uebernimmt");
c.send("TOG", "leave"); ok((await c.wait((p) => p[0] === "TOGROOM" && p[1] === "-")) !== null, "Raum verlassen");
console.log(failed ? failed + " FEHLER" : "Alles ok"); process.exit(failed ? 1 : 0);
