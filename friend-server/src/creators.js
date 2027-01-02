/*
 * Creator Codes: der Besitzer macht jemanden zum Creator (Name + Code). Jeder Creator bekommt ein eigenes Symbol, das nur fuer
 * ihn gezeichnet wird und neben seinem Namen steht. Wer seinen Code benutzt, traegt es auch. Es kostet nichts und gibt keine Rechte.
 *
 *   ADMIN CREATOR name code | ADMIN CREATOR name none | ADMIN CREATORS
 *   CODE code ("-" = keinen mehr)          -> PERKS
 *   CWISH b64(text) farbe                  Creator wuenscht sich ein Symbol, "-" = Wunsch zurueck
 *   ADMIN CREATORICON name nummer|none     welches fertige Symbol ein Creator traegt
 *   ADMIN WISHES | ADMIN WISH name open|work|no
 *
 * Ein Symbol fertig machen: in tools/creator-icons/Draw.java zeichnen und bei SHIP eintragen (die Reihenfolge dort ist die Nummer,
 * Anleitung steht oben in der Datei), in der Mod Creators.TOTAL erhoehen und hier bei MADE eintragen. Beim naechsten Update hat es
 * der Creator von selbst.
 */
/** Fertige Symbole: Name klein geschrieben (= uid) -> [Nummer, Farbe]. */
export const MADE = {};
/** So viele fertige Symbole gibt es (wie Creators.TOTAL in der Mod) und ihre Farbe. 0 = Stern mit Sonnenbrille, den traegt der erste Creator. */
export const ICONS = [0xffffff];
export const CREATOR_TABLES = `
	CREATE TABLE IF NOT EXISTS creators (uid TEXT PRIMARY KEY, name TEXT NOT NULL, code TEXT NOT NULL UNIQUE, icon INTEGER NOT NULL DEFAULT 0, rgb INTEGER NOT NULL DEFAULT 16777215, since INTEGER);
	CREATE TABLE IF NOT EXISTS creator_fans (uid TEXT PRIMARY KEY, code TEXT NOT NULL, since INTEGER);
	CREATE TABLE IF NOT EXISTS creator_wishes (uid TEXT PRIMARY KEY, name TEXT NOT NULL, text TEXT NOT NULL, rgb INTEGER NOT NULL, at INTEGER NOT NULL, state TEXT NOT NULL DEFAULT 'open', had INTEGER NOT NULL DEFAULT 0, told INTEGER NOT NULL DEFAULT 0);
	CREATE TABLE IF NOT EXISTS creator_icons (uid TEXT PRIMARY KEY, icon INTEGER NOT NULL);
	CREATE INDEX IF NOT EXISTS creator_fans_code ON creator_fans (code);
`;
const CODE_RE = /^[a-z0-9_]{3,16}$/;
const NAME_RE = /^[A-Za-z0-9_]{3,16}$/;

/** Text aus b64: eine Zeile, keine Steuer- und Farbzeichen, hoechstens 160 Zeichen. */
export function cleanWish(raw) {
	try {
		const t = new TextDecoder().decode(Uint8Array.from(atob(String(raw || "").slice(0, 1200).replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0)));
		return [...t.replace(/\u00a7./g, "").replace(/[\u0000-\u001f\u007f-\u009f\u200b-\u200f\u2028-\u202e\u2066-\u2069\ue000-\uf8ff]/g, " ").replace(/ +/g, " ").trim()].slice(0, 160).join("");
	} catch {
		return "";
	}
}

export class Creators {
	constructor(hub) {
		this.hub = hub;
		this.asked = new Map();
		this.wished = new Map();
		this.toldFans = new Map();
	}

	byUid(uid) {
		return this.hub.one("SELECT * FROM creators WHERE uid = ?", uid);
	}

	byCode(code) {
		return this.hub.one("SELECT * FROM creators WHERE code = ?", code);
	}

	fans(code) {
		return this.hub.one("SELECT COUNT(*) AS n FROM creator_fans WHERE code = ?", code).n;
	}

	/** So viele sind in den letzten sieben Tagen dazugekommen. */
	week(code) {
		return this.hub.one("SELECT COUNT(*) AS n FROM creator_fans WHERE code = ? AND since > ?", code, Date.now() - 7 * 86400000).n;
	}

	/** Ein neuer Fan: der Creator sieht die neue Zahl sofort und erfaehrt es (ohne Namen, hoechstens alle fuenf Minuten). */
	newFan(c) {
		const now = Date.now(), n = this.fans(c.code);
		this.hub.sendPerks(c.uid);
		if (now - (this.toldFans.get(c.uid) || 0) < 300000) return;
		if (this.toldFans.size > 1000) this.toldFans.clear();
		this.toldFans.set(c.uid, now);
		this.hub.notice(c.uid, (n === 1 ? "1 person uses" : n + " people use") + " your creator code now.");
	}

	/** Welches Creator-Symbol steht bei diesem Spieler? Das eigene, sonst das vom benutzten Code. */
	iconOf(uid) {
		const c = this.byUid(uid) || this.hub.one("SELECT c.* FROM creator_fans f JOIN creators c ON c.code = f.code WHERE f.uid = ?", uid);
		return c ? this.made(c.uid) : null;
	}

