/*
 * Musik und Toene fuer die Emotes: alles hier ausgerechnet (keine Aufnahmen, keine fremden Samples).
 * Die Instrumente sind nachgebaut: Saiten als schwingende Saite, Klavier aus seinen Teiltoenen, Blech und Floete mit Atem, Schlagzeug.
 *   npm i wasm-media-encoders   dann   node render.mjs <Ordner fuer die .ogg> [name,name]
 */
import { createRequire } from "module";
import fs from "fs";
import path from "path";
const require = createRequire(path.join(process.env.ENC || process.cwd(), "x.js"));
const { createOggEncoder } = require("wasm-media-encoders");

const SR = 44100, TICK = SR / 20, PI2 = Math.PI * 2;
let seed = 1;
const rnd = () => ((seed = (seed * 1664525 + 1013904223) >>> 0) / 4294967296) * 2 - 1;
const hz = (midi) => 440 * Math.pow(2, (midi - 69) / 12);

// ---------- kleine Filter ----------
function biquad(x, type, f, q = 0.707, gain = 0) {
	const w = (PI2 * Math.min(f, SR * 0.45)) / SR, c = Math.cos(w), s = Math.sin(w), a = s / (2 * q), A = Math.pow(10, gain / 40);
	let b0, b1, b2, a0, a1, a2;
	if (type === "lp") [b0, b1, b2, a0, a1, a2] = [(1 - c) / 2, 1 - c, (1 - c) / 2, 1 + a, -2 * c, 1 - a];
	else if (type === "hp") [b0, b1, b2, a0, a1, a2] = [(1 + c) / 2, -1 - c, (1 + c) / 2, 1 + a, -2 * c, 1 - a];
	else if (type === "bp") [b0, b1, b2, a0, a1, a2] = [a, 0, -a, 1 + a, -2 * c, 1 - a];
	else [b0, b1, b2, a0, a1, a2] = [1 + a * A, -2 * c, 1 - a * A, 1 + a / A, -2 * c, 1 - a / A]; // peak
	let x1 = 0, x2 = 0, y1 = 0, y2 = 0;
	for (let i = 0; i < x.length; i++) {
		const v = x[i], y = (b0 * v + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2) / a0;
		x2 = x1; x1 = v; y2 = y1; y1 = y; x[i] = y;
	}
	return x;
}
const buf = (sec) => new Float32Array(Math.ceil(sec * SR));
function add(out, x, at, vol = 1) {
	at = Math.round(at);
	for (let i = 0; i < x.length && at + i < out.length; i++) if (at + i >= 0) out[at + i] += x[i] * vol;
}

// ---------- Saiten ----------
/** Schwingende Saite: Anschlag an einer Stelle, Hoehen verklingen zuerst. */
function string(f, sec, { bright = 0.5, decay = 4, pick = 0.18, vib = 0, soft = 0, hold = sec } = {}) {
	const n = Math.ceil(sec * SR), out = new Float32Array(n), size = Math.ceil(SR / f) + 8, d = new Float32Array(size), per = SR / f;
	const len = Math.round(per), ex = new Float32Array(len);
	let lp = 0;
	const k = 0.25 + bright * 0.7;
	for (let i = 0; i < len; i++) { lp += (rnd() - lp) * k; ex[i] = lp; }
	if (soft) for (let r = 0; r < soft; r++) for (let i = 1; i < len; i++) ex[i] = (ex[i] + ex[i - 1]) / 2;
	const pp = Math.max(1, Math.round(len * pick));
	const damp = 0.5 - bright * 0.42; // Tiefpass in der Schleife
	const g = Math.pow(0.001, 1 / (f * decay));
	let w = 0, last = 0;
	const loopDelay = damp / (1 - damp + damp); // Verzoegerung des Filters
	for (let i = 0; i < n; i++) {
		const vibr = vib && i > SR * 0.18 ? 1 + vib * Math.sin((PI2 * 5.6 * i) / SR) * Math.min(1, (i / SR - 0.18) * 4) : 1;
		const del = per * vibr - loopDelay, r = w - del + size * 4, i0 = Math.floor(r), fr = r - i0;
		const y = d[i0 % size] * (1 - fr) + d[(i0 + 1) % size] * fr;
		const e = i < len ? ex[i] - (i >= pp ? ex[i - pp] : 0) * 0.9 : i < len + pp ? -ex[i - pp] * 0.9 : 0;
		const lpv = y * (1 - damp) + last * damp;
		last = y;
		const gg = i > hold * SR ? 0.985 : g;
		d[w % size] = e + lpv * gg;
		out[i] = d[w % size];
		w = (w + 1) % (size * 1024);
	}
	return out;
}
function acoustic(m, sec, v) {
	const x = string(hz(m), sec + 1.2, { bright: 0.45 + v * 0.3, decay: 3.2, pick: 0.2, hold: sec + 0.35 });
	biquad(x, "peak", 105, 1.6, 6); biquad(x, "peak", 205, 2, 4); biquad(x, "peak", 420, 1.5, 2); biquad(x, "peak", 3200, 1, 3);
	return biquad(x, "hp", 70);
}
function nylon(m, sec, v) {
	const x = string(hz(m), sec + 1.4, { bright: 0.3 + v * 0.2, decay: 2.6, pick: 0.28, soft: 1, hold: sec + 0.5 });
	biquad(x, "peak", 110, 1.4, 5); biquad(x, "peak", 230, 2, 3);
	return x;
}
function funk(m, sec, v) { // saubere E-Gitarre, kurz abgedaempft
	const x = string(hz(m), sec + 0.25, { bright: 0.75, decay: 1.6, pick: 0.12, hold: sec });
	biquad(x, "peak", 900, 1, 3); biquad(x, "hp", 160);
	return biquad(x, "lp", 6500);
}
function bass(m, sec, v) {
	const x = string(hz(m), sec + 0.3, { bright: 0.34 + v * 0.16, decay: 3, pick: 0.14, soft: 1, hold: sec });
	biquad(x, "peak", 90, 1, 4); biquad(x, "peak", 750, 1.2, 3);
	return biquad(x, "lp", 3200);
}
function harp(m, sec, v) {
	return biquad(string(hz(m), sec + 2, { bright: 0.42, decay: 3.2, pick: 0.45, soft: 1 }), "peak", 300, 1, 2);
}
/** Alles, was durch denselben verzerrten Verstaerker geht. */
function amp(x, drive) {
	biquad(x, "hp", 120); biquad(x, "peak", 750, 0.8, 5);
	let env = 0;
	for (let i = 0; i < x.length; i++) {
		env += (Math.abs(x[i]) - env) * (Math.abs(x[i]) > env ? 0.02 : 0.0004);
		const y = (x[i] / (env * 1.6 + 0.03)) * Math.min(1, env * 14); // haelt den Ton lange
		const a = y * drive;
		x[i] = a > 0 ? Math.tanh(a) : Math.tanh(a * 0.8) * 1.05;
	}
	biquad(x, "hp", 90); biquad(x, "peak", 2600, 1, 5); biquad(x, "peak", 420, 1, -2); biquad(x, "lp", 4600, 0.8);
	return biquad(x, "lp", 5600, 0.7);
}
const lead = (m, sec, v) => string(hz(m), sec + 0.12, { bright: 0.7, decay: 9, pick: 0.14, vib: sec > 0.3 ? 0.006 : 0, hold: sec });
function power(m, sec, v) {
	const x = string(hz(m), sec + 0.1, { bright: 0.62, decay: 7, pick: 0.12, hold: sec }), y = string(hz(m + 7), sec + 0.1, { bright: 0.6, decay: 7, pick: 0.12, hold: sec }), z = string(hz(m + 12), sec + 0.1, { bright: 0.6, decay: 7, pick: 0.12, hold: sec });
	for (let i = 0; i < x.length; i++) x[i] = x[i] * 0.8 + y[i] * 0.6 + z[i] * 0.4;
	return x;
}

