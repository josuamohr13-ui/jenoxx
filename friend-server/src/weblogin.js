/*
 * Anmelden im Website-Shop ueber den JenoXx Launcher (dort ist man schon mit Microsoft angemeldet).
 *
 * Weg 1, von der Website aus:
 *   POST /web/start                    -> { id, key, code }   Website zeigt den Code und oeffnet jenoxx://login?id=<id>
 *   GET  /web/info?id=                 -> { code }            der Launcher zeigt denselben Code und fragt nach
 *   POST /web/approve {id}             (Anmeldung wie beim Cloud-Sync, siehe cloud.js)
 *   POST /web/poll {id, key}           -> { wait } oder { session, name }
 * Weg 1b, nur mit dem Namen (auch am Handy): POST /web/start {name}. Ist der Spieler gerade im Spiel oder im Launcher
 *   angemeldet, fragt es dort nach und zeigt drei Codes (WEBLOGIN). Erst der richtige meldet die Website an; ein falscher
 *   beendet die Anfrage. Ob jemand online ist, verraet die Antwort nicht.
 * Weg 2, vom Launcher aus (Knopf "Shop"):
 *   POST /web/ticket                   (Anmeldung wie beim Cloud-Sync) -> { ticket }, einmal und 2 Minuten gueltig
 *   POST /web/use {ticket}             -> { session, name }
 * Danach (Kopfzeile "Authorization: Bearer <session>"):
 *   GET  /web/me                       -> { name, uuid, plus, plusUntil, discount, items, free }
 *   POST /web/checkout {item, for}     -> { url }  (PayPal oder Stripe)
 *   POST /web/discord                  -> { code, invite, guild }  (Code fuer /link auf dem Discord, siehe discord.js)
 *   POST /web/logout
 *
 * Der Server speichert von Sitzungen nur die Pruefsumme. "key" kennt nur der Browser, "id" steht im Link zum Launcher.
 */
import { cloudAuth } from "./cloud.js";
import { startCheckout } from "./shop.js";

const START_AGE = 10 * 60 * 1000;
const TICKET_AGE = 2 * 60 * 1000;
const SESSION_AGE = 30 * 24 * 3600 * 1000;
const MAX_OPEN = 5000;
const HEX = /^[a-f0-9]{32}$/;
const NAME = /^[A-Za-z0-9_]{1,16}$/;

const json = (v, status = 200) => Response.json(v, { status, headers: { "cache-control": "no-store" } });
const hex = (n) => [...crypto.getRandomValues(new Uint8Array(n))].map((b) => b.toString(16).padStart(2, "0")).join("");
export async function sha(s) {
	return [...new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s)))].map((b) => b.toString(16).padStart(2, "0")).join("");
}
/** Kurzer Code zum Vergleichen (ohne leicht verwechselbare Zeichen). */
export function shortCode() {
	const abc = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
	return [...crypto.getRandomValues(new Uint8Array(4))].map((b) => abc[b % abc.length]).join("");
}

async function hub(env, op, body) {
	const r = await env.HUB.get(env.HUB.idFromName("global")).fetch("https://hub/web/" + op, { method: "POST", body: JSON.stringify(body) });
	return r.json();
}

