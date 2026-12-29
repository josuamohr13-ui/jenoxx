import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/**
 * Baut die Schrift fuer die JenoXx+ Namens-Animationen: jeder Buchstabe steht darin fertig gedreht, gekippt und in mehreren
 * Groessen als Umriss. Die Nummern der Bilder muessen zu NameStyle.java passen.
 *   java tools/name-font/TurnFont.java <minecraft.jar> <Ordner assets/jenoxxclient/font>
 */
public class TurnFont {
	static final String CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ_abcdefghijklmnopqrstuvwxyz";
	static final int FIRST = 0xF0000, UNIT = 100; // 100 Einheiten = 1 Schrift-Pixel
	/** Drehung in der Flaeche (Grad): alle 15 Grad, dazu feine Schritte zum Pendeln. */
	static final int[] ROLL = {5, 10, 15, 20, 25, 30, 45, 60, 75, 90, 105, 120, 135, 150, 165, 180, 195, 210, 225, 240, 255, 270, 285, 300, 315, 330, 335, 340, 345, 350, 355};
	static final int[] SCALE = {40, 60, 80, 90, 110, 120, 130, 140, 150, 160};

	interface Map2 { double[] at(double x, double y); }

	public static void main(String[] a) throws Exception {
		BufferedImage img;
		try (ZipFile z = new ZipFile(a[0]); InputStream in = z.getInputStream(z.getEntry("assets/minecraft/textures/font/ascii.png"))) {
			img = ImageIO.read(in);
		}
		int cell = img.getWidth() / 16;
		boolean[][][] bits = new boolean[CHARS.length()][][];
		int[] width = new int[CHARS.length()];
		for (int i = 0; i < CHARS.length(); i++) {
			int c = CHARS.charAt(i);
			boolean[][] b = new boolean[8][8];
			for (int y = 0; y < 8; y++) {
				for (int x = 0; x < 8; x++) {
					if (img.getRGB(c % 16 * cell + x * cell / 8, c / 16 * cell + y * cell / 8) >>> 24 > 127) {
						b[y][x] = true;
						width[i] = Math.max(width[i], x + 1);
					}
				}
			}
			bits[i] = b;
		}
		List<Map2> frames = new ArrayList<>();
		frames.add((x, y) -> new double[]{x, y});
		for (int deg : ROLL) {
			double r = Math.toRadians(-deg); // im Uhrzeigersinn
			frames.add((x, y) -> new double[]{x * Math.cos(r) - y * Math.sin(r), x * Math.sin(r) + y * Math.cos(r)});
		}
		double eye = 16; // Abstand des Auges: je kleiner, desto mehr Tiefe
		for (int axis = 0; axis < 2; axis++) {
			for (int deg = 15; deg < 360; deg += 15) {
				double r = Math.toRadians(deg == 90 || deg == 270 ? deg + 4 : deg); // nie ganz unsichtbar
				boolean side = axis == 0;
				frames.add((x, y) -> {
					double u = side ? x : y, k = eye / (eye + u * Math.sin(r));
					return side ? new double[]{x * Math.cos(r) * k, y * k} : new double[]{x * k, y * Math.cos(r) * k};
				});
			}
		}
		for (int s : SCALE) {
			frames.add((x, y) -> new double[]{x * s / 100.0, y * s / 100.0});
		}
		Path dir = Path.of(a[1]);
		Files.write(dir.resolve("name_turn.ttf"), font("JenoXx Name Turn", bits, width, frames));
		Files.write(dir.resolve("name_fine.ttf"), font("JenoXx Name Fine", bits, width, frames.subList(0, 1)));
		for (int q = -16; q <= 16; q++) { // gerade Buchstaben in Viertel-Pixeln verschoben
			json(dir, "name_fine_" + (q + 16), "name_fine", q / 4.0, 4);
		}
		for (int h = -2; h <= 2; h++) { // gedrehte in ganzen Pixeln
			json(dir, "name_turn_" + (h + 2), "name_turn", h, 6);
		}
		System.out.println(frames.size() + " Bilder, " + frames.size() * CHARS.length() + " Zeichen");
	}

