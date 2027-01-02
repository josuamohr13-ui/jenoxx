/*
 * "Dev JenoXx": Uebersicht fuer den Besitzer und sein Team (Seite website/dev/, Programm dev-app/).
 *
 * Anmeldung wie im Shop (weblogin.js); wer hinein darf, prueft nur der Server:
 *   3 = Besitzer (alles, auch vergeben)   2 = Developer (alles ansehen)   1 = Moderator (Spieler und Fehler, kein Geld)
 * Der Zugang ist getrennt von den Rollen-Sternen: die sind nur Schmuck und geben keine Rechte.
 *
 *   POST /dev/api/<op>   (Authorization: Bearer <session>), op siehe DevDesk.run
 *
 * Spielzeit zaehlt der Server selbst, solange das Spiel verbunden ist (ab dem Zeitpunkt, an dem es diese Datei gibt).
 * Gesamtzeit (Tabelle online) = Spiel oder Launcher offen, beides gleichzeitig zaehlt einmal; sie beginnt mit der bisherigen Spielzeit.
 * Was davor war, kennt nur der Launcher des Spielers: er schickt seine gesamte Spielzeit als eine Zahl (TIME, Tabelle launchertime), wenn der Spieler Ja gesagt hat.
 * Fehlerberichte kommen vom Spiel oder Launcher, nur wenn der Spieler zustimmt. Dazu gehoeren Log und Mod-Liste (gepackt);
 * Chat, Server, Ordner und Namen sind dort schon entfernt. Je Fehler bleiben die letzten 6 Berichte, hoechstens 30 Tage.
 * Loesungen (Tabelle fixes): das Team schickt sie an Betroffene, bei eindeutigen Abstuerzen auch von selbst (devset autofix). Der Launcher
 * zeigt sie an, geaendert wird erst nach einem Klick des Spielers. Danach meldet er FIXANS, so sieht man, ob es geholfen hat.
 * Computer und Mods (Tabelle tech): nur von Spielern, die im Launcher Ja gesagt haben; beim Ausschalten wird es geloescht.
 */
import { CATALOG, payMethods } from "./shop.js";
import { STEPS, analyze, beta, cleanSteps, diagnose, unpack } from "./devfix.js";
import { advise, clues } from "./devbot.js";
import { DAY, day, insights, label, newest, priceOf, stats } from "./devstats.js";

export const DEV_TABLES = `
	CREATE TABLE IF NOT EXISTS play (uid TEXT PRIMARY KEY, secs INTEGER NOT NULL DEFAULT 0, starts INTEGER NOT NULL DEFAULT 0, first INTEGER, version TEXT, mc TEXT);
	CREATE TABLE IF NOT EXISTS online (uid TEXT PRIMARY KEY, secs INTEGER NOT NULL DEFAULT 0);
	CREATE TABLE IF NOT EXISTS launchertime (uid TEXT PRIMARY KEY, secs INTEGER NOT NULL);
	CREATE TABLE IF NOT EXISTS playdays (day TEXT NOT NULL, uid TEXT NOT NULL, secs INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (day, uid));
	CREATE TABLE IF NOT EXISTS bugs (sig TEXT PRIMARY KEY, kind TEXT NOT NULL, title TEXT NOT NULL, count INTEGER NOT NULL DEFAULT 0, first INTEGER, last INTEGER, status TEXT NOT NULL DEFAULT 'open', note TEXT NOT NULL DEFAULT '', sample TEXT NOT NULL, versions TEXT NOT NULL DEFAULT '{}');
	CREATE TABLE IF NOT EXISTS bugusers (sig TEXT NOT NULL, uid TEXT NOT NULL, time INTEGER, PRIMARY KEY (sig, uid));
	CREATE TABLE IF NOT EXISTS bugreports (rid TEXT PRIMARY KEY, sig TEXT NOT NULL, uid TEXT NOT NULL, time INTEGER NOT NULL, kind TEXT NOT NULL, v TEXT, mc TEXT, text TEXT NOT NULL);
	CREATE INDEX IF NOT EXISTS bugreports_sig ON bugreports (sig, time);
	CREATE TABLE IF NOT EXISTS buglogs (rid TEXT NOT NULL, i INTEGER NOT NULL, data TEXT NOT NULL, PRIMARY KEY (rid, i));
	CREATE TABLE IF NOT EXISTS bugdays (day TEXT NOT NULL, sig TEXT NOT NULL, kind TEXT NOT NULL, v TEXT NOT NULL, mc TEXT NOT NULL, n INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (day, sig, v, mc));
	CREATE TABLE IF NOT EXISTS verdays (day TEXT NOT NULL, uid TEXT NOT NULL, v TEXT NOT NULL, mc TEXT NOT NULL, secs INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (day, uid, v, mc));
	CREATE TABLE IF NOT EXISTS usehours (h TEXT PRIMARY KEY, secs INTEGER NOT NULL DEFAULT 0);
	CREATE TABLE IF NOT EXISTS peaks (day TEXT PRIMARY KEY, n INTEGER NOT NULL);
	CREATE TABLE IF NOT EXISTS tech (uid TEXT PRIMARY KEY, time INTEGER NOT NULL, data TEXT NOT NULL);
	CREATE TABLE IF NOT EXISTS worn (uid TEXT PRIMARY KEY, code TEXT NOT NULL);
	CREATE TABLE IF NOT EXISTS fixes (id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL, sig TEXT NOT NULL, kind TEXT NOT NULL, why TEXT NOT NULL, steps TEXT NOT NULL, text TEXT NOT NULL, v TEXT NOT NULL, mc TEXT NOT NULL, src TEXT NOT NULL, time INTEGER NOT NULL, state TEXT NOT NULL DEFAULT 'sent', stime INTEGER);
	CREATE INDEX IF NOT EXISTS fixes_uid ON fixes (uid, state);
	CREATE INDEX IF NOT EXISTS fixes_sig ON fixes (sig, time);
	CREATE TABLE IF NOT EXISTS devset (k TEXT PRIMARY KEY, v TEXT NOT NULL);
	CREATE TABLE IF NOT EXISTS team (uid TEXT PRIMARY KEY, name TEXT NOT NULL, level INTEGER NOT NULL, since INTEGER);
`;

const json = (v, status = 200) => Response.json(v, { status, headers: { "cache-control": "no-store" } });
const NAME = /^[A-Za-z0-9_]{1,16}$/;