// ---------- Klavier und Klinger ----------
function piano(m, sec, v) {
	const f = hz(m), n = Math.ceil((sec + 0.9) * SR), out = new Float32Array(n), B = 0.00012 * Math.pow(2, (m - 48) / 14), cut = 900 + v * 3800 + f * 1.5, T = 5.5 * Math.pow(2, -(m - 48) / 17);
	const max = Math.min(34, Math.floor(9000 / f));
	for (let k = 1; k <= max; k++) {
		const fk = f * k * Math.sqrt(1 + B * k * k), a = (Math.abs(Math.sin(Math.PI * k * 0.122)) + 0.05) / Math.pow(k, 0.75) * Math.exp(-(f * k) / cut), t1 = T / (1 + k * 0.32);
		for (const [det, amt] of [[1, 0.5], [1.00035, 0.32], [0.9996, 0.32]]) {
			let c = Math.sin(rnd() * 3), s = Math.cos(0);
			const w = (PI2 * fk * det) / SR, cw = 2 * Math.cos(w);
			let y1 = Math.sin(-w), y2 = Math.sin(-2 * w);
			const d1 = Math.exp(-6.9 / (t1 * 0.35 * SR)), d2 = Math.exp(-6.9 / (t1 * 1.6 * SR));
			let e1 = a * amt * 0.7, e2 = a * amt * 0.3;
			for (let i = 0; i < n; i++) { const y = cw * y1 - y2; y2 = y1; y1 = y; out[i] += y * (e1 + e2); e1 *= d1; e2 *= d2; }
		}
	}
	const th = buf(0.05); for (let i = 0; i < th.length; i++) th[i] = rnd() * Math.exp(-i / (SR * 0.008)); // Hammer
	biquad(th, "lp", 700 + v * 900); add(out, th, 0, 0.35 * v);
	const off = Math.floor((sec + 0.12) * SR); // Daempfer
	for (let i = 0; i < n; i++) { if (i < 60) out[i] *= i / 60; if (i > off) out[i] *= Math.exp(-(i - off) / (SR * 0.16)); }
	return out;
}
function modal(f, sec, parts, click = 0) {
	const n = Math.ceil(sec * SR), out = new Float32Array(n);
	for (const [r, a, t] of parts) {
		if (f * r > 16000) continue;
		const w = (PI2 * f * r) / SR, d = Math.exp(-6.9 / (t * SR));
		let e = a;
		for (let i = 0; i < n; i++) { out[i] += Math.sin(w * i) * e; e *= d; }
	}
	if (click) for (let i = 0; i < SR * 0.01; i++) out[i] += rnd() * click * Math.exp(-i / (SR * 0.002));
	for (let i = 0; i < 30; i++) out[i] *= i / 30;
	for (let i = 0; i < 800; i++) out[n - 1 - i] *= i / 800;
	return out;
}
const vibes = (m, sec) => { const x = modal(hz(m), 2.6, [[1, 0.8, 2.6], [3.98, 0.22, 0.9], [10.1, 0.06, 0.25]], 0.1); for (let i = 0; i < x.length; i++) x[i] *= 1 + 0.18 * Math.sin((PI2 * 5.2 * i) / SR); return x; };
const musicbox = (m) => modal(hz(m), 1.8, [[1, 0.7, 1.8], [2.02, 0.12, 0.9], [5.6, 0.16, 0.5], [9.2, 0.05, 0.2]], 0.16);
const glock = (m) => modal(hz(m), 1.8, [[1, 0.7, 1.9], [2.76, 0.28, 0.8], [5.4, 0.14, 0.35], [8.9, 0.06, 0.15]], 0.12);
const bowl = (m) => { const x = modal(hz(m), 6.5, [[1, 0.6, 7], [1.004, 0.4, 7], [2.71, 0.32, 5], [2.722, 0.2, 5], [5.15, 0.12, 2.6], [8.1, 0.05, 1.2]]); for (let i = 0; i < SR * 0.06; i++) x[i] *= i / (SR * 0.06); return x; };
const timpani = (m, sec, v) => { const x = modal(hz(m), 1.8, [[1, 0.9, 1.6], [1.504, 0.55, 1.2], [1.98, 0.36, 0.8], [2.44, 0.22, 0.5], [2.98, 0.12, 0.3]]), n = buf(0.06); for (let i = 0; i < n.length; i++) n[i] = rnd() * Math.exp(-i / (SR * 0.012)); add(x, biquad(n, "lp", 700), 0, 0.8 * v); return x; };

