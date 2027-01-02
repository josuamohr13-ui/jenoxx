/*
 * Regeln der neueren Mini Games: Schiffe versenken, Reversi, Dame, Muehle, Kaesekaestchen und Fuenf in einer Reihe.
 * Genauso wie im Client (GameRules2.java). Felder wie in games.js: k Art, b Brett, t dran, w Sieger, s Punkte, line, last.
 */
export const KINDS2 = { ships: "Battleship", reversi: "Reversi", checkers: "Checkers", mill: "Nine Men's Morris", dots: "Dots and Boxes", five: "Five in a Row" };
export const FLEET = [5, 4, 3, 3, 2];
const put = (b, i, c) => b.slice(0, i) + c + b.slice(i + 1);
const count = (b, c) => b.split(c).length - 1;

export const MILLS = [[0, 1, 2], [3, 4, 5], [6, 7, 8], [9, 10, 11], [12, 13, 14], [15, 16, 17], [18, 19, 20], [21, 22, 23], [0, 9, 21], [3, 10, 18], [6, 11, 15], [1, 4, 7], [16, 19, 22], [8, 12, 17], [5, 13, 20], [2, 14, 23]];
const near = (a, b) => MILLS.some((m) => (m[1] === a && m.includes(b) && a !== b) || (m[1] === b && m.includes(a) && a !== b));
const inMill = (b, i) => MILLS.some((m) => m.includes(i) && m.every((x) => b[x] === b[i]));

export function start2(s, first) {
	if (s.k === "ships") Object.assign(s, { t: 2, f: first, pick: ["", ""], ships: [".".repeat(100), ".".repeat(100)], shots: [".".repeat(100), ".".repeat(100)] });
	if (s.k === "reversi") Object.assign(s, { b: ".".repeat(27) + "10" + ".".repeat(6) + "01" + ".".repeat(27), s: [2, 2] });
	if (s.k === "checkers") Object.assign(s, { b: Array.from({ length: 64 }, (_, i) => ((i >> 3) + i) % 2 === 0 ? "." : i < 24 ? "b" : i > 39 ? "a" : ".").join(""), e: -1, quiet: 0 });
	if (s.k === "mill") Object.assign(s, { b: ".".repeat(24), c: "99", e: -1, quiet: 0 });
	if (s.k === "dots") s.b = ".".repeat(85);
	if (s.k === "five") s.b = ".".repeat(169);
}

/** Flotte "0h,20v,..." (Feld und Richtung je Schiff) als Brett; null = passt nicht oder beruehrt sich. */
export function fleet(text) {
	const p = String(text).split(",");
	if (p.length !== FLEET.length) return null;
	let b = ".".repeat(100);
	for (let n = 0; n < p.length; n++) {
		const m = /^(\d{1,2})([hv])$/.exec(p[n]);
		if (!m) return null;
		const x = +m[1] % 10, y = Math.floor(+m[1] / 10), h = m[2] === "h";
		if ((h ? x : y) + FLEET[n] > 10) return null;
		for (let j = -1; j <= FLEET[n]; j++) for (let k = -1; k < 2; k++) {
			const q = x + (h ? j : k), r = y + (h ? k : j);
			if (q >= 0 && q < 10 && r >= 0 && r < 10 && b[r * 10 + q] !== "." && b[r * 10 + q] !== String(n)) return null;
		}
		for (let j = 0; j < FLEET[n]; j++) b = put(b, (y + (h ? 0 : j)) * 10 + x + (h ? j : 0), String(n));
	}
	return b;
}

export function flips(b, who, i) {
	if (b[i] !== ".") return [];
	const me = String(who), out = [];
	for (let dx = -1; dx < 2; dx++) for (let dy = -1; dy < 2; dy++) {
		if (!dx && !dy) continue;
		const l = [];
		for (let x = (i % 8) + dx, y = (i >> 3) + dy; x >= 0 && x < 8 && y >= 0 && y < 8; x += dx, y += dy) {
			const c = b[y * 8 + x];
			if (c === ".") break;
			if (c === me) {
				out.push(...l);
				break;
			}
			l.push(y * 8 + x);
		}
	}
	return out;
}
const canFlip = (b, who) => [...b].some((_, i) => flips(b, who, i).length);

