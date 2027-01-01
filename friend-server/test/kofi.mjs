// Test fuer das Guthaben ueber Ko-fi (src/kofi.js) gegen "wrangler dev ... --var ALLOW_OFFLINE:1 --var OWNER:PlusOwner":
//   node test/kofi.mjs http://127.0.0.1:8799
import { randomBytes } from "node:crypto";
import { findPlayer, pageName, toCents } from "../src/kofi.js";

const base = (process.argv[2] || "http://127.0.0.1:8799").replace(/^ws/, "http"), TOKEN = "11111111-2222-4333-8444-" + randomBytes(6).toString("hex");
let failed = 0;
const ok = (label, cond, extra) => { console.log((cond ? "  ok " : "FAIL ") + label + (cond ? "" : " -> " + JSON.stringify(extra))); if (!cond) failed++; };
const sleep = (ms) => new Promise((f) => setTimeout(f, ms));
const known = (u) => ["steve_12", "alexx", "danke", "maxmustermann"].includes(u);
ok("Minecraft: Name", findPlayer("Minecraft: Steve_12", "", known) === "steve_12");
ok("auch mit Text davor und danach", findPlayer("Hey cooler Client!\nmc name = @AlexX\nlg", "", known) === "alexx");
ok("nur der Name", findPlayer(" AlexX ", "", known) === "alexx");
ok("Name im Satz", findPlayer("das ist von Steve_12 viel Spass", "", known) === "steve_12");
ok("gewoehnliches Wort im Satz zaehlt nicht", findPlayer("vielen lieben danke fuer den Client", "", known) === "");
ok("zwei Namen sind nicht eindeutig", findPlayer("Steve_12 AlexX", "", known) === "" && findPlayer("Minecraft: AlexX Minecraft: Steve_12", "", known) === "");
ok("unbekannt nach Minecraft: bleibt offen", findPlayer("Minecraft: Stevee_12 oder AlexX", "AlexX", known) === "");
ok("Teil eines laengeren Worts zaehlt nicht", findPlayer("Minecraft: Steve_12345678901234567", "", known) === "");
ok("ohne Nachricht zaehlt der Ko-fi-Name", findPlayer("", "AlexX", known) === "alexx" && findPlayer("hallo", "AlexX", known) === "");
ok("Betraege", toCents("3") === 300 && toCents("3.50") === 350 && toCents("1,234.50") === 123450 && !toCents("-3") && !toCents("abc") && !toCents("1e9") && !toCents("3.999"));
ok("Ko-fi-Seite", pageName("https://ko-fi.com/jenoxx?x=1") === "jenoxx" && pageName("jenoxx") === "jenoxx" && pageName("") === "" && pageName("boese.de/x y") === null);

const join = (name) => new Promise((done) => {
	const got = [], ws = new WebSocket(base.replace(/^http/, "ws") + "/friends");
	ws.onopen = () => ws.send("HELLO\t" + name + "\t\t2");
	ws.onmessage = (e) => String(e.data).split("\n").forEach((l) => { const q = l.split("\t"); got.push(q); if (q[0] === "CHALLENGE") ws.send("AUTH_OFFLINE"); });
	const last = (op) => got.filter((m) => m[0] === op).pop();
	setTimeout(() => done({ got, last, perks: () => JSON.parse(last("PERKS")[1]), send: (...p) => ws.send(p.join("\t")) }), 700);
});
async function call(method, path, body, session) {
	const r = await fetch(base + path, { method, headers: session ? { authorization: "Bearer " + session } : {}, body: body === undefined ? undefined : JSON.stringify(body) });
	return { status: r.status, ...(await r.json().catch(() => ({}))) };
}
async function login(name, p) {
	const s = await call("POST", "/web/start", { name });
	await sleep(300);
	p.send("WEBOK", s.id, s.code);
	await sleep(300);
	return (await call("POST", "/web/poll", { id: s.id, key: s.key })).session;
}
let n = 0;
const pay = (o) => fetch(base + "/pay/kofi", { method: "POST", headers: { "content-type": "application/x-www-form-urlencoded" }, body: new URLSearchParams({ data: JSON.stringify({
	verification_token: TOKEN, message_id: "m" + ++n, type: "Donation", is_public: true, from_name: "Jo Example", message: "", amount: "3.00", currency: "EUR", email: "jo.example@example.com", kofi_transaction_id: "t" + n, ...o }) }) }).then((r) => r.status);