// ---------- Blaeser und Streicher ----------
/** Klang aus Obertoenen: spec(k, f, huelle) = Staerke. */
function blown(m, sec, { att = 0.05, rel = 0.1, vib = 0.004, vibRate = 5.3, spec, noise = 0, voices = 1, spread = 0.002, top = 7500 }) {
	const f = hz(m), n = Math.ceil((sec + rel) * SR), out = new Float32Array(n), max = Math.max(1, Math.min(40, Math.floor(top / f)));
	for (let q = 0; q < voices; q++) {
		const det = 1 + (voices > 1 ? (q / (voices - 1) - 0.5) * 2 * spread + rnd() * spread * 0.3 : 0), vr = vibRate * (1 + rnd() * 0.12), vp = rnd() * 3, late = voices > 1 ? Math.abs(rnd()) * 0.03 : 0, ph0 = rnd() * 3;
		let ph = ph0;
		const S = new Float32Array(max + 1);
		for (let i = 0; i < n; i++) {
			const t = i / SR - late, e = t < 0 ? 0 : (t < att ? Math.sin((t / att) * Math.PI / 2) : 1) * (t > sec ? Math.max(0, 1 - (t - sec) / rel) : 1);
			if (i % 64 === 0) for (let k = 1; k <= max; k++) S[k] = spec(k, f, e);
			ph += (PI2 * f * det * (1 + vib * Math.min(1, Math.max(0, t - 0.15) * 3) * Math.sin(PI2 * vr * t + vp))) / SR;
			let y = 0;
			const c = 2 * Math.cos(ph);
			let a = 0, b = Math.sin(ph); // sin(k ph) ueber die Rekursion
			for (let k = 1; k <= max; k++) { y += b * S[k]; const z = c * b - a; a = b; b = z; }
			out[i] += (y * e) / voices;
		}
	}
	if (noise) {
		const r = new Float32Array(n); for (let i = 0; i < n; i++) r[i] = rnd();
		biquad(r, "bp", Math.min(6000, f * 2.2), 0.8);
		for (let i = 0; i < n; i++) { const t = i / SR; out[i] += r[i] * noise * (t < att ? 1.6 : 1) * (t > sec ? Math.max(0, 1 - (t - sec) / rel) : Math.min(1, t / 0.015)); }
	}
	return out;
}
const form = (f, c, w) => Math.exp(-Math.pow((f - c) / w, 2));
const strings = (m, sec, v) => blown(m, sec, { att: 0.09, rel: 0.22, vib: 0.005, voices: 5, spread: 0.0035, spec: (k, f) => (1 / k) * (0.55 + form(f * k, 480, 260) + 0.7 * form(f * k, 1100, 500) + 0.6 * form(f * k, 2700, 900)) / (1 + Math.pow((f * k) / 5200, 4)) });
const pizz = (m) => biquad(string(hz(m), 0.7, { bright: 0.35, decay: 0.7, pick: 0.3, soft: 1 }), "peak", 420, 1.2, 4);
const flute = (m, sec, v) => blown(m, sec, { att: 0.055, rel: 0.09, vib: 0.0045, noise: 0.05, spec: (k) => [0, 1, 0.55, 0.22, 0.1, 0.05, 0.02][k] || 0 });
const horn = (m, sec, v) => blown(m, sec, { att: 0.07, rel: 0.14, vib: 0.002, voices: 2, spread: 0.0015, spec: (k, f, e) => Math.exp(-(k - 1) * (0.75 - 0.35 * e * v)) * (0.6 + form(f * k, 420, 260)) });
const trumpet = (m, sec, v) => blown(m, sec, { att: 0.028, rel: 0.07, vib: sec > 0.35 ? 0.004 : 0, voices: 3, spread: 0.0012, top: 9000, spec: (k, f, e) => Math.exp(-(k - 1) * (0.62 - 0.42 * e * v)) * (0.45 + form(f * k, 1250, 700) + 0.4 * form(f * k, 2600, 900)) * 0.8 });
const theremin = (m, sec) => blown(m, sec, { att: 0.12, rel: 0.2, vib: 0.014, vibRate: 6.1, spec: (k) => [0, 1, 0.34, 0.16, 0.05][k] || 0 });
/** Synthesizer fuer DJ und Roboter: Saegezahn durch ein Filter, das zugeht. */
function synth(m, sec, v, { open = 4200, close = 500, q = 3, square = false } = {}) {
	const f = hz(m), n = Math.ceil((sec + 0.05) * SR), out = new Float32Array(n);
	let l = 0, b = 0;
	for (let i = 0; i < n; i++) {
		let y = 0;
		for (const d of [1, 1.006, 0.994]) { const p = (i * f * d / SR) % 1, dt = f / SR; let s = square ? (p < 0.5 ? 1 : -1) : 2 * p - 1; if (!square) { if (p < dt) { const x = p / dt; s -= x + x - x * x - 1; } else if (p > 1 - dt) { const x = (p - 1) / dt; s -= x * x + x + x + 1; } } y += s / 3; }
		const cut = close + (open - close) * Math.exp(-i / (SR * 0.11)), g = Math.min(0.9, 2 * Math.sin((Math.PI * cut) / SR));
		for (let r = 0; r < 2; r++) { l += (g / 2) * b; b += (g / 2) * (y - l - b / q); }
		out[i] = l * Math.min(1, i / 90) * (i > sec * SR ? Math.max(0, 1 - (i - sec * SR) / (SR * 0.05)) : 1);
	}
	return out;
}
const sub = (m, sec, v) => synth(m, sec, v, { open: 900, close: 180, q: 1.4 });
const chip = (m, sec, v) => biquad(synth(m, sec, v, { open: 6000, close: 2500, q: 1, square: true }), "hp", 200);

