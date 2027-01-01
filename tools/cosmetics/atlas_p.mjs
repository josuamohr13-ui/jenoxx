// Malt textures/cosmetics/atlas_p.png: die kleinen Bilder (Funken, Herzen, Flocken ...) fuer den Pixel-Stil, 13 x 13 Pixel je Bild.
// Aufteilung wie atlas.png (4 x 4 Felder, Reihenfolge wie in Art.java, Mitte = weiss). Aufruf: node tools/cosmetics/atlas_p.mjs <ziel.png>
import { deflateSync, crc32 } from 'node:zlib';
import { writeFileSync } from 'node:fs';
// # = weiss, + = etwas dunkler, o = Schatten, - = halb durchsichtig, . = leer
const mirror = (s) => s + [...s.slice(0, 6)].reverse().join('');
const both = (rows) => { const r = rows.map(mirror); return [...r, ...r.slice(0, 6).reverse()]; };
const ART = [
	both(['.......', '.......', '.....--', '....-++', '...-+##', '..-+###', '..-+###']), // Lichtpunkt
	['.............', '..##+...+##..', '.#####.#####.', '.###########.', '.###########.', '.##########o.', '.+#########o.', '..+#######o..', '...+#####o...', '....+###o....', '.....+#o.....', '......o......', '.............'], // Herz
	['.............', '......##.....', '....####+....', '...######+...', '..#######+...', '..#######o...', '..######+o...', '...#####+o...', '...####+o....', '....###+o....', '.....#+o.....', '......o......', '.............'], // Bluetenblatt
	both(['......#', '..#..##', '.##...#', '...#..#', '....#.#', '.#...##', '######.'.replace('.', '#')]), // Flocke
	both(['......#', '......#', '......#', '.....-#', '....-+#', '...-+##', '#######']), // Funke
	['.............', '.##.......##.', '####+...+####', '#####+.+#####', '+#####o#####+', '.+####o####+.', '..+###o###+..', '..####o####..', '.####+o+####.', '.###+.o.+###.', '..#+.....+#..', '.............', '.............'], // Schmetterling
	['.............', '....-###-....', '..-#-----#-..', '..#-------#..', '.#--##-----#.', '.#-##------#.', '.#-#-------#.', '.#---------#.', '.#--------##.', '..#------##..', '..-#----##-..', '....-###-....', '.............'], // Blase
	['.............', '.....---.....', '...-------...', '..---++----..', '.---++++----.', '.--+++++++--.', '.--++++++++-.', '.---+++++++-.', '..---++++---.', '...--------..', '....-----....', '.............', '.............'], // Rauch
	['......#......', '.....##......', '.....###.....', '....####.#...', '...#####.#...', '...########..', '..####+####..', '..###+++###..', '.###+++++###.', '.###++o++###.', '..##++o++##..', '...##+++##...', '.............'], // Flamme
	['......#......', '......#......', '.....###.....', '.....###.....', '#####+++#####', '.###+++++###.', '..##+++++##..', '...#+++++#...', '...#######...', '..####.####..', '..##.....##..', '.............', '.............'], // Stern
];
const N = 128, px = Buffer.alloc(N * N * 4);
const put = (x, y, v, a) => { const o = (y * N + x) * 4; px[o] = px[o + 1] = px[o + 2] = v; px[o + 3] = a; };
ART.forEach((rows, k) => rows.forEach((r, y) => [...r].forEach((c, x) => {
	const [v, a] = { '#': [255, 255], '+': [222, 255], o: [176, 255], '-': [255, 110] }[c] || [255, 0];
	for (let i = 0; i < 4; i++) put(k % 4 * 32 + 3 + x * 2 + (i & 1), (k >> 2) * 32 + 3 + y * 2 + (i >> 1), v, a);
})));
for (let y = -2; y < 2; y++) for (let x = -2; x < 2; x++) put(64 + x, 64 + y, 255, 255);
const raw = Buffer.alloc((N * 4 + 1) * N);
for (let y = 0; y < N; y++) px.copy(raw, y * (N * 4 + 1) + 1, y * N * 4, (y + 1) * N * 4);
const chunk = (t, d) => { const b = Buffer.concat([Buffer.from(t), d]), l = Buffer.alloc(4), c = Buffer.alloc(4); l.writeUInt32BE(d.length); c.writeUInt32BE(crc32(b) >>> 0); return Buffer.concat([l, b, c]); };
const head = Buffer.alloc(13); head.writeUInt32BE(N, 0); head.writeUInt32BE(N, 4); head[8] = 8; head[9] = 6;
writeFileSync(process.argv[2], Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]));
