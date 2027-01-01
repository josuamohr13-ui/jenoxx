// Test der Anmeldung im Website-Shop (src/weblogin.js) gegen "wrangler dev ... --var ALLOW_OFFLINE:1":
//   node test/web.mjs http://127.0.0.1:8799
import { randomBytes } from "node:crypto";

const base = (process.argv[2] || "http://127.0.0.1:8799").replace(/^ws/, "http");
let failed = 0;
const ok = (label, cond, extra) => { console.log((cond ? "  ok " : "FAIL ") + label + (cond ? "" : " -> " + JSON.stringify(extra))); if (!cond) failed++; };
const challenge = () => "cloud:" + Date.now() + ":" + randomBytes(12).toString("hex");
const uuid = randomBytes(16).toString("hex"), name = "Web_" + randomBytes(3).toString("hex");
async function call(method, path, body, o = {}) {
	const who = o.as || name;
	const headers = {};
	if (o.launcher) Object.assign(headers, { "x-jx-challenge": o.challenge || challenge(), "x-jx-offline": o.as ? "f".repeat(32) : uuid, "x-jx-offline-name": who });
	if (o.session) headers.authorization = "Bearer " + o.session;
	const r = await fetch(base + path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
	return { status: r.status, ...(await r.json().catch(() => ({}))) };
}
const L = { launcher: true };

let r = await call("GET", "/web/me");
ok("ohne Anmeldung kein Konto", r.status === 401, r);
const s = await call("POST", "/web/start", {});
ok("Anmeldung begonnen", s.status === 200 && s.id && s.key && /^[A-Z2-9]{4}$/.test(s.code), s);
r = await call("POST", "/web/poll", { id: s.id, key: s.key });
ok("wartet auf den Launcher", r.wait === true, r);
r = await call("GET", "/web/info?id=" + s.id);
ok("Launcher sieht denselben Code", r.code === s.code && !r.key, r);
r = await call("POST", "/web/approve", { id: s.id });
ok("Zustimmen nur mit Konto", r.status === 401, r);
r = await call("POST", "/web/approve", { id: "0".repeat(32) }, L);
ok("unbekannte Anmeldung", r.status === 404, r);
const ch = challenge();
r = await call("POST", "/web/approve", { id: s.id }, { ...L, challenge: ch });
ok("im Launcher zugestimmt", r.ok === true && r.name === name, r);
r = await call("POST", "/web/ticket", {}, { ...L, challenge: ch });
ok("Launcher-Anmeldung nur einmal benutzbar", r.status === 401, r);
r = await call("POST", "/web/approve", { id: s.id }, L);
ok("nicht zweimal zustimmen", r.status === 404, r);
r = await call("POST", "/web/poll", { id: s.id, key: "0".repeat(32) });
ok("falscher Schluessel bekommt nichts", r.status === 410 && !r.session, r);
const a = await call("POST", "/web/poll", { id: s.id, key: s.key });
ok("Website ist angemeldet", a.name === name && /^[a-f0-9]{64}$/.test(a.session), a);
r = await call("POST", "/web/poll", { id: s.id, key: s.key });
ok("Anmeldung gilt nur einmal", r.status === 410, r);
r = await call("GET", "/web/me", undefined, { session: a.session });
ok("Konto lesen", r.name === name && r.uuid === uuid && Array.isArray(r.items) && r.plus === false, r);

// Nur mit dem Namen: Frage im Spiel mit drei Codes
{
	const sleep = (ms) => new Promise((f) => setTimeout(f, ms)), pn = "Ask_" + randomBytes(3).toString("hex");
	const join = () => new Promise((done) => { const got = [], ws = new WebSocket(base.replace(/^http/, "ws") + "/friends"); ws.onopen = () => ws.send("HELLO\t" + pn + "\t\t2"); ws.onmessage = (e) => String(e.data).split("\n").forEach((l) => { const q = l.split("\t"); got.push(q); if (q[0] === "CHALLENGE") ws.send("AUTH_OFFLINE"); if (q[0] === "WELCOME") done({ ws, got, send: (...a) => ws.send(a.join("\t")), last: (k) => got.filter((x) => x[0] === k).pop() }); }); });
	const s0 = await call("POST", "/web/start", { name: pn }), p = await join(); await sleep(300);
	let q = p.last("WEBLOGIN");
	ok("Frage kommt auch, wenn Minecraft erst danach startet", q && q[1] === s0.id && q.length === 5 && q.slice(2).includes(s0.code) && new Set(q.slice(2)).size === 3, q);
	ok("nichts ueber online verraten", !("online" in s0) && !("sent" in s0), s0);
	const s1 = await call("POST", "/web/start", { name: pn.toUpperCase() }); await sleep(300); q = p.last("WEBLOGIN");
	ok("neue Frage ersetzt die alte", q[1] === s1.id && p.last("WEBDONE")[1] === s0.id, q);
	p.send("WEBOK", s0.id, s0.code); await sleep(200);
	ok("alte Frage gilt nicht mehr", (await call("POST", "/web/poll", { id: s0.id, key: s0.key })).wait === true);
	p.send("WEBOK", s1.id, s1.code); await sleep(300);
	const got = await call("POST", "/web/poll", { id: s1.id, key: s1.key });
	ok("richtiger Code meldet an", got.name === pn && got.session && p.last("WEBDONE")[1] === s1.id, got);
	const s2 = await call("POST", "/web/start", { name: pn }); await sleep(300); q = p.last("WEBLOGIN");
	p.send("WEBOK", s2.id, q.slice(2).find((c) => c !== s2.code)); await sleep(300);
	ok("falscher Code: Schluss", (await call("POST", "/web/poll", { id: s2.id, key: s2.key })).status === 410);
	p.send("WEBOK", s2.id, s2.code); await sleep(200);
	ok("kein zweiter Versuch", (await call("POST", "/web/poll", { id: s2.id, key: s2.key })).status === 410);
	const s3 = await call("POST", "/web/start", { name: pn }); await sleep(300); p.send("WEBNO", s3.id); await sleep(300);
	const s4 = await call("POST", "/web/start", { name: pn }); await sleep(300);
	ok("nach Das bin ich nicht wird nicht mehr gefragt", s4.id && p.last("WEBLOGIN")[1] === s3.id, p.last("WEBLOGIN"));
	const o = await call("POST", "/web/start", {}); p.send("WEBOK", o.id, o.code); await sleep(200);
	ok("fremde Anmeldung nicht bestaetigen", (await call("POST", "/web/poll", { id: o.id, key: o.key })).wait === true);
	let many = 0; for (let i = 0; i < 9; i++) many = (await call("POST", "/web/start", { name: pn })).status;
	ok("zu viele Versuche werden gebremst", many === 429, many);
	ok("kein Name", (await call("POST", "/web/start", { name: "a b<" })).status === 400);
	p.ws.close();
}

const t = await call("POST", "/web/ticket", {}, L);
ok("Ticket vom Launcher", /^[a-f0-9]{32}$/.test(t.ticket || ""), t);
r = await call("GET", "/web/info?id=" + t.ticket);
ok("Ticket ist kein offener Link", r.status === 404, r);
const b = await call("POST", "/web/use", { ticket: t.ticket });
ok("Ticket eingeloest", b.name === name && b.session && b.session !== a.session, b);
r = await call("POST", "/web/use", { ticket: t.ticket });
ok("Ticket gilt nur einmal", r.status === 410, r);

r = await call("POST", "/web/discord", {}, { session: b.session });
ok("Discord verbinden: Code, oder saubere Meldung ohne Bot", (await call("GET", "/web/me", undefined, { session: b.session })).discordReady ? /^[A-Z2-9]{4}-[A-Z2-9]{4}$/.test(r.code) : r.status === 503 && r.error, r);
r = await call("POST", "/web/discord", {});
ok("Discord verbinden nur angemeldet", r.status === 401, r);
r = await call("POST", "/web/checkout", { item: "plus_month" }, { session: b.session });
ok("Bezahlen ohne Anbieter meldet sich sauber", r.status === 503 && r.error, r);
r = await call("POST", "/web/checkout", { item: "plus_month" });
ok("Bezahlen nur angemeldet", r.status === 401, r);
// Spenden-Link: nur der Besitzer, nur echte PayPal-Seiten
const d = { session: b.session };
ok("Spende: normaler Spieler darf nichts eintragen", (await call("POST", "/web/donate", { link: "paypal.me/abc" }, d)).status === 403);
const ot = await call("POST", "/web/ticket", {}, { launcher: true, as: "PlusOwner" }), od = { session: (await call("POST", "/web/use", { ticket: ot.ticket })).session };
for (const bad of ["https://evil.example/paypal.me/x", "https://paypal.me.evil.example/x", "javascript:alert(1)", "https://x@paypal.me/abc", "https://paypal.com/signin"]) ok("Spende: abgelehnt " + bad, (await call("POST", "/web/donate", { link: bad }, od)).status === 400);
r = await call("POST", "/web/donate", { link: "www.paypal.me/Abc123/" }, od);
ok("Spende: Link gespeichert", r.status === 200 && r.url === "https://paypal.me/Abc123", r);
ok("Spende: steht im Shop", (await call("GET", "/shop/catalog?" + Date.now())).donate === "https://paypal.me/Abc123");
ok("Spende: leer blendet aus", (await call("POST", "/web/donate", { link: "" }, od)).url === "" && (await call("GET", "/shop/catalog?" + Date.now() + "b")).donate === "");
r = await call("POST", "/web/logout", {}, { session: b.session });
ok("abgemeldet", r.ok === true, r);
r = await call("GET", "/web/me", undefined, { session: b.session });
ok("Sitzung ist weg", r.status === 401, r);
r = await call("GET", "/web/me", undefined, { session: a.session });
ok("andere Sitzung bleibt", r.name === name, r);
console.log(failed ? failed + " Fehler" : "Alles gut");
process.exit(failed ? 1 : 0);