// ---------- Schlagzeug ----------
function kick(v, low = 48) { const x = buf(0.42); let p = 0; for (let i = 0; i < x.length; i++) { const t = i / SR; p += (PI2 * (low + 130 * Math.exp(-t / 0.022))) / SR; x[i] = Math.sin(p) * Math.exp(-t / 0.12) + rnd() * 0.35 * Math.exp(-t / 0.003); } return biquad(x, "lp", 5500); }
function snare(v) { const x = modal(186, 0.32, [[1, 0.7, 0.16], [1.78, 0.4, 0.1], [2.6, 0.2, 0.07]]), n = buf(0.32); for (let i = 0; i < n.length; i++) { const t = i / SR; n[i] = rnd() * (Math.exp(-t / 0.055) + 0.5 * Math.exp(-t / 0.008)); } biquad(n, "hp", 1300); biquad(n, "peak", 4200, 0.8, 4); add(x, n, 0, 0.75); return x; }
function metal(sec, tau, low) { const x = buf(sec), fs = [2.05, 3.0, 4.17, 5.43, 6.79, 8.21].map((k) => k * low); for (let i = 0; i < x.length; i++) { const t = i / SR; let s = 0; for (const f of fs) s += (t * f) % 1 < 0.5 ? 1 : -1; x[i] = (s / 6 * 0.6 + rnd() * 0.7) * Math.exp(-t / tau) * Math.min(1, i / 20); } return biquad(biquad(x, "hp", 6200), "lp", 14000); }
const hat = () => metal(0.12, 0.022, 540), open = () => metal(0.45, 0.13, 540), ride = () => biquad(metal(0.9, 0.3, 720), "peak", 7200, 2, 5);
function crash() { const x = metal(2.2, 0.55, 410), y = buf(2.2); for (let i = 0; i < y.length; i++) y[i] = rnd() * Math.exp(-i / (SR * 0.5)); add(x, biquad(y, "hp", 2600), 0, 0.5); return x; }
function tom(f) { const x = buf(0.6); let p = 0; for (let i = 0; i < x.length; i++) { const t = i / SR; p += (PI2 * f * (1 + 0.5 * Math.exp(-t / 0.03))) / SR; x[i] = Math.sin(p) * Math.exp(-t / 0.17) + rnd() * 0.2 * Math.exp(-t / 0.006); } return biquad(x, "lp", 4500); }
function clap() { const x = buf(0.3); for (let i = 0; i < x.length; i++) { const t = i / SR; let e = Math.exp(-Math.max(0, t - 0.03) / 0.06) * (t > 0.03 ? 1 : 0); for (const d of [0, 0.011, 0.021]) if (t >= d) e = Math.max(e, Math.exp(-(t - d) / 0.004)); x[i] = rnd() * e; } return biquad(biquad(x, "bp", 1500, 0.9), "peak", 2400, 1, 6); }
const KIT = { k: [() => kick(1), 1], s: [() => snare(1), 0.8], h: [hat, 0.34], o: [open, 0.34], r: [ride, 0.3], c: [crash, 0.42], p: [clap, 0.9], "1": [() => tom(150), 0.85], "2": [() => tom(112), 0.9], "3": [() => tom(82), 1] };

