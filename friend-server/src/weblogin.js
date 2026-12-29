/*
 * Anmelden im Website-Shop ueber den JenoXx Launcher (dort ist man schon mit Microsoft angemeldet).
 *
 * Weg 1, von der Website aus:
 *   POST /web/start                    -> { id, key, code }   Website zeigt den Code und oeffnet jenoxx://login?id=<id>
 *   GET  /web/info?id=                 -> { code }            der Launcher zeigt denselben Code und fragt nach
 *   POST /web/approve {id}             (Anmeldung wie beim Cloud-Sync, siehe cloud.js)
 *   POST /web/poll {id, key}           -> { wait } oder { session, name }
 * Weg 2, vom Launcher aus (Knopf "Shop"):
 *   POST /web/ticket                   (Anmeldung wie beim Cloud-Sync) -> { ticket }, einmal und 2 Minuten gueltig
 *   POST /web/use {ticket}             -> { session, name }
 * Danach (Kopfzeile "Authorization: Bearer <session>"):
 *   GET  /web/me                       -> { name, uuid, plus, plusUntil, discount, items, free }
 *   POST /web/checkout {item, for}     -> { url }  (Stripe)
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
async function sha(s) {
	return [...new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s)))].map((b) => b.toString(16).padStart(2, "0")).join("");
}
/** Kurzer Code zum Vergleichen (ohne leicht verwechselbare Zeichen). */
function shortCode() {
	const abc = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
	return [...crypto.getRandomValues(new Uint8Array(4))].map((b) => abc[b % abc.length]).join("");
}

async function hub(env, op, body) {
	const r = await env.HUB.get(env.HUB.idFromName("global")).fetch("https://hub/web/" + op, { method: "POST", body: JSON.stringify(body) });
	return r.json();
}

/** Wege des Workers. null = nicht zustaendig. */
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
			const r = await hub(env, "start", { id: s.id, key: await sha(s.key), code: s.code });
			return r.ok ? json(s) : json({ error: "Gerade melden sich zu viele an. Versuch es gleich nochmal." }, 429);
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
		case "POST /web/logout":
			await hub(env, "logout", { session: await sha(m[1]) });
			return json({ ok: true });
		case "POST /web/checkout": {
			const r = await startCheckout(env, url.origin, String(body.item || ""), { uid: me.name.toLowerCase(), plus: me.discount > 0 }, String(body.for || "").trim());
			return r.url ? json({ url: r.url }) : json({ error: r.text, title: r.title }, r.status);
		}
	}
	return json({ error: "Nicht gefunden" }, 404);
}

export const WEB_TABLES = `
	CREATE TABLE IF NOT EXISTS weblogins (id TEXT PRIMARY KEY, key TEXT NOT NULL, code TEXT NOT NULL, name TEXT, uuid TEXT, created INTEGER NOT NULL);
	CREATE TABLE IF NOT EXISTS websessions (id TEXT PRIMARY KEY, name TEXT NOT NULL, uuid TEXT NOT NULL, created INTEGER NOT NULL);
	CREATE TABLE IF NOT EXISTS webnonces (n TEXT PRIMARY KEY, t INTEGER NOT NULL);
`;

/** Im FriendHub (kennt die Kaeufe). shop: Spieler-Infos zu einem Namen. */
export function webHub(sql, op, b, shop, now = Date.now()) {
	const one = (q, ...a) => sql.exec(q, ...a).toArray()[0];
	sql.exec("DELETE FROM weblogins WHERE created < ?", now - START_AGE);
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
