// Test: Mini Games.
// npx wrangler dev --var ALLOW_OFFLINE:1   dann: node test/games.mjs
import { start, move, view, chessMoves } from "../src/games.js";
const BASE = process.argv[2] || "ws://127.0.0.1:8787";
let failed = 0;
const ok = (cond, msg) => { console.log((cond ? "  ok   " : "  FAIL ") + msg); if (!cond) failed++; };
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const un = (s) => JSON.parse(Buffer.from(s, "base64url").toString());
// ---------- Regeln ----------
const clone = (s) => JSON.parse(JSON.stringify(s));
const perft = (s, w, d) => { if (!d) return 1; let n = 0; for (const [f, t] of chessMoves(s, w)) { const c = clone(s); c.w = -1; c.t = w ? s.white : 1 - s.white; move(c, c.t, f + "-" + t); n += perft(c, !w, d - 1); } return n; };
ok(perft(start("chess", 0), true, 3) === 8902, "Schach: 8902 Stellungen nach drei Zuegen");
ok(perft({ ...start("chess", 0), b: "r...k..rp.ppqpb.bn..pnp....PN....p..P.....N..Q.pPPPBBPPPR...K..R" }, true, 2) === 2039, "Schach: Rochade, en passant und Umwandlung");
let m = start("chess", 0); for (const [p, z] of [[0, "53-45"], [1, "12-28"], [0, "54-38"], [1, "3-39"]]) move(m, p, z); ok(m.w === 1, "Schach: Narrenmatt erkannt");
let r = start("rps", 0); move(r, 0, "r"); ok(view(r, 1).other === 1 && !JSON.stringify(view(r, 1)).includes('"r"'), "Auswahl bleibt geheim"); move(r, 1, "s"); ok(r.s.join() === "1,0", "Stein schlaegt Schere");
let y = start("memory", 0); ok(view(y, 0).b.startsWith("?".repeat(20)) && !view(y, 0).deck, "Karten bleiben verdeckt");
let q = start("quick", 0); move(q, 0, "200"); ok(!move(q, 0, "100") && !move(q, 1, "5"), "zweimal druecken und unmoegliche Zeiten abgelehnt"); move(q, 1, "9999"); ok(q.s.join() === "1,0", "zu frueh verliert die Runde");
// ---------- zu zweit ----------
class Player {
	constructor(name) { this.name = name; this.inbox = []; }
	async connect(game = true) {
		this.ws = new WebSocket(BASE + "/friends");
		this.ws.onmessage = (e) => { const p = String(e.data).split("\t"); this.inbox.push(p); if (p[0] === "CHALLENGE") this.send("AUTH_OFFLINE"); };
		await new Promise((a, j) => { this.ws.onopen = a; this.ws.onerror = j; });
		this.send("HELLO", this.name, "00000000-0000-0000-0000-000000000000", "2");
		await this.wait((p) => p[0] === "WELCOME");
		if (game) this.send("GAME", "1.0.0-beta.124", "1.21.11");
	}
	send(...p) { this.ws.send(p.join("\t")); }
	async wait(pred, ms = 3000) { const t = Date.now(); while (Date.now() - t < ms) { const i = this.inbox.findIndex(pred); if (i >= 0) return this.inbox.splice(i, 1)[0]; await sleep(15); } return null; }
	async state() { const p = await this.wait((x) => x[0] === "GAMEST"); return p && p[1] !== "-" ? un(p[1]) : p; }
}
const n = Date.now() % 10000, a = new Player("Ann" + n), b = new Player("Ben" + n), c = new Player("Cat" + n), d = new Player("Dan" + n);
for (const p of [a, b, c]) await p.connect();
await d.connect(false);
a.send("PLAY", "invite", b.name, "ttt"); ok(!!(await a.wait((p) => p[0] === "ERROR")), "Fremde kann man nicht einladen");
a.send("FREQ", b.name); await sleep(150); b.send("FREQ", a.name); a.send("FREQ", d.name); await sleep(150); d.send("FREQ", a.name); await sleep(1500);
a.send("PLAY", "invite", b.name, "poker"); a.send("PLAY", "invite", d.name, "ttt"); ok(!!(await a.wait((p) => p[0] === "ERROR")), "nur wer gerade spielt, bekommt eine Einladung"); await sleep(1600);
a.inbox = []; a.send("PLAY", "invite", b.name, "ttt"); let inv = await b.wait((p) => p[0] === "GAMEINV"); ok(inv && inv[2] === a.name && inv[3] === "ttt", "Einladung kommt an");
c.send("PLAY", "join", inv[1]); ok(!!(await c.wait((p) => p[0] === "ERROR")), "andere koennen nicht beitreten");
b.send("PLAY", "no", inv[1]); ok(!!(await a.wait((p) => p[0] === "NOTICE" && Buffer.from(p[1], "base64url").toString().includes("does not want"))), "Absage kommt an"); await sleep(1600);
a.send("PLAY", "invite", b.name, "ttt"); inv = await b.wait((p) => p[0] === "GAMEINV"); b.send("PLAY", "join", inv[1]);
let sa = await a.state(), sb = await b.state(); ok(sa.me === 0 && sb.me === 1 && sa.t === sb.t && sa.names.join() === [a.name, b.name].join(), "beide sehen das Spiel");
const P = [a, b], turn = async (who, z) => { P[who].send("PLAY", "move", String(z)); sa = await a.state(); sb = await b.state(); return sa; };
const f = sa.t; P[1 - f].send("PLAY", "move", "0"); sa = await a.state(); await b.state(); ok(sa.b === ".........", "wer nicht dran ist, kann nicht ziehen");
for (const [p, z] of [[f, 0], [1 - f, 3], [f, 1], [1 - f, 4], [f, 2]]) await turn(p, z); ok(sa.w === f && sb.w === f && sa.wins[f] === 1, "gewonnen, bei beiden gleich");
a.send("PLAY", "again"); sa = await a.state(); await b.state(); ok(sa.b === "........." && sa.t === 1 - f && sa.wins[f] === 1, "noch eine Runde, der andere faengt an");
b.ws.close(); const left = await a.state(); ok(Array.isArray(left) && left[2] === b.name, "Spiel zu: der andere erfaehrt es");
for (const p of [a, c, d]) p.ws.close();
console.log(failed ? failed + " FAIL" : "alles ok"); process.exit(failed ? 1 : 0);