	static void json(Path dir, String name, String file, double up, int over) throws IOException {
		Files.writeString(dir.resolve(name + ".json"), "{\n \"providers\": [\n  {\n   \"type\": \"ttf\",\n   \"file\": \"jenoxxclient:" + file + ".ttf\",\n   \"shift\": [0.0, " + -up
				+ "],\n   \"size\": 8.0,\n   \"oversample\": " + over + ".0\n  }\n ]\n}\n");
	}

	/** Umrisse der Pixel-Form: Ecken im Uhrzeigersinn, Loecher andersherum. */
	static List<int[][]> trace(boolean[][] b) {
		Map<Long, List<int[]>> next = new LinkedHashMap<>();
		for (int y = 0; y < 8; y++) {
			for (int x = 0; x < 8; x++) {
				if (!on(b, x, y)) continue;
				if (!on(b, x, y - 1)) edge(next, x, y, x + 1, y);
				if (!on(b, x + 1, y)) edge(next, x + 1, y, x + 1, y + 1);
				if (!on(b, x, y + 1)) edge(next, x + 1, y + 1, x, y + 1);
				if (!on(b, x - 1, y)) edge(next, x, y + 1, x, y);
			}
		}
		List<int[][]> out = new ArrayList<>();
		while (!next.isEmpty()) {
			long start = next.keySet().iterator().next(), at = start;
			List<int[]> pts = new ArrayList<>();
			int dx = 0, dy = 0;
			do {
				List<int[]> l = next.get(at);
				int pick = 0;
				for (int i = 0; i < l.size(); i++) { // an Ecken, die sich beruehren, rechts abbiegen: die Formen bleiben getrennt
					int[] e = l.get(i);
					if (dx * (e[3] - e[1]) - dy * (e[2] - e[0]) > 0) pick = i;
				}
				int[] e = l.remove(pick);
				if (l.isEmpty()) next.remove(at);
				int nx = e[2] - e[0], ny = e[3] - e[1];
				if (nx != dx || ny != dy) pts.add(new int[]{e[0], e[1]});
				dx = nx;
				dy = ny;
				at = key(e[2], e[3]);
			} while (at != start);
			out.add(pts.toArray(new int[0][]));
		}
		return out;
	}

	static boolean on(boolean[][] b, int x, int y) { return x >= 0 && y >= 0 && x < 8 && y < 8 && b[y][x]; }
	static long key(int x, int y) { return x * 100L + y; }
	static void edge(Map<Long, List<int[]>> m, int x0, int y0, int x1, int y1) { m.computeIfAbsent(key(x0, y0), k -> new ArrayList<>()).add(new int[]{x0, y0, x1, y1}); }