/** Weg im Worker. null = nicht zustaendig. */
export async function devRoute(request, env, url, path, sha) {
	if (!path.startsWith("/dev/api/")) return null;
	if (request.method !== "POST") return json({ error: "POST erwartet" }, 405);
	if (Number(request.headers.get("content-length") || 0) > 8192) return json({ error: "zu gross" }, 413);
	const m = /^Bearer ([a-f0-9]{64})$/.exec(request.headers.get("authorization") || "");
	if (!m) return json({ error: "Nicht angemeldet" }, 401);
	const body = (await request.json().catch(() => null)) || {};
	const r = await env.HUB.get(env.HUB.idFromName("global")).fetch("https://hub/devdesk", { method: "POST", body: JSON.stringify({ op: path.slice(9), body, session: await sha(m[1]) }) });
	return json(await r.json(), r.status);
}

function hash(s) {
	let a = 0x811c9dc5, b = 0x1000193;
	for (let i = 0; i < s.length; i++) {
		a = Math.imul(a ^ s.charCodeAt(i), 16777619);
		b = Math.imul(b ^ s.charCodeAt(s.length - 1 - i), 2246822519);
	}
	return (a >>> 0).toString(16).padStart(8, "0") + (b >>> 0).toString(16).padStart(8, "0");
}

/** Gehoert zum FriendHub. */
export class DevDesk {
	constructor(hub) {
		this.hub = hub;
		this.sent = new Map();
		this.heard = new WeakMap(); // letztes PING je Verbindung
		// cents: wirklich bezahlter Betrag (vorher nicht gespeichert). mods/ana: Mod-IDs und Analyse eines Berichts. fixedin: ab dieser Version behoben
		for (const c of ["payments ADD COLUMN cents INTEGER", "bugreports ADD COLUMN mods TEXT", "bugreports ADD COLUMN ana TEXT", "bugs ADD COLUMN fixedin TEXT NOT NULL DEFAULT ''"]) try {
			hub.sql.exec("ALTER TABLE " + c);
		} catch (e) {} // gibt es schon
		if (!this.setting("verdays")) { // Tage von vorher: die zuletzt gespielte Version annehmen
			hub.sql.exec("INSERT OR IGNORE INTO verdays (day, uid, v, mc, secs) SELECT d.day, d.uid, COALESCE(p.version, ''), COALESCE(p.mc, ''), d.secs FROM playdays d JOIN play p ON p.uid = d.uid");
			this.set("verdays", day(Date.now()));
		}
	}

	setting(k) {
		return (this.hub.one("SELECT v FROM devset WHERE k = ?", k) || {}).v || "";
	}

	set(k, v) {
		this.hub.sql.exec("INSERT INTO devset (k, v) VALUES (?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v", k, String(v));
	}

	// ---------- Spielzeit ----------

	/** Das Spiel (nicht der Launcher) hat sich gemeldet. */
	game(ws, uid, version, mc) {
		const i = this.hub.info(ws), now = Date.now();
		version = String(version || "").replace(/[^0-9A-Za-z.+-]/g, "").slice(0, 32);
		mc = String(mc || "").replace(/[^0-9a-z.]/g, "").slice(0, 12);
		if (!i.since) this.hub.sql.exec("INSERT INTO play (uid, secs, starts, first, version, mc) VALUES (?, 0, 1, ?, ?, ?) ON CONFLICT(uid) DO UPDATE SET starts = starts + 1, version = excluded.version, mc = excluded.mc", uid, now, version, mc);
		this.hub.setInfo(ws, { ...i, since: i.since || now, game: version || "?", mc });
	}

	/** Zeit seit dem letzten Mal aufschreiben. Zwei Spiele gleichzeitig zaehlen nur einmal. */
	flush(ws, end = false) {
		const i = this.hub.info(ws), now = Date.now();
		if (!i.since || !i.uid) return;
		const first = this.hub.ctx.getWebSockets("conn").find((w) => w !== ws && this.hub.info(w).uid === i.uid && this.hub.info(w).since && this.hub.info(w).since <= i.since);
		const secs = first ? 0 : Math.min(86400, Math.round((now - i.since) / 1000));
		if (secs > 0) {
			this.hub.sql.exec("UPDATE play SET secs = secs + ? WHERE uid = ?", secs, i.uid);
			this.hub.sql.exec("INSERT INTO playdays (day, uid, secs) VALUES (?, ?, ?) ON CONFLICT(day, uid) DO UPDATE SET secs = secs + excluded.secs", day(now), i.uid, secs);
			this.hub.sql.exec("INSERT INTO verdays (day, uid, v, mc, secs) VALUES (?, ?, ?, ?, ?) ON CONFLICT(day, uid, v, mc) DO UPDATE SET secs = secs + excluded.secs", day(now), i.uid, i.game || "", i.mc || "", secs);
			this.hub.sql.exec("INSERT INTO usehours (h, secs) VALUES (?, ?) ON CONFLICT(h) DO UPDATE SET secs = secs + excluded.secs", new Date(now - Math.min(secs, 3600) * 500).toISOString().slice(0, 13), secs);
			for (const w of this.hub.ctx.getWebSockets("conn")) { // andere Fenster desselben Spielers ab jetzt
				const o = this.hub.info(w);
				if (w !== ws && o.uid === i.uid && o.since) this.hub.setInfo(w, { ...o, since: now });
			}
		}
		this.hub.setInfo(ws, { ...i, since: end ? 0 : now });
	}

	/** Verbunden, egal ob Spiel oder Launcher: ab hier laeuft die Gesamtzeit. */
	enter(ws) {
		const i = this.hub.info(ws);
		this.hub.sql.exec("INSERT OR IGNORE INTO online (uid, secs) VALUES (?1, COALESCE((SELECT secs FROM play WHERE uid = ?1), 0))", i.uid);
		this.hub.setInfo(ws, { ...i, on: Date.now() });
		this.hub.sql.exec("INSERT INTO peaks (day, n) VALUES (?, ?) ON CONFLICT(day) DO UPDATE SET n = MAX(n, excluded.n)", day(Date.now()), this.live().size);
	}

