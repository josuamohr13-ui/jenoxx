// Test: Creator Codes und zusammen schauen.
// npx wrangler dev --var ALLOW_OFFLINE:1 --var OWNER:PlusOwner   dann: node test/creators.mjs
import { safeUrl, cleanState } from "../src/together.js";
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
// ---------- Creator Codes ----------
f.send("ADMIN", "CREATOR", c.name, "test"); ok(!!(await f.wait((p) => p[0] === "ERROR")), "nur der Besitzer macht Creator");
o.send("ADMIN", "CREATOR", c.name, "x"); ok(!!(await o.wait((p) => p[0] === "ERROR")), "zu kurzer Code abgelehnt");
const code = "crea" + n;
o.send("ADMIN", "CREATOR", c.name, code.toUpperCase());
const list = JSON.parse((await o.wait((p) => p[0] === "CREATORS"))[1]);
ok(list.some((x) => x.name === c.name && x.code === code && x.fans === 0), "Creator angelegt, Code klein geschrieben");
let pc = await c.perks(); ok(pc.creator && pc.creator.code === code && pc.creator.icon >= 0, "Creator sieht seinen Code");
c.send("CICON", "5", String(0xff8800)); await sleep(100); pc = await c.perks(); ok(pc.creator.icon === 5 && pc.creator.rgb === 0xff8800, "Creator waehlt Symbol und Farbe");
c.send("CICON", "99", "1"); c.send("CICON", "2", "-5"); await sleep(100); pc = await c.perks(); ok(pc.creator.icon === 5, "falsches Symbol abgelehnt");
c.send("CICON", "40", "1"); await sleep(80); ok((await c.perks()).creator.icon === 5, "eigene Symbole anderer gehen nicht");
// Wunsch fuer ein eigenes Symbol
f.send("CWISH", b64("Ein Drache"), "1"); ok(!!(await f.wait((p) => p[0] === "ERROR")), "nur Creator wuenschen sich ein Symbol");
c.send("CWISH", b64(" "), "1"); ok(!!(await c.wait((p) => p[0] === "ERROR")), "leerer Wunsch abgelehnt");
c.send("CWISH", b64("  Ein \u00a7cblauer\n Wolf mit \u00c4pfeln \ud83d\udc3a " + "x".repeat(300)), String(0x3366ff)); await sleep(120); pc = await c.perks();
ok(pc.creator.wish.state === "open" && pc.creator.wish.text.startsWith("Ein blauer Wolf mit \u00c4pfeln \ud83d\udc3a x") && [...pc.creator.wish.text].length === 160 && pc.creator.wish.rgb === 0x3366ff && pc.creator.made.length === 0, "Wunsch gespeichert und bereinigt");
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
ok(ex[f.name].c.join() === "5," + 0xff8800 && ex[c.name].c.join() === ex[f.name].c.join() && !(ex[o.name] || {}).c, "andere sehen das Symbol bei Creator und Fan");
ok((await c.perks()).creator.fans === 1, "Creator sieht die Zahl");
o.send("ADMIN", "CREATOR", g.name, code); ok(!!(await o.wait((p) => p[0] === "ERROR")), "Code gibt es nur einmal");
o.send("ADMIN", "CREATOR", c.name, code + "b"); await sleep(120); ok((await f.perks()).fan.code === code + "b", "Code geaendert, Fans bleiben");
f.send("CODE", "-"); await sleep(80); ok(!(await f.perks()).fan, "Code ablegen"); f.send("CODE", code + "b"); await sleep(80);
o.send("ADMIN", "CREATOR", c.name, "none"); await sleep(120); ok(!(await c.perks()).creator && !(await f.perks()).fan, "Creator weg, Fans auch"); o.clear(); o.send("ADMIN", "WISHES"); ok(!JSON.parse((await o.wait((p) => p[0] === "WISHES"))[1]).some((w) => w.name === c.name), "Wunsch mit weg");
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
c.send("TOG", "host", f.name); await sleep(100); f.clear(); f.send("TOG", "state", b64(JSON.stringify({ u: yt, p: 9 }))); ok(!!(await c.wait((p) => p[0] === "TOGSTATE")), "Gastgeber weitergeben");
f.ws.close(); await sleep(300); const last = c.inbox.filter((p) => p[0] === "TOGROOM").pop(); ok(last && un(last[1]).mine && un(last[1]).who.length === 1, "Gastgeber weg: der naechste uebernimmt");
c.send("TOG", "leave"); ok((await c.wait((p) => p[0] === "TOGROOM" && p[1] === "-")) !== null, "Raum verlassen");
console.log(failed ? failed + " FEHLER" : "Alles ok"); process.exit(failed ? 1 : 0);