const pn = "Kofi_" + randomBytes(3).toString("hex");
const owner = await join("PlusOwner"), p = await join(pn);
const os = await login("PlusOwner", owner), ps = await login(pn, p);

ok("ohne Einrichtung keine Gutschrift", (await pay({ message: "Minecraft: " + pn })) === 403);
ok("nur der Besitzer darf einrichten", (await call("POST", "/web/kofi", { op: "save", page: "boese", token: TOKEN }, ps)).status === 403 && (await call("POST", "/web/kofi", { op: "list" })).status === 401);
let r = await call("POST", "/web/kofi", { op: "save", page: "ko-fi.com/jenoxx", token: TOKEN }, os);
ok("eingerichtet", r.page === "jenoxx" && r.token === true && !r.seen && /\/pay\/kofi$/.test(r.hook), r);
ok("Schluessel kommt nie zurueck", !JSON.stringify(r).includes(TOKEN));
ok("noch nicht fuer alle, solange Ko-fi sich nicht gemeldet hat", !(await call("GET", "/shop/catalog?a=1")).kofi && !p.perks().kofi);
ok("falscher Schluessel", (await pay({ verification_token: "x", message: "Minecraft: " + pn })) === 403);
ok("Probe-Meldung", (await pay({ kofi_transaction_id: "00000000-1111-2222-3333-444444444444", message: "Minecraft: " + pn })) === 200);
ok("Probe schenkt nichts", !p.perks().credit, p.perks().credit);
ok("jetzt fuer alle sichtbar", (await call("GET", "/shop/catalog?a=2")).kofi === "jenoxx");

ok("Zahlung angenommen", (await pay({ message: "Minecraft: " + pn, amount: "10.00", kofi_transaction_id: "A" })) === 200);
await sleep(300);
ok("Guthaben ist sofort da", p.perks().credit === 1000 && p.perks().kofi === "jenoxx", p.perks());
ok("Geschenk-Fenster im Spiel", !!p.last("GIFT"));
await pay({ message: "Minecraft: " + pn, amount: "10.00", kofi_transaction_id: "A", message_id: "anders" });
await Promise.all([1, 2, 3].map(() => pay({ message: pn, amount: "2.00", kofi_transaction_id: "B" })));
await sleep(300);
ok("dieselbe Meldung zaehlt nur einmal", p.perks().credit === 1200, p.perks().credit);
await pay({ message: "Minecraft: Gibtsnicht99", amount: "4.00", kofi_transaction_id: "C" });
await pay({ message: "Minecraft: " + pn, amount: "5.00", currency: "USD", kofi_transaction_id: "D" });
await sleep(300);
r = await call("POST", "/web/kofi", { op: "list" }, os);
ok("unklare Zahlungen und andere Waehrungen bleiben offen", r.open.length === 2 && p.perks().credit === 1200, r);
ok("keine E-Mail gespeichert", !JSON.stringify(r).includes("@example"));
ok("unbekannter Spieler", (await call("POST", "/web/kofi", { op: "give", ref: "C", name: "Gibtsnicht99" }, os)).status === 400);
ok("fremde Waehrung braucht einen Betrag", (await call("POST", "/web/kofi", { op: "give", ref: "D", name: pn }, os)).status === 400);
await call("POST", "/web/kofi", { op: "give", ref: "C", name: pn }, os);
r = await call("POST", "/web/kofi", { op: "give", ref: "D", name: pn, euro: "4,50" }, os);
await sleep(300);
ok("zugeordnet", p.perks().credit === 2050 && !r.open.length && r.last.length === 4, [p.perks().credit, r]);
ok("nicht zweimal zuordnen", (await call("POST", "/web/kofi", { op: "give", ref: "C", name: pn }, os)).status === 400);
ok("kaputte Meldung", (await fetch(base + "/pay/kofi", { method: "POST", body: "quatsch" })).status === 400 && (await pay({ amount: "-5" })) === 400);
r = await call("POST", "/web/buy", { item: "emote:guitar" }, ps);
ok("mit dem Guthaben einkaufen", r.ok === true || /does not exist/.test(r.error), r);
r = await call("POST", "/web/kofi", { op: "save", page: "", token: "" }, os);
ok("wieder ausschalten", !r.page && !r.token && (await pay({ message: pn })) === 403 && !(await call("GET", "/shop/catalog?a=3")).kofi, r);
console.log(failed ? failed + " Fehler" : "Alles in Ordnung");
process.exit(failed ? 1 : 0);