// ---------- Mischpult ----------
class Mix {
	constructor(ticks, tail = 1.3) { this.ticks = ticks; this.n = Math.round(ticks * TICK); this.out = new Float32Array(this.n + Math.round(tail * SR)); this.wet = new Float32Array(this.out.length); }
	/** Noten im Abstand step (Ticks): "." = Pause, "-" = Ton klingt weiter, "3+10" = zusammen. */
	voice(inst, base, step, vol, notes, { room = 0.25, gate = 0.95, human = 1, amp: drive = 0, max = 99 } = {}) {
		const t = notes.trim().split(/[\s|]+/), bus = drive ? new Float32Array(this.out.length) : null;
		t.forEach((x, i) => {
			if (x === "." || x === "-") return;
			let len = 1; while (t[i + len] === "-") len++;
			const accent = i % 4 === 0 ? 1 : i % 2 === 0 ? 0.9 : 0.8;
			for (const c of x.split("+")) {
				const v = Math.min(1, accent * (0.94 + rnd() * 0.06)), y = inst(base + Number(c), Math.min(max, (len * step * gate) / 20), v), at = i * step * TICK + rnd() * human * 90 + human * 90;
				if (bus) add(bus, y, at, 1); else { add(this.out, y, at, vol * v); add(this.wet, y, at, vol * v * room); }
			}
		});
		if (bus) { amp(bus, drive); add(this.out, bus, 0, vol); add(this.wet, bus, 0, vol * room); }
		return this;
	}
	drums(step, vol, pattern, room = 0.16) {
		pattern.replace(/[\s|]/g, "").split("").forEach((c, i) => { if (KIT[c]) { const [mk, a] = KIT[c], y = mk(), v = vol * a * (i % 4 === 0 ? 1 : 0.86 + rnd() * 0.06); add(this.out, y, i * step * TICK, v); add(this.wet, y, i * step * TICK, v * (c === "k" ? room * 0.3 : room)); } });
		return this;
	}
	/** Hall eines kleinen Saals, dann auf gute Lautstaerke. */
	done(level = 0.2) {
		const w = this.wet, o = this.out, combs = [1557, 1617, 1491, 1422, 1277, 1356].map((n) => ({ b: new Float32Array(n), i: 0, l: 0 })), aps = [225, 556, 441].map((n) => ({ b: new Float32Array(n), i: 0 }));
		for (let i = 0; i < o.length; i++) {
			let s = 0;
			for (const c of combs) { const y = c.b[c.i]; c.l = y * 0.72 + c.l * 0.28; c.b[c.i] = w[i] + c.l * 0.83; c.i = (c.i + 1) % c.b.length; s += y; }
			s /= 6;
			for (const a of aps) { const y = a.b[a.i]; a.b[a.i] = s + y * 0.5; s = y - s * 0.5; a.i = (a.i + 1) % a.b.length; }
			o[i] += s * 1.7;
		}
		biquad(o, "hp", 32);
		let e = 0; for (let i = 0; i < Math.min(this.n, o.length); i++) e += o[i] * o[i];
		const g = level / Math.sqrt(e / Math.min(this.n, o.length));
		for (let i = 0; i < o.length; i++) { const y = o[i] * g; o[i] = Math.abs(y) < 0.6 ? y : Math.sign(y) * (0.6 + 0.38 * Math.tanh((Math.abs(y) - 0.6) / 0.38)); }
		const f = Math.min(o.length, Math.round(SR * 0.5)); for (let i = 0; i < f; i++) o[o.length - 1 - i] *= i / f;
		return o;
	}
}
const one = (x, level = 0.8) => { let p = 0; for (const v of x) p = Math.max(p, Math.abs(v)); for (let i = 0; i < x.length; i++) x[i] *= level / p; const f = Math.min(x.length, 2000); for (let i = 0; i < f; i++) x[x.length - 1 - i] *= i / f; return x; };

/** Rauschen durch einen Bandpass, der wandert; vol(t) = Lautstaerke. */
function sweep(sec, freq, q, vol) {
	const x = buf(sec);
	let l = 0, b = 0;
	for (let i = 0; i < x.length; i++) { const t = i / SR, g = 2 * Math.sin((Math.PI * Math.min(9000, freq(t))) / SR); l += g * b; b += g * (rnd() - l - b / q); x[i] = b * vol(t); }
	return x;
}
/** Anfang ein- und Ende ausblenden: aufeinanderfolgende Runden gehen ineinander ueber. */
function seam(x, n) { const f = x.length - n; for (let i = 0; i < f; i++) { x[i] *= Math.sin((i / f) * Math.PI / 2); x[x.length - 1 - i] *= Math.sin((i / f) * Math.PI / 2); } return x; }
function crowd(ticks, voices, claps) {
	const m = new Mix(ticks, 1.3), T = ticks / 20;
	for (let v = 0; v < voices; v++) { // "wooo" und "jaaa": Tonhoehe steigt und faellt
		const len = 0.7 + Math.abs(rnd()) * 1.1, x = buf(len), f0 = (Math.abs(rnd()) < 0.5 ? 170 : 300) * (1 + rnd() * 0.25), bend = 0.25 + Math.abs(rnd()) * 0.4, f1 = 480 + Math.abs(rnd()) * 420, f2 = 1050 + Math.abs(rnd()) * 700, vr = 5 + rnd();
		let p = 0;
		for (let i = 0; i < x.length; i++) { const t = i / SR, k = t / len; p += (f0 * (1 + bend * Math.sin(Math.PI * Math.min(1, k * 1.25)) + 0.012 * Math.sin(PI2 * vr * t))) / SR; x[i] = (2 * (p % 1) - 1 + rnd() * 0.5) * Math.min(1, t / 0.08) * Math.min(1, (len - t) / 0.3); }
		const y = Float32Array.from(x); biquad(x, "bp", f1, 3); biquad(y, "bp", f2, 5); add(x, y, 0, 0.6);
		const at = (v < voices * 0.4 ? Math.abs(rnd()) * 0.5 : Math.abs(rnd()) * T) * SR, a = 0.3 + Math.abs(rnd()) * 0.5;
		add(m.out, x, at, a); add(m.wet, x, at, a * 0.7);
	}
	for (let c = 0; c < claps; c++) { const at = (0.2 + Math.abs(rnd()) * (T - 0.2)) * SR, y = biquad(clap(), "peak", 1000 + Math.abs(rnd()) * 1400, 1, 5), a = 0.08 + Math.abs(rnd()) * 0.12; add(m.out, y, at, a); add(m.wet, y, at, a); }
	add(m.out, seam(sweep(m.out.length / SR, () => 900, 0.7, () => 1), m.n), 0, 0.07); // Raunen im Hintergrund
	return m.done(0.13);
}