	static byte[] font(String name, boolean[][][] bits, int[] width, List<Map2> frames) throws IOException {
		int n = CHARS.length(), glyphs = 1 + n * frames.size();
		ByteArrayOutputStream glyf = new ByteArrayOutputStream(), locaB = new ByteArrayOutputStream(), hmtxB = new ByteArrayOutputStream();
		DataOutputStream loca = new DataOutputStream(locaB), hmtx = new DataOutputStream(hmtxB);
		loca.writeInt(0);
		loca.writeInt(0);
		hmtx.writeShort(6 * UNIT);
		hmtx.writeShort(0);
		int minX = 0, minY = 0, maxX = 0, maxY = 0, maxP = 0, maxC = 0;
		for (Map2 f : frames) {
			for (int i = 0; i < n; i++) {
				List<int[][]> shape = trace(bits[i]);
				double cx = width[i] / 2.0, cy = CHARS.charAt(i) == '_' ? 7.5 : 3.5; // um die eigene Mitte
				List<Integer> xs = new ArrayList<>(), ys = new ArrayList<>(), ends = new ArrayList<>();
				for (int[][] c : shape) {
					for (int[] p : c) {
						double[] q = f.at(p[0] - cx, cy - p[1]); // y nach oben
						xs.add((int) Math.round((q[0] + cx) * UNIT));
						ys.add((int) Math.round((q[1] + 7 - cy) * UNIT)); // Grundlinie 7 Pixel unter der Oberkante
					}
					ends.add(xs.size() - 1);
				}
				int x0 = Collections.min(xs), x1 = Collections.max(xs), y0 = Collections.min(ys), y1 = Collections.max(ys);
				minX = Math.min(minX, x0); maxX = Math.max(maxX, x1); minY = Math.min(minY, y0); maxY = Math.max(maxY, y1);
				maxP = Math.max(maxP, xs.size()); maxC = Math.max(maxC, ends.size());
				DataOutputStream o = new DataOutputStream(glyf);
				o.writeShort(ends.size());
				for (int v : new int[]{x0, y0, x1, y1}) o.writeShort(v);
				for (int e : ends) o.writeShort(e);
				o.writeShort(0);
				ByteArrayOutputStream fl = new ByteArrayOutputStream(), xb = new ByteArrayOutputStream(), yb = new ByteArrayOutputStream();
				int px = 0, py = 0;
				for (int p = 0; p < xs.size(); p++) {
					int dx = xs.get(p) - px, dy = ys.get(p) - py;
					fl.write(1 | delta(xb, dx, 2, 16) | delta(yb, dy, 4, 32));
					px = xs.get(p);
					py = ys.get(p);
				}
				fl.writeTo(o);
				xb.writeTo(o);
				yb.writeTo(o);
				while (glyf.size() % 4 != 0) glyf.write(0);
				loca.writeInt(glyf.size());
				hmtx.writeShort((width[i] + 1) * UNIT); // Abstand bleibt immer gleich, der Name wackelt nicht
				hmtx.writeShort(x0);
			}
		}
		TreeMap<String, byte[]> t = new TreeMap<>();
		t.put("glyf", glyf.toByteArray());
		t.put("loca", locaB.toByteArray());
		t.put("hmtx", hmtxB.toByteArray());
		int fMinX = minX, fMinY = minY, fMaxX = maxX, fMaxY = maxY, fP = maxP, fC = maxC;
		t.put("head", table(o -> {
			o.writeInt(0x10000); o.writeInt(0x10000); o.writeInt(0); o.writeInt(0x5F0F3CF5);
			o.writeShort(0b11); o.writeShort(8 * UNIT); o.writeLong(3_600_000_000L); o.writeLong(3_600_000_000L);
			o.writeShort(fMinX); o.writeShort(fMinY); o.writeShort(fMaxX); o.writeShort(fMaxY);
			o.writeShort(0); o.writeShort(8); o.writeShort(2); o.writeShort(1); o.writeShort(0);
		}));
		t.put("hhea", table(o -> {
			o.writeInt(0x10000); o.writeShort(7 * UNIT); o.writeShort(-UNIT); o.writeShort(0); o.writeShort(7 * UNIT);
			o.writeShort(fMinX); o.writeShort(0); o.writeShort(fMaxX); o.writeShort(1);
			for (int i = 0; i < 7; i++) o.writeShort(0);
			o.writeShort(glyphs);
		}));
		t.put("maxp", table(o -> {
			o.writeInt(0x10000); o.writeShort(glyphs); o.writeShort(fP); o.writeShort(fC);
			o.writeShort(0); o.writeShort(0); o.writeShort(1);
			for (int i = 0; i < 8; i++) o.writeShort(0);
		}));
		t.put("cmap", table(o -> {
			o.writeShort(0); o.writeShort(1); o.writeShort(3); o.writeShort(10); o.writeInt(12);
			o.writeShort(12); o.writeShort(0); o.writeInt(16 + 12 * frames.size()); o.writeInt(0); o.writeInt(frames.size());
			for (int f = 0; f < frames.size(); f++) {
				o.writeInt(FIRST + f * 64); o.writeInt(FIRST + f * 64 + n - 1); o.writeInt(1 + f * n);
			}
		}));
		t.put("post", table(o -> { o.writeInt(0x30000); for (int i = 0; i < 7; i++) o.writeInt(0); }));
		t.put("OS/2", table(o -> {
			o.writeShort(3); o.writeShort(6 * UNIT); o.writeShort(400); o.writeShort(5); o.writeShort(0);
			for (int i = 0; i < 10; i++) o.writeShort(UNIT);
			o.writeShort(0); o.write(new byte[10]); o.writeLong(0); o.writeLong(0); o.writeBytes("JXCL");
			o.writeShort(64); o.writeShort(0xFFFF); o.writeShort(0xFFFF); o.writeShort(7 * UNIT); o.writeShort(-UNIT); o.writeShort(0);
			o.writeShort(7 * UNIT); o.writeShort(UNIT); o.writeLong(0); o.writeShort(5 * UNIT); o.writeShort(7 * UNIT);
			o.writeShort(0); o.writeShort(32); o.writeShort(1);
		}));
		byte[][] names = {name.getBytes(StandardCharsets.UTF_16BE), "Regular".getBytes(StandardCharsets.UTF_16BE), name.getBytes(StandardCharsets.UTF_16BE), name.replace(" ", "").getBytes(StandardCharsets.UTF_16BE)};
		int[] ids = {1, 2, 4, 6};
		t.put("name", table(o -> {
			o.writeShort(0); o.writeShort(4); o.writeShort(6 + 12 * 4);
			int at = 0;
			for (int i = 0; i < 4; i++) {
				o.writeShort(3); o.writeShort(1); o.writeShort(0x409); o.writeShort(ids[i]); o.writeShort(names[i].length); o.writeShort(at);
				at += names[i].length;
			}
			for (byte[] b : names) o.write(b);
		}));
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		DataOutputStream o = new DataOutputStream(out);
		int k = t.size(), p2 = Integer.highestOneBit(k);
		o.writeInt(0x10000); o.writeShort(k); o.writeShort(p2 * 16); o.writeShort(31 - Integer.numberOfLeadingZeros(p2)); o.writeShort(k * 16 - p2 * 16);
		int at = 12 + 16 * k, headAt = 0;
		for (var e : t.entrySet()) {
			byte[] b = e.getValue();
			if (e.getKey().equals("head")) headAt = at;
			o.writeBytes(e.getKey()); o.writeInt(sum(b)); o.writeInt(at); o.writeInt(b.length);
			at += (b.length + 3) / 4 * 4;
		}
		for (byte[] b : t.values()) {
			o.write(b);
			while (out.size() % 4 != 0) o.write(0);
		}
		byte[] r = out.toByteArray();
		int adj = 0xB1B0AFBA - sum(r);
		for (int i = 0; i < 4; i++) r[headAt + 8 + i] = (byte) (adj >>> (24 - 8 * i));
		return r;
	}

	static int delta(ByteArrayOutputStream o, int d, int small, int same) {
		if (d == 0) return same;
		if (Math.abs(d) < 256) {
			o.write(Math.abs(d));
			return small | (d > 0 ? same : 0);
		}
		o.write(d >> 8);
		o.write(d);
		return 0;
	}

	interface W { void write(DataOutputStream o) throws IOException; }

	static byte[] table(W w) throws IOException {
		ByteArrayOutputStream b = new ByteArrayOutputStream();
		w.write(new DataOutputStream(b));
		return b.toByteArray();
	}

	static int sum(byte[] b) {
		int s = 0;
		for (int i = 0; i < b.length; i++) s += (b[i] & 255) << (24 - 8 * (i % 4));
		return s;
	}
}
