package dev.jenoxx.client;

import java.util.Arrays;

/** Liest kleine verlustfreie WebP-Bilder (VP8L, RFC 9649). Java selbst kann das nicht, Modrinth liefert seine Vorschaubilder aber so. */
final class WebP {
	private static final int[] ORDER = {17, 18, 0, 1, 2, 3, 4, 5, 16, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15};
	/** Nahe Nachbarn (dx, dy), die ein Bild besonders kurz benennen darf. */
	private static final byte[] NEAR = {0, 1, 1, 0, 1, 1, -1, 1, 0, 2, 2, 0, 1, 2, -1, 2, 2, 1, -2, 1, 2, 2, -2, 2, 0, 3, 3, 0, 1, 3, -1, 3, 3, 1, -3, 1, 2, 3, -2, 3, 3, 2, -3, 2, 0, 4, 4, 0, 1, 4, -1, 4,
			4, 1, -4, 1, 3, 3, -3, 3, 2, 4, -2, 4, 4, 2, -4, 2, 0, 5, 3, 4, -3, 4, 4, 3, -4, 3, 5, 0, 1, 5, -1, 5, 5, 1, -5, 1, 2, 5, -2, 5, 5, 2, -5, 2, 4, 4, -4, 4, 3, 5, -3, 5, 5, 3, -5, 3, 0, 6, 6, 0, 1, 6,
			-1, 6, 6, 1, -6, 1, 2, 6, -2, 6, 6, 2, -6, 2, 4, 5, -4, 5, 5, 4, -5, 4, 3, 6, -3, 6, 6, 3, -6, 3, 0, 7, 7, 0, 1, 7, -1, 7, 5, 5, -5, 5, 7, 1, -7, 1, 4, 6, -4, 6, 6, 4, -6, 4, 2, 7, -2, 7, 7, 2, -7, 2,
			3, 7, -3, 7, 7, 3, -7, 3, 5, 6, -5, 6, 6, 5, -6, 5, 8, 0, 4, 7, -4, 7, 7, 4, -7, 4, 8, 1, 8, 2, 6, 6, -6, 6, 8, 3, 5, 7, -5, 7, 7, 5, -7, 5, 8, 4, 6, 7, -6, 7, 7, 6, -7, 6, 8, 5, 7, 7, -7, 7, 8, 6, 8, 7};

	record Image(int width, int height, int[] argb) {}

	private final byte[] b;
	private final int end;
	private int pos, bit;

	private WebP(byte[] b, int from, int end) {
		this.b = b;
		this.pos = from;
		this.end = end;
	}

	/** null = ein anderes Format. */
	static Image read(byte[] b, int max) {
		if (b.length < 30 || !tag(b, 0, "RIFF") || !tag(b, 8, "WEBP")) {
			return null;
		}
		for (int p = 12; p + 8 <= b.length;) {
			int size = b[p + 4] & 255 | (b[p + 5] & 255) << 8 | (b[p + 6] & 255) << 16 | (b[p + 7] & 255) << 24;
			if (size < 0 || size > b.length - p - 8) {
				return null;
			}
			if (tag(b, p, "VP8L")) {
				return new WebP(b, p + 8, p + 8 + size).image(max);
			}
			p += 8 + size + (size & 1);
		}
		return null;
	}

	private static boolean tag(byte[] b, int at, String s) {
		for (int i = 0; i < 4; i++) {
			if (b[at + i] != s.charAt(i)) {
				return false;
			}
		}
		return true;
	}

	private int bits(int n) {
		int v = 0;
		for (int i = 0; i < n; i++) {
			if (pos >= end) {
				throw new IllegalArgumentException("WebP ends too early");
			}
			v |= (b[pos] >> bit & 1) << i;
			if (++bit == 8) {
				bit = 0;
				pos++;
			}
		}
		return v;
	}

	private Image image(int max) {
		if (bits(8) != 0x2F) {
			return null;
		}
		int w = bits(14) + 1, h = bits(14) + 1;
		bits(1);
		if (bits(3) != 0 || w > max || h > max) {
			return null;
		}
		int[] kind = new int[4], size = new int[4], widths = new int[4];
		int[][] data = new int[4][];
		int n = 0, x = w;
		while (bits(1) == 1) {
			if (n == 4) {
				return null;
			}
			kind[n] = bits(2);
			widths[n] = x;
			if (kind[n] < 2) {
				size[n] = bits(3) + 2;
				data[n] = pixels(part(x, size[n]), part(h, size[n]), false);
			} else if (kind[n] == 3) {
				int colors = bits(8) + 1;
				int[] t = pixels(colors, 1, false);
				for (int i = 1; i < colors; i++) {
					t[i] = add(t[i], t[i - 1]);
				}
				data[n] = t;
				size[n] = colors <= 2 ? 3 : colors <= 4 ? 2 : colors <= 16 ? 1 : 0;
				x = part(x, size[n]);
			}
			n++;
		}
		int[] px = pixels(x, h, true);
		while (--n >= 0) {
			px = switch (kind[n]) {
				case 0 -> predict(px, widths[n], h, size[n], data[n]);
				case 1 -> color(px, widths[n], h, size[n], data[n]);
				case 2 -> green(px);
				default -> palette(px, widths[n], h, size[n], data[n]);
			};
		}
		return new Image(w, h, px);
	}

