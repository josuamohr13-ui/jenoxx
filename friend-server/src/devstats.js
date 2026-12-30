/*
 * Dev JenoXx: die Seite "Statistik". Alles zaehlt der Server selbst aus dem, was er ohnehin sieht (Version, Spielzeit, Kaeufe).
 * Nur der Teil "Technik" (System, RAM, Grafikkarte, Mods) kommt vom Launcher, und nur von Spielern, die dort Ja gesagt haben.
 */
import { CATALOG } from "./shop.js";
import { beta } from "./devfix.js";

export const DAY = 24 * 3600 * 1000;
export const day = (t) => new Date(t).toISOString().slice(0, 10);
export const priceOf = (p) => (p.cents === null || p.cents === undefined ? (CATALOG[p.item] || { price: 0 }).price : p.cents);
export const label = (k) => (CATALOG[k] || {}).name || k;
const hrs = (s) => Math.round((s || 0) / 360) / 10;
const short = (v) => (beta(v) ? "beta." + beta(v) : v || "unbekannt");
const count = (m, k, n = 1) => m.set(k, (m.get(k) || 0) + n);
const top = (m, n) => [...m].sort((a, b) => b[1] - a[1]).slice(0, n).map(([k, c]) => ({ k, n: c }));

/** Neueste JenoXx-Version, die jemand spielt. Test-Versionen vom Rechner des Besitzers koennen hoeher sein, deshalb mindestens zwei Spieler oder die hoechste ueberhaupt. */
export function newest(h) {
	const m = new Map();
	for (const r of h.all("SELECT version AS v, COUNT(*) AS n FROM play GROUP BY version")) if (beta(r.v)) count(m, beta(r.v), r.n);
	const s = [...m].sort((a, b) => b[0] - a[0]);
	return (s.find((x) => x[1] > 1) || s[0] || [0])[0];
}

/** Woertlich: wer kam nach n Tagen wieder? Nur Spieler, bei denen schon n Tage vorbei sind. */
function back(h, now, n) {
	const r = h.one("SELECT COUNT(*) AS a, SUM(EXISTS (SELECT 1 FROM playdays d WHERE d.uid = p.uid AND d.day >= date(p.first / 1000, 'unixepoch', '+" + n + " days'))) AS b FROM play p WHERE p.first > ? AND p.first < ?", now - 90 * DAY, now - n * DAY);
	return { of: r.a || 0, n: r.b || 0 };
}

