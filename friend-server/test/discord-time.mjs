// Ablauf von JenoXx+ mit vorgestellter Uhr (ohne Server).  node test/discord-time.mjs
import { DatabaseSync } from "node:sqlite";
import { DiscordBot, DISCORD_TABLES } from "../src/discord.js";
let failed = 0, now = Date.now(), down = false, calls = 0;
const ok = (c, m) => { console.log((c ? "  ok   " : "  FAIL ") + m); if (!c) failed++; };
const DAY = 864e5, members = new Map();
Date.now = () => now;
globalThis.fetch = async (u, o) => {
	calls++;
	const m = /members\/(\w+)\/roles/.exec(u);
	if (down) return Response.json({}, { status: 429 });
	if (!members.has(m[1])) return Response.json({ code: 10007 }, { status: 404 });
	members.set(m[1], o.method === "PUT");
	return new Response(null, { status: 204 });
};
const db = new DatabaseSync(":memory:");
db.exec("CREATE TABLE perks (uid TEXT PRIMARY KEY, plus_until INTEGER NOT NULL DEFAULT 0, discord TEXT, discord_name TEXT, role INTEGER NOT NULL DEFAULT 0);" + DISCORD_TABLES);
const hub = {
	env: { DISCORD_BOT_TOKEN: "t" }, wake: Infinity,
	sql: { exec: (q, ...a) => db.prepare(q).run(...a) },
	all: (q, ...a) => db.prepare(q).all(...a), one: (q, ...a) => db.prepare(q).get(...a),
	perkRow: (u) => hub.one("SELECT * FROM perks WHERE uid = ?", u), ownerId: () => "owner",
	hasPlus: (u) => { const r = hub.perkRow(u); return !!r && (r.plus_until === -1 || r.plus_until > now); },
	sendPerks() {}, notice() {}, online: () => false, wakeBy(t) { hub.wake = Math.min(hub.wake, t); },
};
const bot = new DiscordBot(hub);
bot.set("state", "ready"); bot.set("guild", "g"); bot.set("role", "r");
const add = (u, until) => { hub.sql.exec("INSERT INTO perks (uid, plus_until, discord) VALUES (?, ?, ?)", u, until, u); members.set(u, false); };
add("monat", now + 31 * DAY); add("immer", -1); add("ohne", 0);
await bot.sweep();
ok(members.get("monat") && members.get("immer") && !members.get("ohne"), "Rolle nur mit JenoXx+");
now += 31 * DAY - 20 * 60000;
ok(bot.next(now) === now + 20 * 60000 + 5000, "wacht genau zum Ablauf auf");
await bot.sweep(); ok(members.get("monat"), "20 Minuten vorher: Rolle noch da");
now = bot.next(now); down = true; await bot.sweep();
ok(members.get("monat") && hub.perkRow("monat").role === 1 && hub.wake <= now + 120000, "Discord bremst: in 2 Minuten nochmal");
down = false; now += 120000; await bot.sweep();
ok(!members.get("monat") && members.get("immer"), "abgelaufen: Rolle weg, fuer immer bleibt");
hub.sql.exec("UPDATE perks SET plus_until = ? WHERE uid = 'monat'", now + 366 * DAY); await bot.sync("monat");
ok(members.get("monat"), "verlaengert: Rolle wieder da");
members.set("immer", false); now += 25 * 3600e3; await bot.sweep();
ok(members.get("immer"), "Rolle von Hand entfernt oder neu beigetreten: am naechsten Tag wieder da");
for (let i = 0; i < 90; i++) add("viele" + i, -1);
calls = 0; hub.wake = Infinity; await bot.sweep();
ok(calls <= 30 && hub.wake < Infinity, "viele auf einmal: hoechstens 30 Anfragen je Durchlauf (" + calls + ")");
for (let i = 0; i < 6; i++) { now += 120000; await bot.sweep(); }
ok([...members].filter(([k, v]) => k.startsWith("viele") && v).length === 90, "alle 90 kommen dran");
calls = 0; now += 60000; await bot.sweep(); ok(calls === 0, "nichts zu tun: keine Anfragen");
console.log(failed ? failed + " FAILED" : "all ok"); process.exit(failed ? 1 : 0);