	private static int part(int v, int bits) {
		return v + (1 << bits) - 1 >> bits;
	}

	// ---------- Huffman ----------

	private static final class Code {
		final int[] count = new int[16];
		int[] symbols;
		int only = -1;

		Code(int[] len) {
			int used = 0;
			for (int i = 0; i < len.length; i++) {
				if (len[i] > 0) {
					count[len[i]]++;
					used++;
					only = i;
				}
			}
			if (used != 1) {
				only = used == 0 ? 0 : -1;
			}
			symbols = new int[used];
			int[] at = new int[17];
			for (int i = 1; i < 16; i++) {
				at[i + 1] = at[i] + count[i];
			}
			for (int i = 0; i < len.length; i++) {
				if (len[i] > 0) {
					symbols[at[len[i]]++] = i;
				}
			}
		}
	}

	private int next(Code c) {
		if (c.only >= 0) {
			return c.only;
		}
		int code = 0, first = 0, index = 0;
		for (int l = 1; l < 16; l++) {
			code |= bits(1);
			int n = c.count[l];
			if (code - n < first) {
				return c.symbols[index + code - first];
			}
			index += n;
			first = first + n << 1;
			code <<= 1;
		}
		throw new IllegalArgumentException("WebP code");
	}

	private Code code(int alphabet) {
		int[] len = new int[alphabet];
		if (bits(1) == 1) {
			int n = bits(1) + 1;
			len[bits(bits(1) == 1 ? 8 : 1)] = 1;
			if (n == 2) {
				len[bits(8)] = 1;
			}
			return new Code(len);
		}
		int[] small = new int[19];
		int n = 4 + bits(4);
		for (int i = 0; i < n; i++) {
			small[ORDER[i]] = bits(3);
		}
		Code c = new Code(small);
		int left = bits(1) == 0 ? alphabet : 2 + bits(2 + 2 * bits(3)), before = 8;
		for (int i = 0; i < alphabet && left-- > 0;) {
			int s = next(c);
			if (s < 16) {
				len[i++] = s;
				if (s > 0) {
					before = s;
				}
			} else {
				int times = s == 16 ? 3 + bits(2) : s == 17 ? 3 + bits(3) : 11 + bits(7);
				Arrays.fill(len, i, i += times, s == 16 ? before : 0);
			}
		}
		return new Code(len);
	}

	// ---------- Bildpunkte ----------

	private int far(int symbol) {
		if (symbol < 4) {
			return symbol + 1;
		}
		int extra = symbol - 2 >> 1;
		return (2 + (symbol & 1) << extra) + bits(extra) + 1;
	}

	private int[] pixels(int w, int h, boolean main) {
		int cacheBits = bits(1) == 1 ? bits(4) : 0;
		int[] cache = new int[cacheBits == 0 ? 0 : 1 << cacheBits], groups = null;
		int shift = 0, gw = 0, n = 1;
		if (main && bits(1) == 1) {
			shift = bits(3) + 2;
			gw = part(w, shift);
			groups = pixels(gw, part(h, shift), false);
			for (int i = 0; i < groups.length; i++) {
				groups[i] = groups[i] >> 8 & 0xFFFF;
				n = Math.max(n, groups[i] + 1);
			}
		}
		Code[][] codes = new Code[n][];
		for (int i = 0; i < n; i++) {
			codes[i] = new Code[] {code(280 + cache.length), code(256), code(256), code(256), code(40)};
		}
		int[] px = new int[w * h];
		for (int i = 0; i < px.length;) {
			Code[] c = codes[groups == null ? 0 : groups[(i / w >> shift) * gw + (i % w >> shift)]];
			int s = next(c[0]), from = i;
			if (s < 256) {
				int r = next(c[1]), bl = next(c[2]), a = next(c[3]);
				px[i++] = a << 24 | r << 16 | s << 8 | bl;
			} else if (s < 280) {
				int len = far(s - 256), d = far(next(c[4]));
				if (d > 120) {
					d -= 120;
				} else {
					d = Math.max(1, NEAR[d * 2 - 2] + NEAR[d * 2 - 1] * w);
				}
				if (d > i) {
					throw new IllegalArgumentException("WebP distance");
				}
				for (int k = Math.min(px.length, i + len); i < k; i++) {
					px[i] = px[i - d];
				}
			} else {
				px[i++] = cache[s - 280];
			}
			for (int k = from; k < i && cache.length > 0; k++) {
				cache[0x1E35A7BD * px[k] >>> 32 - cacheBits] = px[k];
			}
		}
		return px;
	}

