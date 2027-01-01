// Malt textures/cosmetics/pixels.png: fuer jede Groesse 1..24 x 1..24 Pixel ein Stueck Oberflaeche (Grautoene, die Farbe kommt vom Teil).
// Links mit hellen und dunklen Kanten, rechts nur die Maserung. Aufruf: node tools/cosmetics/pixels.mjs <ziel.png>
import { deflateSync, crc32 } from 'node:zlib';
import { writeFileSync } from 'node:fs';
const T = 24, W = 608, H = 304, px = new Uint8Array(W * H * 3).fill(255);
// Stufe 0 = Grundton (0.86), dunkler wird leicht blaeulich, heller leicht warm
const set = (i, l) => { const v = 0.86 + l * 0.07, c = l < 0 ? [0, -0.004 * -l * 2, 0.022 * -l] : [0.006 * l, 0.003 * l, -0.008 * l]; for (let k = 0; k < 3; k++) px[i * 3 + k] = Math.round(Math.max(0, Math.min(1, v + c[k])) * 255); };
const rnd = (x, y, s) => { let h = (x * 374761393 + y * 668265263 + s * 1274126177) | 0; h = Math.imul(h ^ (h >>> 13), 1274126177); return ((h ^ (h >>> 16)) >>> 0) / 4294967296; };
for (let w = 1; w <= T; w++) for (let h = 1; h <= T; h++) for (let kind = 0; kind < 2; kind++) {
	const x0 = w * (w - 1) / 2 + kind * W / 2, y0 = h * (h - 1) / 2;
	for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
		const n = rnd(x, y, w * 31 + h + kind * 977);
		let l = n > 0.9 ? 1 : n > 0.72 ? 0.5 : n < 0.12 ? -1 : n < 0.3 ? -0.5 : 0; // Koernung in klaren Stufen
		if (kind === 0 && w > 2 && h > 2) {
			const f = (y + 0.5) / h;
			if (h > 4) { // nach unten dunkler, der Uebergang gestrichelt
				if (f > 0.8) l -= 1; else if (f > 0.58 && (x + y) % 2 === 0) l -= 1; else if (f < 0.34 && (x + y) % 2 === 0) l += 0.5;
			}
			if (x === w - 1) l -= 0.8;
			if (x === 0) l += 0.4;
			if (y === h - 1) l -= 1.2;
			if (y === 0) l = 2 - (x === w - 1 ? 1 : 0);
		}
		set((y0 + y) * W + x0 + x, l);
	}
}
for (let k = 0; k < 64; k++) { const n = rnd(k, 7, 5); set(k * W + 301, n > 0.85 ? 1 : n > 0.65 ? 0.5 : n < 0.15 ? -1 : n < 0.35 ? -0.5 : 0); } // einzelne Pixel
const raw = Buffer.alloc((W * 4 + 1) * H);
for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) { const o = y * (W * 4 + 1) + 1 + x * 4, i = (y * W + x) * 3; raw[o] = px[i]; raw[o + 1] = px[i + 1]; raw[o + 2] = px[i + 2]; raw[o + 3] = 255; }
const chunk = (t, d) => { const b = Buffer.concat([Buffer.from(t), d]), l = Buffer.alloc(4), c = Buffer.alloc(4); l.writeUInt32BE(d.length); c.writeUInt32BE(crc32(b) >>> 0); return Buffer.concat([l, b, c]); };
const head = Buffer.alloc(13); head.writeUInt32BE(W, 0); head.writeUInt32BE(H, 4); head[8] = 8; head[9] = 6;
writeFileSync(process.argv[2], Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]));
