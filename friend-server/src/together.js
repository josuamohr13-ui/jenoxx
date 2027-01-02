/*
 * Zusammen schauen und hoeren (YouTube, Twitch, Spotify ...): ein Raum mit einem Gastgeber. Der Server gibt nur weiter, welche
 * Seite offen ist und an welcher Stelle. Das Video selbst laedt jeder direkt vom Anbieter.
 *
 *   TOG open b64(json)        Raum aufmachen           -> TOGROOM b64(json)
 *   TOG invite name           einladen                 -> beim anderen TOGINV id von b64(json)
 *   TOG join id | TOG no id   annehmen / ablehnen
 *   TOG state b64(json)       Gastgeber: Seite, Stelle, laeuft / Pause -> TOGSTATE an alle
 *   TOG ask b64(json)         Gast moechte etwas aendern (nur wenn der Gastgeber es erlaubt) -> TOGASK beim Gastgeber
 *   TOG free 0|1, TOG kick name, TOG host name, TOG leave
 */
export const TOGETHER_TABLES = `
	CREATE TABLE IF NOT EXISTS tog_rooms (id TEXT PRIMARY KEY, host TEXT NOT NULL, free INTEGER NOT NULL DEFAULT 0, state TEXT NOT NULL DEFAULT '{}', time INTEGER NOT NULL);
	CREATE TABLE IF NOT EXISTS tog_members (uid TEXT PRIMARY KEY, room TEXT NOT NULL, since INTEGER NOT NULL);
	CREATE TABLE IF NOT EXISTS tog_invites (room TEXT NOT NULL, uid TEXT NOT NULL, time INTEGER NOT NULL, PRIMARY KEY (room, uid));
`;
const MAX_MEMBERS = 10, INVITE_MS = 5 * 60 * 1000, ROOM_MS = 12 * 60 * 60 * 1000;
const NAME_RE = /^[A-Za-z0-9_]{3,16}$/;

/** Nur echte https-Seiten, keine Adressen im eigenen Netz. */
export function safeUrl(raw) {
	let u;
	try {
		u = new URL(String(raw || ""));
	} catch (e) {
		return "";
	}
	const h = u.hostname.toLowerCase();
	if (u.protocol !== "https:" || u.username || u.password || (u.port && u.port !== "443")) return "";
	if (!/\.[a-z]{2,}$/.test(h) || /(^|\.)(localhost|local|lan|internal|home|corp|test|example|invalid|onion)$/.test(h)) return "";
	return u.href.length <= 600 ? u.href : "";
}

/** Zustand vom Gastgeber: nur bekannte Felder. */
export function cleanState(raw) {
	const o = raw && typeof raw === "object" ? raw : {};
	const num = (v, max) => (Number.isFinite(Number(v)) ? Math.max(0, Math.min(max, Math.round(Number(v) * 10) / 10)) : 0);
	return { u: safeUrl(o.u), t: String(o.t || "").replace(/[\x00-\x1f\u00a7]/g, "").slice(0, 100), p: num(o.p, 360000), d: num(o.d, 360000), on: o.on ? 1 : 0 };
}

/** Ab dieser Version kennt das Spiel Einladungen (Zusammen schauen, Mini Games). Die Test-Versionen davor heissen 123.x. */
export const knows = (info) => {
	const m = /beta\.(\d+)(?:\.(\d+))?/.exec(info.game || "");
	return !!info.game && (!m || Number(m[1]) >= 124 || (Number(m[1]) === 123 && !!m[2]));
};

/** Kennt dieses Spiel auch die neueren Mini Games (Schiffe versenken usw.)? */
export const knowsNew = (info) => {
	const m = /beta\.(\d+)(?:\.(\d+))?/.exec(info.game || "");
	return !!info.game && (!m || Number(m[1]) >= 126 || (Number(m[1]) === 125 && Number(m[2] || 0) >= 16));
};

