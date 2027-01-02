/*
 * JenoXx Friend Server (Cloudflare Worker + Durable Objects)
 *
 * Laeuft komplett in der Cloud - niemand muss ein Programm offen haben.
 *   /friends          WebSocket: Freunde, Anfragen, Gruppen, Chats, Welt-Einladungen
 *   /relay/host|join|data   WebSocket: Tunnel fuer Welt-Hosting ohne Port-Freigabe
 *   /status           kurzer Status (JSON)
 *   alles andere      Webseite + Update-Dateien (statische Dateien aus public/)
 *
 * Protokoll (Text-Zeilen, Felder mit TAB getrennt) wie beim bisherigen JenoXx Friend Server:
 *   Client: HELLO name uuid ver | AUTH | AUTH_OFFLINE | FREQ | FACCEPT | FDENY | FCANCEL | FREMOVE | MSG | GMSG
 *           GCREATE | GINVITE | GACCEPT | GDENY | GLEAVE | GKICK | WINVITE | HISTORY | PRIVACY | STATUS | PING | RELAY
 *   Server: CHALLENGE | WELCOME | SYNC | CHAT | HIST | WINVITE | NOTICE | ERROR | PONG | RELAYCODE
 */

import { verifyKeyAuth } from "./auth.js";
import { cloudRoute } from "./cloud.js";
export { CloudStore } from "./cloud.js";
import { capesRoute } from "./capes.js";
export { CapeHub } from "./capes.js";
export { StoryHub } from "./stories.js";
import { DiscordBot, DISCORD_TABLES } from "./discord.js";
import { CATALOG, PAID_ITEMS, itemsOf, plusDays, shopRoute, DAY, cleanStyle, styleUsed, PLUS_DISCOUNT, payReady } from "./shop.js";
import { MAX_CREDIT, WALLET_TABLES, Wallet } from "./wallet.js";
import { KOFI_TABLES, Kofi } from "./kofi.js";
import { WEB_TABLES, WebAsk, donateLink, sha, webHub, webRoute } from "./weblogin.js";
import { DEV_TABLES, DevDesk, devRoute } from "./dev.js";
import { CREATOR_TABLES, Creators } from "./creators.js";
import { TOGETHER_TABLES, Together } from "./together.js";
import { GAMES_TABLES, Games } from "./games.js";

const NAME_RE =/^[A-Za-z0-9_]{1,16}$/;
const CODE_RE = /^[a-f0-9]{24}$/;
const GOOGLE_FILE = "googlecaa2a0c1af5ed917.html";
const MAX_TEXT = 256;
const MAX_HISTORY = 100;
const KEEP_MESSAGES = 200;
const MAX_GROUP_SIZE = 30;
/** Rollen, die der Besitzer vergeben kann (reine Anzeige, keine Rechte). */
const ROLES = { dev: "Developer", vip: "VIP", special: "Special", tester: "Tester", friend: "Friends" };
// Sterne, die sich der Besitzer selbst geben kann (seine Rechte aendern sich dadurch nie)
const STARS = { ...ROLES, owner: "Owner", plus: "JenoXx+", white: "White" };
const MAX_OWNED_GROUPS = 10, MAX_OWNED_GROUPS_PLUS = 75;
const MAX_RELAY_STREAMS = 16;
// Privatsphaere-Bits (Reihenfolge wie in der Mod): Server zeigen, Welt-Einladungen, Nachrichten, Anfragen, Gruppen, unsichtbar
const P_SHOW = 0, P_INVITES = 1, P_MESSAGES = 2, P_REQUESTS = 3, P_GROUPS = 4, P_INVISIBLE = 5, P_MSG_ALL = 6;
const DEFAULT_PRIVACY = "111110";
const MAX_FRIENDS = 100; // mit JenoXx+ unbegrenzt
const SKIN_URL_RE = /^https:\/\/textures\.minecraft\.net\/texture\/[0-9a-f]{32,80}$/;

/**
 * Prueft bei Mojang, ob der Spieler wirklich dieses Konto ist (wie ein normaler Minecraft-Server).
 * Mehrere Versuche, weil Mojang direkt nach dem Join manchmal noch 204 meldet oder kurz drosselt (429/5xx).
 * Ergebnis: { prof } bei Erfolg, sonst { why } mit dem Grund fuer die Fehlermeldung.
 */
async function verifyMojang(name, serverId) {
	const delays = [0, 400, 800, 1500, 2500];
	let why = "no answer";
	for (const d of delays) {
		if (d) await new Promise((r) => setTimeout(r, d));
		try {
			const r = await fetch("https://sessionserver.mojang.com/session/minecraft/hasJoined?username=" + encodeURIComponent(name) + "&serverId=" + encodeURIComponent(serverId), {
				headers: { "User-Agent": "JenoXx-FriendServer/1.0", Accept: "application/json" },
			});
			if (r.status === 200) {
				const prof = await r.json().catch(() => null);
				if (prof && prof.id) return { prof };
				why = "Mojang 200 without profile";
			} else {
				why = "Mojang " + r.status;
				if (r.status === 403) break; // Cloudflare-Netz gesperrt - Wiederholen hilft nicht, Client nutzt AUTH_KEY
			}
		} catch (e) {
			why = "Mojang unreachable";
		}
	}
	return { why };
}

/** Dauer in Tagen lesbar: "3 hours", "4 days", "5 years" ... */
export function spanText(days) {
	const r = (n) => Math.round(n * 10) / 10;
	const unit = (n, w) => r(n) + " " + w + (r(n) === 1 ? "" : "s");
	if (days < 1) return unit(days * 24, "hour");
	if (days >= 365 && Math.abs(days / 365 - Math.round(days / 365)) < 0.01) return unit(days / 365, "year");
	if (days >= 31 && Math.abs(days / 31 - Math.round(days / 31)) < 0.01) return unit(days / 31, "month");
	if (days >= 7 && Math.abs(days / 7 - Math.round(days / 7)) < 0.01) return unit(days / 7, "week");
	return unit(days, "day");
}

export default {
	async fetch(request, env) {
		const url = new URL(request.url);
		const path = url.pathname.replace(/\/+$/, "") || "/";
		const ws = (request.headers.get("Upgrade") || "").toLowerCase() === "websocket";

		if (path === "/friends") {
			if (!ws) return text("WebSocket erwartet", 426);
			return env.HUB.get(env.HUB.idFromName("global")).fetch(request);
		}
		if (path.startsWith("/story/")) {
			// MCStory (src/stories.js)
			if (!env.STORY) return text("MCStory ist noch nicht eingerichtet", 503);
			return env.STORY.get(env.STORY.idFromName("global")).fetch(request);
		}
		if (path === "/relay/status") {
			// Vor dem Beitreten: ist der Host gerade ueber das Relay erreichbar?
			const code = url.searchParams.get("code") || "";
			if (!CODE_RE.test(code)) return text("Ungueltiger Code", 400);
			return env.RELAY.get(env.RELAY.idFromName(code)).fetch("https://relay/status");
		}
		const m = path.match(/^\/relay\/(host|join|data)$/);
		if (m) {
			if (!ws) return text("WebSocket erwartet", 426);
			const code = url.searchParams.get("code") || "";
			if (!CODE_RE.test(code)) return text("Ungueltiger Code", 400);
			return env.RELAY.get(env.RELAY.idFromName(code)).fetch(request);
		}
		// Downloads von der Webseite: zaehlen, dann zur Datei weiterleiten (Launcher oder JenoXx Mod fuer eine Version)
		const dl = path.match(/^\/dl\/(launcher|mod)(?:\/([0-9][0-9.]{0,15}|linux-amd64(?:-targz)?|darwin-arm64|darwin-amd64))?$/);
		if (dl) return downloadRoute(env, url, dl[1], dl[2]);
		// Google Search Console: Nachweis, dass die Seite uns gehoert. Als Datei in website/ wuerde Cloudflare auf die Adresse ohne .html umleiten.
		if (path === "/" + GOOGLE_FILE) return new Response("google-site-verification: " + GOOGLE_FILE, { headers: { "content-type": "text/html; charset=utf-8" } });
		if (path === "/stats") {
			const r = await env.HUB.get(env.HUB.idFromName("global")).fetch("https://hub/stats");
			return new Response(await r.text(), { headers: { "content-type": "application/json", "access-control-allow-origin": "*", "cache-control": "max-age=60" } });
		}
		if (path === "/" || path === "/status") {
			const r = await env.HUB.get(env.HUB.idFromName("global")).fetch("https://hub/status");
			return new Response(await r.text(), { headers: { "content-type": "application/json", "access-control-allow-origin": "*" } });
		}
		const cloud = await cloudRoute(request, env, url, path);
		if (cloud) return cloud;
		const capes = await capesRoute(request, env, url, path);
		if (capes) return capes;
		const web = await webRoute(request, env, url, path);
		if (web) return web;
		const dev = await devRoute(request, env, url, path, sha);
		if (dev) return dev;
		const shop = await shopRoute(request, env, url, path);
		if (shop) return shop;
		return text("Nicht gefunden", 404);
	},
};

/** update.json (aus den Webseiten-Dateien) lesen, Download zaehlen, auf die Datei umleiten. */
async function downloadRoute(env, url, kind, mc) {
	// Launcher: die Setup-Datei, die ueber viele Updates gleich bleibt (ci/setup.sh)
	if (kind === "launcher" && !mc && env.ASSETS) {
		const r = await env.ASSETS.fetch(new Request(new URL("/setup/setup.json", url))).catch(() => null);
		if (r && r.ok) {
			await countDownload(env, kind);
			return Response.redirect(new URL("/setup/JenoXxClient.exe", url).href, 302);
		}
	}
	let manifest = null;
	for (const ch of ["beta", "stable"]) {
		try {
			const r = env.ASSETS ? await env.ASSETS.fetch(new Request(new URL("/" + ch + "/update.json", url))) : null;
			if (r && r.ok) {
				manifest = await r.json();
				break;
			}
		} catch (e) {}
	}
	if (!manifest) return text("Download gerade nicht verfuegbar", 503);
	let target = null;
	if (kind === "launcher") {
		// Linux und Mac: am liebsten AppImage oder DMG, "-targz" ist ausdruecklich das Archiv
		const l = manifest.launcher || {}, all = { ...l.older, ...l.systems }, s = mc && (all[mc + "-appimage"] || all[mc + "-dmg"] || all[mc.replace("-targz", "")]);
		target = mc ? s && s.url : l.url;
	}
	else if (mc && manifest.mods && manifest.mods[mc]) target = manifest.mods[mc].url;
	if (!target) return text("Diese Version gibt es nicht", 404);
	await countDownload(env, kind);
	return Response.redirect(target, 302);
}

