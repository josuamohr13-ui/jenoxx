// Malt textures/cosmetics/pixels.png: fuer jede Groesse 1..24 x 1..24 Pixel ein Stueck Oberflaeche (Grautoene, die Farbe kommt vom Teil).
// Links mit hellen und dunklen Kanten, rechts nur die Maserung. Aufruf: node tools/cosmetics/pixels.mjs <ziel.png>
import { deflateSync, crc32 } from 'node:zlib';
import { writeFileSync } from 'node:fs';
const T = 24, W = 608, H = 304, px = new Uint8Array(W * H).fill(255);
const rnd = (x, y, s) => { let h = (x * 374761393 + y * 668265263 + s * 1274126177) | 0; h = Math.imul(h ^ (h >>> 13), 1274126177); return ((h ^ (h >>> 16)) >>> 0) / 4294967296; };
for (let w = 1; w <= T; w++) for (let h = 1; h <= T; h++) for (let kind = 0; kind < 2; kind++) {
	const x0 = w * (w - 1) / 2 + kind * W / 2, y0 = h * (h - 1) / 2;
	for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
		const n = rnd(x, y, w * 31 + h + kind * 977);
		let v = 0.915 + (n - 0.5) * 0.05;
		if (n > 0.93) v += 0.035;
		if (kind === 0 && w > 2 && h > 2) {
			const f = (y + 0.5) / h;
			if (h > 4) { // nach unten dunkler, der Uebergang gestrichelt
				if (f > 0.84) v -= 0.09; else if (f > 0.66 && (x + y) % 2 === 0) v -= 0.07; else if (f < 0.3 && (x + y) % 3 === 0) v += 0.035;
			}
			if (x === w - 1) v -= 0.09;
			if (x === 0) v += 0.03;
			if (y === h - 1) v -= 0.12;
			if (y === 0) v = 1 - (x === 0 || x === w - 1 ? 0.05 : 0);
		}
		px[(y0 + y) * W + x0 + x] = Math.round(Math.max(0, Math.min(1, v)) * 255);
	}
}
const raw = Buffer.alloc((W * 4 + 1) * H);
for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) { const o = y * (W * 4 + 1) + 1 + x * 4, v = px[y * W + x]; raw[o] = raw[o + 1] = raw[o + 2] = v; raw[o + 3] = 255; }
const chunk = (t, d) => { const b = Buffer.concat([Buffer.from(t), d]), l = Buffer.alloc(4), c = Buffer.alloc(4); l.writeUInt32BE(d.length); c.writeUInt32BE(crc32(b) >>> 0); return Buffer.concat([l, b, c]); };
const head = Buffer.alloc(13); head.writeUInt32BE(W, 0); head.writeUInt32BE(H, 4); head[8] = 8; head[9] = 6;
writeFileSync(process.argv[2], Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]));
