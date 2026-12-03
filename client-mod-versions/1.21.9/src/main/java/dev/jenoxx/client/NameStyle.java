package dev.jenoxx.client;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

/**
 * JenoXx+ Namens-Stil: eigene Namensfarbe oder Verlauf (auch laufend) und bis zu vier Effekte.
 * Jeder Buchstabe bekommt eigene Farbe und (ueber verschobene Schriften) eine eigene Hoehe.
 * Funktioniert im Namensschild, in der Tab-Liste und in Menues, weil nur ein normales Component gebaut wird.
 * Ausserdem der Stern vor dem Namen: weiss, eine Farbe, Verlauf (laeuft von links unten nach rechts oben) oder Regenbogen.
 */
public final class NameStyle {
	/** Verschobene Schriften: Index 0 = 4 Pixel tiefer ... 6 = 2 Pixel hoeher (hoeher geht bei Bitmap-Schriften nicht). */
	private static final ResourceLocation[] SHIFT = {
			ResourceLocation.fromNamespaceAndPath("jenoxxclient", "shift_d4"),
			ResourceLocation.fromNamespaceAndPath("jenoxxclient", "shift_d3"),
			ResourceLocation.fromNamespaceAndPath("jenoxxclient", "shift_d2"),
			ResourceLocation.fromNamespaceAndPath("jenoxxclient", "shift_d1"),
			ResourceLocation.fromNamespaceAndPath("jenoxxclient", "shift_0"),
			ResourceLocation.fromNamespaceAndPath("jenoxxclient", "shift_u1"),
			ResourceLocation.fromNamespaceAndPath("jenoxxclient", "shift_u2")};

	/** Streifen des Sterns (links unten -> rechts oben) und das Zeichen, das um eine Sternbreite zurueckspringt. */
	private static final int BANDS = 8;
	private static final char BAND0 = '';
	private static final String BACK = "";

	private NameStyle() {}

	private static float time() {
		return (System.currentTimeMillis() % 1_000_000L) / 50f; // Ticks
	}

	/** Weicher Hopser 0..1..0 (Parabel) fuer p in 0..1, sonst 0. */
	private static float arc(float p) {
		return p <= 0 || p >= 1 ? 0 : 4 * p * (1 - p);
	}

	public static MutableComponent build(String name, Plus.Style st) {
		return build(name, st, time());
	}