	/** Fuer PERKS: eigener Creator-Eintrag und benutzter Code. */
	perks(uid) {
		const own = this.byUid(uid), f = this.hub.one("SELECT c.* FROM creator_fans f JOIN creators c ON c.code = f.code WHERE f.uid = ?", uid), out = {};
		if (own) {
			out.creator = { code: own.code, ...this.look(uid), fans: this.fans(own.code), week: this.week(own.code), last: this.last(own.code) };
			const w = this.wishOf(uid);
			if (w) {
				out.creator.wish = { text: w.text, rgb: w.rgb, state: w.state };
				if (w.state === "done" && !w.told) {
					this.hub.sql.exec("UPDATE creator_wishes SET told = 1 WHERE uid = ?", uid);
					this.hub.notice(uid, "Your own creator icon is ready! It is next to your name now.");
				}
			}
		}
		if (f) out.fan = { code: f.code, name: f.name, ...this.look(f.uid) };
		return out;
	}

	/** [Nummer, Farbe] oder null, solange noch keins da ist. Vom Besitzer ausgesucht, sonst fuer ihn gezeichnet, sonst bekommt der erste Creator Symbol 0. */
	made(uid) {
		const set = this.hub.one("SELECT icon FROM creator_icons WHERE uid = ?", uid);
		if (set) return ICONS[set.icon] === undefined ? null : [set.icon, ICONS[set.icon]];
		if (Object.hasOwn(MADE, uid)) return MADE[uid];
		const first = this.hub.one("SELECT uid FROM creators ORDER BY since, rowid LIMIT 1");
		return first && first.uid === uid ? [0, ICONS[0]] : null;
	}

	/** Die letzten 20, die diesen Code benutzt haben: [Name, seit wann]. */
	last(code) {
		return this.hub.all("SELECT f.uid, f.since, u.name FROM creator_fans f LEFT JOIN users u ON u.id = f.uid WHERE f.code = ? ORDER BY f.since DESC LIMIT 20", code).map((f) => [f.name || f.uid, f.since || 0]);
	}

	/** Nur der Besitzer: Symbol aussuchen. */
	iconSet(ws, rawName, raw, done) {
		const uid = String(rawName || "").toLowerCase(), c = this.byUid(uid), n = raw === "none" ? -1 : Number(raw);
		if (!c) return this.hub.error(ws, "This player is not a creator.");
		if (n !== -1 && ICONS[n] === undefined) return this.hub.error(ws, "This icon does not exist.");
		this.hub.sql.exec("INSERT OR REPLACE INTO creator_icons (uid, icon) VALUES (?, ?)", uid, n);
		this.hub.sendPerks(uid);
		this.hub.all("SELECT uid FROM creator_fans WHERE code = ?", c.code).forEach((f) => this.hub.sendPerks(f.uid));
		this.list(ws);
		return done(c.name + (n < 0 ? " has no icon now." : " has a new icon."));
	}

	look(uid) {
		const m = this.made(uid);
		return { icon: m ? m[0] : -1, rgb: m ? m[1] : 0xffffff };
	}

	/** Wunsch dieses Creators; "done", sobald es seit dem Wunsch ein neues Symbol gibt. */
	wishOf(uid) {
		const w = this.hub.one("SELECT * FROM creator_wishes WHERE uid = ?", uid);
		return w ? { ...w, state: this.made(uid) && this.look(uid).icon !== w.had ? "done" : w.state } : null;
	}

	/** Creator schreibt, welches Symbol er gern haette. Ein Wunsch auf einmal; solange keiner daran arbeitet, kann er ihn aendern. */
	wish(ws, me, raw, color) {
		const hub = this.hub, own = this.byUid(me), old = this.wishOf(me), now = Date.now();
		if (!own) return hub.error(ws, "Only creators can wish for an icon.");
		if (old && old.state === "work") return hub.error(ws, "The JenoXx team is already drawing your icon.");
		if (raw === "-") {
			hub.sql.exec("DELETE FROM creator_wishes WHERE uid = ?", me);
			return hub.sendPerks(me);
		}
		const text = cleanWish(raw), rgb = Number(color);
		if (text.length < 3) return hub.error(ws, "Describe your icon in a few words.");
		const last = (this.wished.get(me) || []).filter((t) => now - t < 3600000);
		if (last.length >= 6) return hub.error(ws, "Too many changes. Try again later.");
		if (this.wished.size > 1000) this.wished.clear();
		this.wished.set(me, [...last, now]);
		hub.sql.exec("INSERT OR REPLACE INTO creator_wishes (uid, name, text, rgb, at, state, had, told) VALUES (?, ?, ?, ?, ?, 'open', ?, 0)",
			me, own.name, text, Number.isInteger(rgb) && rgb >= 0 && rgb <= 0xffffff ? rgb : 0xffffff, now, this.look(me).icon);
		hub.sendPerks(me);
		hub.notice(me, "Your wish is with the JenoXx team now.");
		const boss = hub.ownerId();
		if (boss !== me) hub.notice(boss, own.name + (old && old.state === "open" ? " changed the wish for an icon: " : " wishes for an icon: ") + text);
	}