/** Dame: alle Zuege [von, nach]. Schlagen ist Pflicht; only = nur dieser Stein darf weiter schlagen. */
export function draughts(b, who, only = -1) {
	const jump = [], step = [], man = who ? "b" : "a", king = man.toUpperCase(), his = who ? "aA" : "bB";
	for (let f = 0; f < 64; f++) {
		if ((b[f] !== man && b[f] !== king) || (only >= 0 && f !== only)) continue;
		for (const dx of [-1, 1]) for (const dy of b[f] === king ? [-1, 1] : [who ? 1 : -1]) {
			const x = (f % 8) + dx, y = (f >> 3) + dy;
			if (x < 0 || x > 7 || y < 0 || y > 7) continue;
			if (b[y * 8 + x] === ".") step.push([f, y * 8 + x]);
			else if (his.includes(b[y * 8 + x]) && x + dx >= 0 && x + dx < 8 && y + dy >= 0 && y + dy < 8 && b[(y + dy) * 8 + x + dx] === ".") jump.push([f, (y + dy) * 8 + x + dx]);
		}
	}
	return jump.length || only >= 0 ? jump : step;
}

/** Muehle: erlaubte Zuege als Text (Feld, von-nach, xFeld zum Wegnehmen). */
export function millMoves(s, who) {
	const b = s.b, me = String(who), his = String(1 - who), all = [...b].map((_, i) => i);
	if (s.e === 1) {
		const l = all.filter((i) => b[i] === his), free = l.filter((i) => !inMill(b, i));
		return (free.length ? free : l).map((i) => "x" + i);
	}
	const open = all.filter((i) => b[i] === ".");
	if (+s.c[who]) return open.map(String);
	const mine = all.filter((i) => b[i] === me);
	return mine.flatMap((f) => open.filter((t) => mine.length === 3 || near(f, t)).map((t) => f + "-" + t));
}

const box = (b, n) => {
	const x = n % 5, y = Math.floor(n / 5);
	return [n, n + 5, 30 + y * 6 + x, 31 + y * 6 + x].every((i) => b[i] !== ".");
};

function five(b, i) {
	for (const [dx, dy] of [[1, 0], [0, 1], [1, 1], [-1, 1]]) {
		const l = [i];
		for (const d of [-1, 1]) for (let x = (i % 13) + dx * d, y = Math.floor(i / 13) + dy * d; x >= 0 && x < 13 && y >= 0 && y < 13 && b[y * 13 + x] === b[i]; x += dx * d, y += dy * d) l.push(y * 13 + x);
		if (l.length > 4) return l.sort((p, q) => p - q);
	}
	return null;
}

