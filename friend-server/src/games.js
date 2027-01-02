/*
 * Mini Games: kleine Spiele zu zweit, mitten im Spiel. Der Server kennt die Regeln und verteilt den Stand, damit keiner schummelt
 * und verdeckte Karten verdeckt bleiben.
 *
 *   PLAY invite name art      einladen                -> beim anderen GAMEINV id von art
 *   PLAY join id | no id      annehmen / ablehnen     -> GAMEST b64(json) an beide
 *   PLAY move zug             Zug machen
 *   PLAY again                noch eine Runde (wenn eine zu Ende ist)
 *   PLAY quit                 aufhoeren               -> GAMEST - beim anderen mit Hinweis
 */
import { KINDS2, move2, start2, view2 } from "./games2.js";
import { knows, knowsNew, whyNot } from "./together.js";

export const GAMES_TABLES = `
	CREATE TABLE IF NOT EXISTS games (id TEXT PRIMARY KEY, a TEXT NOT NULL, b TEXT NOT NULL, state TEXT NOT NULL, time INTEGER NOT NULL);
	CREATE TABLE IF NOT EXISTS game_invites (id TEXT PRIMARY KEY, a TEXT NOT NULL, b TEXT NOT NULL, kind TEXT NOT NULL, time INTEGER NOT NULL);
`;
export const KINDS = { ttt: "Tic Tac Toe", four: "Connect Four", rps: "Rock Paper Scissors", quick: "Quick Draw", memory: "Memory", chess: "Chess", ...KINDS2 };
const INVITE_MS = 3 * 60 * 1000, GAME_MS = 24 * 60 * 60 * 1000, NAME_RE = /^[A-Za-z0-9_]{3,16}$/;

// ---------- Regeln ----------

const shuffle = (a, rnd) => {
	for (let i = a.length - 1; i > 0; i--) {
		const k = Math.floor(rnd() * (i + 1));
		[a[i], a[k]] = [a[k], a[i]];
	}
	return a;
};
const delay = (rnd, more) => Math.round(more + 1800 + rnd() * 3200);

/** Neue Runde. turn 2 = beide gleichzeitig, win -1 = laeuft noch, 2 = unentschieden. */
export function start(kind, first, rnd = Math.random) {
	const s = { k: kind, b: "", t: first, w: -1, s: [0, 0], line: [], last: [] };
	if (kind === "ttt") s.b = ".".repeat(9);
	if (kind === "four") s.b = ".".repeat(42);
	if (kind === "memory") {
		s.deck = shuffle([..."ABCDEFGHIJABCDEFGHIJ"], rnd).join("");
		s.b = ".".repeat(20);
	}
	if (kind === "rps") Object.assign(s, { t: 2, pick: ["", ""], prev: ["", ""], n: 1 });
	if (kind === "quick") Object.assign(s, { t: 2, pick: [-1, -1], prev: [-1, -1], n: 1, d: delay(rnd, 1200) });
	if (kind === "chess") Object.assign(s, { b: "rnbqkbnrpppppppp" + ".".repeat(32) + "PPPPPPPPRNBQKBNR", c: "KQkq", e: -1, white: first, quiet: 0 });
	start2(s, first);
	return s;
}

function lines(b, w, h, n) {
	for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) for (const [dx, dy] of [[1, 0], [0, 1], [1, 1], [-1, 1]]) {
		const ex = x + dx * (n - 1), ey = y + dy * (n - 1);
		if (ex < 0 || ex >= w || ey >= h || b[y * w + x] === ".") continue;
		const c = Array.from({ length: n }, (_, i) => (y + dy * i) * w + x + dx * i);
		if (c.every((i) => b[i] === b[c[0]])) return c;
	}
	return null;
}

const put = (b, i, c) => b.slice(0, i) + c + b.slice(i + 1);
const white = (c) => c !== "." && c === c.toUpperCase();