	/** Gesamtzeit aufschreiben. Mehrere Fenster gleichzeitig zaehlen nur einmal. */
	leave(ws, end = true) {
		const i = this.hub.info(ws), h = this.heard.get(ws);
		if (!i.on || !i.uid) return;
		// lange kein PING: der PC war im Ruhezustand, dann nur bis zum letzten zaehlen
		const to = h && Date.now() - h > 3 * 60 * 1000 ? Math.max(h, i.on) : Date.now(), others = this.hub.ctx.getWebSockets("conn").filter((w) => w !== ws && this.hub.info(w).uid === i.uid && this.hub.info(w).on);
		if (!others.some((w) => this.hub.info(w).on <= i.on)) {
			this.hub.sql.exec("UPDATE online SET secs = secs + ? WHERE uid = ?", Math.min(86400, Math.round((to - i.on) / 1000)), i.uid);
			for (const w of others) {
				const o = this.hub.info(w);
				if (o.on < to) this.hub.setInfo(w, { ...o, on: to });
			}
		}
		this.hub.setInfo(ws, { ...i, on: end ? 0 : Date.now() });
	}

	/** TIME: gesamte Spielzeit laut Launcher (bei mehreren PCs die groesste); -1 = nicht mehr zeigen. */
	time(uid, raw) {
		const n = Number(raw);
		if (n === -1) this.hub.sql.exec("DELETE FROM launchertime WHERE uid = ?", uid);
		else if (Number.isInteger(n) && n > 0 && n < 20 * 365 * 86400) this.hub.sql.exec("INSERT INTO launchertime (uid, secs) VALUES (?, ?) ON CONFLICT(uid) DO UPDATE SET secs = MAX(secs, excluded.secs)", uid, n);
	}

	/** TECH: System, RAM, Grafikkarte und Mods, nur wenn der Spieler im Launcher Ja gesagt hat; "-" = wieder loeschen. */
	tech(uid, raw) {
		if (raw === "-") return this.hub.sql.exec("DELETE FROM tech WHERE uid = ?", uid);
		let b;
		try {
			b = JSON.parse(raw);
		} catch (e) {
			return;
		}
		if (!b || typeof b !== "object") return;
		const str = (x, n) => String(x || "").replace(/[\u0000-\u001f<>]/g, "").trim().slice(0, n), int = (x, max) => (Number.isInteger(x) && x > 0 && x <= max ? x : 0);
		const mods = (Array.isArray(b.mods) ? b.mods : []).slice(0, 250).filter((m) => Array.isArray(m) && /^[a-z0-9_-]{2,64}$/.test(m[0])).map((m) => [m[0], str(m[1], 48) || m[0]]);
		this.hub.sql.exec("INSERT INTO tech (uid, time, data) VALUES (?, ?, ?) ON CONFLICT(uid) DO UPDATE SET time = excluded.time, data = excluded.data", uid, Date.now(), JSON.stringify({ os: str(b.os, 24), ram: int(b.ram, 4096), pram: int(b.pram, 4096), gpu: str(b.gpu, 60), lv: str(b.lv, 32), mods }));
	}

	/** Welche Cosmetics jemand traegt (sehen im Spiel ohnehin alle). */
	worn(uid, code) {
		if (code) this.hub.sql.exec("INSERT INTO worn (uid, code) VALUES (?, ?) ON CONFLICT(uid) DO UPDATE SET code = excluded.code", uid, code);
		else this.hub.sql.exec("DELETE FROM worn WHERE uid = ?", uid);
	}

	ping(ws) {
		const i = this.hub.info(ws), h = this.heard.get(ws);
		if (!i.on) this.enter(ws);
		else if (Date.now() - i.on > 10 * 60 * 1000 || (h && Date.now() - h > 3 * 60 * 1000)) this.leave(ws, false);
		this.heard.set(ws, Date.now());
		if (i.since && Date.now() - i.since > 10 * 60 * 1000) this.flush(ws);
	}

	// ---------- Fehlerberichte ----------

	bug(uid, kind, raw) {
		const now = Date.now(), t = (this.sent.get(uid) || []).filter((x) => now - x < 3600 * 1000);
		if (t.length >= 10 || !["crash", "report", "error"].includes(kind)) return { ok: false, quiet: kind === "error" };
		if (this.sent.size > 2000) this.sent.clear();
		this.sent.set(uid, [...t, now]);
		let b;
		try {
			b = JSON.parse(raw);
		} catch (e) {
			return { ok: false };
		}
		if (!b || typeof b !== "object") return { ok: false };
		if (this.hub.one("SELECT 1 AS x FROM bugreports WHERE rid = ?", String(b.r || ""))) return { ok: true, quiet: true }; // schon vom Launcher gemeldet
		const text = String(b.t || "").replace(/[\u0000-\u0008\u000b-\u001f]/g, "").slice(0, 6000);
		if (text.trim().length < 5) return { ok: false };
		const d = diagnose(kind, text), sig = hash(d.key), version = String(b.v || "?").slice(0, 32) + " / " + String(b.mc || "?").slice(0, 12);
		const sample = JSON.stringify({ t: text, v: b.v || "", mc: b.mc || "", mods: String(b.mods || "").slice(0, 1500), n: this.hub.display(uid) });
		const old = this.hub.one("SELECT versions, status, fixedin FROM bugs WHERE sig = ?", sig);
		const v = old ? JSON.parse(old.versions) : {};
		if (v[version] || Object.keys(v).length < 40) v[version] = (v[version] || 0) + 1;
		this.hub.sql.exec("INSERT INTO bugdays (day, sig, kind, v, mc, n) VALUES (?, ?, ?, ?, ?, 1) ON CONFLICT(day, sig, v, mc) DO UPDATE SET n = n + 1", day(now), sig, kind, String(b.v || "").slice(0, 32), String(b.mc || "").slice(0, 12));
		// behoben ab beta.N: aeltere Versionen haben den Fehler natuerlich noch
		const known = old && old.fixedin && beta(b.v) && beta(b.v) < beta(old.fixedin);
		if (old) {
			this.hub.sql.exec("UPDATE bugs SET count = count + 1, last = ?, sample = ?, versions = ?, status = CASE WHEN status = 'fixed' AND ? = 0 THEN 'back' ELSE status END WHERE sig = ?", now, sample, JSON.stringify(v), known ? 1 : 0, sig);
		} else {
			if (this.hub.one("SELECT COUNT(*) AS n FROM bugs").n >= 2000) this.hub.sql.exec("DELETE FROM bugs WHERE sig IN (SELECT sig FROM bugs ORDER BY last LIMIT 100)");
			this.hub.sql.exec("INSERT INTO bugs (sig, kind, title, count, first, last, sample, versions) VALUES (?, ?, ?, 1, ?, ?, ?, ?)", sig, kind, d.title, now, now, sample, JSON.stringify(v));
		}
		this.hub.sql.exec("INSERT OR REPLACE INTO bugusers (sig, uid, time) VALUES (?, ?, ?)", sig, uid, now);
		if (/^[a-f0-9]{16}$/.test(b.r || "")) {
			this.hub.sql.exec("INSERT INTO bugreports (rid, sig, uid, time, kind, v, mc, text) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", b.r, sig, uid, now, kind, String(b.v || "").slice(0, 32), String(b.mc || "").slice(0, 12), text);
			this.hub.sql.exec("DELETE FROM bugreports WHERE time < ? OR (sig = ? AND rid NOT IN (SELECT rid FROM bugreports WHERE sig = ? ORDER BY time DESC LIMIT 6)) OR rid IN (SELECT rid FROM bugreports ORDER BY time DESC LIMIT -1 OFFSET 600)", now - 30 * DAY, sig, sig);
			this.hub.sql.exec("DELETE FROM buglogs WHERE rid NOT IN (SELECT rid FROM bugreports)");
			setTimeout(() => this.look(b.r, true).catch((e) => console.log("Analyse: " + e)), 2500); // gleich kommt noch das Log
		}
		return { ok: true, quiet: kind === "error" || b.q === 1 };
	}