async function countDownload(env, kind) {
	try {
		await env.HUB.get(env.HUB.idFromName("global")).fetch("https://hub/count?k=" + kind, { method: "POST" });
	} catch (e) {}
}

function text(s, status) {
	return new Response(s, { status, headers: { "content-type": "text/plain; charset=utf-8" } });
}

function b64(s) {
	const bytes = new TextEncoder().encode(s);
	let bin = "";
	for (const b of bytes) bin += String.fromCharCode(b);
	return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function unb64(s) {
	s = (s || "").replace(/-/g, "+").replace(/_/g, "/");
	while (s.length % 4) s += "=";
	const bin = atob(s);
	const bytes = new Uint8Array(bin.length);
	for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
	return new TextDecoder().decode(bytes);
}

function randomHex(bytes) {
	const a = crypto.getRandomValues(new Uint8Array(bytes));
	return [...a].map((b) => b.toString(16).padStart(2, "0")).join("");
}

const lc = (s) => (s || "").toLowerCase();
const pair = (a, b) => (a < b ? [a, b] : [b, a]);
const friendConv = (a, b) => "f:" + pair(lc(a), lc(b)).join("|");
const clean = (s, max) => [...(s || "").replace(/[\u0000-\u001f\u007f]/g, " ").trim()].slice(0, max).join("");

// =====================================================================================
//  FriendHub: eine Instanz fuer alle Spieler
// =====================================================================================
export class FriendHub {
	constructor(ctx, env) {
		this.ctx = ctx;
		this.env = env;
		this.sql = ctx.storage.sql;
		this.sql.exec(`
			CREATE TABLE IF NOT EXISTS users (id TEXT PRIMARY KEY, name TEXT NOT NULL, uuid TEXT, privacy TEXT NOT NULL DEFAULT '${DEFAULT_PRIVACY}', seen INTEGER);
			CREATE TABLE IF NOT EXISTS friends (a TEXT NOT NULL, b TEXT NOT NULL, since INTEGER, PRIMARY KEY (a, b));
			CREATE TABLE IF NOT EXISTS requests (src TEXT NOT NULL, dst TEXT NOT NULL, time INTEGER, PRIMARY KEY (src, dst));
			CREATE TABLE IF NOT EXISTS groups (id TEXT PRIMARY KEY, name TEXT NOT NULL, owner TEXT NOT NULL, created INTEGER);
			CREATE TABLE IF NOT EXISTS members (gid TEXT NOT NULL, uid TEXT NOT NULL, joined INTEGER, PRIMARY KEY (gid, uid));
			CREATE TABLE IF NOT EXISTS ginvites (gid TEXT NOT NULL, uid TEXT NOT NULL, src TEXT, PRIMARY KEY (gid, uid));
			CREATE TABLE IF NOT EXISTS counters (k TEXT PRIMARY KEY, n INTEGER NOT NULL DEFAULT 0);
			CREATE TABLE IF NOT EXISTS messages (seq INTEGER PRIMARY KEY AUTOINCREMENT, conv TEXT NOT NULL, sender TEXT NOT NULL, time INTEGER, text TEXT);
			CREATE INDEX IF NOT EXISTS messages_conv ON messages (conv, seq);
			CREATE TABLE IF NOT EXISTS relays (code TEXT PRIMARY KEY, uid TEXT NOT NULL, created INTEGER);
			CREATE TABLE IF NOT EXISTS perks (uid TEXT PRIMARY KEY, plus_until INTEGER NOT NULL DEFAULT 0, items TEXT NOT NULL DEFAULT '', discord TEXT, discord_name TEXT, role INTEGER NOT NULL DEFAULT 0, style TEXT);
			CREATE TABLE IF NOT EXISTS gifts (id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL, item TEXT NOT NULL, text TEXT NOT NULL, src TEXT NOT NULL, time INTEGER);
			CREATE TABLE IF NOT EXISTS roles (uid TEXT PRIMARY KEY, name TEXT NOT NULL, role TEXT NOT NULL, since INTEGER);
			CREATE TABLE IF NOT EXISTS stars (uid TEXT PRIMARY KEY, pick TEXT NOT NULL);
			CREATE TABLE IF NOT EXISTS shares (id TEXT PRIMARY KEY, src TEXT NOT NULL, dst TEXT NOT NULL, kind TEXT NOT NULL, time INTEGER NOT NULL);
			CREATE TABLE IF NOT EXISTS sitelinks (k TEXT PRIMARY KEY, v TEXT NOT NULL);
			CREATE TABLE IF NOT EXISTS freebies (item TEXT PRIMARY KEY);
			CREATE TABLE IF NOT EXISTS tokens (token TEXT PRIMARY KEY, uid TEXT NOT NULL, created INTEGER);
			CREATE TABLE IF NOT EXISTS payments (ref TEXT PRIMARY KEY, uid TEXT NOT NULL, item TEXT NOT NULL, buyer TEXT, time INTEGER);
		` + WEB_TABLES + DISCORD_TABLES + DEV_TABLES + CREATOR_TABLES + TOGETHER_TABLES + GAMES_TABLES + WALLET_TABLES + KOFI_TABLES);
		this.desk = new DevDesk(this);
		this.creators = new Creators(this);
		this.together = new Together(this, b64, unb64, randomHex);
		this.games = new Games(this, b64, randomHex);
		this.bot = new DiscordBot(this);
		this.webAsk = new WebAsk(this);
		this.wallet = new Wallet(this);
		this.kofi = new Kofi(this);
	}

	// ---------- Hilfen fuer Verbindungen (ueberleben das Ruhen des Objekts ueber die Attachments) ----------
	info(ws) {
		return ws.deserializeAttachment() || {};
	}

	setInfo(ws, info) {
		ws.serializeAttachment(info);
	}

	/** Alle angemeldeten Verbindungen eines Spielers (die uid steht im Attachment). */
	sockets(uid) {
		return this.ctx.getWebSockets("conn").filter((w) => {
			const i = this.info(w);
			return i.authed && i.uid === uid;
		});
	}

	/** Wen hat welche Verbindung gerade in der Naehe (aus WHO, nur im Speicher; fuer Emotes). */
	nearby() {
		if (!this._near) this._near = new Map();
		return this._near;
	}

	online(uid) {
		return this.sockets(uid).length > 0;
	}

	presence(uid) {
		// Launcher und Spiel sind oft gleichzeitig verbunden: was das Spiel sagt (Server, Welt), zaehlt
		const all = this.sockets(uid).map((w) => this.info(w));
		return all.find((i) => i.game) || all.find((i) => i.where) || all[0] || null;
	}

	send(ws, ...parts) {
		try {
			ws.send(parts.join("\t"));
		} catch (e) {
			// Verbindung schon zu
		}
	}

	sendUser(uid, ...parts) {
		for (const ws of this.sockets(uid)) this.send(ws, ...parts);
	}

	notice(uid, msg) {
		this.sendUser(uid, "NOTICE", b64(msg));
	}

	error(ws, msg) {
		this.send(ws, "ERROR", b64(msg));
	}

	// ---------- Datenbank ----------
	one(q, ...a) {
		const r = this.sql.exec(q, ...a).toArray();
		return r.length ? r[0] : null;
	}

	all(q, ...a) {
		return this.sql.exec(q, ...a).toArray();
	}

	user(uid) {
		return this.one("SELECT * FROM users WHERE id = ?", uid);
	}

	display(uid) {
		const u = this.user(uid);
		return u ? u.name : uid;
	}

	privacy(uid) {
		const u = this.user(uid);
		return (u && u.privacy) || DEFAULT_PRIVACY;
	}

	allows(uid, bit) {
		return this.privacy(uid)[bit] === "1";
	}

	visible(uid) {
		return this.online(uid) && !this.allows(uid, P_INVISIBLE);
	}

	areFriends(a, b) {
		const [x, y] = pair(a, b);
		return !!this.one("SELECT 1 AS x FROM friends WHERE a = ? AND b = ?", x, y);
	}

	friendIds(uid) {
		return this.all("SELECT a, b FROM friends WHERE a = ? OR b = ?", uid, uid).map((r) => (r.a === uid ? r.b : r.a));
	}

	isMember(gid, uid) {
		return !!this.one("SELECT 1 AS x FROM members WHERE gid = ? AND uid = ?", gid, uid);
	}

	memberIds(gid) {
		return this.all("SELECT uid FROM members WHERE gid = ? ORDER BY joined", gid).map((r) => r.uid);
	}

	// ---------- Zustand fuer einen Spieler ----------
	stateFor(uid) {
		const friends = this.friendIds(uid).map((fid) => {
			const vis = this.visible(fid);
			const p = vis ? this.presence(fid) : null;
			const mode = p ? p.mode || 0 : 0;
			return {
				name: this.display(fid),
				online: vis,
				where: vis && this.allows(fid, P_SHOW) ? p.where || "" : "",
				// Public-Welten sieht jeder Freund; "nur Einladung" kommt nur ueber WINVITE
				host: vis && mode === 1 ? p.host || "" : "",
				hostMode: vis ? mode : 0,
				invites: this.allows(fid, P_INVITES),
				messages: this.allows(fid, P_MESSAGES),
			};
		});
		const sent = this.all("SELECT dst FROM requests WHERE src = ? ORDER BY time", uid).map((r) => this.display(r.dst));
		const requests = this.all("SELECT src FROM requests WHERE dst = ? ORDER BY time", uid).map((r) => this.display(r.src));
		const groups = this.all("SELECT g.* FROM groups g JOIN members m ON m.gid = g.id WHERE m.uid = ? ORDER BY g.created", uid).map((g) => ({
			id: g.id,
			name: g.name,
			owner: this.display(g.owner),
			members: this.memberIds(g.id).map((m) => ({ name: this.display(m), online: this.visible(m) })),
			invited: this.all("SELECT uid FROM ginvites WHERE gid = ?", g.id).map((r) => this.display(r.uid)),
		}));
		const groupInvites = this.all("SELECT g.*, i.src FROM ginvites i JOIN groups g ON g.id = i.gid WHERE i.uid = ?", uid).map((g) => ({
			id: g.id,
			name: g.name,
			owner: this.display(g.src || g.owner),
			size: this.memberIds(g.id).length,
		}));
		return { me: this.display(uid), friends, sent, requests, groups, groupInvites };
	}

	sync(...uids) {
		for (const uid of new Set(uids.filter(Boolean))) {
			if (!this.online(uid)) continue;
			this.sendUser(uid, "SYNC", JSON.stringify(this.stateFor(uid)));
		}
	}

	/** Alle, deren Ansicht sich aendert, wenn sich uid aendert (Freunde + Gruppen-Mitglieder). */
	syncAround(uid) {
		const ids = [uid, ...this.friendIds(uid)];
		for (const g of this.all("SELECT gid FROM members WHERE uid = ?", uid)) ids.push(...this.memberIds(g.gid));
		this.sync(...ids);
	}

	syncGroup(gid, ...extra) {
		const ids = [...this.memberIds(gid), ...this.all("SELECT uid FROM ginvites WHERE gid = ?", gid).map((r) => r.uid), ...extra];
		this.sync(...ids);
	}

	// ---------- Nachrichten ----------
	store(conv, sender, msg) {
		const time = Date.now();
		this.sql.exec("INSERT INTO messages (conv, sender, time, text) VALUES (?, ?, ?, ?)", conv, sender, time, msg);
		this.sql.exec(
			"DELETE FROM messages WHERE conv = ? AND seq <= (SELECT seq FROM messages WHERE conv = ? ORDER BY seq DESC LIMIT 1 OFFSET ?)",
			conv, conv, KEEP_MESSAGES,
		);
		return JSON.stringify({ conv, from: sender, time, text: msg });
	}

	shopInfo(uid) {
		const owner = uid === this.ownerId();
		return {
			known: !!this.perkRow(uid) || owner,
			plus: this.hasPlus(uid),
			discount: this.hasPlus(uid) && !owner ? PLUS_DISCOUNT : 0,
			items: owner ? [...PAID_ITEMS] : [...this.ownedItems(uid)],
			free: [...this.freeItems()],
		};
	}

	// ---------- HTTP ----------
	async fetch(request) {
		const url = new URL(request.url);
		if (url.pathname === "/status") {
			const n = new Set(this.ctx.getWebSockets().map((w) => this.info(w)).filter((i) => i.authed).map((i) => i.uid)).size;
			return Response.json({ name: "JenoXx Friend Server", ok: true, online: n, version: 2 });
		}
		if (url.pathname === "/count" && request.method === "POST") {
			const k = url.searchParams.get("k");
			if (k === "launcher" || k === "mod") {
				this.sql.exec("INSERT INTO counters (k, n) VALUES (?, 1) ON CONFLICT(k) DO UPDATE SET n = n + 1", k);
			}
			return new Response("ok");
		}
		if (url.pathname === "/stats") {
			const get = (k) => {
				const r = this.sql.exec("SELECT n FROM counters WHERE k = ?", k).toArray();
				return r.length ? r[0].n : 0;
			};
			const launcher = get("launcher"), mod = get("mod");
			const players = this.sql.exec("SELECT COUNT(*) AS n FROM users").toArray()[0].n;
			return Response.json({ downloads: launcher + mod, launcher, mod, players });
		}
		if (url.pathname === "/shopinfo") {
			// Fuer den Website-Shop: hat der Spieler JenoXx+, was besitzt er schon (kein Login - nur oeffentliche Infos)
			return Response.json(this.shopInfo(lc(url.searchParams.get("name") || "")));
		}
		if (url.pathname === "/donate") { // freiwillige Unterstuetzung: Link zu PayPal, den nur der Besitzer eintraegt
			if (request.method === "POST") {
				const b = await request.json(), who = webHub(this.sql, "me", b, (uid) => ({ uid }));
				if (!who.uid || who.uid !== this.ownerId()) return Response.json({ error: "owner" });
				const link = donateLink(b.link);
				if (link === null) return Response.json({ error: "link" });
				this.sql.exec("DELETE FROM sitelinks WHERE k = 'donate'");
				if (link) this.sql.exec("INSERT INTO sitelinks (k, v) VALUES ('donate', ?)", link);
			}
			return Response.json({ url: (this.one("SELECT v FROM sitelinks WHERE k = 'donate'") || {}).v || "", kofi: this.kofi.page() });
		}
		if (url.pathname === "/kofi") { // Guthaben ueber Ko-fi (src/kofi.js): Meldung von Ko-fi oder die Seite des Besitzers
			const b = await request.json();
			if (b.hook) return Response.json({ status: await this.kofi.hook(b.hook) });
			const who = webHub(this.sql, "me", b, (uid) => ({ uid }));
			return Response.json(who.uid && who.uid === this.ownerId() ? await this.kofi.admin(b) : { error: "owner" });
		}
		if (url.pathname.startsWith("/web/") && request.method === "POST") {
			// Anmeldung im Website-Shop (src/weblogin.js)
			if (url.pathname === "/web/buy") { // mit Guthaben bezahlen
				const b = await request.json(), who = webHub(this.sql, "me", b, () => ({}));
				return Response.json(who.name ? await this.wallet.buy(lc(who.name), b.item, b.for) : { error: "login" });
			}
			const plusUntil = (uid) => (this.perkRow(uid) || {}).plus_until || 0;
			const op = url.pathname.slice(5), b = await request.json();
			if (op === "start" && b.name && !this.webAsk.may(lc(b.name), b.ip)) return Response.json({ many: true });
			const who = webHub(this.sql, op === "discord" ? "me" : op, b, (uid) => ({ ...this.shopInfo(uid), owner: uid === this.ownerId(), credit: this.wallet.get(uid), plusUntil: plusUntil(uid), discord: (this.perkRow(uid) || {}).discord_name || "", discordReady: this.bot.ready() }));
			if (op === "start" && who.ok && b.name) this.webAsk.start(b.id, b.code, lc(b.name));
			if (op !== "discord") return Response.json(who);
			return Response.json(who.name && this.bot.ready() ? { ...this.bot.newCode(lc(who.name)), name: who.name } : {});
		}
		if (url.pathname === "/tokeninfo") {
			const t = url.searchParams.get("t") || "";
			this.sql.exec("DELETE FROM tokens WHERE created < ?", Date.now() - 30 * 60 * 1000);
			const r = this.one("SELECT uid FROM tokens WHERE token = ?", t);
			return Response.json(r ? { uid: r.uid, name: this.display(r.uid), plus: this.hasPlus(r.uid) && r.uid !== this.ownerId() } : {});
		}
		if (url.pathname === "/grant" && request.method === "POST") {
			const b = await request.json();
			if (this.one("SELECT 1 AS x FROM payments WHERE ref = ?", b.ref)) return Response.json({ ok: true, dup: true });
			this.sql.exec("INSERT INTO payments (ref, uid, item, buyer, time, cents) VALUES (?, ?, ?, ?, ?, ?)", b.ref, lc(b.uid), b.item, lc(b.buyer || ""), Date.now(), b.cents ?? null);
			await this.grant(lc(b.uid), b.item);
			if (plusDays(b.item) && this.bot.ready() && !(this.perkRow(lc(b.uid)) || {}).discord) this.notice(lc(b.uid), "Keep Discord open: you get the JenoXx+ role on our Discord by itself.");
			if (b.buyer && lc(b.buyer) !== lc(b.uid)) {
				this.notice(lc(b.buyer), "Your gift for " + this.display(lc(b.uid)) + ((CATALOG[b.item] || {}).credit ? " has arrived." : " is unlocked."));
				this.addGift(lc(b.uid), b.item, (CATALOG[b.item] || {}).name || b.item, this.display(lc(b.buyer)));
			} else this.notice(lc(b.uid), "Thank you! " + ((CATALOG[b.item] || {}).name || b.item) + ((CATALOG[b.item] || {}).credit ? " is on your account now." : " is now unlocked."));
			return Response.json({ ok: true });
		}
		if (url.pathname === "/refund" && request.method === "POST") {
			await this.refund((await request.json()).ref);
			return Response.json({ ok: true });
		}
		if (url.pathname === "/discordlink" && request.method === "POST") {
			const b = await request.json();
			await this.bot.link(lc(b.uid), String(b.id), String(b.name || b.id));
			return Response.json({ ok: true });
		}
		if (url.pathname === "/devdesk" && request.method === "POST") {
			const b = await request.json();
			const [res, status] = await this.desk.run(b.session, b.op, b.body || {});
			return Response.json(res, { status });
		}
		if (url.pathname === "/discord/interactions") return this.bot.interaction(request);
		// Nummer der App, damit die Mod bei Discord "Spielt JenoXx Client" zeigen kann (steht oeffentlich in jedem Bot-Link)
		if (url.pathname === "/discord/app") return Response.json({ app: this.discordApp() }, { headers: { "Cache-Control": "public, max-age=3600" } });
		if (url.pathname === "/discord/setup" && request.method === "POST") {
			const b = await request.json();
			if (Date.now() - (this.lastSetup || 0) < (this.bot.ready() ? 60000 : 5000)) return Response.json(this.bot.info());
			this.lastSetup = Date.now();
			const r = await this.bot.setup(b.origin);
			this.wakeBy(this.bot.next(Date.now()));
			return Response.json(r);
		}
		if (url.pathname === "/discord/code" && request.method === "POST") {
			const b = await request.json();
			return Response.json(this.bot.ready() ? this.bot.newCode(lc(b.uid)) : {});
		}
		if (url.pathname === "/relaycheck") {
			const code = url.searchParams.get("code") || "";
			const r = this.one("SELECT uid FROM relays WHERE code = ?", code);
			return new Response(r && this.online(r.uid) ? "ok" : "no", { status: r && this.online(r.uid) ? 200 : 403 });
		}
		const pairWs = new WebSocketPair();
		const [client, server] = Object.values(pairWs);
		this.ctx.acceptWebSocket(server, ["conn"]);
		this.setInfo(server, { authed: false });
		return new Response(null, { status: 101, webSocket: client });
	}

	async webSocketMessage(ws, data) {
		if (typeof data !== "string" || data.length > 8192) {
			ws.close(1009, "too large");
			return;
		}
		for (const line of data.split("\n")) {
			if (!line.trim()) continue;
			try {
				await this.handle(ws, line.replace(/\r$/, "").split("\t"));
			} catch (e) {
				this.error(ws, "Server error: " + (e && e.message ? e.message : e));
			}
		}
	}

	async webSocketClose(ws) {
		this.nearby().delete(ws);
		if (this._lastPing) this._lastPing.delete(ws);
		this.desk.flush(ws, true);
		this.desk.leave(ws);
		const info = this.info(ws);
		this.setInfo(ws, { ...info, authed: false });
		if (info.authed && !this.online(info.uid)) {
			this.sql.exec("UPDATE users SET seen = ? WHERE id = ?", Date.now(), info.uid);
			this.sql.exec("DELETE FROM relays WHERE uid = ?", info.uid);
			this.syncAround(info.uid);
		}
		if (info.authed && info.game) {
			this.together.gone(info.uid);
			this.games.gone(info.uid);
		}
	}

	async webSocketError(ws) {
		await this.webSocketClose(ws);
	}

	async handle(ws, p) {
		const info = this.info(ws);
		const cmd = p[0];

		if (!info.authed) {
			if (cmd === "HELLO") {
				const name = p[1] || "";
				if (!NAME_RE.test(name)) return this.fail(ws, "Invalid Minecraft name.");
				const challenge = randomHex(16);
				this.setInfo(ws, { authed: false, name, challenge });
				const offline = this.env.ALLOW_OFFLINE === "1";
				return this.send(ws, "CHALLENGE", challenge, offline ? "offline" : "online");
			}
			if (cmd === "AUTH_KEY") {
				// Beweis mit dem von Mojang zertifizierten Spieler-Schluessel (siehe auth.js) - ohne Anfrage an Mojang
				if (!info.name || !info.challenge) return this.fail(ws, "Send HELLO first.");
				const res = await verifyKeyAuth(p, info.challenge);
				if (!res.name) {
					console.log("AUTH_KEY failed for " + info.name + ": " + res.why);
					return this.fail(ws, "Login failed - could not verify your Minecraft account (" + res.why + "). Retrying automatically...");
				}
				return this.login(ws, res.name, res.uuid);
			}
			if (cmd === "AUTH" || cmd === "AUTH_OFFLINE") {
				if (!info.name || !info.challenge) return this.fail(ws, "Send HELLO first.");
				let name = info.name;
				let uuid = "";
				if (cmd === "AUTH_OFFLINE") {
					if (this.env.ALLOW_OFFLINE !== "1") return this.fail(ws, "This friend server needs a real Minecraft account.");
				} else {
					const res = await verifyMojang(info.name, info.challenge);
					if (!res.prof) {
						console.log("hasJoined failed for " + info.name + ": " + res.why);
						return this.fail(ws, "Login failed - could not verify your Minecraft account (" + res.why + "). Retrying automatically...");
					}
					const prof = res.prof;
					name = prof.name || name;
					uuid = prof.id || "";
				}
				return this.login(ws, name, uuid);
			}
			if (cmd === "PING") return this.send(ws, "PONG");
			return this.fail(ws, "Not logged in.");
		}

		const me = info.uid;
		switch (cmd) {
			case "PING":
				this.desk.ping(ws);
				return this.send(ws, "PONG");
			case "GAME": // nur das Spiel, nicht der Launcher: Version und Beginn der Spielzeit
				return this.desk.game(ws, me, p[1], p[2]);
			case "TIME": // vom Launcher: gesamte Spielzeit in Sekunden
				return this.desk.time(me, p[1]);
			case "TECH": // vom Launcher, freiwillig: System, RAM, Grafikkarte, Mods
				return this.desk.tech(me, p[1] === "-" ? "-" : unb64(p[1] || ""));
			case "FIXES": // Launcher: gibt es Loesungen fuer mich?
				return this.desk.fixes(ws, me);
			case "FIXANS":
				return this.desk.fixAnswer(me, p[1], p[2]);
			case "BUG":
				{
					const r = this.desk.bug(me, p[1], unb64(p[2] || ""));
					return r.quiet ? undefined : this.notice(me, r.ok ? "Thank you! Your report reached the JenoXx team." : "This report could not be sent. Try again later.");
				}
			case "BUGLOG": // Log und Mods zu einem Bericht, in Stuecken
				return this.desk.bugLog(me, p);
			case "PAYCREDIT": { // mit Guthaben kaufen: Name des Teils, Empfaenger oder "-"
				const r = await this.wallet.buy(me, String(p[1] || ""), p[2] && p[2] !== "-" ? p[2] : "");
				return r.ok ? this.notice(me, "Thank you! " + r.name + (p[2] && p[2] !== "-" ? " was sent to " + p[2] + "." : " is now unlocked.")) : this.error(ws, r.error);
			}
			case "STAR": {
				// welchen eigenen Stern alle sehen: auto, role, plus oder white
				const pick = ["role", "plus", "white"].includes(p[1]) ? p[1] : "";
				if (pick) this.sql.exec("INSERT INTO stars (uid, pick) VALUES (?, ?) ON CONFLICT(uid) DO UPDATE SET pick = excluded.pick", me, pick);
				else this.sql.exec("DELETE FROM stars WHERE uid = ?", me);
				return this.sendPerks(me);
			}
			case "CODE": // Creator Code benutzen, "-" = keinen mehr
				return this.creators.use(ws, me, p[1]);
			case "CWISH":
				return this.creators.wish(ws, me, p[1], p[2]);
			case "TOG": // zusammen schauen und hoeren
				return this.together.handle(ws, me, p);
			case "PLAY": // Mini Games
				return this.games.handle(ws, me, p);
			case "SHARE":
				return this.share(ws, me, p);
			case "SHAREANS": {
				const s = this.one("SELECT * FROM shares WHERE id = ? AND dst = ?", p[1] || "", me);
				if (!s || !["yes", "no", "off", "done"].includes(p[2])) return;
				if (p[2] !== "yes") this.sql.exec("DELETE FROM shares WHERE id = ?", s.id);
				return this.sendUser(s.src, "SHAREANS", s.id, p[2], this.display(me));
			}
			case "PRIVACY": {
				const bits = (p[1] || "").replace(/[^01]/g, "");
				if (bits.length !== 6 && bits.length !== 7) return; // 7. Stelle (Nachrichten von allen) ab Mod-Version beta.18
				if (bits !== this.privacy(me)) {
					this.sql.exec("UPDATE users SET privacy = ? WHERE id = ?", bits, me);
					this.syncAround(me);
				}
				return;
			}
			case "STATUS": {
				const where = clean(unb64(p[1] || ""), 64);
				const host = clean(unb64(p[2] || ""), 80);
				const mode = [0, 1, 2].includes(Number(p[3])) ? Number(p[3]) : 0;
				for (const w of this.sockets(me)) this.setInfo(w, { ...this.info(w), where, host, mode });
				return this.syncAround(me);
			}
			case "FREQ":
				return this.friendRequest(ws, me, p[1]);
			case "GIFTS": // nach dem Verbinden: Geschenke, die noch niemand gesehen hat
				return this.sendGifts(me);
			case "GIFTSEEN":
				this.sql.exec("DELETE FROM gifts WHERE uid = ? AND id <= ?", me, Number(p[1]) || 0);
				return;
			case "PERKS":
				return this.sendPerks(me);
			case "WEBOK": // Anmeldung auf der Website: der Spieler hat einen Code angeklickt
				return this.webAsk.answer(me, String(p[1] || ""), String(p[2] || "-"));
			case "WEBNO":
				return this.webAsk.answer(me, String(p[1] || ""), "");
			case "DISCORD": {
				// Konto aus der Discord-App auf dem PC des Spielers (nur mit JenoXx+)
				const now = Date.now();
				if (now - ((this.discordAsk ||= new Map()).get(me) || 0) < 3000) return;
				if (this.discordAsk.size > 2000) this.discordAsk.clear();
				this.discordAsk.set(me, now);
				await this.bot.auto(me, String(p[1] || ""), unb64(p[2] || ""), p[3] === "1");
				if (this.bot.ready()) this.wakeBy(this.bot.next(now));
				return;
			}
			case "TOKEN": {
				// einmaliger Link fuer Kauf / Discord (30 Minuten gueltig), purpose = buy | discord
				const t = randomHex(16);
				this.sql.exec("INSERT INTO tokens (token, uid, created) VALUES (?, ?, ?)", t, me, Date.now());
				return this.send(ws, "TOKEN", (p[1] || "").replace(/[^a-z]/g, "").slice(0, 12), t);
			}
			case "STYLE": {
				// Namens- und Symbol-Stil (JenoXx+): Effekte, eigene Namensfarbe/Verlauf, Farbe des Sterns
				let st = {};
				try {
					st = JSON.parse(unb64(p[1] || "") || "{}");
				} catch (e) {
					st = {};
				}
				this.ensurePerks(me);
				this.sql.exec("UPDATE perks SET style = ? WHERE uid = ?", JSON.stringify(cleanStyle(st)), me);
				return this.sendPerks(me);
			}
			case "MUSIC": {
				// Was ich gerade hoere (JenoXx+, nur wenn der Spieler es freigibt): b64(json {t, a}) oder leer
				let m = null;
				try {
					const j = JSON.parse(unb64(p[1] || "") || "null");
					if (j && j.t) m = { t: clean(String(j.t), 60), a: clean(String(j.a || ""), 60) };
				} catch (e) {
					m = null;
				}
				for (const w of this.sockets(me)) this.setInfo(w, { ...this.info(w), music: m });
				return;
			}
			case "SKIN": {
				// neuer Skin: andere JenoXx-Spieler sehen ihn sofort (ohne neu beizutreten)
				const u = p[1] || "";
				const skin = SKIN_URL_RE.test(u) ? { u, slim: p[2] === "1" } : null;
				for (const w of this.sockets(me)) this.setInfo(w, { ...this.info(w), skin });
				return;
			}
			case "ADMIN":
				return this.admin(ws, me, p);
			case "FACCEPT": {
				const other = lc(p[1]);
				if (!this.one("SELECT 1 AS x FROM requests WHERE src = ? AND dst = ?", other, me)) return this.error(ws, "No request from " + p[1] + ".");
				if (this.atFriendLimit(me)) return this.error(ws, "You have reached your friend limit (" + MAX_FRIENDS + "). With JenoXx+ you can have unlimited friends.");
				this.makeFriends(me, other);
				this.notice(other, this.display(me) + " accepted your friend request.");
				return this.syncAround(me), this.syncAround(other);
			}
			case "FDENY":
				this.sql.exec("DELETE FROM requests WHERE src = ? AND dst = ?", lc(p[1]), me);
				return this.sync(me, lc(p[1]));
			case "FCANCEL":
				this.sql.exec("DELETE FROM requests WHERE src = ? AND dst = ?", me, lc(p[1]));
				return this.sync(me, lc(p[1]));
			case "FREMOVE": {
				const [a, b] = pair(me, lc(p[1]));
				this.sql.exec("DELETE FROM friends WHERE a = ? AND b = ?", a, b);
				return this.sync(me, lc(p[1]));
			}
			case "MSG": {
				const other = lc(p[1]);
				if (other === me) return;
				if (this.areFriends(me, other)) {
					if (!this.allows(other, P_MESSAGES)) return this.error(ws, this.display(other) + " does not accept messages.");
				} else {
					// Nicht-Freunde nur, wenn der Empfaenger Nachrichten von allen erlaubt (und JenoXx schon mal benutzt hat)
					if (!this.one("SELECT 1 AS x FROM users WHERE id = ?", other)) return this.error(ws, p[1] + " does not use JenoXx Client.");
					if (!this.allows(other, P_MSG_ALL)) return this.error(ws, this.display(other) + " only accepts messages from friends.");
				}
				const msg = clean(unb64(p[2] || ""), MAX_TEXT);
				if (!msg) return;
				const json = this.store(friendConv(me, other), this.display(me), msg);
				this.sendUser(me, "CHAT", json);
				return this.sendUser(other, "CHAT", json);
			}
			case "GMSG": {
				const gid = p[1] || "";
				if (!this.isMember(gid, me)) return this.error(ws, "You are not in this group.");
				const msg = clean(unb64(p[2] || ""), MAX_TEXT);
				if (!msg) return;
				const json = this.store("g:" + gid, this.display(me), msg);
				for (const m of this.memberIds(gid)) this.sendUser(m, "CHAT", json);
				return;
			}
			case "GCREATE": {
				const name = clean(unb64(p[1] || ""), 24);
				if (!name) return this.error(ws, "Give the group a name.");
				if (this.one("SELECT COUNT(*) AS n FROM groups WHERE owner = ?", me).n >= this.maxGroups(me)) {
					return this.error(ws, "You can own at most " + this.maxGroups(me) + " groups." + (this.hasPlus(me) ? "" : " With JenoXx+ you can own 75."));
				}
				const id = randomHex(6);
				const now = Date.now();
				this.sql.exec("INSERT INTO groups (id, name, owner, created) VALUES (?, ?, ?, ?)", id, name, me, now);
				this.sql.exec("INSERT INTO members (gid, uid, joined) VALUES (?, ?, ?)", id, me, now);
				return this.sync(me);
			}
			case "GINVITE": {
				const gid = p[1] || "";
				const other = lc(p[2]);
				if (!this.isMember(gid, me)) return this.error(ws, "You are not in this group.");
				if (!this.areFriends(me, other)) return this.error(ws, "You can only invite friends.");
				if (!this.allows(other, P_GROUPS)) return this.error(ws, this.display(other) + " does not accept group invites.");
				if (this.isMember(gid, other)) return this.error(ws, this.display(other) + " is already in the group.");
				if (this.memberIds(gid).length >= MAX_GROUP_SIZE) return this.error(ws, "The group is full.");
				this.sql.exec("INSERT OR REPLACE INTO ginvites (gid, uid, src) VALUES (?, ?, ?)", gid, other, me);
				const g = this.one("SELECT name FROM groups WHERE id = ?", gid);
				this.notice(other, this.display(me) + " invited you to the group " + g.name + ".");
				return this.syncGroup(gid);
			}
			case "GACCEPT": {
				const gid = p[1] || "";
				if (!this.one("SELECT 1 AS x FROM ginvites WHERE gid = ? AND uid = ?", gid, me)) return this.error(ws, "No invite for this group.");
				this.sql.exec("DELETE FROM ginvites WHERE gid = ? AND uid = ?", gid, me);
				if (this.memberIds(gid).length >= MAX_GROUP_SIZE) return this.sync(me), this.error(ws, "The group is full.");
				this.sql.exec("INSERT OR IGNORE INTO members (gid, uid, joined) VALUES (?, ?, ?)", gid, me, Date.now());
				return this.syncGroup(gid);
			}
			case "GDENY": {
				const gid = p[1] || "";
				this.sql.exec("DELETE FROM ginvites WHERE gid = ? AND uid = ?", gid, me);
				return this.syncGroup(gid, me);
			}
			case "GLEAVE":
				return this.leaveGroup(p[1] || "", me);
			case "GKICK": {
				const gid = p[1] || "";
				const other = lc(p[2]);
				const g = this.one("SELECT owner FROM groups WHERE id = ?", gid);
				if (!g || g.owner !== me) return this.error(ws, "Only the group owner can remove members.");
				if (other === me) return;
				this.sql.exec("DELETE FROM ginvites WHERE gid = ? AND uid = ?", gid, other);
				this.sql.exec("DELETE FROM members WHERE gid = ? AND uid = ?", gid, other);
				return this.syncGroup(gid, other);
			}
			case "WINVITE": {
				const other = lc(p[1]);
				const host = (this.presence(me) || {}).host || "";
				if (!host) return this.error(ws, "Start hosting a world first.");
				if (!this.areFriends(me, other)) return this.error(ws, "You can only invite friends.");
				if (!this.allows(other, P_INVITES)) return this.error(ws, this.display(other) + " does not accept world invites.");
				if (!this.online(other)) return this.error(ws, this.display(other) + " is offline.");
				this.sendUser(other, "WINVITE", JSON.stringify({ from: this.display(me), address: host }));
				return this.notice(me, "Invite sent to " + this.display(other) + ".");
			}
			case "HISTORY": {
				const target = p[1] || "";
				let conv;
				if (target.startsWith("g:")) {
					if (!this.isMember(target.slice(2), me)) return;
					conv = target;
				} else {
					if (!this.areFriends(me, lc(target))) return;
					conv = friendConv(me, target);
				}
				const messages = this.all("SELECT sender, time, text FROM messages WHERE conv = ? ORDER BY seq DESC LIMIT ?", conv, MAX_HISTORY)
					.reverse()
					.map((m) => ({ from: m.sender, time: m.time, text: m.text }));
				return this.send(ws, "HIST", JSON.stringify({ conv, messages }));
			}
			case "WHO": {
				// Welche dieser Spieler nutzen gerade JenoXx? (fuer das Icon vor dem Namensschild)
				// Nur wer online und nicht unsichtbar ist; hoechstens 200 Namen pro Anfrage.
				const asked = (p[1] || "").split(",").map((n) => n.trim()).filter((n) => NAME_RE.test(n)).slice(0, 200);
				const onlineNow = new Set();
				for (const w of this.ctx.getWebSockets("conn")) {
					const i = this.info(w);
					if (i.authed) onlineNow.add(i.uid);
				}
				const users = asked.filter((n) => onlineNow.has(lc(n)) && !this.allows(lc(n), P_INVISIBLE));
				// fuer Emotes merken, wen dieser Spieler gerade in der Naehe hat (nur im Speicher)
				this.nearby().set(ws, new Set(asked.map(lc)));
				this.send(ws, "JXUSERS", users.join(","));
				// Cosmetics dieser Spieler
				const cos = [];
				for (const n of users) {
					const pres = this.presence(lc(n));
					if (pres && pres.cos) cos.push(n + "=" + pres.cos);
				}
				this.send(ws, "JXCOS", cos.join(";"));
				const extra = {};
				for (const n of users) {
					const uid = lc(n);
					const pres = this.presence(uid);
					const e = {};
					const role = this.starOf(uid);
					if (role) e.r = role;
					const badge = this.creators.iconOf(uid);
					if (badge) e.c = badge;
					if (this.hasPlus(uid)) {
						e.p = 1;
						const st = this.styleOf(uid);
						if (styleUsed(st)) e.s = st;
						if (pres && pres.music) e.m = pres.music;
					}
					if (pres && pres.skin) e.k = pres.skin;
					if (Object.keys(e).length) extra[n] = e;
				}
				return this.send(ws, "JXEXTRA", JSON.stringify(extra));
			}
			case "COS": {
				// eigene Cosmetics (z. B. "wings:angel,cape:galaxy"), gilt fuer alle Verbindungen des Spielers
				const code = this.filterCos(me, (p[1] || "").toLowerCase().replace(/[^a-z0-9_:,@]/g, "").slice(0, 400));
				for (const w of this.sockets(me)) this.setInfo(w, { ...this.info(w), cos: code });
				return this.desk.worn(me, code);
			}
			case "MARK": {
				// Ping (markierter Block/Mob) an JenoXx-Spieler, die mich in der Naehe haben - optional nur Freunde
				// MARK dim x y z entityId b64(label) lebensdauer farbe nurFreunde ("PING" ist schon das Keepalive)
				const now = Date.now();
				if (!this._lastPing) this._lastPing = new Map();
				if (now - (this._lastPing.get(ws) || 0) < 200) return;
				this._lastPing.set(ws, now);
				const dim = (p[1] || "").replace(/[^0-9a-f-]/gi, "").slice(0, 12);
				const nums = [p[2], p[3], p[4]].map(Number);
				if (!dim || nums.some((n) => !Number.isFinite(n) || Math.abs(n) > 3e7)) return;
				const entity = Number.isInteger(Number(p[5])) ? String(Number(p[5])) : "-1";
				const label = clean(unb64(p[6] || ""), 40);
				const life = String(Math.max(1, Math.min(90, Number(p[7]) | 0)));
				const color = /^[0-9a-f]{1,6}$/i.test(p[8] || "") ? p[8] : "5cb8ff";
				const friendsOnly = p[9] === "1";
				const name = this.display(me);
				for (const w of this.ctx.getWebSockets("conn")) {
					const i = this.info(w);
					if (w === ws || !i.authed) continue;
					const near = this.nearby().get(w);
					if (!near || !near.has(me)) continue;
					if (friendsOnly && !this.areFriends(me, i.uid)) continue;
					this.send(w, "MARK", name, dim, nums[0].toFixed(2), nums[1].toFixed(2), nums[2].toFixed(2), entity, b64(label), life, color);
				}
				return;
			}
			case "EMOTE": {
				// Emote an alle JenoXx-Spieler schicken, die mich gerade in der Naehe haben ("" = beendet)
				const id = (p[1] || "").toLowerCase().replace(/[^a-z0-9_]/g, "").slice(0, 24);
				// Bank: "bench_12" (mit Richtung) gehoert zum Kauf "bench"; die Plaetze "seat_1".."seat_4" sind fuer alle frei
				if (id && !this.owns(me, "emote_" + id.replace(/^bench_\d+$/, "bench"))) return; // nicht gekauft
				const name = this.display(me);
				for (const w of this.ctx.getWebSockets("conn")) {
					if (w === ws || !this.info(w).authed) continue;
					const near = this.nearby().get(w);
					if (near && near.has(me)) this.send(w, "EMOTE", name, id);
				}
				return;
			}
			case "DUO": {
				// Duo-Emote (Handschlag, Umarmung, Boxkampf): Einladung/Zusage/Abbruch an einen Spieler in der Naehe
				const target = (p[1] || "").toLowerCase().replace(/[^a-z0-9_]/g, "").slice(0, 16);
				const action = ["invite", "accept", "cancel"].includes(p[2]) ? p[2] : "";
				const kind = (p[3] || "").toLowerCase().replace(/[^a-z0-9_]/g, "").slice(0, 16);
				if (!target || !action || !kind || target === me) return;
				for (const w of this.sockets(target)) {
					const near = this.nearby().get(w);
					if (near && near.has(me)) this.send(w, "DUO", this.display(me), action, kind);
				}
				return;
			}
			case "RELAY": {
				// Code fuer den Hosting-Tunnel; gilt, solange der Host verbunden ist
				this.sql.exec("DELETE FROM relays WHERE uid = ?", me);
				const code = randomHex(12);
				this.sql.exec("INSERT INTO relays (code, uid, created) VALUES (?, ?, ?)", code, me, Date.now());
				return this.send(ws, "RELAYCODE", code);
			}
			default:
				return;
		}
	}

	/** Tasten oder ein Pack mit einem Spieler teilen. Tasten stehen gleich in der Nachricht, ein Pack geht danach direkt durch einen Relay-Tunnel. */
	share(ws, me, p) {
		const other = lc(p[1]), kind = p[2], data = p[3] || "", now = Date.now();
		if (!NAME_RE.test(p[1] || "") || other === me || !["keys", "pack"].includes(kind) || !/^[A-Za-z0-9_-]{4,7000}$/.test(data)) return;
		const last = ((this._shared ||= new Map()).get(me) || []).filter((t) => now - t < 600000);
		if (last.length >= 12 || now - (last[last.length - 1] || 0) < 2000) return this.error(ws, "You are sharing too fast. Wait a moment.");
		const to = this.sockets(other), name = this.user(other) ? this.display(other) : p[1];
		if (!to.length) return this.error(ws, name + " is not playing with JenoXx Client right now.");
		const games = to.filter((w) => this.info(w).game);
		if (!games.length) return this.error(ws, name + " needs the newest JenoXx version in Minecraft for this.");
		const here = (this.presence(me) || {}).where || "";
		if (!this.areFriends(me, other) && !games.some((w) => { const near = this.nearby().get(w); return (near && near.has(me)) || (here && this.info(w).where === here); }))
			return this.error(ws, "You can only share with friends or players on your server.");
		this._shared.set(me, [...last, now]);
		this.sql.exec("DELETE FROM shares WHERE time < ?", now - 30 * 60 * 1000);
		const id = randomHex(8), code = kind === "pack" ? randomHex(12) : "-";
		this.sql.exec("INSERT INTO shares (id, src, dst, kind, time) VALUES (?, ?, ?, ?, ?)", id, me, other, kind, now);
		if (kind === "pack") this.sql.exec("INSERT INTO relays (code, uid, created) VALUES (?, ?, ?)", code, me, now);
		this.send(ws, "SHAREID", id, kind, code, name);
		for (const w of games) this.send(w, "SHARED", id, this.display(me), kind, code, data);
	}

	fail(ws, msg) {
		this.error(ws, msg);
		try {
			ws.close(1008, "auth");
		} catch (e) {
			// egal
		}
	}

	login(ws, name, uuid) {
		const uid = lc(name);
		const existing = this.user(uid);
		if (existing) {
			this.sql.exec("UPDATE users SET name = ?, uuid = COALESCE(NULLIF(?, ''), uuid), seen = ? WHERE id = ?", name, uuid, Date.now(), uid);
		} else {
			this.sql.exec("INSERT INTO users (id, name, uuid, privacy, seen) VALUES (?, ?, ?, ?, ?)", uid, name, uuid, DEFAULT_PRIVACY, Date.now());
		}
		const wasOnline = this.online(uid);
		this.setInfo(ws, { authed: true, uid, name, where: "", host: "", mode: 0 });
		this.desk.enter(ws);
		this.send(ws, "WELCOME", b64(name));
		this.sync(uid);
		this.sendPerks(uid);
		this.webAsk.show(uid);
		this.ensureAlarm();
		if (this.bot.ready() && (this.perkRow(uid) || {}).discord) this.wakeBy(this.bot.next(Date.now()));
		if (!wasOnline) this.syncAround(uid);
	}

	friendRequest(ws, me, rawName) {
		const name = (rawName || "").trim();
		if (!NAME_RE.test(name)) return this.error(ws, "That is not a valid Minecraft name.");
		const other = lc(name);
		if (other === me) return this.error(ws, "You cannot add yourself.");
		if (!this.user(other)) return this.error(ws, name + " is not using the JenoXx friends system yet.");
		if (this.areFriends(me, other)) return this.error(ws, this.display(other) + " is already your friend.");
		if (this.one("SELECT 1 AS x FROM requests WHERE src = ? AND dst = ?", other, me)) {
			// Gegenseitige Anfrage -> direkt befreundet
			this.makeFriends(me, other);
			this.notice(other, this.display(me) + " accepted your friend request.");
			this.syncAround(me);
			return this.syncAround(other);
		}
		if (!this.allows(other, P_REQUESTS)) return this.error(ws, this.display(other) + " does not accept friend requests.");
		if (this.atFriendLimit(me)) return this.error(ws, "You have reached your friend limit (" + MAX_FRIENDS + "). With JenoXx+ you can have unlimited friends.");
		if (this.one("SELECT 1 AS x FROM requests WHERE src = ? AND dst = ?", me, other)) return this.error(ws, "Request already sent.");
		this.sql.exec("INSERT INTO requests (src, dst, time) VALUES (?, ?, ?)", me, other, Date.now());
		this.notice(other, this.display(me) + " sent you a friend request.");
		this.notice(me, "Friend request sent to " + this.display(other) + ".");
		return this.sync(me, other);
	}

	/** -1 = unbegrenzt (JenoXx+). */
	maxFriends(uid) {
		return this.hasPlus(uid) ? -1 : MAX_FRIENDS;
	}

	atFriendLimit(uid) {
		const max = this.maxFriends(uid);
		return max >= 0 && this.friendIds(uid).length >= max;
	}

	maxGroups(uid) {
		return this.hasPlus(uid) ? MAX_OWNED_GROUPS_PLUS : MAX_OWNED_GROUPS;
	}

	// ---------- JenoXx+, Cosmetics, Besitzer ----------
	ownerId() {
		return lc(this.env.OWNER || "JenoXx_");
	}

	ensurePerks(uid) {
		this.sql.exec("INSERT OR IGNORE INTO perks (uid) VALUES (?)", uid);
		return this.one("SELECT * FROM perks WHERE uid = ?", uid);
	}

	perkRow(uid) {
		return this.one("SELECT * FROM perks WHERE uid = ?", uid);
	}

	hasPlus(uid) {
		if (uid === this.ownerId()) return true;
		const r = this.perkRow(uid);
		return !!r && (r.plus_until === -1 || r.plus_until > Date.now());
	}

	/** Rolle eines Spielers (nur Anzeige: Farbe des Sterns), "" = keine. Der Besitzer hat "owner" oder den Stern, den er sich ausgesucht hat. */
	roleOf(uid) {
		const r = this.one("SELECT role FROM roles WHERE uid = ?", uid);
		if (uid === this.ownerId()) return r && STARS[r.role] ? r.role : "owner";
		return r && ROLES[r.role] ? r.role : "";
	}

	/** Die vergebene Rolle, egal welchen Stern der Spieler zeigt. */
	realRole(uid) {
		return uid === this.ownerId() ? "owner" : this.roleOf(uid);
	}

	/** Der Stern, den alle sehen: die Rolle, oder was sich der Spieler von seinen Sternen ausgesucht hat. "" = JenoXx+ schwarz, sonst weiss. */
	starOf(uid) {
		const role = this.roleOf(uid), r = uid === this.ownerId() ? null : this.one("SELECT pick FROM stars WHERE uid = ?", uid);
		if (!r || r.pick === "role" || (r.pick === "plus" && !this.hasPlus(uid))) return role;
		return role || this.hasPlus(uid) ? r.pick : "";
	}

	/** Geschenk merken und zeigen. Es bleibt liegen, bis das Spiel meldet, dass es zu sehen war (auch wenn der Spieler gerade offline ist). */
	addGift(uid, item, text, src) {
		this.sql.exec("INSERT INTO gifts (uid, item, text, src, time) VALUES (?, ?, ?, ?, ?)", uid, item, text, src, Date.now());
		this.sql.exec("DELETE FROM gifts WHERE uid = ? AND id NOT IN (SELECT id FROM gifts WHERE uid = ? ORDER BY id DESC LIMIT 20)", uid, uid);
		this.sendGifts(uid);
	}

	sendGifts(uid) {
		const all = this.all("SELECT id, item, text, src FROM gifts WHERE uid = ? ORDER BY id", uid);
		if (all.length) this.sendUser(uid, "GIFT", b64(JSON.stringify(all)));
	}

	/** Fuer die Verschenken-Seite des Besitzers: was ein Spieler schon hat. */
	sendPlayer(ws, name) {
		const uid = lc(name), u = this.user(uid), pj = this.perksJson(uid);
		this.send(ws, "PLAYER", b64(JSON.stringify({ n: u ? u.name : name, known: !!u, on: this.online(uid), plus: pj.plus, until: pj.until, items: pj.items, role: this.roleOf(uid), credit: pj.credit,
			discord: pj.discord, waiting: this.one("SELECT COUNT(*) AS c FROM gifts WHERE uid = ?", uid).c })));
	}

	sendRoles(ws) {
		this.send(ws, "ROLES", JSON.stringify(this.all("SELECT uid, name, role FROM roles ORDER BY since DESC").filter((r) => ROLES[r.role] && r.uid !== this.ownerId())
			.map((r) => ({ n: this.user(r.uid) ? this.display(r.uid) : r.name, r: r.role }))));
	}

	ownedItems(uid) {
		const r = this.perkRow(uid);
		return new Set(r && r.items ? r.items.split(",").filter(Boolean) : []);
	}

	freeItems() {
		return new Set(this.all("SELECT item FROM freebies").map((r) => r.item));
	}

	owns(uid, item) {
		return !PAID_ITEMS.has(item) || uid === this.ownerId() || this.ownedItems(uid).has(item) || this.freeItems().has(item);
	}

	/** Nur Cosmetics behalten, die der Spieler benutzen darf ("slot:id" oder "slot:id@name"). */
	filterCos(uid, code) {
		return code.split(",").filter((part) => {
			const id = (part.split(":")[1] || "").split("@")[0];
			return !id || this.owns(uid, id);
		}).join(",");
	}

	styleOf(uid) {
		const r = this.perkRow(uid);
		try {
			const st = r && r.style ? JSON.parse(r.style) : null;
			return st ? cleanStyle(st) : null;
		} catch (e) {
			return null;
		}
	}

	perksJson(uid) {
		const r = this.perkRow(uid) || {};
		const owner = uid === this.ownerId();
		return {
			plus: this.hasPlus(uid),
			until: owner ? -1 : r.plus_until || 0,
			items: [...this.ownedItems(uid)],
			free: [...this.freeItems()],
			credit: this.wallet.get(uid),
			owner,
			role: this.starOf(uid),
			ownRole: this.realRole(uid),
			...this.creators.perks(uid),
			maxFriends: this.maxFriends(uid),
			style: this.styleOf(uid) || cleanStyle({}),
			maxGroups: this.maxGroups(uid),
			discount: this.hasPlus(uid) && uid !== this.ownerId() ? PLUS_DISCOUNT : 0,
			discord: r.discord_name || (r.discord ? "linked" : ""),
			shop: payReady(this.env),
			kofi: this.kofi.page(),
			discordReady: this.bot.ready(),
			discordApp: this.discordApp(),
			discordOff: !!this.bot.get("off:" + uid),
			prices: Object.fromEntries(Object.entries(CATALOG).map(([k, v]) => [k, v.price])),
		};
	}

	/** Oeffentliche Nummer der JenoXx-App bei Discord; der Test-Server hat keinen eigenen Bot und bekommt sie beim Aufspielen. */
	discordApp() {
		return this.bot.get("app") || String(this.env.DISCORD_APP_ID || "");
	}

	perksToAll() {
		const all = new Set();
		for (const w of this.ctx.getWebSockets("conn")) {
			const i = this.info(w);
			if (i && i.uid) all.add(i.uid);
		}
		all.forEach((uid) => this.sendPerks(uid));
	}

	sendPerks(uid) {
		if (this.online(uid)) this.sendUser(uid, "PERKS", JSON.stringify(this.perksJson(uid)));
	}

	/** Kauf oder Geschenk freischalten (plus_month, plus_year, item:x, set:x). days ueberschreibt die Dauer (-1 = fuer immer). */
	async grant(uid, key, days) {
		const r = this.ensurePerks(uid);
		const d = days !== undefined ? days : plusDays(key);
		if (d) {
			const base = r.plus_until === -1 ? -1 : Math.max(Date.now(), r.plus_until || 0);
			const until = d < 0 || base === -1 ? -1 : base + d * DAY;
			this.sql.exec("UPDATE perks SET plus_until = ? WHERE uid = ?", until, uid);
		}
		const add = itemsOf(key);
		if (add.length) {
			const set = this.ownedItems(uid);
			add.forEach((i) => set.add(i));
			this.sql.exec("UPDATE perks SET items = ? WHERE uid = ?", [...set].join(","), uid);
		}
		const c = CATALOG[key];
		if (c && c.credit) this.wallet.add(uid, c.credit);
		await this.syncRole(uid);
		this.sendPerks(uid);
		this.syncAround(uid);
	}

	/** Geld zurueck: Gekauftes wieder wegnehmen, ausser ein anderer Kauf enthaelt es auch. Der Eintrag bleibt mit 0 Euro stehen. */
	async refund(ref) {
		const p = this.one("SELECT uid, item, cents FROM payments WHERE ref = ?", String(ref));
		if (!p || p.cents === 0) return;
		this.sql.exec("UPDATE payments SET cents = 0 WHERE ref = ?", ref);
		const credit = (CATALOG[p.item] || {}).credit;
		if (credit) this.wallet.add(p.uid, -credit);
		const r = this.ensurePerks(p.uid), d = plusDays(p.item);
		if (d && r.plus_until > 0) this.sql.exec("UPDATE perks SET plus_until = ? WHERE uid = ?", Math.max(0, r.plus_until - d * DAY), p.uid);
		const keep = new Set(this.all("SELECT item FROM payments WHERE uid = ? AND (cents IS NULL OR cents > 0)", p.uid).flatMap((x) => itemsOf(x.item)).concat(this.wallet.items(p.uid)));
		const gone = new Set(itemsOf(p.item).filter((i) => !keep.has(i)));
		if (gone.size) this.sql.exec("UPDATE perks SET items = ? WHERE uid = ?", [...this.ownedItems(p.uid)].filter((i) => !gone.has(i)).join(","), p.uid);
		await this.syncRole(p.uid);
		this.sendPerks(p.uid);
		this.syncAround(p.uid);
	}

	/** Discord-Rolle an JenoXx+ anpassen (src/discord.js). */
	async syncRole(uid) {
		const res = await this.bot.sync(uid);
		if (res === "ok" && this.hasPlus(uid)) this.notice(uid, "You have the JenoXx+ role on Discord now.");
		if (this.bot.ready()) this.wakeBy(this.bot.next(Date.now()));
	}

	/** Spaetestens dann wieder aufwachen (alarm). */
	wakeBy(t) {
		this.ctx.storage.getAlarm().then((a) => {
			if (!a || a > t) return this.ctx.storage.setAlarm(t);
		}).catch(() => {});
	}

	ensureAlarm() {
		this.ctx.storage.getAlarm().then((a) => {
			if (!a) this.ctx.storage.setAlarm(Date.now() + 6 * 60 * 60 * 1000);
		}).catch(() => {});
	}

	/** Regelmaessig: Discord-Rollen an JenoXx+ anpassen (abgelaufen -> weg). Ist der Bot noch nicht fertig, neu versuchen. */
	async alarm() {
		const later = this.env.DISCORD_BOT_TOKEN ? 60 * 60 * 1000 : 6 * 60 * 60 * 1000;
		await this.ctx.storage.setAlarm(Date.now() + later); // zuerst: so geht es auch nach einem Fehler weiter
		try {
			if (this.bot.ready()) await this.bot.sweep();
			else if (this.env.DISCORD_BOT_TOKEN) await this.bot.setup();
		} catch (e) {
			console.log("Discord-Bot: " + e);
		}
		if (this.bot.ready()) this.wakeBy(this.bot.next(Date.now()));
	}

	/** Nur der Besitzer: JenoXx+ / Cosmetics vergeben oder fuer alle freigeben. */
	async admin(ws, me, p) {
		if (me !== this.ownerId()) return this.error(ws, "Only the owner can do that.");
		const op = (p[1] || "").toUpperCase();
		const target = lc(p[2] || "");
		const done = (msg) => (ws.say ? ws.say(msg) : this.notice(me, msg));
		const keyOf = (raw) => {
			const id = lc(raw || "").replace(/[^a-z0-9_]/g, "");
			if (id.startsWith("emote_")) return "emote:" + id.slice(6);
			return CATALOG["set:" + id] ? "set:" + id : "item:" + id;
		};
		if (op === "ROLES") return this.sendRoles(ws);
		if (op === "CREATORS") return this.creators.list(ws);
		if (op === "CREATORICON") return this.creators.iconSet(ws, p[2], p[3], done);
		if (op === "WISHES" || op === "WISH") {
			if (op === "WISH" && !this.creators.wishSet(p[2], lc(p[3] || ""))) return this.error(ws, "This wish does not exist anymore.");
			return this.send(ws, "WISHES", JSON.stringify(this.creators.wishes()));
		}
		if (op === "CREATOR") return this.creators.admin(ws, p[2], p[3], done);
		if (op === "PLAYER") return NAME_RE.test(p[2] || "") ? this.sendPlayer(ws, p[2]) : undefined;
		if (op === "ROLE") {
			if (!NAME_RE.test(p[2] || "")) return this.error(ws, "Enter a valid player name.");
			const role = lc(p[3] || "");
			if (target === this.ownerId()) {
				// der eigene Stern: nur das Aussehen, der Besitzer bleibt Besitzer
				const star = role === "none" ? "owner" : role;
				if (!STARS[star]) return this.error(ws, "Unknown star.");
				this.sql.exec("INSERT INTO roles (uid, name, role, since) VALUES (?, ?, ?, ?) ON CONFLICT(uid) DO UPDATE SET role = excluded.role, since = excluded.since", target, this.display(target), star, Date.now());
				this.sendPerks(target);
				return done("Your star is now: " + STARS[star] + ".");
			}
			const had = this.roleOf(target);
			if (role === "none") {
				this.sql.exec("DELETE FROM roles WHERE uid = ?", target);
			} else {
				if (!ROLES[role]) return this.error(ws, "Unknown role.");
				this.sql.exec("INSERT INTO roles (uid, name, role, since) VALUES (?, ?, ?, ?) ON CONFLICT(uid) DO UPDATE SET name = excluded.name, role = excluded.role, since = excluded.since",
					target, p[2], role, Date.now());
				if (role !== had) this.notice(target, "You are now " + ROLES[role] + " on JenoXx Client! Your star has a new colour.");
			}
			this.sendPerks(target);
			this.sendRoles(ws);
			return done(role === "none" ? (had ? p[2] + " has no role anymore." : p[2] + " had no role.") : p[2] + " is now " + ROLES[role] + ".");
		}
		if (op === "PLUS") {
			if (!NAME_RE.test(p[2] || "")) return this.error(ws, "Enter a valid player name.");
			const days = Number(p[3]);
			if (!Number.isFinite(days)) return;
			this.ensurePerks(target);
			if (days === 0) {
				this.sql.exec("UPDATE perks SET plus_until = 0 WHERE uid = ?", target);
				await this.syncRole(target);
				this.sendPerks(target);
				this.syncAround(target);
				this.sendPlayer(ws, p[2]);
				return done("JenoXx+ removed from " + p[2] + ".");
			}
			if (days > 0 && days < 1 / 24 - 1e-9) return this.error(ws, "At least 1 hour.");
			await this.grant(target, "", days < 0 ? -1 : days);
			const span = days < 0 ? "forever" : "for " + spanText(days);
			this.addGift(target, "plus", "JenoXx+ " + span, "JenoXx");
			this.sendPlayer(ws, p[2]);
			return done("JenoXx+ given to " + p[2] + " (" + span + ").");
		}
		if (op === "CREDIT") { // Guthaben verschenken, mit Minus wieder wegnehmen
			const cents = Number(p[3]);
			if (!NAME_RE.test(p[2] || "")) return this.error(ws, "Enter a valid player name.");
			if (!Number.isInteger(cents) || !cents || Math.abs(cents) > MAX_CREDIT) return this.error(ws, "Enter a valid amount.");
			const sum = Math.max(cents, -Math.max(0, this.wallet.get(target))), text = (Math.abs(sum) / 100).toFixed(2).replace(".", ",") + " € credit";
			if (!sum) return this.error(ws, p[2] + " has no credit.");
			this.ensurePerks(target);
			this.wallet.add(target, sum);
			if (sum > 0) this.addGift(target, "credit:" + sum, text, "JenoXx");
			this.sendPerks(target);
			this.sendPlayer(ws, p[2]);
			return done(text + (sum > 0 ? " given to " : " taken from ") + p[2] + ".");
		}
		if (op === "ITEM" || op === "UNITEM") {
			if (!NAME_RE.test(p[2] || "")) return this.error(ws, "Enter a valid player name.");
			const key = keyOf(p[3]);
			const list = itemsOf(key);
			if (!list.length) return this.error(ws, "Unknown cosmetic or set: " + (p[3] || ""));
			if (op === "ITEM") {
				await this.grant(target, key, 0);
				this.addGift(target, key, CATALOG[key].name, "JenoXx");
				this.sendPlayer(ws, p[2]);
				return done(CATALOG[key].name + " given to " + p[2] + ".");
			}
			this.ensurePerks(target);
			const set = this.ownedItems(target);
			list.forEach((i) => set.delete(i));
			this.sql.exec("UPDATE perks SET items = ? WHERE uid = ?", [...set].join(","), target);
			this.sendPerks(target);
			this.sql.exec("DELETE FROM gifts WHERE uid = ? AND item = ?", target, key);
			this.sendPlayer(ws, p[2]);
			return done(CATALOG[key].name + " taken from " + p[2] + ".");
		}
		if (op === "FREE" || op === "UNFREE") {
			const key = keyOf(p[2]);
			const list = itemsOf(key);
			if (!list.length) return this.error(ws, "Unknown cosmetic or set: " + (p[2] || ""));
			for (const i of list) {
				if (op === "FREE") this.sql.exec("INSERT OR IGNORE INTO freebies (item) VALUES (?)", i);
				else this.sql.exec("DELETE FROM freebies WHERE item = ?", i);
			}
			for (const w of this.ctx.getWebSockets("conn")) {
				const i = this.info(w);
				if (i.authed) this.send(w, "PERKS", JSON.stringify(this.perksJson(i.uid)));
			}
			return done(CATALOG[key].name + (op === "FREE" ? " is now free for everyone." : " costs money again."));
		}
		if (op === "INFO") {
			if (!this.user(target)) return this.error(ws, (p[2] || "?") + " has never used JenoXx.");
			const pj = this.perksJson(target);
			const until = pj.until === -1 ? "forever" : pj.until > Date.now() ? "until " + new Date(pj.until).toISOString().slice(0, 10) : "no";
			return done(this.display(target) + ": " + (pj.ownRole ? "role " + (ROLES[pj.ownRole] || "Owner") + ", " : "") + "JenoXx+ " + until + ", cosmetics: " + (pj.items.join(", ") || "none") + (pj.discord ? ", Discord: " + pj.discord : ""));
		}
		return this.error(ws, "Unknown admin command.");
	}

	makeFriends(a, b) {
		this.sql.exec("DELETE FROM requests WHERE (src = ? AND dst = ?) OR (src = ? AND dst = ?)", a, b, b, a);
		const [x, y] = pair(a, b);
		this.sql.exec("INSERT OR IGNORE INTO friends (a, b, since) VALUES (?, ?, ?)", x, y, Date.now());
	}

	leaveGroup(gid, me) {
		const g = this.one("SELECT * FROM groups WHERE id = ?", gid);
		if (!g || !this.isMember(gid, me)) return;
		this.sql.exec("DELETE FROM members WHERE gid = ? AND uid = ?", gid, me);
		const rest = this.memberIds(gid);
		if (!rest.length) {
			this.sql.exec("DELETE FROM ginvites WHERE gid = ?", gid);
			this.sql.exec("DELETE FROM messages WHERE conv = ?", "g:" + gid);
			this.sql.exec("DELETE FROM groups WHERE id = ?", gid);
			return this.sync(me);
		}
		if (g.owner === me) this.sql.exec("UPDATE groups SET owner = ? WHERE id = ?", rest[0], gid);
		return this.syncGroup(gid, me);
	}
}

// =====================================================================================
//  Relay: Tunnel fuer Welt-Hosting (eine Instanz pro Host-Code)
//    Host:     /relay/host?code=C     (Steuerung, bekommt "OPEN <id>")
//    Spieler:  /relay/join?code=C     (Daten vom/zum Spieler)
//    Host:     /relay/data?code=C&id=N (Daten fuer genau diesen Spieler)
// =====================================================================================
export class Relay {
	constructor(ctx, env) {
		this.ctx = ctx;
		this.env = env;
	}

	async fetch(request) {
		const url = new URL(request.url);
		const kind = url.pathname.split("/").pop();
		const code = url.searchParams.get("code");
		if (kind === "status") {
			return text(this.ctx.getWebSockets("ctrl").length ? "online" : "offline", this.ctx.getWebSockets("ctrl").length ? 200 : 404);
		}
		const [client, server] = Object.values(new WebSocketPair());

		if (kind === "host") {
			const ok = await this.env.HUB.get(this.env.HUB.idFromName("global")).fetch("https://hub/relaycheck?code=" + code);
			if (!ok.ok) return text("Unbekannter Relay-Code", 403);
			for (const old of this.ctx.getWebSockets("ctrl")) old.close(1000, "replaced");
			this.ctx.acceptWebSocket(server, ["ctrl"]);
			server.serializeAttachment({ kind: "ctrl" });
		} else if (kind === "join") {
			const ctrl = this.ctx.getWebSockets("ctrl")[0];
			if (!ctrl) return text("Host ist nicht online", 404);
			if (this.ctx.getWebSockets("join").length >= MAX_RELAY_STREAMS) return text("Zu viele Spieler", 429);
			const id = String(((await this.ctx.storage.get("next")) || 0) + 1);
			await this.ctx.storage.put("next", Number(id));
			this.ctx.acceptWebSocket(server, ["join", "j:" + id]);
			server.serializeAttachment({ kind: "join", id, buf: [] });
			ctrl.send("OPEN\t" + id);
		} else if (kind === "data") {
			const id = url.searchParams.get("id") || "";
			const joiner = this.ctx.getWebSockets("j:" + id)[0];
			if (!joiner) return text("Spieler-Verbindung nicht gefunden", 404);
			this.ctx.acceptWebSocket(server, ["data", "d:" + id]);
			server.serializeAttachment({ kind: "data", id });
			// Was der Spieler schon geschickt hat, bevor der Host bereit war
			const pending = this.pending && this.pending.get(id);
			if (pending) {
				for (const chunk of pending) server.send(chunk);
				this.pending.delete(id);
			}
		} else {
			return text("?", 400);
		}
		return new Response(null, { status: 101, webSocket: client });
	}

	peer(ws) {
		const a = ws.deserializeAttachment() || {};
		if (a.kind === "join") return this.ctx.getWebSockets("d:" + a.id)[0];
		if (a.kind === "data") return this.ctx.getWebSockets("j:" + a.id)[0];
		return null;
	}

	async webSocketMessage(ws, data) {
		const a = ws.deserializeAttachment() || {};
		if (a.kind === "ctrl") {
			if (data === "PING") ws.send("PONG");
			return;
		}
		const p = this.peer(ws);
		if (p) {
			p.send(data);
		} else if (a.kind === "join") {
			// Host-Datenleitung noch nicht da: kurz puffern (max. 1 MB)
			this.pending = this.pending || new Map();
			const list = this.pending.get(a.id) || [];
			const size = list.reduce((n, c) => n + (c.byteLength || c.length || 0), 0);
			if (size < 1 << 20) list.push(data);
			this.pending.set(a.id, list);
		}
	}

	async webSocketClose(ws, code, reason) {
		const a = ws.deserializeAttachment() || {};
		if (a.kind === "ctrl") {
			for (const w of this.ctx.getWebSockets()) {
				if (w !== ws) w.close(1001, "host left");
			}
			return;
		}
		const p = this.peer(ws);
		if (p) p.close(1000, "closed");
		if (this.pending) this.pending.delete(a.id);
	}

	async webSocketError(ws) {
		await this.webSocketClose(ws);
	}
}