	public static MutableComponent build(String name, Plus.Style st, float t) {
		MutableComponent out = Component.empty();
		java.util.List<String> fx = st.fx();
		int n = name.length();
		boolean bold = fx.contains("outline") || fx.contains("glow");
		boolean italic = fx.contains("slant");
		// Typewriter: Buchstaben erscheinen nacheinander, dann kurz Pause
		int typed = n + 6;
		if (fx.contains("typewriter")) {
			typed = (int) (t / 3) % (n + 8);
		}
		// Neon: ab und zu flackert der ganze Name kurz
		boolean neonOff = fx.contains("neon") && rnd((int) (t / 2)) > 0.93f;
		// Glitch: kurze Stoerungen, in denen einzelne Buchstaben springen und sich verfaerben
		boolean glitchNow = fx.contains("glitch") && rnd((int) (t / 3) * 7 + 3) > 0.7f;
		for (int i = 0; i < n; i++) {
			int color = base(st, i, n, t);
			int y = 0;
			for (String f : fx) {
				switch (f) {
					// ---- Farbe ----
					case "gradient" -> color = mix(0xFFFFFF, 0x5C9DFF, n <= 1 ? 0 : i / (float) (n - 1));
					case "rainbow" -> color = hsv(i * 0.07f - t * 0.02f, 0.7f, 1f);
					case "aurora" -> color = stops(wave(i * 0.32f - t * 0.06f), 0x3DFFB0, 0x4D9DFF, 0xB45CFF);
					case "ocean" -> color = stops(wave(i * 0.45f - t * 0.12f), 0x1E5BFF, 0x2FB8FF, 0x7DF9FF);
					case "sunset" -> color = stops(wave(i * 0.3f - t * 0.05f), 0xFF4F7B, 0xFF8A4C, 0xFFD36E);
					case "frost" -> {
						color = mix(0xA8E4FF, 0xFFFFFF, wave(i * 0.8f + t * 0.07f));
						if (rnd(i * 13 + (int) (t / 4)) > 0.9f) {
							color = 0xFFFFFF;
						}
					}
					case "toxic" -> color = mix(0x39D353, 0xC6FF3D, wave(i * 1.1f - t * 0.2f));
					case "candy" -> color = ((i + (int) (t / 6)) % 2 == 0) ? 0xFF7EC8 : 0xFFFFFF;
					case "gold" -> {
						float s = (float) Math.sin(i * 0.5f - t * 0.18f);
						color = mix(0xD4A017, 0xFFF1B0, s > 0.55f ? (s - 0.55f) * 2.2f : 0.1f);
					}
					case "metallic" -> {
						float s = (float) Math.sin(i * 0.6f - t * 0.25f);
						color = mix(0x9AA3AF, 0xFFFFFF, s > 0.6f ? (s - 0.6f) * 2.5f : 0.15f);
					}
					case "fire" -> {
						float h = 0.5f + 0.5f * (float) Math.sin(t * 0.5f + i * 1.7f) * (float) Math.cos(t * 0.31f + i);
						color = mix(0xFF3A1A, 0xFFE070, h);
					}
					case "chromatic" -> color = ((i + (int) (t / 4)) % 2 == 0) ? 0x5CF0FF : 0xFF5CE0;
					default -> { }
				}
			}
			for (String f : fx) {
				switch (f) {
					// ---- Licht ----
					case "blink" -> {
						if (((int) (t / 8)) % 2 == 1) {
							color = mix(color, 0x30343C, 0.8f);
						}
					}
					case "pulse" -> color = mix(color, 0x40444C, 0.5f - 0.5f * (float) Math.sin(t * 0.2f));
					case "heartbeat" -> {
						float p = (t % 24) / 24f; // zwei kurze Schlaege, dann Ruhe
						float beat = Math.max(bump(p, 0.06f), 0.7f * bump(p, 0.24f));
						color = mix(mix(color, 0x3A2030, 0.45f), mix(color, 0xFFFFFF, 0.35f), beat);
					}
					case "glow" -> color = mix(color, 0xE8F6FF, 0.35f + 0.25f * (float) Math.sin(t * 0.15f));
					case "sparkle" -> {
						if (rnd(i * 977 + (int) (t / 3)) > 0.86f) {
							color = 0xFFFFFF;
						}
					}
					case "shimmer" -> {
						float pos = (t * 0.35f) % (n + 6) - 3;
						float d = Math.abs(i - pos);
						if (d < 2) {
							color = mix(color, 0xFFFFFF, (2 - d) / 2f * 0.85f);
						}
					}
					case "neon" -> color = neonOff ? mix(color, 0x202228, 0.75f) : mix(color, 0xFFFFFF, 0.12f);
					case "typewriter" -> {
						if (i >= typed) {
							color = mix(color, 0x202228, 0.85f);
						}
					}
					// ---- Bewegung ----
					case "wave" -> y += Math.round(2.2f * (float) Math.sin(t * 0.24f - i * 0.42f));
					case "hop" -> {
						// ein Buchstabe nach dem anderen springt schnell hoch und wieder runter, dann kurze Pause
						float cyc = (t * 0.9f) % (n * 1.6f + 10);
						y += Math.round(2.4f * arc((cyc - i * 1.6f) / 3.2f));
					}
					case "ripple" -> {
						// Welle laeuft von der Mitte nach aussen
						float d = Math.abs(i - (n - 1) / 2f);
						y += Math.round(2.2f * (float) Math.sin(t * 0.32f - d * 0.9f));
					}
					case "float" -> y += Math.round(1.5f * (float) Math.sin(t * 0.12f));
					case "drop" -> {
						// Buchstaben fallen nacheinander nach unten und federn zurueck
						float cyc = (t * 0.8f) % (n * 1.4f + 14);
						float p = (cyc - i * 1.4f) / 6f;
						if (p > 0 && p < 1) {
							y -= Math.round(4f * (p < 0.35f ? p / 0.35f : (float) Math.cos((p - 0.35f) / 0.65f * Math.PI / 2)));
						}
					}
					case "zigzag" -> y += (i % 2 == 0 ? 1 : -1) * Math.round(2f * (float) Math.sin(t * 0.2f));
					case "bounce" -> y += Math.round(1.8f * Math.abs((float) Math.sin(t * 0.22f - i * 0.45f)));
					case "jump" -> {
						int at = (int) (t / 2.5f) % (n + 5);
						if (at == i) {
							y += 2;
						} else if (Math.abs(at - i) == 1) {
							y += 1;
						}
					}
					case "shake" -> y += (int) ((rnd(i * 31 + (int) t) * 3) - 1);
					case "wobble" -> y += (i % 2 == 0 ? 1 : -1) * Math.round((float) Math.sin(t * 0.18f));
					case "spin" -> y += Math.round(2f * (float) Math.sin(t * 0.45f - i * 1.05f));
					case "glitch" -> {
						if (glitchNow && rnd(i * 53 + (int) (t / 3)) > 0.6f) {
							y += rnd(i * 7 + (int) t) > 0.5f ? 1 : -1;
							color = rnd(i * 11 + (int) t) > 0.5f ? 0x5CF0FF : 0xFF3D7F;
						}
					}
					default -> { }
				}
			}
			y = Math.max(-4, Math.min(2, y));
			final int c = color;
			final ResourceLocation font = SHIFT[y + 4];
			final boolean b = bold;
			final boolean it = italic;
			out.append(Component.literal(String.valueOf(name.charAt(i))).withStyle(s0 -> {
				Style s = s0.withColor(c).withBold(b).withItalic(it);
				return s.withFont(new net.minecraft.network.chat.FontDescription.Resource(font));
			}));
		}
		return out;
	}

