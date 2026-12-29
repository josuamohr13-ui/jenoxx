// Test der Anmeldung im Website-Shop (src/weblogin.js) gegen "wrangler dev ... --var ALLOW_OFFLINE:1":
//   node test/web.mjs http://127.0.0.1:8799
import { randomBytes } from "node:crypto";

const base = (process.argv[2] || "http://127.0.0.1:8799").replace(/^ws/, "http");
let failed = 0;
const ok = (label, cond, extra) => { console.log((cond ? "  ok " : "FAIL ") + label + (cond ? "" : " -> " + JSON.stringify(extra))); if (!cond) failed++; };
const challenge = () => "cloud:" + Date.now() + ":" + randomBytes(12).toString("hex");
const uuid = randomBytes(16).toString("hex"), name = "Web_" + randomBytes(3).toString("hex");
async function call(method, path, body, o = {}) {
	const headers = {};
	if (o.launcher) Object.assign(headers, { "x-jx-challenge": o.challenge || challenge(), "x-jx-offline": uuid, "x-jx-offline-name": name });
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
ok("Bezahlen ohne Stripe meldet sich sauber", r.status === 503 && r.error, r);
r = await call("POST", "/web/checkout", { item: "plus_month" });
ok("Bezahlen nur angemeldet", r.status === 401, r);
r = await call("POST", "/web/logout", {}, { session: b.session });
ok("abgemeldet", r.ok === true, r);
r = await call("GET", "/web/me", undefined, { session: b.session });
ok("Sitzung ist weg", r.status === 401, r);
r = await call("GET", "/web/me", undefined, { session: a.session });
ok("andere Sitzung bleibt", r.name === name, r);
console.log(failed ? failed + " Fehler" : "Alles gut");
process.exit(failed ? 1 : 0);