/** Wird das Feld von dieser Farbe angegriffen? */
function attacked(b, sq, byWhite) {
	const x = sq % 8, y = sq >> 3, is = (i, j, set) => i >= 0 && i < 8 && j >= 0 && j < 8 && b[j * 8 + i] !== "." && white(b[j * 8 + i]) === byWhite && set.includes(b[j * 8 + i].toLowerCase());
	const d = byWhite ? 1 : -1;
	if (is(x - 1, y + d, "p") || is(x + 1, y + d, "p")) return true;
	for (const [i, j] of [[1, 2], [2, 1], [-1, 2], [-2, 1], [1, -2], [2, -1], [-1, -2], [-2, -1]]) if (is(x + i, y + j, "n")) return true;
	for (let i = -1; i < 2; i++) for (let j = -1; j < 2; j++) {
		if (!i && !j) continue;
		if (is(x + i, y + j, "k")) return true;
		for (let k = 1; k < 8; k++) {
			const q = x + i * k, r = y + j * k;
			if (q < 0 || q > 7 || r < 0 || r > 7) break;
			if (b[r * 8 + q] === ".") continue;
			if (is(q, r, i && j ? "bq" : "rq")) return true;
			break;
		}
	}
	return false;
}

const inCheck = (b, w) => attacked(b, b.indexOf(w ? "K" : "k"), !w);

/** Alle erlaubten Zuege als [von, nach]. */
export function chessMoves(s, w) {
	const b = s.b, out = [], add = (f, t) => {
		const n = apply(s, f, t).b;
		if (!inCheck(n, w)) out.push([f, t]);
	};
	for (let f = 0; f < 64; f++) {
		if (b[f] === "." || white(b[f]) !== w) continue;
		const x = f % 8, y = f >> 3, p = b[f].toLowerCase(), free = (i, j) => i >= 0 && i < 8 && j >= 0 && j < 8 && (b[j * 8 + i] === "." || white(b[j * 8 + i]) !== w);
		if (p === "p") {
			const d = w ? -1 : 1;
			if (b[f + d * 8] === ".") {
				add(f, f + d * 8);
				if (y === (w ? 6 : 1) && b[f + d * 16] === ".") add(f, f + d * 16);
			}
			for (const i of [-1, 1]) {
				const t = f + d * 8 + i;
				if (x + i >= 0 && x + i < 8 && (t === s.e || (b[t] !== "." && b[t] !== undefined && white(b[t]) !== w))) add(f, t);
			}
		} else if (p === "n") {
			for (const [i, j] of [[1, 2], [2, 1], [-1, 2], [-2, 1], [1, -2], [2, -1], [-1, -2], [-2, -1]]) if (free(x + i, y + j)) add(f, (y + j) * 8 + x + i);
		} else {
			for (let i = -1; i < 2; i++) for (let j = -1; j < 2; j++) {
				if ((!i && !j) || (p === "b" && !(i && j)) || (p === "r" && i && j)) continue;
				for (let k = 1; k < (p === "k" ? 2 : 8); k++) {
					if (!free(x + i * k, y + j * k)) break;
					add(f, (y + j * k) * 8 + x + i * k);
					if (b[(y + j * k) * 8 + x + i * k] !== ".") break;
				}
			}
			if (p === "k" && !attacked(b, f, !w)) {
				if (s.c.includes(w ? "K" : "k") && b[f + 1] === "." && b[f + 2] === "." && !attacked(b, f + 1, !w)) add(f, f + 2);
				if (s.c.includes(w ? "Q" : "q") && b[f - 1] === "." && b[f - 2] === "." && b[f - 3] === "." && !attacked(b, f - 1, !w)) add(f, f - 2);
			}
		}
	}
	return out;
}

function apply(s, f, t) {
	let b = s.b, c = s.c, e = -1;
	const p = b[f], l = p.toLowerCase(), took = b[t] !== ".";
	b = put(put(b, f, "."), t, l === "p" && (t < 8 || t > 55) ? (white(p) ? "Q" : "q") : p);
	if (l === "p" && t === s.e) b = put(b, t + (white(p) ? 8 : -8), ".");
	if (l === "p" && Math.abs(t - f) === 16) e = (f + t) / 2;
	if (l === "k" && Math.abs(t - f) === 2) b = t > f ? put(put(b, t + 1, "."), t - 1, white(p) ? "R" : "r") : put(put(b, t - 2, "."), t + 1, white(p) ? "R" : "r");
	for (const [sq, r] of [[60, "KQ"], [4, "kq"], [63, "K"], [56, "Q"], [7, "k"], [0, "q"]]) if (f === sq || t === sq) for (const q of r) c = c.replace(q, "");
	return { b, c, e, quiet: took || l === "p" ? 0 : (s.quiet || 0) + 1 };
}