/** Warum kann man diesen Spieler gerade nicht einladen? "" = geht. */
export function whyNot(all, shown, ok = knows) {
	if (!all.length) return shown + " is not online right now.";
	if (!all.some((i) => i.game)) return shown + " only has the launcher open. " + shown + " needs to start the game first.";
	if (!all.some(ok)) return shown + " has an old JenoXx version. " + shown + " only needs to close the game and restart the launcher.";
	return "";
}

export class Together {
	constructor(hub, b64, unb64, id) {
		this.hub = hub;
		this.b64 = b64;
		this.unb64 = unb64;
		this.id = id;
		this.last = new Map();
	}

	room(uid) {
		return this.hub.one("SELECT r.* FROM tog_members m JOIN tog_rooms r ON r.id = m.room WHERE m.uid = ?", uid);
	}

	members(id) {
		return this.hub.all("SELECT uid FROM tog_members WHERE room = ? ORDER BY since", id).map((r) => r.uid);
	}

	json(raw) {
		try {
			return JSON.parse(this.unb64(raw || "") || "{}");
		} catch (e) {
			return {};
		}
	}

	/** Nur an das Spiel, der Launcher kann damit nichts anfangen. */
	toGame(uid, ...parts) {
		for (const w of this.hub.sockets(uid)) if (this.hub.info(w).game) this.hub.send(w, ...parts);
	}

	/** Wer ist im Raum? An alle. */
	sync(id) {
		const r = this.hub.one("SELECT * FROM tog_rooms WHERE id = ?", id);
		if (!r) return;
		const all = this.members(id), names = all.map((u) => this.hub.display(u));
		for (const u of all) this.toGame(u, "TOGROOM", this.b64(JSON.stringify({ id, host: this.hub.display(r.host), mine: u === r.host, free: !!r.free, who: names })));
	}

	leave(uid) {
		const r = this.room(uid);
		if (!r) return;
		this.hub.sql.exec("DELETE FROM tog_members WHERE uid = ?", uid);
		this.toGame(uid, "TOGROOM", "-");
		const rest = this.members(r.id);
		if (!rest.length) {
			this.hub.sql.exec("DELETE FROM tog_rooms WHERE id = ?", r.id);
			this.hub.sql.exec("DELETE FROM tog_invites WHERE room = ?", r.id);
			return;
		}
		if (r.host === uid) this.hub.sql.exec("UPDATE tog_rooms SET host = ? WHERE id = ?", rest[0], r.id);
		this.sync(r.id);
	}

	/** Spiel zu: nach dem Trennen nicht im Raum haengen bleiben. */
	gone(uid) {
		if (!this.hub.sockets(uid).some((w) => this.hub.info(w).game)) this.leave(uid);
	}