	// ---------- Umrechnungen rueckgaengig machen ----------

	private static int add(int a, int b) {
		return (a & 0xFF00FF00) + (b & 0xFF00FF00) & 0xFF00FF00 | (a & 0xFF00FF) + (b & 0xFF00FF) & 0xFF00FF;
	}

	private static int half(int a, int b) {
		return (a & b) + (((a ^ b) & 0xFEFEFEFE) >>> 1);
	}

	private static int ch(int v, int s) {
		return v >>> s & 255;
	}

	private static int clamp(int v) {
		return v < 0 ? 0 : Math.min(v, 255);
	}

	private static int select(int l, int t, int tl) {
		int pl = 0, pt = 0;
		for (int s = 0; s < 32; s += 8) {
			pl += Math.abs(ch(t, s) - ch(tl, s));
			pt += Math.abs(ch(l, s) - ch(tl, s));
		}
		return pl < pt ? l : t;
	}

	private static int full(int l, int t, int tl) {
		int o = 0;
		for (int s = 0; s < 32; s += 8) {
			o |= clamp(ch(l, s) + ch(t, s) - ch(tl, s)) << s;
		}
		return o;
	}

	private static int halfway(int a, int tl) {
		int o = 0;
		for (int s = 0; s < 32; s += 8) {
			o |= clamp(ch(a, s) + (ch(a, s) - ch(tl, s)) / 2) << s;
		}
		return o;
	}

	private static int[] predict(int[] px, int w, int h, int size, int[] modes) {
		int mw = part(w, size);
		for (int y = 0, i = 0; y < h; y++) {
			for (int x = 0; x < w; x++, i++) {
				int p;
				if (i == 0) {
					p = 0xFF000000;
				} else if (y == 0) {
					p = px[i - 1];
				} else if (x == 0) {
					p = px[i - w];
				} else {
					int l = px[i - 1], t = px[i - w], tl = px[i - w - 1], tr = px[i - w + 1];
					p = switch (modes[(y >> size) * mw + (x >> size)] >> 8 & 15) {
						case 1 -> l;
						case 2 -> t;
						case 3 -> tr;
						case 4 -> tl;
						case 5 -> half(half(l, tr), t);
						case 6 -> half(l, tl);
						case 7 -> half(l, t);
						case 8 -> half(tl, t);
						case 9 -> half(t, tr);
						case 10 -> half(half(l, tl), half(t, tr));
						case 11 -> select(l, t, tl);
						case 12 -> full(l, t, tl);
						case 13 -> halfway(half(l, t), tl);
						default -> 0xFF000000;
					};
				}
				px[i] = add(px[i], p);
			}
		}
		return px;
	}

	private static int[] color(int[] px, int w, int h, int size, int[] rules) {
		int mw = part(w, size);
		for (int y = 0, i = 0; y < h; y++) {
			for (int x = 0; x < w; x++, i++) {
				int m = rules[(y >> size) * mw + (x >> size)], c = px[i];
				int g = (byte) (c >> 8), r = (c >> 16) + ((byte) m * g >> 5) & 255;
				int bl = c + ((byte) (m >> 8) * g >> 5) + ((byte) (m >> 16) * (byte) r >> 5) & 255;
				px[i] = c & 0xFF00FF00 | r << 16 | bl;
			}
		}
		return px;
	}

	private static int[] green(int[] px) {
		for (int i = 0; i < px.length; i++) {
			int g = px[i] >> 8 & 255;
			px[i] = add(px[i], g << 16 | g);
		}
		return px;
	}

	private static int[] palette(int[] px, int w, int h, int size, int[] colors) {
		int pw = part(w, size), each = 8 >> size, mask = (1 << each) - 1;
		int[] out = new int[w * h];
		for (int y = 0, i = 0; y < h; y++) {
			for (int x = 0; x < w; x++, i++) {
				int v = px[y * pw + (x >> size)] >> 8 & 255;
				v = v >> (x & (1 << size) - 1) * each & mask;
				out[i] = v < colors.length ? colors[v] : 0;
			}
		}
		return out;
	}
}