// ---------- die Stuecke (Laenge in Ticks = eine Runde des Emotes) ----------
const DRUM = 7.854, DJ = 10.472;
const SONGS = {
	// Beethoven: Fuer Elise (gemeinfrei)
	piano: () => new Mix(144, 1.8).voice(piano, 54, 3, 0.9, "22 21 | 22 21 22 17 20 18 | 15 - . 6 10 15 | 17 - . 10 14 17 | 18 - . 10 22 21 | 22 21 22 17 20 18 | 15 - . 6 10 15 | 17 - . 10 18 17 | 15 - - -", { room: 0.4, gate: 1.3 })
		.voice(piano, 30, 3, 0.75, ". . | . . . . . . | 15 - - - . . | 10 - - - . . | 15 - - - . . | . . . . . . | 15 - - - . . | 10 - - - . . | 15 - - -", { room: 0.4 })
		.voice(piano, 42, 3, 0.6, ". . | . . . . . . | . 10 15 - . . | . 10 14 - . . | . 10 15 - . . | . . . . . . | . 10 15 - . . | . 10 14 - . . | . 10 15 -", { room: 0.4 }).done(0.17),
	// Beethoven: Ode an die Freude (gemeinfrei), fuer Orchester
	conductor: () => new Mix(335.1, 1.8).voice(strings, 54, 5.236, 0.5, "10 - 10 - 11 - 13 - | 13 - 11 - 10 - 8 - | 6 - 6 - 8 - 10 - | 10 - - 8 8 - - . | 10 - 10 - 11 - 13 - | 13 - 11 - 10 - 8 - | 6 - 6 - 8 - 10 - | 8 - - 6 6 - - .", { room: 0.5, gate: 1 })
		.voice(flute, 66, 5.236, 0.22, ". . . . . . . . | . . . . . . . . | . . . . . . . . | . . . . . . . . | 10 - 10 - 11 - 13 - | 13 - 11 - 10 - 8 - | 6 - 6 - 8 - 10 - | 8 - - 6 6 - - .", { room: 0.5 })
		.voice(horn, 42, 5.236, 0.4, "13+18 - - - 13+20 - - - | 15+18 - - - 13+17 - - - | 13+18 - - - 13+17 - - - | 13+18 - - - 13+17 - - - | 13+18 - - - 13+20 - - - | 15+18 - - - 13+17 - - - | 13+18 - - - 13+17 - - - | 13+17 - - - 10+13+18 - - .", { room: 0.5, gate: 1 })
		.voice(strings, 30, 5.236, 0.5, "6 - . . 13 - . . | 11 - . . 13 - . . | 6 - . . 13 - . . | 6 - . . 13 - . . | 6 - . . 13 - . . | 11 - . . 13 - . . | 6 - . . 13 - . . | 13 - - - 6 - - .", { room: 0.4 })
		.voice(pizz, 54, 5.236, 0.35, ". 6 10 6 . 8 13 8 | . 6 11 6 . 5 8 5 | . 6 10 6 . 5 8 5 | . 6 10 6 . 5 8 5 | . 6 10 6 . 8 13 8 | . 6 11 6 . 5 8 5 | . 6 10 6 . 5 8 5 | . 5 8 5 . . . .", { room: 0.4 })
		.voice(timpani, 42, 5.236, 0.5, "6 . . . . . . . | . . . . . . . . | . . . . . . . . | . . . . 1 1 1 1 | 6 . . . 1 . . . | . . . . 1 . . . | 6 . . . 1 . . . | 1 1 1 1 6 . . .", { room: 0.5 }).done(0.16),
	guitar_solo: () => new Mix(152.3).voice(lead, 54, 2.38, 0.3, "10 - 13 15 - 13 15 17 - 15 13 - 10 - 8 10 | 10 - 13 15 - 17 20 17 - 15 17 - 15 13 10 - | 22 - 20 22 - 20 17 - 20 17 15 - 17 15 13 - | 15 17 15 13 10 13 8 10 - - 10 - 22 - - -", { amp: 5, gate: 1, room: 0.4 })
		.voice(power, 42, 2.38, 0.2, "10 - - - 10 - 10 - 10 - - - 8 - 8 - | 10 - - - 10 - 10 - 1 - - - 3 - - - | 10 - - - 10 - 10 - 6 - - - 8 - - - | 6 - - - 8 - - - 10 - - - 10 - - -", { amp: 4, room: 0.2 })
		.voice(bass, 30, 2.38, 0.8, "10 - - - 10 - 10 - 10 - - - 8 - 8 - | 10 - - - 10 - 10 - 13 - - - 15 - - - | 10 - - - 10 - 10 - 6 - - - 8 - - - | 6 - - - 8 - - - 10 - - - 10 - - -", { room: 0.05 })
		.drums(2.38, 0.6, "k.h.s.h.k.k.s.h. k.h.s.h.k.k.s.h. k.h.s.h.k.k.s.h. k.h.s.h.k.112233").drums(2.38, 0.6, "c............... ................ c...............").done(0.2),
	rock: () => new Mix(111.7).voice(power, 42, 3.49, 0.34, "10 10 . 10 13 - 10 . 3 - 1 - 10 - 8 - | 10 10 . 10 13 - 10 . 5 - 3 - 1 - 3 -", { amp: 4.5, room: 0.25 })
		.voice(bass, 30, 3.49, 0.8, "10 10 . 10 13 - 10 . 15 - 13 - 10 - 8 - | 10 10 . 10 13 - 10 . 17 - 15 - 13 - 15 -", { room: 0.05 })
		.drums(3.49, 0.65, "k.h.s.h.k.h.s.h. k.h.s.h.k.h.s1s2").drums(3.49, 0.6, "c...............").drums(3.49, 0.5, "..........k.......k.......k.....").done(0.2),
	drums: () => new Mix(62.83).drums(1.9635, 0.8, "k.h.s.h.k.k.s.h. k.h.s.112233s3sk").drums(1.9635, 0.7, "c.......o.......").drums(1.9635, 0.3, "..s..s.s..s..s.s").done(0.18),
	dj: () => new Mix(8 * DJ, 0.8).drums(DJ / 4, 0.85, "k.o.k.o.k.o.k.o. k.o.k.o.k.o.kphh").drums(DJ / 4, 0.6, "....p.......p... ....p.......p.p.")
		.voice(sub, 30, DJ / 4, 0.7, ". . 10 10 . . 10 13 . . 10 10 . . 8 6 | . . 6 6 . . 6 10 . . 8 8 . . 8 13", { room: 0.02, human: 0 })
		.voice(synth, 54, DJ / 4, 0.34, "10+17+22 - . 10+17+22 - . 8+15+20 . 10+17+22 - . 10+17+22 . 8+15 10+17 . | 6+13+18 - . 6+13+18 - . 10+17 . 8+15+20 - . 8+15 . 10+17 13+20 .", { room: 0.3, human: 0 })
		.voice(chip, 66, DJ / 4, 0.09, "10 . 17 . 22 . 17 . 10 . 17 . 20 . 17 . | 6 . 13 . 18 . 13 . 8 . 15 . 20 . 15 .", { room: 0.5, gate: 0.5, human: 0 }).done(0.19),
	disco: () => new Mix(8 * DRUM).drums(DRUM / 2, 0.75, "khkhkhkh khkhkhks").drums(DRUM / 2, 0.55, ".opo.opo .opo.op.").drums(DRUM / 2, 0.6, "c")
		.voice(bass, 30, DRUM / 4, 0.75, "3 . 15 . 3 3 15 . 6 . 18 . 6 6 18 . | 11 . 23 . 11 11 23 . 1 . 13 . 1 1 13 .", { room: 0.03 })
		.voice(funk, 54, DRUM / 4, 0.4, ". . 10+15+18 . . 10+15+18 . 10+15+18 . . 10+13+18 . . 10+13+18 . 10+13+18 | . . 11+15+18 . . 11+15+18 . 11+15+18 . . 11+13+17 . . 11+13+17 . 11+13+17", { gate: 0.5, room: 0.15 })
		.voice(strings, 66, DRUM / 2, 0.3, "3 - 6 - 10 - 6 - | 11 - 10 - 8 - 5 -", { room: 0.5, gate: 1 }).done(0.19),
	dance: () => new Mix(96).drums(3, 0.7, "k..hs..hk.khs..h k..hs..hk.khs.sh").drums(3, 0.6, "h.h.h.h.h.h.h.oh h.h.h.h.h.h.h.oh").drums(3, 0.5, "....p.......p.......p.......p...")
		.voice(bass, 30, 3, 0.8, "10 - . 10 . . 13 . 15 - . 13 . . 8 . | 6 - . 6 . . 10 . 8 - . 8 . 13 . .", { room: 0.03 })
		.voice(funk, 54, 3, 0.45, ". . 10+13+17 . . 10+13+17 . . . 10+13+17 . . 10+13+17 . 8+11+15 . | . . 10+13+18 . . 10+13+18 . . . 8+11+15 . . 8+11+15 . 8+13+17 .", { gate: 0.6, room: 0.15 })
		.voice(trumpet, 54, 3, 0.2, ". . . . . . . . . . . . . . 13+17 15+18 | 17+22 - - . . . . . 15+20 - - . . . . .", { room: 0.4 }).done(0.19),
	six_seven: () => new Mix(15.708, 0.9).voice(trumpet, 54, 7.854, 0.5, "10+15+22 12+17+24", { gate: 0.45, room: 0.35, human: 0 }).voice(bass, 30, 7.854, 0.9, "3 5", { gate: 0.7, room: 0.02, human: 0 })
		.drums(3.927, 0.8, "k.s.").drums(3.927, 0.7, "..p.").drums(1.9635, 0.5, "h.hhh.hh").done(0.19),
	// nur die Klangschale
	meditate: () => new Mix(160, 3).voice(bowl, 42, 20, 0.6, "6 . . . . . . .", { room: 0.6, human: 0 }).voice(bowl, 54, 20, 0.2, ". . . . 6 . . .", { room: 0.6 }).done(0.09),
	// ---------- Geraeusche ----------
	/** Jubelnde Menge: viele Stimmen, die durcheinander rufen, dazu Klatschen. */
	trophy: () => crowd(170, 34, 90),
	cheer: () => crowd(44, 20, 22),
	/** Wind beim Schweben, wird staerker und schwaecher. */
	wind: () => { const m = new Mix(120, 1.3); m.out = seam(sweep(m.out.length / SR, (t) => 420 + 190 * Math.sin(PI2 * t / 6) + 90 * Math.sin(PI2 * t / 2.3), 1.1, (t) => 0.6 + 0.3 * Math.sin(PI2 * t / 6 + 0.6) + 0.1 * Math.sin(PI2 * t / 1.7)), m.n); return m.done(0.07); },
	/** Kraft sammeln: Brummen und Rauschen steigen, bis es losgeht. */
	n_charge: () => { const T = 2.9, x = sweep(T, (t) => 180 + 2600 * Math.pow(t / T, 2.2), 2.2, (t) => Math.pow(t / T, 1.5)); let p = 0, q = 0; for (let i = 0; i < x.length; i++) { const t = i / SR, k = t / T, f = 46 + 120 * k * k; p += PI2 * f / SR; q += PI2 * f * 2.01 / SR; x[i] = x[i] * 0.8 + (Math.sin(p) + 0.45 * Math.sin(q) + 0.25 * Math.sin(p * 3)) * 0.4 * Math.min(1, t * 3) * (0.4 + 0.6 * k) * (0.72 + 0.28 * Math.sin(PI2 * (5 + 13 * k) * t)); } return one(x, 0.8); },
	throne: () => new Mix(60, 1.6).voice(trumpet, 54, 4, 0.4, "10 10 10 15 - - 13 15 17+22 - - -", { room: 0.5 }).voice(horn, 42, 4, 0.45, "10 10 10 15 - - 13 15 17+22 - - -", { room: 0.5 }).voice(timpani, 30, 4, 0.7, "10 . . 15 . . 13 13 10 . . .", { room: 0.4 }).done(0.14),
	// ---------- einzelne Toene (Tonhoehe 1 = Fis wie beim Notenblock) ----------
	n_whoosh: () => one(sweep(0.42, (t) => 500 + 1700 * Math.sin(Math.PI * Math.min(1, t / 0.4)), 1.3, (t) => Math.pow(Math.sin(Math.PI * Math.min(1, t / 0.42)), 2)), 0.7),
	/** Stellmotor: kurzes Surren, am Ende rastet er ein. */
	n_servo: () => { const x = buf(0.24); let p = 0; for (let i = 0; i < x.length; i++) { const t = i / SR, on = t < 0.13 ? Math.min(1, t / 0.012) * Math.min(1, (0.13 - t) / 0.015) : 0; p += (PI2 * (290 + 260 * Math.sin(Math.PI * Math.min(1, t / 0.13)))) / SR; x[i] = on * (0.5 * Math.sin(p + 1.3 * Math.sin(p * 2)) + 0.22 * Math.sin(p * 5.02) + rnd() * 0.12); } biquad(x, "hp", 220); biquad(x, "lp", 5200); add(x, modal(410, 0.1, [[1, 0.6, 0.05], [2.7, 0.5, 0.035], [5.9, 0.3, 0.02]], 0.6), 0.125 * SR, 0.8); return one(x, 0.7); },
	n_ball: () => { const x = buf(0.3); let p = 0; for (let i = 0; i < x.length; i++) { const t = i / SR; p += (PI2 * (92 + 60 * Math.exp(-t / 0.02))) / SR; x[i] = Math.sin(p) * Math.exp(-t / 0.05) + 0.16 * Math.sin(PI2 * 1030 * t) * Math.exp(-t / 0.05) + rnd() * 0.22 * Math.exp(-t / 0.004); } return one(x, 0.85); },
};