/** Zug von Spieler who (0 / 1). false = nicht erlaubt. */
export function move(s, who, mv, rnd = Math.random) {
	if (s.w !== -1) return false;
	if (mv === "giveup") {
		s.w = 1 - who;
		return true;
	}
	if (s.t !== 2 && s.t !== who) return false;
	if (Object.hasOwn(KINDS2, s.k)) return move2(s, who, mv);
	const i = Number(mv), me = String(who);
	if (s.k === "ttt" || s.k === "four") {
		let c = i;
		if (!Number.isInteger(i) || i < 0) return false;
		if (s.k === "four") {
			if (i > 6) return false;
			for (c = 35 + i; c >= 0 && s.b[c] !== "."; c -= 7);
		}
		if (c < 0 || s.b[c] !== ".") return false;
		s.b = put(s.b, c, me);
		s.last = [c];
		const l = s.k === "ttt" ? lines(s.b, 3, 3, 3) : lines(s.b, 7, 6, 4);
		if (l) {
			s.line = l;
			s.w = who;
		} else if (!s.b.includes(".")) s.w = 2;
		else s.t = 1 - who;
		return true;
	}
	if (s.k === "memory") { // b: . zu, 0 / 1 = wem das Paar gehoert; last = offene Karten
		if (!Number.isInteger(i) || i < 0 || i > 19 || s.b[i] !== ".") return false;
		if (s.last.length === 2) s.last = [];
		if (s.last.includes(i)) return false;
		s.last.push(i);
		if (s.last.length < 2) return true;
		const [a, b] = s.last;
		if (s.deck[a] === s.deck[b]) {
			s.b = put(put(s.b, a, me), b, me);
			s.s[who]++;
			s.last = [];
			if (!s.b.includes(".")) s.w = s.s[0] === s.s[1] ? 2 : s.s[0] > s.s[1] ? 0 : 1;
		} else s.t = 1 - who;
		return true;
	}
	if (s.k === "rps" || s.k === "quick") {
		const rps = s.k === "rps", empty = rps ? "" : -1;
		if (s.pick[who] !== empty) return false;
		if (rps ? !/^[rps]$/.test(mv) : !Number.isInteger(i) || i < 60 || i > 9999) return false;
		s.pick[who] = rps ? mv : i;
		if (s.pick.includes(empty)) return true;
		const [a, b] = s.pick, win = a === b ? 2 : rps ? ("rsprs".includes(a + b) || a + b === "pr" ? 0 : 1) : a < b ? 0 : 1;
		if (win < 2) s.s[win]++;
		s.prev = [a, b];
		s.pick = [empty, empty];
		s.n++;
		if (!rps) s.d = delay(rnd, 2600);
		if (win < 2 && s.s[win] === 3) s.w = win;
		return true;
	}
	if (s.k === "chess") {
		const m = /^(\d{1,2})-(\d{1,2})$/.exec(mv), w = who === s.white;
		if (!m || !chessMoves(s, w).some(([f, t]) => f === +m[1] && t === +m[2])) return false;
		Object.assign(s, apply(s, +m[1], +m[2]), { last: [+m[1], +m[2]], t: 1 - who });
		if (!chessMoves(s, !w).length) s.w = inCheck(s.b, !w) ? who : 2;
		else if (s.quiet >= 100 || /^[.kK]*[bnBN]?[.kK]*$/.test(s.b)) s.w = 2;
		return true;
	}
	return false;
}

/** Was dieser Spieler sehen darf. */
export function view(s, who) {
	const o = { k: s.k, b: s.b, t: s.t, w: s.w, s: s.s, line: s.line, last: s.last };
	if (s.k === "memory") o.b = [...s.b].map((c, i) => (c === "." && !s.last.includes(i) ? "?" : c === "." ? s.deck[i].toLowerCase() : s.deck[i])).join("") + "|" + s.b;
	if (s.k === "rps" || s.k === "quick") Object.assign(o, { mine: s.pick[who], other: s.pick[1 - who] === "" || s.pick[1 - who] === -1 ? 0 : 1, prev: s.prev, n: s.n, d: s.d || 0 });
	if (s.k === "chess") Object.assign(o, { c: s.c, e: s.e, white: s.white });
	view2(s, who, o);
	return o;
}

// ---------- Server ----------

export class Games {
	constructor(hub, b64, id) {
		this.hub = hub;
		this.b64 = b64;
		this.id = id;
		this.last = new Map();
	}

	pace(key, ms) {
		const now = Date.now();
		if (now - (this.last.get(key) || 0) < ms) return false;
		if (this.last.size > 4000) this.last.clear();
		this.last.set(key, now);
		return true;
	}

	toGame(uid, ...parts) {
		for (const w of this.hub.sockets(uid)) if (this.hub.info(w).game) this.hub.send(w, ...parts);
	}

