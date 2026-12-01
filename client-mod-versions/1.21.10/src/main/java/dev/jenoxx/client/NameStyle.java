package dev.jenoxx.client;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * JXC+ Namens-Effekte: jeder Buchstabe bekommt eigene Farbe und (ueber verschobene Schriften) eine eigene Hoehe.
 * Funktioniert im Namensschild, in der Tab-Liste und in Menues, weil nur ein normales Component gebaut wird.
 */
public final class NameStyle {
	private static final ResourceLocation[] SHIFT = {
			ResourceLocation.fromNamespaceAndPath("jenoxxclient", "shift_d2"),
			ResourceLocation.fromNamespaceAndPath("jenoxxclient", "shift_d1"),
			ResourceLocation.fromNamespaceAndPath("jenoxxclient", "shift_0"),
			ResourceLocation.fromNamespaceAndPath("jenoxxclient", "shift_u1"),
			ResourceLocation.fromNamespaceAndPath("jenoxxclient", "shift_u2")};

	private NameStyle() {}

	private static float time() {
		return (System.currentTimeMillis() % 1_000_000L) / 50f; // Ticks
	}

	/** Name mit bis zu drei Effekten. */
	public static MutableComponent build(String name, List<String> fx) {
		return build(name, fx, time());
	}

	public static MutableComponent build(String name, List<String> fx, float t) {
		MutableComponent out = Component.empty();
		int n = name.length();
		boolean bold = fx.contains("outline") || fx.contains("glow");
		for (int i = 0; i < n; i++) {
			int color = 0xFFFFFF;
			int y = 0;
			for (String f : fx) {
				switch (f) {
					case "gradient" -> color = mix(0xFFFFFF, 0x5C9DFF, n <= 1 ? 0 : i / (float) (n - 1));
					case "rainbow" -> color = hsv(i * 0.07f - t * 0.02f, 0.7f, 1f);
					case "metallic" -> {
						float s = (float) Math.sin(i * 0.6f - t * 0.25f);
						color = mix(0x9AA3AF, 0xFFFFFF, s > 0.6f ? (s - 0.6f) * 2.5f : 0.15f);
					}
					case "fire" -> {
						float h = 0.5f + 0.5f * (float) Math.sin(t * 0.5f + i * 1.7f) * (float) Math.cos(t * 0.31f + i);
						color = mix(0xFF3A1A, 0xFFE070, h);
					}
					case "chromatic" -> color = ((i + (int) (t / 4)) % 2 == 0) ? 0x5CF0FF : 0xFF5CE0;
					case "blink" -> {
						if (((int) (t / 8)) % 2 == 1) {
							color = mix(color, 0x30343C, 0.8f);
						}
					}
					case "pulse" -> color = mix(color, 0x40444C, 0.5f - 0.5f * (float) Math.sin(t * 0.2f));
					case "glow" -> color = mix(color, 0xE8F6FF, 0.35f + 0.25f * (float) Math.sin(t * 0.15f));
					case "wave" -> y += Math.round(1.6f * (float) Math.sin(t * 0.3f - i * 0.7f));
					case "bounce" -> y += Math.round(1.8f * Math.abs((float) Math.sin(t * 0.22f - i * 0.45f)));
					case "shake" -> y += (int) ((rnd(i * 31 + (int) t) * 3) - 1);
					case "wobble" -> y += (i % 2 == 0 ? 1 : -1) * Math.round((float) Math.sin(t * 0.18f));
					case "spin" -> y += Math.round(2f * (float) Math.sin(t * 0.45f - i * 1.05f));
					default -> { }
				}
			}
			y = Math.max(-2, Math.min(2, y));
			final int c = color;
			final ResourceLocation font = SHIFT[y + 2];
			final boolean b = bold;
			out.append(Component.literal(String.valueOf(name.charAt(i))).withStyle(st -> {
				Style s = st.withColor(c).withBold(b);
				return s.withFont(new net.minecraft.network.chat.FontDescription.Resource(font));
			}));
		}
		return out;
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
	public static Component applyTo(Component tag, String name, List<String> fx) {
		if (fx.isEmpty()) {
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
				out.append(build(name, fx));
				if (at + name.length() < text.length()) {
					out.append(Component.literal(text.substring(at + name.length())).withStyle(style));
				}
			}
			return java.util.Optional.empty();
		}, Style.EMPTY);
		return done[0] ? out : tag;
	}
}
