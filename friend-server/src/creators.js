/*
 * Creator Codes: der Besitzer macht jemanden zum Creator (Name + Code). Der Creator sucht sich ein eigenes Symbol mit Farbe
 * aus, das neben seinem Namen steht. Wer seinen Code benutzt, traegt das Symbol auch. Es kostet nichts und gibt keine Rechte.
 *
 *   ADMIN CREATOR name code | ADMIN CREATOR name none | ADMIN CREATORS
 *   CODE code ("-" = keinen mehr)          -> PERKS
 *   CICON form farbe                       nur fuer Creator
 *   CWISH b64(text) farbe                  Creator wuenscht sich ein eigenes Symbol, "-" = Wunsch zurueck
 *   ADMIN WISHES | ADMIN WISH name open|work|no
 *
 * Ein gewuenschtes Symbol fertig machen: in tools/creator-icons/Draw.java zeichnen (naechste freie Nummer ab 40), in der Mod
 * Creators.TOTAL erhoehen und hier bei MADE eintragen. Beim naechsten Update bekommt es der Creator von selbst, und nur er.
 */
/** Eigene Symbole: Name klein geschrieben -> Nummern der Symbole. */
export const MADE = {};
export const CREATOR_TABLES = `
	CREATE TABLE IF NOT EXISTS creators (uid TEXT PRIMARY KEY, name TEXT NOT NULL, code TEXT NOT NULL UNIQUE, icon INTEGER NOT NULL DEFAULT 0, rgb INTEGER NOT NULL DEFAULT 16777215, since INTEGER);
	CREATE TABLE IF NOT EXISTS creator_fans (uid TEXT PRIMARY KEY, code TEXT NOT NULL, since INTEGER);
	CREATE TABLE IF NOT EXISTS creator_wishes (uid TEXT PRIMARY KEY, name TEXT NOT NULL, text TEXT NOT NULL, rgb INTEGER NOT NULL, at INTEGER NOT NULL, state TEXT NOT NULL DEFAULT 'open', had INTEGER NOT NULL DEFAULT 0, told INTEGER NOT NULL DEFAULT 0);
	CREATE INDEX IF NOT EXISTS creator_fans_code ON creator_fans (code);
`;
/** Anzahl der Symbole in der Schrift der Mod (\ue010 ...). */
export const CREATOR_ICONS = 40;
/** Farbe, die am besten zu jedem Symbol passt (fuer neue Creator). */
const NATURAL = [0xffd23d, 0xff4d6a, 0x3dd8ff, 0xff8a3d, 0x7ce4ff, 0xc9b8ff, 0xffc93d, 0x8fd8ff, 0xc45cff, 0x7b5cff, 0xb9d4e8, 0x5c9dff, 0x3dd8ff, 0xe0a06a, 0x7cff6b, 0xff7cc8, 0xff8a5c, 0xffffff, 0xdde6ff, 0xf2f2f2, 0x5c9dff, 0xff4d6a, 0x2bd96a, 0xffd23d, 0xffb060, 0x2bd9a0, 0xff8a3d, 0x7cff6b, 0x7ce06b, 0xffffff, 0x9fb4c8, 0x9cff6b, 0xff4d4d, 0xffffff, 0xff5cc8, 0xff8ac0, 0xffd23d, 0x6a6a80, 0x2bd9a0, 0xff3d5a];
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

	/** Welches Creator-Symbol steht bei diesem Spieler? Das eigene, sonst das vom benutzten Code. */
	iconOf(uid) {
		const c = this.byUid(uid) || this.hub.one("SELECT c.* FROM creator_fans f JOIN creators c ON c.code = f.code WHERE f.uid = ?", uid);
		return c ? [c.icon, c.rgb] : null;
	}

	/** Fuer PERKS: eigener Creator-Eintrag und benutzter Code. */
	perks(uid) {
		const own = this.byUid(uid), f = this.hub.one("SELECT c.* FROM creator_fans f JOIN creators c ON c.code = f.code WHERE f.uid = ?", uid), out = {};
		if (own) {
			out.creator = { code: own.code, icon: own.icon, rgb: own.rgb, fans: this.fans(own.code), made: this.made(uid) };
			const w = this.wishOf(uid);
			if (w) {
				out.creator.wish = { text: w.text, rgb: w.rgb, state: w.state };
				if (w.state === "done" && !w.told) {
					this.hub.sql.exec("UPDATE creator_wishes SET told = 1 WHERE uid = ?", uid);
					this.hub.notice(uid, "Your own creator icon is ready! Pick it in JenoXx+ -> Creator.");
				}
			}
		}
		if (f) out.fan = { code: f.code, name: f.name, icon: f.icon, rgb: f.rgb };
		return out;
	}

	made(uid) {
		return Object.hasOwn(MADE, uid) ? MADE[uid] : [];
	}

	/** Wunsch dieses Creators; "done", sobald seit dem Wunsch ein neues eigenes Symbol dazugekommen ist. */
	wishOf(uid) {
		const w = this.hub.one("SELECT * FROM creator_wishes WHERE uid = ?", uid);
		return w ? { ...w, state: this.made(uid).length > w.had ? "done" : w.state } : null;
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
			me, own.name, text, Number.isInteger(rgb) && rgb >= 0 && rgb <= 0xffffff ? rgb : own.rgb, now, this.made(me).length);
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
		if (code === "-" || !code) {
			hub.sql.exec("DELETE FROM creator_fans WHERE uid = ?", me);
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
		hub.sql.exec("INSERT INTO creator_fans (uid, code, since) VALUES (?, ?, ?) ON CONFLICT(uid) DO UPDATE SET code = excluded.code, since = excluded.since", me, code, now);
		hub.sendPerks(me);
		hub.sendPerks(c.uid);
		return hub.notice(me, "You support " + c.name + " now. Their icon is next to your name.");
	}

	/** Creator sucht sein Symbol aus. Zwei Creator koennen nicht dasselbe Symbol in derselben Farbe haben. */
	pick(ws, me, icon, rgb) {
		const hub = this.hub, i = Number(icon), c = Number(rgb), own = this.byUid(me);
		if (!own || !Number.isInteger(i) || i < 0 || i >= CREATOR_ICONS && !this.made(me).includes(i) || !Number.isInteger(c) || c < 0 || c > 0xffffff) return;
		if (hub.one("SELECT 1 AS x FROM creators WHERE icon = ? AND rgb = ? AND uid <> ?", i, c, me)) return hub.error(ws, "Another creator already has this icon in this colour.");
		hub.sql.exec("UPDATE creators SET icon = ?, rgb = ? WHERE uid = ?", i, c, me);
		hub.sendPerks(me);
		for (const f of hub.all("SELECT uid FROM creator_fans WHERE code = ?", own.code)) hub.sendPerks(f.uid);
	}

	list(ws) {
		const rows = this.hub.all("SELECT c.name, c.code, c.icon, c.rgb, (SELECT COUNT(*) FROM creator_fans f WHERE f.code = c.code) AS fans FROM creators c ORDER BY fans DESC, c.since DESC LIMIT 200");
		this.hub.send(ws, "CREATORS", JSON.stringify(rows));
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
			// ein Symbol, das noch keiner hat
			const used = new Set(hub.all("SELECT icon FROM creators").map((r) => r.icon));
			let icon = 0;
			while (icon < CREATOR_ICONS - 1 && used.has(icon)) icon++;
			let rgb = NATURAL[icon];
			while (hub.one("SELECT 1 AS x FROM creators WHERE icon = ? AND rgb = ?", icon, rgb)) rgb = (rgb + 0x2f4f1d) & 0xffffff;
			hub.sql.exec("INSERT INTO creators (uid, name, code, icon, rgb, since) VALUES (?, ?, ?, ?, ?, ?)", uid, name, code, icon, rgb, Date.now());
			hub.notice(uid, "You are a JenoXx creator now! Your code is " + code + ". Pick your icon in JenoXx+ -> Creator.");
		}
		hub.sendPerks(uid);
		this.list(ws);
		return done(name + " has the creator code " + code + ".");
	}
}