	/** Offene Wuensche, neue zuerst. */
	wishes() {
		return this.hub.all("SELECT uid, name, text, rgb, at, state FROM creator_wishes WHERE state <> 'no' ORDER BY at DESC LIMIT 200").filter((w) => this.wishOf(w.uid).state !== "done").map(({ uid, ...w }) => w);
	}

	/** Das Team sagt, wie es mit einem Wunsch weitergeht. false = gibt es nicht. */
	wishSet(name, state) {
		const uid = String(name || "").toLowerCase();
		if (!["open", "work", "no"].includes(state) || !this.wishOf(uid)) return false;
		this.hub.sql.exec("UPDATE creator_wishes SET state = ? WHERE uid = ?", state, uid);
		this.hub.sendPerks(uid);
		if (state === "work") this.hub.notice(uid, "The JenoXx team is drawing your creator icon now.");
		return true;
	}

	/** Spieler benutzt einen Code oder legt ihn wieder ab. */
	use(ws, me, raw) {
		const hub = this.hub, now = Date.now(), code = String(raw || "").trim().toLowerCase();
		const had = hub.one("SELECT c.uid, c.code FROM creator_fans f JOIN creators c ON c.code = f.code WHERE f.uid = ?", me);
		if (code === "-" || !code) {
			hub.sql.exec("DELETE FROM creator_fans WHERE uid = ?", me);
			if (had) hub.sendPerks(had.uid);
			return hub.sendPerks(me);
		}
		// nicht durchprobieren lassen
		const last = (this.asked.get(me) || []).filter((t) => now - t < 600000);
		if (last.length >= 15) return hub.error(ws, "Too many tries. Wait a few minutes.");
		if (this.asked.size > 3000) this.asked.clear();
		this.asked.set(me, [...last, now]);
		const c = CODE_RE.test(code) ? this.byCode(code) : null;
		if (!c) return hub.error(ws, "This creator code does not exist.");
		if (c.uid === me) return hub.error(ws, "This is your own code. You already have the icon.");
		if (!had || had.code !== code) {
			hub.sql.exec("INSERT INTO creator_fans (uid, code, since) VALUES (?, ?, ?) ON CONFLICT(uid) DO UPDATE SET code = excluded.code, since = excluded.since", me, code, now);
			if (had) hub.sendPerks(had.uid);
			this.newFan(c);
		}
		hub.sendPerks(me);
		return hub.notice(me, "You support " + c.name + " now. " + (this.made(c.uid) ? "Their icon is next to your name." : "Their icon appears next to your name as soon as it is ready."));
	}

	list(ws) {
		const rows = this.hub.all("SELECT c.uid, c.name, c.code, (SELECT COUNT(*) FROM creator_fans f WHERE f.code = c.code) AS fans FROM creators c ORDER BY fans DESC, c.since DESC LIMIT 200");
		this.hub.send(ws, "CREATORS", JSON.stringify(rows.map(({ uid, ...r }) => ({ ...r, ...this.look(uid) }))));
	}

	/** Nur der Besitzer: Creator machen, Code aendern oder wegnehmen. */
	admin(ws, rawName, rawCode, done) {
		const hub = this.hub, name = String(rawName || ""), uid = name.toLowerCase(), code = String(rawCode || "").trim().toLowerCase();
		if (!NAME_RE.test(name)) return hub.error(ws, "Enter a valid player name.");
		const old = this.byUid(uid);
		if (code === "none") {
			if (!old) return done(name + " is not a creator.");
			const fans = hub.all("SELECT uid FROM creator_fans WHERE code = ?", old.code);
			hub.sql.exec("DELETE FROM creator_fans WHERE code = ?", old.code);
			hub.sql.exec("DELETE FROM creators WHERE uid = ?", uid);
			hub.sql.exec("DELETE FROM creator_wishes WHERE uid = ?", uid);
			hub.sql.exec("DELETE FROM creator_icons WHERE uid = ?", uid);
			hub.sendPerks(uid);
			fans.forEach((f) => hub.sendPerks(f.uid));
			this.list(ws);
			return done(name + " is no creator anymore.");
		}
		if (!CODE_RE.test(code)) return hub.error(ws, "A code has 3 to 16 letters, numbers or _.");
		const other = this.byCode(code);
		if (other && other.uid !== uid) return hub.error(ws, "This code already belongs to " + other.name + ".");
		if (old) {
			hub.sql.exec("UPDATE creators SET name = ?, code = ? WHERE uid = ?", name, code, uid);
			hub.sql.exec("UPDATE creator_fans SET code = ? WHERE code = ?", code, old.code);
		} else {
			hub.sql.exec("INSERT INTO creators (uid, name, code, since) VALUES (?, ?, ?, ?)", uid, name, code, Date.now());
			hub.notice(uid, "You are a JenoXx creator now! Your code is " + code + ". Tell us in JenoXx+ -> Creator which icon you would like.");
		}
		hub.sendPerks(uid);
		this.list(ws);
		return done(name + " has the creator code " + code + ".");
	}
}