	/** Grundfarbe eines Buchstabens: weiss, eigene Farbe oder eigener Verlauf (laeuft auf Wunsch durch den Namen). */
	private static int base(Plus.Style st, int i, int n, float t) {
		return switch (st.nc()) {
			case 1 -> st.n1() & 0xFFFFFF;
			case 2 -> {
				float f = n <= 1 ? 0 : i / (float) (n - 1);
				if (st.na()) {
					f = wave(f * 3.14159f - t * 0.12f);
				}
				yield mix(st.n1(), st.n2(), f);
			}
			default -> 0xFFFFFF;
		};
	}

	// ---------- Stern ----------

	/** Der Stern vor dem Namen: Component mit der Icon-Schrift. */
	public static MutableComponent icon(Plus.Style st, boolean plus) {
		return icon(st, plus, time());
	}

	public static MutableComponent icon(Plus.Style st, boolean plus, float t) {
		if (st == null || st.im() == 0) {
			return Component.literal(plus ? "" : "").withStyle(s -> s.withFont(new net.minecraft.network.chat.FontDescription.Resource(NameIcon.ICON_FONT)));
		}
		if (st.im() == 1) {
			int c = st.i1() & 0xFFFFFF;
			return Component.literal("").withStyle(s -> s.withFont(new net.minecraft.network.chat.FontDescription.Resource(NameIcon.ICON_FONT)).withColor(c));
		}
		// Verlauf/Regenbogen: acht Streifen uebereinander (nach jedem Streifen zurueckspringen)
		MutableComponent out = Component.empty();
		for (int k = 0; k < BANDS; k++) {
			float f = k / (float) (BANDS - 1);
			int c;
			if (st.im() == 3) {
				c = hsv(f * 0.45f - t * 0.015f, 0.75f, 1f);
			} else if (st.ia()) {
				// die beiden Farben wandern laufend von links unten nach rechts oben
				c = mix(st.i1(), st.i2(), wave(f * 3.14159f - t * 0.12f));
			} else {
				c = mix(st.i1(), st.i2(), f);
			}
			final int col = c;
			String glyph = String.valueOf((char) (BAND0 + k)) + (k < BANDS - 1 ? BACK : "");
			out.append(Component.literal(glyph).withStyle(s -> s.withFont(new net.minecraft.network.chat.FontDescription.Resource(NameIcon.ICON_FONT)).withColor(col)));
		}
		return out;
	}