const dir = process.argv[2], only = process.argv[3] ? process.argv[3].split(",") : Object.keys(SONGS);
fs.mkdirSync(dir, { recursive: true });
let sum = 0;
for (const n of only) {
	seed = 7 + n.length * 131 + n.charCodeAt(0);
	const x = SONGS[n](), enc = await createOggEncoder();
	enc.configure({ channels: 1, sampleRate: SR, vbrQuality: n.startsWith("n_") ? 1 : 2, oggSerialNo: 1234 });
	const parts = [Buffer.from(enc.encode([x]))];
	parts.push(Buffer.from(enc.finalize()));
	const o = Buffer.concat(parts);
	fs.writeFileSync(path.join(dir, n + ".ogg"), o);
	if (process.env.WAV) { const w = Buffer.alloc(44 + x.length * 2); w.write("RIFF", 0); w.writeUInt32LE(36 + x.length * 2, 4); w.write("WAVEfmt ", 8); w.writeUInt32LE(16, 16); w.writeUInt16LE(1, 20); w.writeUInt16LE(1, 22); w.writeUInt32LE(SR, 24); w.writeUInt32LE(SR * 2, 28); w.writeUInt16LE(2, 32); w.writeUInt16LE(16, 34); w.write("data", 36); w.writeUInt32LE(x.length * 2, 40); for (let i = 0; i < x.length; i++) w.writeInt16LE(Math.round(Math.max(-1, Math.min(1, x[i])) * 32767), 44 + i * 2); fs.writeFileSync(path.join(process.env.WAV, n + ".wav"), w); }
	let p = 0, bad = 0, e = 0; for (const v of x) { p = Math.max(p, Math.abs(v)); e += v * v; if (!Number.isFinite(v)) bad++; }
	sum += o.length;
	console.log(n.padEnd(12), (x.length / SR).toFixed(2) + " s", (o.length / 1024).toFixed(0) + " KB", "spitze", p.toFixed(2), "rms", Math.sqrt(e / x.length).toFixed(3), bad ? "KAPUTT " + bad : "");
}
console.log("zusammen", (sum / 1024).toFixed(0), "KB");