export function stats(h, days, level) {
	const now = Date.now(), from = day(now - (days - 1) * DAY), before = day(now - (2 * days - 1) * DAY), one = (q, ...a) => h.one(q, ...a) || {}, N = newest(h);
	const sum = (a, b) => one("SELECT COUNT(DISTINCT uid) AS n, SUM(secs) AS s FROM playdays WHERE day >= ? AND day < ?", a, b), cur = sum(from, "9"), old = sum(before, from);
	// Verlauf
	const act = new Map(h.all("SELECT day, COUNT(*) AS n, SUM(secs) AS s FROM playdays WHERE day >= ? GROUP BY day", from).map((r) => [r.day, r]));
	const fresh = new Map(h.all("SELECT date(first / 1000, 'unixepoch') AS d, COUNT(*) AS n FROM play WHERE first >= ? GROUP BY d", now - days * DAY).map((r) => [r.d, r.n]));
	const crash = new Map(h.all("SELECT day, SUM(n) AS n FROM bugdays WHERE kind = 'crash' AND day >= ? GROUP BY day", from).map((r) => [r.day, r.n]));
	const peak = new Map(h.all("SELECT day, n FROM peaks WHERE day >= ?", from).map((r) => [r.day, r.n]));
	const line = [];
	for (let i = days - 1; i >= 0; i--) {
		const d = day(now - i * DAY), a = act.get(d) || {};
		line.push({ d, n: a.n || 0, h: hrs(a.s), f: fresh.get(d) || 0, c: crash.get(d) || 0, p: peak.get(d) || 0 });
	}
	// Versionen: Spieler, Stunden, Abstuerze
	const table = (col, name) => {
		const m = new Map(), row = (k) => m.get(k) || m.set(k, { k, u: new Set(), s: 0, c: 0 }).get(k);
		for (const r of h.all("SELECT " + col + " AS k, uid, SUM(secs) AS s FROM verdays WHERE day >= ? GROUP BY k, uid", from)) { const x = row(name(r.k)); x.u.add(r.uid); x.s += r.s; }
		for (const r of h.all("SELECT " + col + " AS k, SUM(n) AS n FROM bugdays WHERE kind = 'crash' AND day >= ? GROUP BY k", from)) row(name(r.k)).c += r.n;
		const all = [...m.values()].reduce((a, x) => a + x.s, 0) || 1;
		return [...m.values()].sort((a, b) => b.s - a.s || b.c - a.c).slice(0, 20).map((x) => ({ k: x.k, n: x.u.size, h: hrs(x.s), p: Math.round((x.s / all) * 1000) / 10, c: x.c, r: x.s >= 36000 ? Math.round((x.c / (x.s / 360000)) * 10) / 10 : null }));
	};
	const mc = table("mc", (k) => k || "unbekannt"), mod = table("v", short), newestN = one("SELECT COUNT(*) AS n FROM play WHERE instr(version, ?) > 0 AND uid IN (SELECT uid FROM playdays WHERE day >= ?)", "beta." + N + "+", from).n || 0;
	// Beide zusammen: welche Kombination wird gespielt
	const pair = h.all("SELECT v, mc, COUNT(DISTINCT uid) AS n, SUM(secs) AS s FROM verdays WHERE day >= ? GROUP BY v, mc ORDER BY s DESC LIMIT 6", from).map((r) => ({ k: short(r.v) + " auf " + (r.mc || "?"), n: r.n, h: hrs(r.s) }));
	const starts = one("SELECT SUM(secs) AS s, SUM(starts) AS n FROM play"), active = cur.n || 0;
	const out = {
		days, newest: N, active, activeOld: old.n || 0, hours: hrs(cur.s), hoursOld: hrs(old.s), fresh: line.reduce((a, d) => a + d.f, 0), freshOld: one("SELECT COUNT(*) AS n FROM play WHERE first >= ? AND first < ?", now - 2 * days * DAY, now - days * DAY).n || 0,
		perDay: active ? Math.round(line.reduce((a, d) => a + d.n, 0) / days * 10) / 10 : 0, session: starts.n ? Math.round(starts.s / starts.n) : 0, perPlayer: active ? Math.round((cur.s || 0) / active) : 0,
		crashes: line.reduce((a, d) => a + d.c, 0), crashUsers: one("SELECT COUNT(DISTINCT x.uid) AS n FROM bugusers x JOIN bugs b ON b.sig = x.sig WHERE b.kind = 'crash' AND x.time > ?", now - days * DAY).n || 0,
		line, mc, mod, pair, newestN, back1: back(h, now, 1), back7: back(h, now, 7), back30: back(h, now, 30),
		hoursOf: h.all("SELECT h, secs AS s FROM usehours WHERE h >= ?", from + "T00"),
		tops: h.all("SELECT u.name AS n, SUM(d.secs) AS s, COUNT(*) AS d FROM playdays d JOIN users u ON u.id = d.uid WHERE d.day >= ? GROUP BY d.uid ORDER BY s DESC LIMIT 10", from),
		lost: h.all("SELECT u.name AS n, p.secs AS s, u.seen AS t FROM play p JOIN users u ON u.id = p.uid WHERE p.secs > 18000 AND u.seen < ? ORDER BY p.secs DESC LIMIT 8", now - 14 * DAY),
	};
	// Cosmetics, die gerade getragen werden (zuletzt gesehen)
	const worn = new Map();
	for (const r of h.all("SELECT w.code FROM worn w JOIN users u ON u.id = w.uid WHERE u.seen > ?", now - Math.max(30, days) * DAY)) for (const c of new Set(r.code.split(",").map((x) => (x.split(":")[1] || "").split("@")[0]))) if (c) count(worn, c);
	out.worn = top(worn, 10).map((x) => ({ k: label("item:" + x.k) === "item:" + x.k ? x.k.replace(/_/g, " ") : label("item:" + x.k), n: x.n }));
	// Technik (freiwillig)
	const T = { os: new Map(), ram: new Map(), pram: new Map(), gpu: new Map(), brand: new Map(), launcher: new Map(), mods: new Map(), names: new Map(), n: 0, m: 0 };
	for (const r of h.all("SELECT data FROM tech WHERE time > ?", now - 90 * DAY)) {
		const t = JSON.parse(r.data);
		T.n++;
		if (t.os) count(T.os, t.os);
		if (t.ram) count(T.ram, t.ram);
		if (t.pram) count(T.pram, t.pram);
		if (t.gpu) { count(T.gpu, t.gpu); count(T.brand, /nvidia|geforce|quadro|rtx|gtx/i.test(t.gpu) ? "NVIDIA" : /amd|radeon/i.test(t.gpu) ? "AMD" : /intel/i.test(t.gpu) ? "Intel" : /apple/i.test(t.gpu) ? "Apple" : "Andere"); }
		if (t.lv) count(T.launcher, short(t.lv));
		if (t.mods && t.mods.length) T.m++;
		for (const [id, name] of t.mods || []) { count(T.mods, id); T.names.set(id, name); }
	}
	out.tech = { n: T.n, mods: T.m, os: top(T.os, 6), brand: top(T.brand, 5), gpu: top(T.gpu, 8), launcher: top(T.launcher, 6), ram: [...T.ram].sort((a, b) => a[0] - b[0]).map(([k, n]) => ({ k: k + " GB", n })), pram: [...T.pram].sort((a, b) => a[0] - b[0]).map(([k, n]) => ({ k: k + " GB", n })), list: top(T.mods, 25).map((x) => ({ k: T.names.get(x.k), n: x.n })) };
	if (level >= 2) out.shop = shop(h, now, days);
	return out;
}