	handle(ws, me, p) {
		const hub = this.hub, op = p[1], now = Date.now();
		if (op === "open") {
			hub.sql.exec("DELETE FROM tog_invites WHERE time < ?", now - INVITE_MS);
			for (const o of hub.all("SELECT id FROM tog_rooms WHERE time < ?", now - ROOM_MS)) {
				hub.sql.exec("DELETE FROM tog_members WHERE room = ?", o.id);
				hub.sql.exec("DELETE FROM tog_rooms WHERE id = ?", o.id);
			}
			this.leave(me);
			const id = this.id(8);
			hub.sql.exec("INSERT INTO tog_rooms (id, host, state, time) VALUES (?, ?, ?, ?)", id, me, JSON.stringify(cleanState(this.json(p[2]))), now);
			hub.sql.exec("INSERT INTO tog_members (uid, room, since) VALUES (?, ?, ?)", me, id, now);
			return this.sync(id);
		}
		if (op === "join" || op === "no") {
			const inv = hub.one("SELECT * FROM tog_invites WHERE room = ? AND uid = ? AND time > ?", String(p[2] || ""), me, now - INVITE_MS);
			const r = inv && hub.one("SELECT * FROM tog_rooms WHERE id = ?", inv.room);
			if (inv) hub.sql.exec("DELETE FROM tog_invites WHERE room = ? AND uid = ?", inv.room, me);
			if (op === "no") return r ? hub.notice(r.host, hub.display(me) + " does not want to join right now.") : undefined;
			if (!r) return hub.error(ws, "This invitation is no longer valid.");
			if (this.members(r.id).length >= MAX_MEMBERS) return hub.error(ws, "This group is full.");
			this.leave(me);
			hub.sql.exec("INSERT INTO tog_members (uid, room, since) VALUES (?, ?, ?)", me, r.id, now);
			this.sync(r.id);
			this.toGame(me, "TOGSTATE", this.b64(r.state));
			this.toGame(r.host, "TOGHI", hub.display(me)); // der Gastgeber schickt gleich die genaue Stelle
			return hub.notice(r.host, hub.display(me) + " joined you.");
		}
		const r = this.room(me);
		if (!r) return op === "leave" ? this.toGame(me, "TOGROOM", "-") : undefined;
		if (op === "leave") return this.leave(me);
		if (op === "ask") {
			if (r.host === me || !r.free || !this.pace(me, 400)) return;
			const j = this.json(p[2]);
			return this.toGame(r.host, "TOGASK", hub.display(me), this.b64(JSON.stringify(cleanState(j))));
		}
		if (r.host !== me && !(op === "invite" && r.free)) return hub.error(ws, op === "invite" ? "Only " + hub.display(r.host) + " can invite more players." : "Only the host can do that.");
		if (op === "invite") {
			const name = String(p[2] || ""), other = name.toLowerCase();
			if (!NAME_RE.test(name) || other === me) return;
			if (!this.pace(me + "/inv", 1500)) return hub.error(ws, "Wait a moment.");
			const to = hub.sockets(other), shown = hub.user(other) ? hub.display(other) : name, games = to.filter((w) => knows(hub.info(w)));
			const no = whyNot(to.map((w) => hub.info(w)), shown);
			if (no) return hub.error(ws, no);
			const here = (hub.presence(me) || {}).where || "";
			if (!hub.areFriends(me, other) && !games.some((w) => { const near = hub.nearby().get(w); return (near && near.has(me)) || (here && hub.info(w).where === here); }))
				return hub.error(ws, "You can only invite friends or players on your server.");
			if (this.members(r.id).includes(other)) return hub.error(ws, shown + " is already here.");
			hub.sql.exec("INSERT OR REPLACE INTO tog_invites (room, uid, time) VALUES (?, ?, ?)", r.id, other, now);
			for (const w of games) hub.send(w, "TOGINV", r.id, hub.display(me), this.b64(r.state));
			return hub.notice(me, "Invitation sent to " + shown + ".");
		}
		if (op === "state") {
			if (!this.pace(me + "/st", 200)) return;
			const st = cleanState(this.json(p[2]));
			const old = JSON.parse(r.state);
			if (st.u !== old.u || st.on !== old.on || Math.abs(st.p - old.p) > 20) hub.sql.exec("UPDATE tog_rooms SET state = ? WHERE id = ?", JSON.stringify(st), r.id);
			for (const u of this.members(r.id)) if (u !== me) this.toGame(u, "TOGSTATE", this.b64(JSON.stringify(st)));
			return;
		}
		if (op === "free") {
			hub.sql.exec("UPDATE tog_rooms SET free = ? WHERE id = ?", p[2] === "1" ? 1 : 0, r.id);
			return this.sync(r.id);
		}
		const other = String(p[2] || "").toLowerCase();
		if (!this.members(r.id).includes(other) || other === me) return;
		if (op === "kick") return this.leave(other);
		if (op === "host") {
			hub.sql.exec("UPDATE tog_rooms SET host = ? WHERE id = ?", other, r.id);
			return this.sync(r.id);
		}
	}

	pace(key, ms) {
		const now = Date.now();
		if (now - (this.last.get(key) || 0) < ms) return false;
		if (this.last.size > 4000) this.last.clear();
		this.last.set(key, now);
		return true;
	}
}