	current(uid) {
		return this.hub.one("SELECT * FROM games WHERE a = ? OR b = ?", uid, uid);
	}

	show(g, s) {
		const names = [this.hub.display(g.a), this.hub.display(g.b)];
		[g.a, g.b].forEach((u, i) => this.toGame(u, "GAMEST", this.b64(JSON.stringify({ id: g.id, me: i, names, wins: s.wins, ...view(s, i) }))));
	}

	quit(uid) {
		const g = this.current(uid);
		if (!g) return;
		this.hub.sql.exec("DELETE FROM games WHERE id = ?", g.id);
		this.toGame(uid, "GAMEST", "-", "");
		this.toGame(g.a === uid ? g.b : g.a, "GAMEST", "-", this.hub.display(uid));
	}

	gone(uid) {
		if (!this.hub.sockets(uid).some((w) => this.hub.info(w).game)) this.quit(uid);
	}

	handle(ws, me, p) {
		const hub = this.hub, op = p[1], now = Date.now();
		if (op === "invite") {
			const name = String(p[2] || ""), other = name.toLowerCase(), kind = String(p[3] || "");
			if (!NAME_RE.test(name) || other === me || !Object.hasOwn(KINDS, kind)) return;
			if (!this.pace(me + "/inv", 1500)) return hub.error(ws, "Wait a moment.");
			const can = Object.hasOwn(KINDS2, kind) ? knowsNew : knows, shown = hub.user(other) ? hub.display(other) : name, to = hub.sockets(other), games = to.filter((w) => can(hub.info(w)));
			const no = whyNot(to.map((w) => hub.info(w)), shown, can);
			if (no) return hub.error(ws, no);
			const here = (hub.presence(me) || {}).where || "";
			if (!hub.areFriends(me, other) && !games.some((w) => { const near = hub.nearby().get(w); return (near && near.has(me)) || (here && hub.info(w).where === here); }))
				return hub.error(ws, "You can only play with friends or players on your server.");
			hub.sql.exec("DELETE FROM game_invites WHERE time < ? OR (a = ? AND b = ?)", now - INVITE_MS, me, other);
			hub.sql.exec("DELETE FROM games WHERE time < ?", now - GAME_MS);
			const id = this.id(8);
			hub.sql.exec("INSERT INTO game_invites (id, a, b, kind, time) VALUES (?, ?, ?, ?, ?)", id, me, other, kind, now);
			for (const w of games) hub.send(w, "GAMEINV", id, hub.display(me), kind);
			return hub.notice(me, "Invitation to " + KINDS[kind] + " sent to " + shown + ".");
		}
		if (op === "join" || op === "no") {
			const v = hub.one("SELECT * FROM game_invites WHERE id = ? AND b = ? AND time > ?", String(p[2] || ""), me, now - INVITE_MS);
			if (v) hub.sql.exec("DELETE FROM game_invites WHERE id = ?", v.id);
			if (op === "no") return v ? hub.notice(v.a, hub.display(me) + " does not want to play right now.") : undefined;
			if (!v || !hub.sockets(v.a).some((w) => hub.info(w).game)) return hub.error(ws, "This invitation is no longer valid.");
			this.quit(v.a);
			this.quit(me);
			const g = { id: v.id, a: v.a, b: me }, s = { ...start(v.kind, Math.random() < 0.5 ? 0 : 1), wins: [0, 0] };
			s.first = s.f ?? (s.t === 2 ? 0 : s.t);
			hub.sql.exec("INSERT INTO games (id, a, b, state, time) VALUES (?, ?, ?, ?, ?)", g.id, g.a, g.b, JSON.stringify(s), now);
			return this.show(g, s);
		}
		if (op === "quit") return this.quit(me);
		const g = this.current(me);
		if (!g) return this.toGame(me, "GAMEST", "-", "");
		let s = JSON.parse(g.state);
		const who = g.a === me ? 0 : 1;
		if (op === "again") {
			if (s.w === -1) return;
			const first = 1 - s.first;
			s = { ...start(s.k, first), wins: s.wins, first };
		} else if (op === "move") {
			if (!move(s, who, String(p[2] || ""))) return this.show(g, s);
			if (s.w === 0 || s.w === 1) s.wins[s.w]++;
		} else return;
		hub.sql.exec("UPDATE games SET state = ?, time = ? WHERE id = ?", JSON.stringify(s), now, g.id);
		this.show(g, s);
	}
}