/** Wege des Workers. null = nicht zustaendig. */
/** Nur echte PayPal-Seiten: paypal.me/name, paypal.com/paypalme/name, /donate/..., /pools/... "" = Knopf ausblenden, null = ungueltig. */
export function donateLink(text) {
	const s = String(text || "").trim();
	if (!s) return "";
	let u;
	try {
		u = new URL(/^https?:\/\//i.test(s) ? s : "https://" + s);
	} catch {
		return null;
	}
	const host = u.hostname.toLowerCase().replace(/^www\./, ""), path = u.pathname.replace(/\/+$/, "");
	if (u.username || u.password || u.port || s.length > 300) return null;
	if (host === "paypal.me" && /^\/[A-Za-z0-9]{1,20}$/.test(path)) return "https://paypal.me" + path;
	if (host === "paypal.com" && /^(\/[a-z]{2})?\/(paypalme\/[A-Za-z0-9]{1,20}|donate|pools\/c\/[A-Za-z0-9]+|ncp\/payment\/[A-Z0-9]+)$/.test(path)) return "https://www.paypal.com" + path + (/donate$/.test(path) ? u.search : "");
	return null;
}

/** Spenden-Link lesen (ohne b) oder setzen. */
export async function donate(env, b) {
	const hub = env.HUB.get(env.HUB.idFromName("global"));
	return (await hub.fetch("https://hub/donate", b ? { method: "POST", body: JSON.stringify(b) } : {})).json();
}

export async function webRoute(request, env, url, path) {
	if (!path.startsWith("/web/")) return null;
	const route = request.method + " " + path;
	if (route === "GET /web/info") {
		const id = url.searchParams.get("id") || "";
		const r = HEX.test(id) ? await hub(env, "info", { id }) : {};
		return r.code ? json({ code: r.code }) : json({ error: "Diese Anmeldung ist abgelaufen" }, 404);
	}
	if (Number(request.headers.get("content-length") || 0) > 4096) return json({ error: "zu gross" }, 413);
	const body = request.method === "POST" ? (await request.json().catch(() => null)) || {} : {};
	switch (route) {
		case "POST /web/start": {
			const s = { id: hex(16), key: hex(16), code: shortCode() };
			const name = String(body.name || "").trim();
			if (name && !NAME.test(name)) return json({ error: "Das ist kein Minecraft-Name" }, 400);
			const r = await hub(env, "start", { id: s.id, key: await sha(s.key), code: s.code, name, ip: request.headers.get("cf-connecting-ip") || "" });
			return r.ok ? json(s) : json({ error: r.many ? "Zu viele Versuche. Warte ein paar Minuten." : "Gerade melden sich zu viele an. Versuch es gleich nochmal." }, 429);
		}
		case "POST /web/approve":
		case "POST /web/ticket": {
			const a = await cloudAuth(request, env);
			if (!a.uuid || !NAME.test(a.name || "")) return json({ error: "Anmeldung fehlgeschlagen: " + (a.why || "Name fehlt") }, 401);
			const who = { uuid: a.uuid, name: a.name, nonce: a.challenge };
			if (path === "/web/ticket") {
				const ticket = hex(16);
				const r = await hub(env, "ticket", { ...who, id: await sha(ticket) });
				return r.ok ? json({ ticket }) : json({ error: "Anfrage schon benutzt" }, 401);
			}
			const r = HEX.test(body.id || "") ? await hub(env, "approve", { ...who, id: body.id }) : {};
			return r.ok ? json({ ok: true, name: a.name }) : json({ error: r.used ? "Anfrage schon benutzt" : "Diese Anmeldung ist abgelaufen" }, r.used ? 401 : 404);
		}
		case "POST /web/poll":
		case "POST /web/use": {
			const session = hex(32);
			const poll = path === "/web/poll";
			if (!HEX.test((poll ? body.key : body.ticket) || "") || (poll && !HEX.test(body.id || ""))) return json({ error: "ungueltig" }, 400);
			const r = await hub(env, poll ? "poll" : "use", poll ? { id: body.id, key: await sha(body.key), session: await sha(session) } : { id: await sha(body.ticket), session: await sha(session) });
			if (r.wait) return json({ wait: true });
			return r.name ? json({ session, name: r.name }) : json({ error: "Diese Anmeldung ist abgelaufen" }, 410);
		}
	}
	const m = /^Bearer ([a-f0-9]{64})$/.exec(request.headers.get("authorization") || "");
	const me = m ? await hub(env, "me", { session: await sha(m[1]) }) : {};
	if (!me.name) return json({ error: "Nicht angemeldet" }, 401);
	switch (route) {
		case "GET /web/me":
			return json(me);
		case "POST /web/discord": {
			const r = await hub(env, "discord", { session: await sha(m[1]) });
			return r.code ? json(r) : json({ error: "Der Discord-Bot ist noch nicht eingerichtet" }, 503);
		}
		case "POST /web/donate": { // nur der Besitzer, siehe /donate im FriendHub
			const r = await donate(env, { session: await sha(m[1]), link: String(body.link || "") });
			return r.error ? json({ error: r.error === "owner" ? "Das kann nur der Besitzer" : "Bitte einen Link von paypal.me oder paypal.com einfuegen" }, r.error === "owner" ? 403 : 400) : json(r);
		}
		case "POST /web/kofi": { // nur der Besitzer, src/kofi.js
			const r = await env.HUB.get(env.HUB.idFromName("global")).fetch("https://hub/kofi", { method: "POST", body: JSON.stringify({ ...body, hook: undefined, session: await sha(m[1]) }) }).then((x) => x.json());
			const why = { owner: "Das kann nur der Besitzer", page: "Das ist kein Ko-fi-Name", token: "Der Schlüssel sieht nicht richtig aus. Kopier den ganzen Verification Token.", gone: "Diese Zahlung ist schon erledigt", name: "Diesen Spieler kennt JenoXx nicht", euro: "Bitte einen Betrag in Euro angeben" };
			return r.error ? json({ error: why[r.error] }, r.error === "owner" ? 403 : 400) : json({ ...r, hook: url.origin + "/pay/kofi" });
		}
		case "POST /web/logout":
			await hub(env, "logout", { session: await sha(m[1]) });
			return json({ ok: true });
		case "POST /web/buy": { // mit Guthaben, src/wallet.js
			const r = await hub(env, "buy", { session: await sha(m[1]), item: String(body.item || ""), for: String(body.for || "").trim() });
			return r.ok ? json(r) : json({ error: r.error === "login" ? "Nicht angemeldet" : r.error }, r.error === "login" ? 401 : 400);
		}
		case "POST /web/checkout": {
			const r = await startCheckout(env, url.origin, String(body.item || ""), { uid: me.name.toLowerCase(), plus: me.discount > 0 }, String(body.for || "").trim());
			return r.url ? json({ url: r.url }) : json({ error: r.text, title: r.title }, r.status);
		}
	}
	return json({ error: "Nicht gefunden" }, 404);
}

/** Anmelden nur mit dem Namen: fragt den Spieler im Spiel und im Launcher. Gehoert zum FriendHub. */
export class WebAsk {
	constructor(hub) {
		this.hub = hub;
		this.tries = new Map(); // "u:<name>" / "i:<ip>" -> Zeiten (nur im Speicher)
		this.quiet = new Map(); // Name -> bis wann nicht mehr fragen
	}

	/** Hoechstens n Versuche in ms? Zaehlt diesen mit. */
	allow(key, n, ms, now) {
		if (this.tries.size > 5000) this.tries.clear();
		const t = (this.tries.get(key) || []).filter((x) => now - x < ms);
		if (t.length >= n) return false;
		this.tries.set(key, [...t, now]);
		return true;
	}

	may(uid, ip, now = Date.now()) {
		return (!ip || this.allow("i:" + ip, 12, START_AGE, now)) && this.allow("u:" + uid, 8, START_AGE, now);
	}

	start(id, code, uid, now = Date.now()) {
		if ((this.quiet.get(uid) || 0) > now) return; // hat eben "Das bin ich nicht" gesagt
		const sql = this.hub.sql;
		for (const o of this.hub.all("SELECT id FROM webasks WHERE uid = ?", uid)) this.close(uid, o.id); // immer nur eine Frage
		const codes = [code];
		while (codes.length < 3) {
			const c = shortCode();
			if (!codes.includes(c)) codes.push(c);
		}
		const at = crypto.getRandomValues(new Uint8Array(1))[0] % 3;
		[codes[0], codes[at]] = [codes[at], codes[0]];
		sql.exec("INSERT INTO webasks (id, uid, codes, created) VALUES (?, ?, ?, ?)", id, uid, codes.join(","), now);
		this.show(uid);
	}

	/** Offene Frage (nochmal) schicken, z. B. wenn der Spieler erst jetzt Minecraft startet. */
	show(uid, now = Date.now()) {
		const r = this.hub.one("SELECT id, codes FROM webasks WHERE uid = ? AND created > ?", uid, now - START_AGE);
		if (r) this.hub.sendUser(uid, "WEBLOGIN", r.id, ...r.codes.split(","));
	}

	close(uid, id) {
		this.hub.sql.exec("DELETE FROM webasks WHERE id = ?", id);
		this.hub.sendUser(uid, "WEBDONE", id);
	}

	/** Antwort des Spielers. code leer = "Das bin ich nicht". */
	answer(uid, id, code, now = Date.now()) {
		const sql = this.hub.sql, r = this.hub.one("SELECT id FROM webasks WHERE id = ? AND uid = ? AND created > ?", id, uid, now - START_AGE);
		if (!r) return this.hub.notice(uid, "This sign-in is no longer open.");
		this.close(uid, id);
		const u = this.hub.user(uid);
		if (code && u && this.hub.one("SELECT 1 AS x FROM weblogins WHERE id = ? AND code = ? AND name IS NULL", id, code)) {
			sql.exec("UPDATE weblogins SET name = ?, uuid = ? WHERE id = ?", u.name, u.uuid || "", id);
			return this.hub.notice(uid, "You are signed in on the JenoXx website now.");
		}
		sql.exec("DELETE FROM weblogins WHERE id = ? AND name IS NULL", id);
		if (!code) this.quiet.set(uid, now + 3600 * 1000);
		this.hub.notice(uid, code ? "That was the wrong code. Nobody was signed in." : "Nobody was signed in.");
	}
}

export const WEB_TABLES = `
	CREATE TABLE IF NOT EXISTS weblogins (id TEXT PRIMARY KEY, key TEXT NOT NULL, code TEXT NOT NULL, name TEXT, uuid TEXT, created INTEGER NOT NULL);
	CREATE TABLE IF NOT EXISTS webasks (id TEXT PRIMARY KEY, uid TEXT NOT NULL, codes TEXT NOT NULL, created INTEGER NOT NULL);
	CREATE TABLE IF NOT EXISTS websessions (id TEXT PRIMARY KEY, name TEXT NOT NULL, uuid TEXT NOT NULL, created INTEGER NOT NULL);
	CREATE TABLE IF NOT EXISTS webnonces (n TEXT PRIMARY KEY, t INTEGER NOT NULL);
`;

/** Im FriendHub (kennt die Kaeufe). shop: Spieler-Infos zu einem Namen. */
export function webHub(sql, op, b, shop, now = Date.now()) {
	const one = (q, ...a) => sql.exec(q, ...a).toArray()[0];
	sql.exec("DELETE FROM weblogins WHERE created < ?", now - START_AGE);
	sql.exec("DELETE FROM webasks WHERE created < ?", now - START_AGE);
	const fresh = () => { // jede Launcher-Anmeldung gilt nur einmal
		sql.exec("DELETE FROM webnonces WHERE t < ?", now - 2 * START_AGE);
		if (one("SELECT 1 FROM webnonces WHERE n = ?", b.nonce)) return false;
		sql.exec("INSERT INTO webnonces (n, t) VALUES (?, ?)", b.nonce, now);
		return true;
	};
	const open = (r) => {
		sql.exec("DELETE FROM weblogins WHERE id = ?", r.id);
		sql.exec("DELETE FROM websessions WHERE created < ?", now - SESSION_AGE);
		sql.exec("INSERT INTO websessions (id, name, uuid, created) VALUES (?, ?, ?, ?)", b.session, r.name, r.uuid, now);
		return { name: r.name };
	};
	switch (op) {
		case "start":
			if (one("SELECT COUNT(*) AS n FROM weblogins").n >= MAX_OPEN) return {};
			sql.exec("INSERT INTO weblogins (id, key, code, created) VALUES (?, ?, ?, ?)", b.id, b.key, b.code, now);
			return { ok: true };
		case "info":
			return one("SELECT code FROM weblogins WHERE id = ? AND name IS NULL AND key != ''", b.id) || {};
		case "approve":
			if (!fresh()) return { used: true };
			if (!one("SELECT 1 FROM weblogins WHERE id = ? AND name IS NULL AND key != ''", b.id)) return {};
			sql.exec("UPDATE weblogins SET name = ?, uuid = ? WHERE id = ?", b.name, b.uuid, b.id);
			return { ok: true };
		case "ticket":
			if (!fresh()) return {};
			sql.exec("INSERT INTO weblogins (id, key, code, name, uuid, created) VALUES (?, '', '', ?, ?, ?)", b.id, b.name, b.uuid, now);
			return { ok: true };
		case "poll": {
			const r = one("SELECT id, name, uuid FROM weblogins WHERE id = ? AND key = ?", b.id, b.key);
			return !r ? {} : r.name ? open(r) : { wait: true };
		}
		case "use": {
			const r = one("SELECT id, name, uuid FROM weblogins WHERE id = ? AND key = '' AND created > ?", b.id, now - TICKET_AGE);
			return r ? open(r) : {};
		}
		case "me": {
			const r = one("SELECT name, uuid FROM websessions WHERE id = ? AND created > ?", b.session, now - SESSION_AGE);
			return r ? { ...shop(r.name.toLowerCase()), name: r.name, uuid: r.uuid } : {};
		}
		case "logout":
			sql.exec("DELETE FROM websessions WHERE id = ?", b.session);
			return { ok: true };
	}
	return {};
}