	// ---------- Helfer ----------

	/** 0..1..0 weich (Cosinus), fuer Farben, die hin und her laufen. */
	private static float wave(float x) {
		return 0.5f - 0.5f * (float) Math.cos(x);
	}

	/** Kurzer Ausschlag um p0 (fuer den Herzschlag). */
	private static float bump(float p, float p0) {
		float d = Math.abs(p - p0) / 0.07f;
		return d >= 1 ? 0 : 1 - d * d;
	}

	/** Drei Farbstopps (0 -> a, 0.5 -> b, 1 -> c). */
	private static int stops(float f, int a, int b, int c) {
		return f < 0.5f ? mix(a, b, f * 2) : mix(b, c, (f - 0.5f) * 2);
	}

	private static float rnd(int i) {
		int x = i * 374761393 + 668265263;
		x = (x ^ (x >>> 13)) * 1274126177;
		return ((x ^ (x >>> 16)) & 0xFFFF) / 65535f;
	}

	static int mix(int a, int b, float f) {
		f = Math.max(0, Math.min(1, f));
		int r = (int) (((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * f);
		int g = (int) (((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * f);
		int bl = (int) ((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * f);
		return (r << 16) | (g << 8) | bl;
	}

	static int hsv(float h, float s, float v) {
		return Cosmetics.hsv(h, s, v, 0xFF) & 0xFFFFFF;
	}

	/**
	 * Ersetzt im Namensschild den Spielernamen durch die gestylte Fassung (Praefixe/Farben vom Server bleiben).
	 * name = Spielername, wie er im Text steht.
	 */
	public static Component applyTo(Component tag, String name, Plus.Style st) {
		return applyTo(tag, name, st, false);
	}

	/** Kraeftigere Farbe fuer flache Anzeigen ohne Leucht-Effekt (Tab-Liste): Saettigung hoch, Weiss bleibt Weiss. */
	static int vivid(int rgb) {
		float[] hsb = java.awt.Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, null);
		if (hsb[1] < 0.06f) {
			return rgb;
		}
		float s = Math.min(1f, hsb[1] * 1.45f + 0.25f);
		float b = Math.max(hsb[2], 0.97f);
		return java.awt.Color.HSBtoRGB(hsb[0], s, b) & 0xFFFFFF;
	}

	private static MutableComponent vividAll(MutableComponent c) {
		MutableComponent out = Component.empty();
		c.visit((style, text) -> {
			net.minecraft.network.chat.TextColor tc = style.getColor();
			out.append(Component.literal(text).withStyle(tc == null ? style : style.withColor(vivid(tc.getValue()))));
			return java.util.Optional.empty();
		}, Style.EMPTY);
		return out;
	}

	public static Component applyTo(Component tag, String name, Plus.Style st, boolean vivid) {
		if (st.fx().isEmpty() && st.nc() == 0) {
			return tag;
		}
		MutableComponent out = Component.empty();
		boolean[] done = {false};
		tag.visit((style, text) -> {
			int at = done[0] ? -1 : text.indexOf(name);
			if (at < 0) {
				out.append(Component.literal(text).withStyle(style));
			} else {
				done[0] = true;
				if (at > 0) {
					out.append(Component.literal(text.substring(0, at)).withStyle(style));
				}
				out.append(vivid ? vividAll(build(name, st)) : build(name, st));
				if (at + name.length() < text.length()) {
					out.append(Component.literal(text.substring(at + name.length())).withStyle(style));
				}
			}
			return java.util.Optional.empty();
		}, Style.EMPTY);
		return done[0] ? out : tag;
	}
}