export function move2(s, who, mv) {
	const me = String(who), i = /^\d{1,3}$/.test(mv) ? +mv : -1;
	if (s.k === "ships") {
		if (s.t === 2) {
			const f = s.pick[who] ? null : fleet(mv);
			if (!f) return false;
			s.ships[who] = f;
			s.pick[who] = "1";
			if (s.pick[1 - who]) s.t = s.f;
			return true;
		}
		const his = s.ships[1 - who];
		if (i < 0 || i > 99 || s.shots[who][i] !== ".") return false;
		const n = his[i];
		let b = put(s.shots[who], i, n === "." ? "o" : "x");
		s.last = [i, who];
		if (n === ".") s.t = 1 - who;
		else if ([...his].every((c, k) => c !== n || b[k] === "x")) { // versenkt: rundherum kann nichts sein
			for (let k = 0; k < 100; k++) if (b[k] === "." && [...his].some((c, q) => c === n && Math.abs((q % 10) - (k % 10)) < 2 && Math.abs(Math.floor(q / 10) - Math.floor(k / 10)) < 2)) b = put(b, k, "o");
			for (let k = 0; k < 100; k++) if (his[k] === n) b = put(b, k, n);
			if (++s.s[who] === FLEET.length) s.w = who;
		}
		s.shots[who] = b;
		return true;
	}
	if (s.k === "reversi") {
		const l = i < 0 || i > 63 ? [] : flips(s.b, who, i);
		if (!l.length) return false;
		for (const k of [i, ...l]) s.b = put(s.b, k, me);
		s.last = [i, ...l];
		s.s = [count(s.b, "0"), count(s.b, "1")];
		if (canFlip(s.b, 1 - who)) s.t = 1 - who;
		else if (!canFlip(s.b, who)) s.w = s.s[0] === s.s[1] ? 2 : s.s[0] > s.s[1] ? 0 : 1;
		return true;
	}
	if (s.k === "checkers") {
		const m = /^(\d{1,2})-(\d{1,2})$/.exec(mv), f = m ? +m[1] : 0, t = m ? +m[2] : 0;
		if (!m || !draughts(s.b, who, s.e).some(([a, b]) => a === f && b === t)) return false;
		const jump = Math.abs((t >> 3) - (f >> 3)) === 2, man = s.b[f] === "a" || s.b[f] === "b", up = man && (who ? t > 55 : t < 8);
		s.b = put(put(s.b, t, up ? s.b[f].toUpperCase() : s.b[f]), f, ".");
		if (jump) s.b = put(s.b, (f + t) / 2, ".");
		s.last = jump ? [f, t, (f + t) / 2] : [f, t];
		s.quiet = jump || man ? 0 : s.quiet + 1;
		s.e = -1;
		if (jump) s.s[who]++;
		if (jump && !up && draughts(s.b, who, t).length) s.e = t;
		else {
			s.t = 1 - who;
			if (!draughts(s.b, 1 - who).length) s.w = who;
			else if (s.quiet >= 60) s.w = 2;
		}
		return true;
	}
	if (s.k === "mill") {
		if (!millMoves(s, who).includes(mv)) return false;
		const his = String(1 - who);
		let mill = false;
		if (mv[0] === "x") {
			s.b = put(s.b, +mv.slice(1), ".");
			s.last = [+mv.slice(1)];
			s.s[who]++;
			s.e = -1;
			s.quiet = 0;
		} else {
			const [f, t] = mv.includes("-") ? mv.split("-").map(Number) : [-1, +mv];
			if (f >= 0) s.b = put(s.b, f, ".");
			else s.c = put(s.c, who, String(s.c[who] - 1));
			s.b = put(s.b, t, me);
			s.last = f >= 0 ? [f, t] : [t];
			s.quiet++;
			mill = inMill(s.b, t) && s.b.includes(his);
		}
		if (mill) s.e = 1;
		else {
			s.t = 1 - who;
			if ((s.c[1 - who] === "0" && count(s.b, his) < 3) || !millMoves(s, 1 - who).length) s.w = who;
			else if (s.quiet >= 80) s.w = 2;
		}
		return true;
	}
	if (s.k === "dots") {
		if (i < 0 || i > 59 || s.b[i] !== ".") return false;
		s.b = put(s.b, i, me);
		s.last = [i];
		let won = 0;
		for (let n = 0; n < 25; n++) if (s.b[60 + n] === "." && box(s.b, n)) {
			s.b = put(s.b, 60 + n, me);
			s.last.push(60 + n);
			won++;
		}
		s.s[who] += won;
		if (s.s[0] + s.s[1] === 25) s.w = s.s[0] > s.s[1] ? 0 : 1;
		else if (!won) s.t = 1 - who;
		return true;
	}
	if (s.k === "five") {
		if (i < 0 || i > 168 || s.b[i] !== ".") return false;
		s.b = put(s.b, i, me);
		s.last = [i];
		const l = five(s.b, i);
		if (l) Object.assign(s, { line: l, w: who });
		else if (!s.b.includes(".")) s.w = 2;
		else s.t = 1 - who;
		return true;
	}
	return false;
}

/** Was man sehen darf: bei Schiffen eigene Flotte, Treffer auf mich, meine Schuesse und erst am Ende die andere Flotte. */
export function view2(s, who, o) {
	if (s.k === "ships") Object.assign(o, { b: s.ships[who] + s.shots[1 - who] + s.shots[who] + (s.w === -1 ? ".".repeat(100) : s.ships[1 - who]), mine: s.pick[who], other: s.pick[1 - who] ? 1 : 0, prev: ["", ""], n: 1, d: 0 });
	if (s.k === "checkers" || s.k === "mill") Object.assign(o, { c: s.c || "", e: s.e, white: 0 });
}
