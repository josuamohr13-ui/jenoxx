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
 */
import { CATALOG, payMethods } from "./shop.js";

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
	CREATE TABLE IF NOT EXISTS team (uid TEXT PRIMARY KEY, name TEXT NOT NULL, level INTEGER NOT NULL, since INTEGER);
`;

const DAY = 24 * 3600 * 1000;
const day = (t) => new Date(t).toISOString().slice(0, 10);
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

// ---------- Fehler verstehen ----------

const PACKAGES = [["dev.jenoxx", "JenoXx"], ["net.caffeinemc", "Sodium"], ["me.jellysquid", "Sodium"], ["net.irisshaders", "Iris"], ["net.coderbot", "Iris"], ["dev.isxander", "YACL / Controlify"],
	["xaero", "Xaero"], ["com.replaymod", "ReplayMod"], ["com.moulberry", "Axiom / Flashback"], ["de.maxhenkel", "Simple Voice Chat"], ["gg.essential", "Essential"], ["org.polyfrost", "OneConfig"], ["net.fabricmc", "Fabric"], ["dev.tr7zw", "tr7zw-Mod"],
	["com.terraformersmc", "Mod Menu"], ["squeek.appleskin", "AppleSkin"], ["net.minecraft", "Minecraft"], ["com.mojang", "Minecraft"], ["org.lwjgl", "Grafik (LWJGL)"], ["java", "Java"], ["jdk", "Java"]];

export function areaOf(frame) {
	for (const [p, n] of PACKAGES) if (frame.startsWith(p + ".")) return n === "JenoXx" ? "JenoXx: " + (/client\.(?:mixin\.)?([A-Za-z0-9]+)/.exec(frame) || [, "?"])[1] : n;
	return frame.split(".").slice(0, 3).join(".");
}

/** Regeln: woran man den Fehler erkennt, was dahinter steckt, was der Spieler tun kann und was wir tun. */
const RULES = [
	[/OutOfMemoryError|Java heap space|GC overhead/i, "Zu wenig Arbeitsspeicher", "Minecraft hat allen zugeteilten RAM verbraucht.", "Im Launcher mehr RAM einstellen (6 GB) und Render Distance senken.", "Kommt es oft vor: nach Listen und Texturen suchen, die nie geleert werden."],
	[/Mixin apply|InvalidInjection|MixinApplyError|InjectionError|Mixin transformation/i, "Mod passt nicht zu dieser Version", "Eine Mod wollte Minecraft an einer Stelle ändern, die es so nicht gibt.", "Die genannte Mod aktualisieren oder ausschalten.", "Steht dev.jenoxx im Bericht: den Mixin für diese Minecraft-Version prüfen und require = 0 setzen."],
	[/NoSuchMethodError|NoSuchFieldError|NoClassDefFoundError|ClassNotFoundException|AbstractMethodError/i, "Falsche Version einer Mod", "Ein Programmteil fehlt. Meist ist eine Mod für eine andere Minecraft-Version gebaut.", "Mods aktualisieren, zuletzt hinzugefügte ausschalten.", "Kommt der Aufruf aus dev.jenoxx: Methode in dieser Minecraft-Version umbenannt. Port prüfen."],
	[/ConcurrentModificationException/i, "Liste wurde gleichzeitig geändert", "Ein Programmteil liest eine Liste, während ein anderer sie ändert.", "Spiel neu starten. Tritt meist nur selten auf.", "Zugriff in den Haupt-Thread legen (mc.execute) oder über eine Kopie laufen."],
	[/NullPointerException/i, "Etwas war noch nicht da", "Der Code hat etwas benutzt, das gerade leer war, zum Beispiel Welt oder Spieler beim Verlassen.", "Neu starten. Passiert es immer an derselben Stelle: die betroffene Mod ausschalten.", "Vor dem Zugriff auf null prüfen (mc.player, mc.level)."],
	[/IndexOutOfBounds|ArrayIndexOutOfBounds/i, "Zugriff neben die Liste", "Der Code wollte einen Eintrag lesen, den es nicht gibt.", "Neu starten und die betroffene Mod ausschalten.", "Grenzen prüfen, besonders bei leeren Listen."],
	[/GLFW error|Pixel format|No OpenGL context|OpenGL|GlStateManager|EXCEPTION_ACCESS_VIOLATION|atio6axx|nvoglv/i, "Grafiktreiber", "Die Grafikkarte oder ihr Treiber hat gestreikt.", "Grafiktreiber aktualisieren, Shader ausschalten.", "Prüfen, ob wir außerhalb des Render-Threads zeichnen."],
	[/Pose stack not empty|Not building|Already building|BufferBuilder/i, "Zeichnen nicht sauber beendet", "Ein Zeichenvorgang wurde begonnen, aber nicht beendet.", "Die genannte Mod ausschalten.", "Jedes Gfx.push braucht ein Gfx.pop, auch bei vorzeitigem return."],
	[/Ticking (entity|block entity|screen)|Rendering (entity|screen|overlay|item)/i, "Fehler beim Zeichnen oder Berechnen", "Ein bestimmtes Objekt oder Menü bringt das Spiel zum Absturz.", "Das betroffene Menü oder Objekt meiden, Mods aktualisieren.", "Im Bericht steht unter „Details“, welches Objekt es war."],
	[/Timed out|ConnectException|UnknownHost|SocketException/i, "Verbindung", "Das Internet oder ein Server hat nicht geantwortet.", "Internet prüfen und neu verbinden.", "Netzwerkfehler abfangen, statt sie weiterzugeben."],
	[/Watching Server|server tick took|deadlock/i, "Spiel hing fest", "Ein Rechenschritt hat zu lange gedauert.", "Render Distance senken, weniger Mods.", "Lange Arbeit in einen eigenen Thread legen."],
];

/** Aus dem Text: Titel, Bereich, Kennung und Loesung. */
export function diagnose(kind, text) {
	const lines = text.split("\n").map((l) => l.trim());
	if (kind === "report") return { title: (lines[0] || "Meldung").slice(0, 120), area: "Meldung von Spielern", cause: "", player: "", dev: "", key: "r:" + lines.join(" ").toLowerCase().replace(/[^a-zäöüß0-9]+/g, " ").slice(0, 160) };
	const exc = lines.find((l) => /^(Caused by: )?[\w.$]+(Exception|Error|Throwable)\b/.test(l)) || lines[0] || "Unbekannt";
	const caused = lines.filter((l) => /^Caused by: /.test(l)).pop();
	const main = (caused || exc).replace(/^Caused by: /, "");
	const from = lines.indexOf(caused || exc);
	const frames = lines.slice(Math.max(0, from)).filter((l) => /^at /.test(l)).map((l) => l.slice(3).replace(/^(knot|app|TRANSFORMER)[^/]*\/+/, "").replace(/\(.*$/, ""));
	const all = lines.filter((l) => /^at /.test(l)).map((l) => l.slice(3).replace(/^(knot|app|TRANSFORMER)[^/]*\/+/, "").replace(/\(.*$/, ""));
	const ours = frames.find((f) => f.startsWith("dev.jenoxx.")) || all.find((f) => f.startsWith("dev.jenoxx."));
	const other = frames.find((f) => !/^(java|jdk|sun|net\.minecraft|com\.mojang|org\.lwjgl)\./.test(f));
	const spot = ours || other || frames[0] || "";
	const rule = RULES.find((r) => r[0].test(text));
	const cls = main.split(/[:\s]/)[0].split(".").pop();
	return {
		title: (rule ? rule[1] : cls) + (spot ? " in " + areaOf(spot) : ""), area: spot ? areaOf(spot) : "?", spot, error: main.slice(0, 240), ours: !!ours,
		cause: rule ? rule[2] : "Diesen Fehler kennt die Liste noch nicht.", player: rule ? rule[3] : "Mods aktualisieren und zuletzt hinzugefügte ausschalten.", dev: rule ? rule[4] : "Die erste Zeile mit dev.jenoxx im Bericht ansehen.",
		key: "c:" + cls + "|" + spot,
	};
}

function hash(s) {
	let a = 0x811c9dc5, b = 0x1000193;
	for (let i = 0; i < s.length; i++) {
		a = Math.imul(a ^ s.charCodeAt(i), 16777619);
		b = Math.imul(b ^ s.charCodeAt(s.length - 1 - i), 2246822519);
	}
	return (a >>> 0).toString(16).padStart(8, "0") + (b >>> 0).toString(16).padStart(8, "0");
}

const priceOf = (p) => (p.cents === null || p.cents === undefined ? (CATALOG[p.item] || { price: 0 }).price : p.cents);

/** Gehoert zum FriendHub. */
export class DevDesk {
	constructor(hub) {
		this.hub = hub;
		this.sent = new Map();
		this.heard = new WeakMap(); // letztes PING je Verbindung
		try {
			hub.sql.exec("ALTER TABLE payments ADD COLUMN cents INTEGER"); // wirklich bezahlter Betrag (vorher nicht gespeichert)
		} catch (e) {} // gibt es schon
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
		const old = this.hub.one("SELECT versions, status FROM bugs WHERE sig = ?", sig);
		const v = old ? JSON.parse(old.versions) : {};
		if (v[version] || Object.keys(v).length < 40) v[version] = (v[version] || 0) + 1;
		if (old) {
			this.hub.sql.exec("UPDATE bugs SET count = count + 1, last = ?, sample = ?, versions = ?, status = CASE WHEN status = 'fixed' THEN 'back' ELSE status END WHERE sig = ?", now, sample, JSON.stringify(v), sig);
		} else {
			if (this.hub.one("SELECT COUNT(*) AS n FROM bugs").n >= 2000) this.hub.sql.exec("DELETE FROM bugs WHERE sig IN (SELECT sig FROM bugs ORDER BY last LIMIT 100)");
			this.hub.sql.exec("INSERT INTO bugs (sig, kind, title, count, first, last, sample, versions) VALUES (?, ?, ?, 1, ?, ?, ?, ?)", sig, kind, d.title, now, now, sample, JSON.stringify(v));
		}
		this.hub.sql.exec("INSERT OR REPLACE INTO bugusers (sig, uid, time) VALUES (?, ?, ?)", sig, uid, now);
		if (/^[a-f0-9]{16}$/.test(b.r || "")) {
			this.hub.sql.exec("INSERT INTO bugreports (rid, sig, uid, time, kind, v, mc, text) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", b.r, sig, uid, now, kind, String(b.v || "").slice(0, 32), String(b.mc || "").slice(0, 12), text);
			this.hub.sql.exec("DELETE FROM bugreports WHERE time < ? OR (sig = ? AND rid NOT IN (SELECT rid FROM bugreports WHERE sig = ? ORDER BY time DESC LIMIT 6)) OR rid IN (SELECT rid FROM bugreports ORDER BY time DESC LIMIT -1 OFFSET 600)", now - 30 * DAY, sig, sig);
			this.hub.sql.exec("DELETE FROM buglogs WHERE rid NOT IN (SELECT rid FROM bugreports)");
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
			case "me": return [{ name: s.name, level }, 200];
			case "overview": return [{ ...this.overview(level), ...(level === 3 ? { pay: await payMethods(this.hub.env) } : {}) }, 200];
			case "players": return [this.players(b, level), 200];
			case "player": return this.player(String(b.name || ""), level);
			case "bugs": return [{ list: this.bugList(String(b.status || "open")) }, 200];
			case "bug": return this.bugOne(String(b.sig || ""));
			case "buglog": {
				const parts = this.hub.all("SELECT data FROM buglogs WHERE rid = ? ORDER BY i", String(b.rid || ""));
				return parts.length ? [{ data: parts.map((x) => x.data).join("") }, 200] : [{ error: "Zu diesem Bericht gibt es kein Log" }, 404];
			}
			case "bugset": return this.bugSet(String(b.sig || ""), String(b.status || ""), b.note);
		}
		if (level < 3) return [{ error: "Das darf nur der Besitzer" }, 403];
		if (op === "team") return [{ list: this.hub.all("SELECT name, level, since FROM team ORDER BY level DESC, name") }, 200];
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
		h.sql.exec("DELETE FROM playdays WHERE day < ?", day(now - 90 * DAY));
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
			bugs: n("SELECT COUNT(*) AS n FROM bugs WHERE status IN ('open', 'back')"), days,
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
			const label = (k) => (CATALOG[k] || {}).name || k;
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
			bugs: h.all("SELECT b.sig, b.title, x.time FROM bugusers x JOIN bugs b ON b.sig = x.sig WHERE x.uid = ? ORDER BY x.time DESC LIMIT 10", uid) };
		if (level >= 2) {
			const pay = h.all("SELECT uid, item, buyer, time, cents FROM payments WHERE uid = ? OR buyer = ? ORDER BY time DESC", uid, uid);
			out.pay = pay.map((x) => ({ item: (CATALOG[x.item] || {}).name || x.item, cents: priceOf(x), guess: x.cents === null, time: x.time, to: x.uid !== uid ? h.display(x.uid) : "", by: x.uid === uid && x.buyer && x.buyer !== uid ? h.display(x.buyer) : "" }));
			out.spent = pay.filter((x) => (x.buyer || x.uid) === uid).reduce((s, x) => s + priceOf(x), 0);
		}
		return [out, 200];
	}

	bugList(status) {
		const where = status === "all" ? "" : status === "open" ? "WHERE b.status IN ('open', 'back')" : "WHERE b.status = 'fixed'";
		return this.hub.all("SELECT b.sig, b.kind, b.title, b.count, b.first, b.last, b.status, (SELECT COUNT(*) FROM bugusers x WHERE x.sig = b.sig) AS users, EXISTS (SELECT 1 FROM bugreports r JOIN buglogs l ON l.rid = r.rid WHERE r.sig = b.sig) AS log FROM bugs b " + where + " ORDER BY b.last DESC LIMIT 200");
	}

	bugOne(sig) {
		const r = this.hub.one("SELECT * FROM bugs WHERE sig = ?", sig);
		if (!r) return [{ error: "Nicht gefunden" }, 404];
		const s = JSON.parse(r.sample), { key, ...d } = diagnose(r.kind, s.t);
		return [{ sig, kind: r.kind, count: r.count, first: r.first, last: r.last, status: r.status, note: r.note, sample: s, versions: JSON.parse(r.versions), ...d, title: r.title,
			reports: this.hub.all("SELECT r.rid, r.uid, r.time, r.v, r.mc, r.text, EXISTS (SELECT 1 FROM buglogs l WHERE l.rid = r.rid) AS log FROM bugreports r WHERE r.sig = ? ORDER BY r.time DESC", sig).map((x) => ({ rid: x.rid, n: this.hub.display(x.uid), time: x.time, v: x.v, mc: x.mc, t: x.text, log: !!x.log })),
			users: this.hub.all("SELECT uid, time FROM bugusers WHERE sig = ? ORDER BY time DESC LIMIT 12", sig).map((x) => ({ n: this.hub.display(x.uid), time: x.time })) }, 200];
	}

	bugSet(sig, status, note) {
		if (!this.hub.one("SELECT 1 AS x FROM bugs WHERE sig = ?", sig)) return [{ error: "Nicht gefunden" }, 404];
		if (["open", "fixed"].includes(status)) this.hub.sql.exec("UPDATE bugs SET status = ? WHERE sig = ?", status, sig);
		if (typeof note === "string") this.hub.sql.exec("UPDATE bugs SET note = ? WHERE sig = ?", note.slice(0, 1000), sig);
		return [{ ok: true }, 200];
	}
}