function shop(h, now, days) {
	const all = h.all("SELECT uid, item, buyer, time, cents FROM payments ORDER BY time DESC"), since = now - days * DAY, mine = all.filter((p) => p.time > since), old = all.filter((p) => p.time <= since && p.time > since - days * DAY);
	const total = (a) => a.reduce((s, p) => s + priceOf(p), 0), items = new Map(), kinds = new Map(), by = new Map(), line = new Map();
	const kind = (k) => (k.startsWith("plus_") ? "JenoXx+" : k.startsWith("emote:") ? "Emotes" : k.startsWith("set:") ? "Sets" : "Cosmetics");
	for (const p of mine) {
		const c = priceOf(p), x = items.get(p.item) || { k: label(p.item), n: 0, c: 0 };
		x.n++; x.c += c; items.set(p.item, x);
		count(kinds, kind(p.item), c);
		count(line, day(p.time), c);
	}
	for (const p of all) count(by, p.buyer || p.uid, priceOf(p));
	const players = h.one("SELECT COUNT(*) AS n FROM users").n || 1;
	return {
		sum: total(mine), old: total(old), n: mine.length, avg: mine.length ? Math.round(total(mine) / mine.length) : 0, buyers: by.size, rate: Math.round((by.size / players) * 1000) / 10, gifts: mine.filter((p) => p.buyer && p.buyer !== p.uid).length, guess: mine.some((p) => p.cents === null),
		line: Array.from({ length: days }, (_, i) => { const d = day(now - (days - 1 - i) * DAY); return { d, e: (line.get(d) || 0) / 100 }; }),
		items: [...items.values()].sort((a, b) => b.c - a.c).slice(0, 12), kinds: top(kinds, 4), best: top(by, 5).map((x) => ({ k: h.display(x.k), n: x.n })),
		ending: h.all("SELECT uid, plus_until AS t FROM perks WHERE plus_until > ? AND plus_until < ? ORDER BY plus_until LIMIT 10", now, now + 7 * DAY).map((r) => ({ n: h.display(r.uid), t: r.t })),
	};
}

/** "Das fällt auf": kurze Saetze fuer die Uebersicht. go = Seite, auf der man mehr sieht. */
export function insights(h) {
	const now = Date.now(), week = day(now - 6 * DAY), out = [], N = newest(h), add = (kind, text, go) => out.push({ kind, text, go }), pct = (a, b) => Math.round((a / b) * 100);
	const spikes = h.all("SELECT b.sig, b.title, SUM(d.n) AS n FROM bugdays d JOIN bugs b ON b.sig = d.sig WHERE d.day >= ? AND b.status != 'fixed' AND b.kind != 'report' GROUP BY b.sig ORDER BY n DESC LIMIT 1", day(now - DAY))[0];
	if (spikes && spikes.n >= 3) add("bad", `„${spikes.title}“ kam seit gestern ${spikes.n}×.`, "bug:" + spikes.sig);
	const back = h.one("SELECT COUNT(*) AS n FROM bugs WHERE status = 'back'").n;
	if (back) add("bad", back === 1 ? "Ein behobener Fehler ist wieder da." : `${back} behobene Fehler sind wieder da.`, "bugs");
	const rows = h.all("SELECT mc, COUNT(DISTINCT uid) AS n, SUM(secs) AS s FROM verdays WHERE day >= ? GROUP BY mc ORDER BY s DESC", week), all = rows.reduce((a, r) => a + r.s, 0);
	if (all > 0) add("info", `${pct(rows[0].s, all)} % der Spielzeit läuft auf Minecraft ${rows[0].mc || "?"}.`, "stats");
	const act = h.all("SELECT version AS v FROM play WHERE uid IN (SELECT uid FROM playdays WHERE day >= ?)", week), old = act.filter((r) => beta(r.v) && beta(r.v) < N).length;
	if (act.length && N) add(old * 2 > act.length ? "warn" : "good", old ? `${old} von ${act.length} aktiven Spielern haben noch nicht beta.${N}.` : `Alle aktiven Spieler haben beta.${N}.`, "stats");
	const a = h.one("SELECT COUNT(DISTINCT uid) AS n FROM playdays WHERE day >= ?", week).n, b = h.one("SELECT COUNT(DISTINCT uid) AS n FROM playdays WHERE day >= ? AND day < ?", day(now - 13 * DAY), week).n;
	if (a && b && a !== b) add(a > b ? "good" : "warn", `Diese Woche ${Math.abs(a - b)} aktive Spieler ${a > b ? "mehr" : "weniger"} als letzte Woche.`, "stats");
	const work = h.one("SELECT COUNT(*) AS n FROM fixes WHERE state = 'done' AND stime > ?", now - 7 * DAY).n;
	if (work) add("good", work === 1 ? "Eine Lösung wurde diese Woche angewendet." : `${work} Lösungen wurden diese Woche angewendet.`, "bugs");
	return out.slice(0, 6);
}