	/** BUGLOG id nummer daten: nur zum eigenen, gerade erst geschickten Bericht. */
	bugLog(uid, p) {
		const i = Number(p[2]);
		if (!/^[a-f0-9]{16}$/.test(p[1] || "") || !Number.isInteger(i) || i < 0 || i > 11 || !/^[A-Za-z0-9_-]{1,7600}$/.test(p[3] || "")) return;
		if (!this.hub.one("SELECT 1 AS x FROM bugreports WHERE rid = ? AND uid = ? AND time > ?", p[1], uid, Date.now() - 600000)) return;
		this.hub.sql.exec("INSERT OR IGNORE INTO buglogs (rid, i, data) VALUES (?, ?, ?)", p[1], i, p[3]);
	}

	/** Bericht mit Log pruefen und das Ergebnis merken. auto: eindeutige Loesung gleich an den Spieler schicken. */
	async look(rid, auto) {
		const h = this.hub, r = h.one("SELECT * FROM bugreports WHERE rid = ?", rid);
		if (!r) return null;
		const parts = h.all("SELECT data FROM buglogs WHERE rid = ? ORDER BY i", rid);
		let d = { log: "", crash: "", mods: [] };
		if (parts.length) try {
			d = await unpack(parts.map((x) => x.data).join(""));
		} catch (e) {} // unvollstaendig: dann nur mit dem Text
		h.sql.exec("UPDATE bugreports SET mods = ? WHERE rid = ?", JSON.stringify(d.mods.map((m) => m[0])), rid);
		const ana = analyze({ kind: r.kind, text: r.text, v: r.v, mc: r.mc, ...d }, newest(h), this.common(r.sig));
		ana.clues = clues({ text: r.text, ...d });
		h.sql.exec("UPDATE bugreports SET ana = ? WHERE rid = ?", JSON.stringify(ana), rid);
		if (auto && r.kind === "crash" && ana.sure === 3 && ana.steps.length && this.setting("autofix") !== "0" && !h.one("SELECT 1 AS x FROM fixes WHERE uid = ? AND sig = ? AND time > ?", r.uid, r.sig, Date.now() - 14 * DAY)) this.sendFix({ uid: r.uid, sig: r.sig, kind: "fix", why: ana.rule, steps: ana.steps, mc: r.mc, src: "auto" });
		return ana;
	}

	/** Mods, die alle Berichte dieses Fehlers haben, die anderen Spieler aber meistens nicht. */
	common(sig) {
		const rows = this.hub.all("SELECT sig, uid, mods FROM bugreports WHERE mods IS NOT NULL AND mods != '[]' ORDER BY time DESC LIMIT 200"), mine = rows.filter((r) => r.sig === sig), other = new Map();
		if (new Set(mine.map((r) => r.uid)).size < 2) return []; // ein Spieler allein beweist nichts
		for (const r of rows) if (r.sig !== sig && !other.has(r.uid)) other.set(r.uid, new Set(JSON.parse(r.mods)));
		for (const r of this.hub.all("SELECT uid, data FROM tech ORDER BY time DESC LIMIT 200")) if (!other.has(r.uid) && !mine.some((m) => m.uid === r.uid)) other.set(r.uid, new Set((JSON.parse(r.data).mods || []).map((m) => m[0])));
		if (other.size < 3) return [];
		const sets = mine.map((r) => new Set(JSON.parse(r.mods))), rate = (id) => [...other.values()].filter((s) => s.has(id)).length / other.size;
		return [...sets[0]].filter((id) => sets.every((s) => s.has(id)) && rate(id) < 0.4).sort((a, b) => rate(a) - rate(b)).slice(0, 5);
	}

	// ---------- Loesungen ----------

	/** kind: fix = Loesung mit Schritten, work = wir sind dran, fixed = behoben (v = ab Version), msg = nur Text */
	sendFix(f) {
		const h = this.hub;
		h.sql.exec("DELETE FROM fixes WHERE time < ?", Date.now() - 120 * DAY);
		if (h.one("SELECT COUNT(*) AS n FROM fixes WHERE uid = ? AND state IN ('sent', 'seen')", f.uid).n >= 10) h.sql.exec("DELETE FROM fixes WHERE id = (SELECT MIN(id) FROM fixes WHERE uid = ? AND state IN ('sent', 'seen'))", f.uid);
		// eine neue Nachricht zum selben Fehler ersetzt die alte, solange der Spieler nichts damit gemacht hat
		if (f.sig) h.sql.exec("DELETE FROM fixes WHERE uid = ? AND sig = ? AND state IN ('sent', 'seen')", f.uid, f.sig);
		h.sql.exec("INSERT INTO fixes (uid, sig, kind, why, steps, text, v, mc, src, time) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", f.uid, f.sig || "", f.kind, f.why || "", JSON.stringify(f.steps || []), f.text || "", f.v || "", f.mc || "", f.src, Date.now());
		const ws = h.sockets(f.uid), launcher = ws.filter((w) => h.info(w).fx);
		for (const w of launcher) this.showFixes(w, f.uid);
		if (!launcher.length && ws.length) for (const w of ws.filter((x) => h.info(x).game)) h.send(w, "NOTICE", this.b64("JenoXx has news about your crash report. Open the JenoXx launcher to see it."));
	}

	/** FIXES: der Launcher kann Loesungen anzeigen und fragt, ob es welche gibt. */
	fixes(ws, uid) {
		this.hub.setInfo(ws, { ...this.hub.info(ws), fx: 1 });
		this.showFixes(ws, uid);
	}

	showFixes(ws, uid) {
		const list = this.hub.all("SELECT f.id, f.kind, f.why, f.steps, f.text, f.v, f.mc, f.time, b.title, b.kind AS bk FROM fixes f LEFT JOIN bugs b ON b.sig = f.sig WHERE f.uid = ? AND f.state IN ('sent', 'seen') ORDER BY f.id", uid)
			.map((f) => ({ ...f, title: f.bk === "report" ? f.title : "", steps: JSON.parse(f.steps) })); // Titel nur bei eigenen Meldungen: das sind die Worte des Spielers
		if (list.length) this.hub.send(ws, "FIXES", this.b64(JSON.stringify(list)));
	}

	b64(s) {
		return btoa(String.fromCharCode(...new TextEncoder().encode(s))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
	}

	/** FIXANS id zustand: seen, done, no, undo, fine (war schon so) */
	fixAnswer(uid, id, state) {
		if (!["seen", "done", "no", "undo", "fine"].includes(state)) return;
		this.hub.sql.exec("UPDATE fixes SET state = ?, stime = ? WHERE id = ? AND uid = ? AND (? != 'seen' OR state = 'sent')", state, Date.now(), Number(id) || 0, uid, state);
	}

	/** Was aus einer Loesung wurde: sent, seen, no, undo, done, helped (danach gespielt, Fehler kam nicht mehr), again (kam wieder) */
	outcome(f) {
		if (f.state !== "done" || f.kind !== "fix") return f.state;
		if (this.hub.one("SELECT 1 AS x FROM bugusers WHERE sig = ? AND uid = ? AND time > ?", f.sig, f.uid, f.stime)) return "again";
		return this.hub.one("SELECT 1 AS x FROM playdays WHERE uid = ? AND day > ?", f.uid, day(f.stime)) ? "helped" : "done";
	}

	/** Wie oft die Loesung einer Regel geholfen hat. */
	record(why) {
		const o = { helped: 0, again: 0 };
		if (why) for (const f of this.hub.all("SELECT * FROM fixes WHERE why = ? AND state = 'done' AND kind = 'fix' ORDER BY id DESC LIMIT 200", why)) { const x = this.outcome(f); if (x in o) o[x]++; }
		return o;
	}

	/** Von der Seite: an einen Spieler oder an alle Betroffenen eines Fehlers. */
	send(from, b) {
		const kind = ["fix", "work", "fixed", "msg"].includes(b.kind) ? b.kind : "", sig = String(b.sig || ""), h = this.hub, text = String(b.text || "").replace(/[\u0000-\u0009\u000b-\u001f]/g, "").trim().slice(0, 500), steps = kind === "fix" ? cleanSteps(b.steps) : [];
		if (!kind || (kind === "msg" && text.length < 3)) return [{ error: "Schreib noch eine Nachricht dazu" }, 400];
		if (kind === "fix" && !steps.length) return [{ error: "Wähle mindestens einen Schritt aus" }, 400];
		if (sig && !h.one("SELECT 1 AS x FROM bugs WHERE sig = ?", sig)) return [{ error: "Diesen Fehler gibt es nicht mehr" }, 404];
		const one = String(b.name || "").toLowerCase(), to = one ? (h.user(one) ? [one] : []) : sig ? h.all("SELECT uid FROM bugusers WHERE sig = ? ORDER BY time DESC LIMIT 200", sig).map((r) => r.uid) : [];
		if (!to.length) return [{ error: "Kein Spieler gefunden" }, 404];
		const last = this.sentFix || (this.sentFix = new Map()), t = (last.get(from) || []).filter((x) => Date.now() - x < 3600 * 1000);
		if (t.length >= 60) return [{ error: "Das waren viele Nachrichten. Warte etwas." }, 429];
		last.set(from, [...t, Date.now()]);
		const mc = (uid) => (sig && (h.one("SELECT mc FROM bugreports WHERE sig = ? AND uid = ? ORDER BY time DESC", sig, uid) || {}).mc) || "";
		for (const uid of to) this.sendFix({ uid, sig, kind, why: String(b.why || "").replace(/[^a-z]/g, "").slice(0, 12), steps, text, v: beta(b.v) ? "beta." + beta(b.v) : "", mc: mc(uid), src: from });
		return [{ ok: true, n: to.length }, 200];
	}

	// ---------- Seite ----------

	level(uid) {
		if (uid === this.hub.ownerId()) return 3;
		const r = this.hub.one("SELECT level FROM team WHERE uid = ?", uid);
		return r ? r.level : 0;
	}

	async run(session, op, b) {
		const s = this.hub.one("SELECT name FROM websessions WHERE id = ? AND created > ?", session, Date.now() - 30 * DAY);
		if (!s) return [{ error: "Nicht angemeldet" }, 401];
		const uid = s.name.toLowerCase(), level = this.level(uid);
		if (!level) return [{ error: "Dieses Konto hat keinen Zugang", name: s.name }, 403];
		switch (op) {
			case "me": return [{ name: s.name, level, steps: STEPS }, 200];
			case "overview": return [{ ...this.overview(level), wishes: this.hub.creators.wishes().filter((w) => w.state === "open").length, ...(level === 3 ? { pay: await payMethods(this.hub.env) } : {}) }, 200];
			case "players": return [this.players(b, level), 200];
			case "player": return this.player(String(b.name || ""), level);
			case "bugs": return [this.bugPage(String(b.status || "open")), 200];
			case "stats": return [stats(this.hub, [7, 30, 90].includes(b.days) ? b.days : 30, level), 200];
			case "send": return this.send(uid, b);
			case "bug": return await this.bugOne(String(b.sig || ""));
			case "buglog": {
				const parts = this.hub.all("SELECT data FROM buglogs WHERE rid = ? ORDER BY i", String(b.rid || ""));
				return parts.length ? [{ data: parts.map((x) => x.data).join("") }, 200] : [{ error: "Zu diesem Bericht gibt es kein Log" }, 404];
			}
			case "wishes": return [{ list: this.hub.creators.wishes() }, 200];
			case "wishset": return this.hub.creators.wishSet(b.name, String(b.state || "")) ? [{ ok: true }, 200] : [{ error: "Diesen Wunsch gibt es nicht mehr" }, 404];
			case "bugset": return this.bugSet(String(b.sig || ""), String(b.status || ""), b.note, b.v);
		}
		if (level < 3) return [{ error: "Das darf nur der Besitzer" }, 403];
		if (op === "team") return [{ list: this.hub.all("SELECT name, level, since FROM team ORDER BY level DESC, name") }, 200];
		if (op === "autofix") {
			this.set("autofix", b.on ? "1" : "0");
			return [{ ok: true }, 200];
		}
		if (op === "teamset") {
			const n = String(b.name || "").trim(), l = Number(b.level);
			if (!NAME.test(n) || ![0, 1, 2].includes(l) || n.toLowerCase() === this.hub.ownerId()) return [{ error: "Name oder Zugang passt nicht" }, 400];
			if (l) this.hub.sql.exec("INSERT INTO team (uid, name, level, since) VALUES (?, ?, ?, ?) ON CONFLICT(uid) DO UPDATE SET level = excluded.level", n.toLowerCase(), n, l, Date.now());
			else this.hub.sql.exec("DELETE FROM team WHERE uid = ?", n.toLowerCase());
			return [{ ok: true }, 200];
		}
		if (op === "act") {
			// dieselben Befehle wie im Spiel (JenoXx+ -> Roles / Gifts)
			const cmd = ["ROLE", "PLUS", "ITEM", "UNITEM"].includes(b.cmd) ? b.cmd : "";
			if (!cmd || !NAME.test(b.name || "")) return [{ error: "ungueltig" }, 400];
			let said = "", bad = "";
			const ws = { say: (m) => (said = m), send: (l) => { if (l.startsWith("ERROR\t")) bad = new TextDecoder().decode(Uint8Array.from(atob(l.slice(6).replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0))); } };
			await this.hub.admin(ws, uid, ["ADMIN", cmd, b.name, String(b.value ?? "")]);
			return bad ? [{ error: bad }, 400] : [{ ok: true, said }, 200];
		}
		return [{ error: "Nicht gefunden" }, 404];
	}

	/** Alle verbundenen Spieler: im Spiel oder nur im Launcher. */
	live() {
		const m = new Map();
		for (const w of this.hub.ctx.getWebSockets("conn")) {
			const i = this.hub.info(w);
			if (i.authed) m.set(i.uid, { on: Math.max((m.get(i.uid) || {}).on || 0, i.on ? (Date.now() - i.on) / 1000 : 0), game: i.game || (m.get(i.uid) || {}).game || "", mc: i.mc || (m.get(i.uid) || {}).mc || "", extra: (m.get(i.uid) || { extra: 0 }).extra + (i.since ? (Date.now() - i.since) / 1000 : 0) });
		}
		return m;
	}

	overview(level) {
		const h = this.hub, now = Date.now(), live = this.live(), n = (q, ...a) => h.one(q, ...a).n || 0;
		h.sql.exec("DELETE FROM playdays WHERE day < ?", day(now - 200 * DAY));
		for (const t of ["verdays", "bugdays", "peaks"]) h.sql.exec("DELETE FROM " + t + " WHERE day < ?", day(now - 200 * DAY));
		h.sql.exec("DELETE FROM usehours WHERE h < ?", day(now - 200 * DAY));
		const rows = new Map(h.all("SELECT day, COUNT(*) AS n, SUM(secs) AS s FROM playdays WHERE day >= ? GROUP BY day", day(now - 29 * DAY)).map((r) => [r.day, r]));
		const days = [];
		for (let i = 29; i >= 0; i--) {
			const d = day(now - i * DAY), r = rows.get(d);
			days.push({ d, n: r ? r.n : 0, h: r ? Math.round(r.s / 360) / 10 : 0 });
		}
		const out = {
			players: n("SELECT COUNT(*) AS n FROM users"), online: live.size, playing: [...live.values()].filter((x) => x.game).length,
			week: Math.max([...live.values()].filter((x) => x.game).length, n("SELECT COUNT(DISTINCT uid) AS n FROM playdays WHERE day > ?", day(now - 7 * DAY))), fresh: n("SELECT COUNT(*) AS n FROM play WHERE first > ?", now - 7 * DAY),
			plus: n("SELECT COUNT(*) AS n FROM perks WHERE plus_until = -1 OR plus_until > ?", now), hours: Math.round(n("SELECT SUM(MAX(COALESCE(p.secs, 0), COALESCE(t.secs, 0))) AS n FROM users u LEFT JOIN play p ON p.uid = u.id LEFT JOIN launchertime t ON t.uid = u.id") / 3600), total: Math.round(n("SELECT SUM(MAX(COALESCE(o.secs, 0), COALESCE(p.secs, 0)) + MAX(0, COALESCE(t.secs, 0) - COALESCE(p.secs, 0))) AS n FROM users u LEFT JOIN online o ON o.uid = u.id LEFT JOIN play p ON p.uid = u.id LEFT JOIN launchertime t ON t.uid = u.id") / 3600),
			downloads: h.all("SELECT k, n FROM counters").reduce((o, r) => ({ ...o, [r.k]: r.n }), {}),
			bugs: n("SELECT COUNT(*) AS n FROM bugs WHERE status != 'fixed'"), days, notes: insights(h),
			versions: h.all("SELECT version AS k, COUNT(*) AS n FROM play GROUP BY version ORDER BY n DESC LIMIT 80"), mc: h.all("SELECT mc AS k, COUNT(*) AS n FROM play GROUP BY mc ORDER BY n DESC LIMIT 8"),
		};
		if (level >= 2) {
			const all = h.all("SELECT uid, item, buyer, time, cents FROM payments ORDER BY time DESC"), best = {};
			let sum = 0, month = 0;
			for (const p of all) {
				const c = priceOf(p);
				sum += c;
				if (p.time > now - 30 * DAY) month += c;
				best[p.item] = (best[p.item] || 0) + 1;
			}
			out.money = { sum, month, sales: all.length, guess: all.some((p) => p.cents === null),
				best: Object.entries(best).sort((a, b) => b[1] - a[1]).slice(0, 6).map(([k, c]) => ({ k: label(k), n: c })),
				last: all.slice(0, 8).map((p) => ({ n: h.display(p.uid), by: p.buyer && p.buyer !== p.uid ? h.display(p.buyer) : "", item: label(p.item), cents: priceOf(p), time: p.time })) };
		}
		return out;
	}

	players(b, level) {
		const h = this.hub, live = this.live(), q = String(b.q || "").toLowerCase().replace(/[^a-z0-9_]/g, "").slice(0, 16);
		const spent = new Map();
		if (level >= 2) for (const p of h.all("SELECT uid, buyer, item, cents FROM payments")) { // zaehlt fuer den, der bezahlt hat
			const who = p.buyer || p.uid;
			spent.set(who, (spent.get(who) || 0) + priceOf(p));
		}
		let list = h.all("SELECT u.id, u.name, u.uuid, u.seen, o.secs AS total, t.secs AS mine, p.secs, p.starts, p.first, p.version, p.mc, k.plus_until AS pl, r.role FROM users u LEFT JOIN play p ON p.uid = u.id LEFT JOIN online o ON o.uid = u.id LEFT JOIN launchertime t ON t.uid = u.id LEFT JOIN perks k ON k.uid = u.id LEFT JOIN roles r ON r.uid = u.id WHERE instr(u.id, ?) > 0", q)
			.map((r) => {
				const l = live.get(r.id);
				return { n: r.name, seen: r.seen, on: l ? (l.game ? 2 : 1) : 0, ...this.times(r.total, r.secs, r.mine, l), v: r.version || "", mc: r.mc || "", plus: r.id === h.ownerId() || r.pl === -1 || r.pl > Date.now(), role: h.roleOf(r.id), ...(level >= 2 ? { spent: spent.get(r.id) || 0 } : {}) };
			});
		const f = { online: (p) => p.on, plus: (p) => p.plus, role: (p) => p.role, paid: (p) => p.spent > 0 }[b.filter];
		if (f) list = list.filter(f);
		const key = { total: (p) => p.total, play: (p) => p.secs, spent: (p) => p.spent || 0, name: null }[b.sort];
		list.sort(b.sort === "name" ? (x, y) => x.n.localeCompare(y.n) : key ? (x, y) => key(y) - key(x) : (x, y) => y.on - x.on || (y.seen || 0) - (x.seen || 0));
		const page = Math.max(0, Math.min(1000, Number(b.page) | 0));
		return { total: list.length, list: list.slice(page * 50, page * 50 + 50) };
	}

	/** secs = Spielzeit, total = Spiel und Launcher zusammen. mine = gesamte Spielzeit laut Launcher, also auch die vor der Zaehlung hier. */
	times(all, play, mine, l) {
		const secs = (play || 0) + (l ? l.extra : 0), before = Math.max(0, (mine || 0) - secs);
		return { secs: Math.round(secs + before), total: Math.round(Math.max((all ?? play ?? 0) + (l ? l.on : 0), secs) + before) };
	}

	player(name, level) {
		const h = this.hub, uid = name.toLowerCase(), u = h.user(uid);
		if (!u) return [{ error: "Diesen Spieler gibt es bei JenoXx nicht" }, 404];
		const p = h.one("SELECT * FROM play WHERE uid = ?", uid) || {}, k = h.perksJson(uid), l = this.live().get(uid), rows = new Map(h.all("SELECT day, secs FROM playdays WHERE uid = ?", uid).map((r) => [r.day, r.secs])), days = [];
		for (let i = 29; i >= 0; i--) days.push({ d: day(Date.now() - i * DAY), h: Math.round((rows.get(day(Date.now() - i * DAY)) || 0) / 360) / 10 });
		const out = { n: u.name, uuid: u.uuid || "", seen: u.seen, on: l ? (l.game ? 2 : 1) : 0, ...this.times((h.one("SELECT secs FROM online WHERE uid = ?", uid) || {}).secs, p.secs, (h.one("SELECT secs FROM launchertime WHERE uid = ?", uid) || {}).secs, l), starts: p.starts || 0, first: p.first || 0, v: p.version || "", mc: p.mc || "",
			plus: k.plus, until: k.until, role: h.realRole(uid), items: k.items, discord: k.discord, friends: h.friendIds(uid).length, days,
			versions: h.all("SELECT v, mc, SUM(secs) AS s, MAX(day) AS d FROM verdays WHERE uid = ? GROUP BY v, mc ORDER BY d DESC, s DESC LIMIT 6", uid), tech: JSON.parse((h.one("SELECT data FROM tech WHERE uid = ?", uid) || { data: "null" }).data),
			fixes: h.all("SELECT * FROM fixes WHERE uid = ? ORDER BY id DESC LIMIT 8", uid).map((f) => this.fixRow(f)),
			bugs: h.all("SELECT b.sig, b.title, x.time FROM bugusers x JOIN bugs b ON b.sig = x.sig WHERE x.uid = ? ORDER BY x.time DESC LIMIT 10", uid) };
		if (level >= 2) {
			const pay = h.all("SELECT uid, item, buyer, time, cents FROM payments WHERE uid = ? OR buyer = ? ORDER BY time DESC", uid, uid);
			out.pay = pay.map((x) => ({ item: (CATALOG[x.item] || {}).name || x.item, cents: priceOf(x), guess: x.cents === null, time: x.time, to: x.uid !== uid ? h.display(x.uid) : "", by: x.uid === uid && x.buyer && x.buyer !== uid ? h.display(x.buyer) : "" }));
			out.spent = pay.filter((x) => (x.buyer || x.uid) === uid).reduce((s, x) => s + priceOf(x), 0);
		}
		return [out, 200];
	}

	fixRow(f) {
		return { id: f.id, n: this.hub.display(f.uid), kind: f.kind, state: this.outcome(f), time: f.stime || f.time, auto: f.src === "auto", by: f.src === "auto" ? "" : this.hub.display(f.src), text: f.text, steps: JSON.parse(f.steps), v: f.v };
	}

	bugPage(status) {
		const h = this.hub, N = newest(h), week = day(Date.now() - 6 * DAY), where = { all: "", open: "WHERE b.status != 'fixed'", work: "WHERE b.status = 'work'" }[status] ?? "WHERE b.status = 'fixed'";
		const list = h.all("SELECT b.sig, b.kind, b.title, b.count, b.first, b.last, b.status, b.versions, b.fixedin, (SELECT COUNT(*) FROM bugusers x WHERE x.sig = b.sig) AS users, (SELECT COUNT(*) FROM bugusers x WHERE x.sig = b.sig AND x.time > ?) AS users7, (SELECT SUM(n) FROM bugdays d WHERE d.sig = b.sig AND d.day >= ?) AS week, EXISTS (SELECT 1 FROM bugreports r JOIN buglogs l ON l.rid = r.rid WHERE r.sig = b.sig) AS log, (SELECT ana FROM bugreports r WHERE r.sig = b.sig AND ana IS NOT NULL ORDER BY time DESC LIMIT 1) AS ana, (SELECT COUNT(*) FROM fixes f WHERE f.sig = b.sig) AS fixes FROM bugs b " + where + " ORDER BY b.last DESC LIMIT 200", Date.now() - 7 * DAY, week)
			.map(({ ana, versions, ...b }) => {
				const a = ana ? JSON.parse(ana) : null, w = b.week || 0, inNew = Object.keys(JSON.parse(versions)).some((v) => beta(v) === N);
				// 3 = wichtig, 2 = mittel, 1 = klein
				const prio = b.status === "fixed" ? 0 : b.users7 >= 3 || b.status === "back" || (b.kind === "crash" && w >= 5) ? 3 : b.users7 >= 2 || (b.kind !== "error" && w > 0) ? 2 : 1;
				return { ...b, week: w, prio, old: !inNew && b.kind !== "report", ours: !!(a && a.ours), sure: a ? a.sure : 0, fix: !!(a && a.steps.length), sus: a && !a.ours && a.suspects[0] ? a.suspects[0].name : "" };
			}).sort((x, y) => y.prio - x.prio || y.last - x.last);
		return { list, newest: N, autofix: this.setting("autofix") !== "0", sent: h.one("SELECT COUNT(*) AS n FROM fixes WHERE kind = 'fix'").n, done: h.one("SELECT COUNT(*) AS n FROM fixes WHERE kind = 'fix' AND state = 'done'").n };
	}

	async bugOne(sig) {
		const h = this.hub, r = h.one("SELECT * FROM bugs WHERE sig = ?", sig);
		if (!r) return [{ error: "Nicht gefunden" }, 404];
		const s = JSON.parse(r.sample), { key, ...d } = diagnose(r.kind, s.t), N = newest(h), versions = JSON.parse(r.versions);
		const reports = h.all("SELECT r.rid, r.uid, r.time, r.v, r.mc, r.text, r.ana, EXISTS (SELECT 1 FROM buglogs l WHERE l.rid = r.rid) AS log FROM bugreports r WHERE r.sig = ? ORDER BY r.time DESC", sig);
		let withLog = false, ana = null; // die sicherste Analyse aller Berichte
		for (const x of reports) {
			let a = x.ana ? JSON.parse(x.ana) : null;
			if (!a || !a.clues) a = await this.look(x.rid); // auch aeltere Berichte bekommen die Spuren
			if (a && (!ana || a.sure > ana.sure)) [ana, withLog] = [a, !!x.log];
		}
		ana = ana || analyze({ kind: r.kind, text: s.t, v: s.v, mc: s.mc }, N);
		const seen = [...new Set(Object.keys(versions).map((k) => beta(k)).filter(Boolean))].sort((a, b) => a - b), mcs = [...new Set(Object.keys(versions).map((k) => k.split(" / ")[1]))], days = new Map(h.all("SELECT day, SUM(n) AS n FROM bugdays WHERE sig = ? AND day >= ? GROUP BY day", sig, day(Date.now() - 29 * DAY)).map((x) => [x.day, x.n]));
		const facts = [];
		if (r.kind !== "report" && seen.length) {
			facts.push(seen[0] === seen[seen.length - 1] ? "Nur in beta." + seen[0] + " gesehen." : "Zuerst in beta." + seen[0] + ", zuletzt in beta." + seen[seen.length - 1] + ".");
			if (N && seen[seen.length - 1] < N) facts.push("In der neuesten Version (beta." + N + ") kam er noch nicht vor. Vielleicht ist er schon behoben.");
			facts.push(mcs.length === 1 ? "Nur auf Minecraft " + mcs[0] + "." : "Auf " + mcs.length + " Minecraft-Versionen.");
		}
		const users = h.all("SELECT uid, time FROM bugusers WHERE sig = ? ORDER BY time DESC", sig), record = this.record(ana.rule);
		const bot = advise({ kind: r.kind, text: s.t, people: users.length, status: r.status, newest: N, last: seen[seen.length - 1] || 0, log: withLog, record, sent: !!h.one("SELECT 1 AS x FROM fixes WHERE sig = ? AND kind = 'fix' AND state IN ('sent', 'seen', 'done')", sig) }, ana);
		return [{ sig, kind: r.kind, count: r.count, first: r.first, last: r.last, status: r.status, note: r.note, fixedin: r.fixedin, newest: N, sample: s, versions, ...d, title: r.title, cause: ana.cause || d.cause, player: ana.player || d.player, dev: ana.dev || d.dev, ana, facts, record, bot,
			days: Array.from({ length: 30 }, (_, i) => { const k = day(Date.now() - (29 - i) * DAY); return { d: k, n: days.get(k) || 0 }; }), 
			reports: reports.map((x) => ({ rid: x.rid, n: h.display(x.uid), time: x.time, v: x.v, mc: x.mc, t: x.text, log: !!x.log })),
			fixes: h.all("SELECT * FROM fixes WHERE sig = ? ORDER BY id DESC LIMIT 40", sig).map((f) => this.fixRow(f)),
			same: d.spot ? h.all("SELECT sig, title, count FROM bugs WHERE sig != ? AND status != 'fixed' AND title LIKE ? ORDER BY last DESC LIMIT 5", sig, "% in " + d.area.replace(/[%_]/g, "")) : [],
			people: users.length, users: users.slice(0, 12).map((x) => ({ n: h.display(x.uid), time: x.time })) }, 200];
	}

	bugSet(sig, status, note, v) {
		if (!this.hub.one("SELECT 1 AS x FROM bugs WHERE sig = ?", sig)) return [{ error: "Nicht gefunden" }, 404];
		if (["open", "work", "fixed"].includes(status)) this.hub.sql.exec("UPDATE bugs SET status = ?, fixedin = ? WHERE sig = ?", status, status === "fixed" && beta(v) ? "beta." + beta(v) : "", sig);
		if (typeof note === "string") this.hub.sql.exec("UPDATE bugs SET note = ? WHERE sig = ?", note.slice(0, 1000), sig);
		return [{ ok: true }, 200];
	}
}
