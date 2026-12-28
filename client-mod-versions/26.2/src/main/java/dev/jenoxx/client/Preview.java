package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Live-Vorschau in den Mod-Einstellungen: zeigt sofort, wie die Einstellungen aussehen. HUDs werden mit ihrem echten
 * Code gezeichnet, Himmel, Wetter, Umrisse und Co. in einer kleinen Klotz-Landschaft.
 */
final class Preview {
	private static final Set<String> OWN = Set.of("custom_sky", "time_changer", "weather_changer", "crosshair", "hitbox", "block_overlay",
			"nametags", "tier_tagger", "glint", "low_fire", "low_shield", "fps_boost", "wavy_capes", "skin_layers", "hide_armor", "low_health", "no_fog", "no_clouds", "fullbright");
	/** HUD, das gerade als Vorschau gezeichnet wird (alle anderen landen ausserhalb des Bildes). */
	static HudSettings hud;
	static int bx, by, bw, bh;
	/** Kleine Bilder in der Auswahl: ohne Beschriftung, jeder Himmel mit eigenem Bild. */
	static boolean small;
	/** Einstellung, deren Moeglichkeiten gerade gezeigt werden (oder null). */
	static Setting picking;

	private Preview() {}

	static boolean has(ClientModule m) {
		return m.hud != null || OWN.contains(m.id);
	}

	static void draw(GuiGraphicsExtractor g, Font font, ClientModule m, int x, int y, int w, int h) {
		long now = System.currentTimeMillis();
		int sky = 0x78A7FF, fog = 0xC0D8FF;
		switch (m.id) {
			case "custom_sky" -> {
				customSky(g, font, x, y, w, h, now);
				return;
			}
			case "time_changer" -> {
				long t = Settings.TIME_PRESET.get() == 0 ? Settings.TIME_VALUE.get() : new int[] {0, 23000, 1000, 6000, 12000, 13000, 18000}[Settings.TIME_PRESET.get()];
				if (!Settings.TIME_FREEZE.bool()) {
					t = (t + now * Settings.TIME_SPEED.get() / 100) % 24000;
				}
				day(g, x, y, w, h, t, false);
				label(g, font, Settings.formatDayTime((int) t), x, y, w);
				return;
			}
			case "weather_changer" -> {
				weather(g, x, y, w, h, now);
				return;
			}
			case "fps_boost" -> {
				fps(g, font, x, y, w, h);
				return;
			}
			case "fullbright" -> {
				boolean lit = now / 1500 % 2 == 0;
				land(g, x, y, w, h, lit ? 0x2A3350 : 0x05070F, lit ? 0x4A5678 : 0x0A0D18, lit ? 0.95f : 0.12f);
				label(g, font, lit ? "Fullbright" : "Normal", x, y, w);
				return;
			}
			case "no_fog" -> {
				boolean clear = now / 1500 % 2 == 0;
				land(g, x, y, w, h, sky, fog, 1);
				if (!clear) {
					Ui.gradient(g, x, y, w, h, 14, 0x40C0D8FF, 0xD8C0D8FF);
				}
				label(g, font, clear ? "No Fog" : "Normal", x, y, w);
				return;
			}
			default -> land(g, x, y, w, h, sky, fog, 1);
		}
		int cx = x + w / 2, cy = y + h / 2;
		switch (m.id) {
			case "crosshair" -> CrosshairRenderer.preview(g, cx, cy, small ? 1.6f : 2.2f);
			case "nametags" -> {
				figure(g, cx, y + h - 6, Math.round(h * 0.3f), now);
				nametag(g, font, cx, y + 16);
			}
			case "tier_tagger" -> {
				figure(g, cx, y + h - 6, Math.round(h * 0.3f), now);
				var c = TierTagger.join(TierTagger.example(), net.minecraft.network.chat.Component.literal(Minecraft.getInstance().getUser().getName()));
				float s = Math.min(1.3f, (w - 12) / (float) (font.width(c) + 4));
				int tw = font.width(c);
				Gfx.push(g);
				Gfx.translate(g, cx - tw * s / 2, y + 16);
				Gfx.scale(g, s);
				g.fill(-2, -2, tw + 2, 10, 0x50000000);
				Gfx.text(g, font, c, 0, 0, 0xFFFFFFFF, false);
				Gfx.pop(g);
			}
			case "hitbox" -> {
				int s = Math.round(h * 0.34f);
				figure(g, cx, y + h - 14, s, now);
				hitbox(g, cx, y + h - 14, s);
			}
			case "wavy_capes", "skin_layers", "hide_armor" -> figure(g, cx, y + h - 6, Math.round(h * 0.4f), now);
			case "block_overlay" -> block(g, cx, cy, now);
			case "glint" -> {
				float s = Math.min(2.6f, h / 40f);
				item(g, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), cx - w / 5, cy, s);
				item(g, new ItemStack(Items.NETHER_STAR), cx + w / 5, cy, s);
			}
			case "low_fire" -> fire(g, x, y, w, h, Settings.LOW_FIRE_HEIGHT.get() / 100f, now);
			case "low_shield" -> {
				float s = h / 26f * Settings.SHIELD_SIZE.get() / 100f;
				clip(g, x, y, w, h, () -> item(g, new ItemStack(Items.SHIELD), x + w / 4, y + h * 3 / 4 + h * Settings.SHIELD_LOWER.get() / 100, s));
			}
			case "low_health" -> {
				int a = (int) (90 + 50 * Math.sin(now / 200.0));
				Ui.gradient(g, x, y, w, h, 14, a << 24 | 0xD01818, 0x08D01818);
				Ui.gradient(g, x, y, w, h, 14, 0x08D01818, a << 24 | 0xD01818);
			}
			case "no_clouds" -> { }
			default -> hud(g, m, x, y, w, h);
		}
	}

	// ---- HUDs ----

	private static void hud(GuiGraphicsExtractor g, ClientModule m, int x, int y, int w, int h) {
		hud = m.hud;
		bx = x + 6;
		by = y + 6;
		bw = w - 12;
		bh = h - 12;
		boolean was = HudEditorScreen.active;
		HudEditorScreen.active = true; // Beispiel-Werte zeigen
		try {
			clip(g, x, y, w, h, () -> HudOverlay.only(g, m));
		} finally {
			HudEditorScreen.active = was;
			hud = null;
		}
	}

	private static void clip(GuiGraphicsExtractor g, int x, int y, int w, int h, Runnable draw) {
		g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
		try {
			draw.run();
		} finally {
			g.disableScissor();
		}
	}

	private static void label(GuiGraphicsExtractor g, Font font, String s, int x, int y, int w) {
		if (small) {
			return;
		}
		int lw = Math.round(Ui.width(font, s) * 0.8f) + 12;
		Ui.fill(g, x + w - lw - 6, y + 6, lw, 13, 6, 0x70000000);
		Ui.textScaled(g, font, s, Ui.REG, x + w - lw, y + 9.5f, 0xFFFFFFFF, 0.8f);
	}

	// ---- Landschaft ----

	private static final int P = 5;

	/** Himmel-Verlauf und Huegel aus kleinen Kloetzen. */
	private static void land(GuiGraphicsExtractor g, int x, int y, int w, int h, int top, int bottom, float light) {
		Ui.gradient(g, x, y, w, h, 14, 0xFF000000 | top, 0xFF000000 | bottom);
		hills(g, x, y, w, h, bottom, light);
	}

	private static void hills(GuiGraphicsExtractor g, int x, int y, int w, int h, int haze, float light) {
		int r = Look.r(14);
		for (int layer = 0; layer < 3; layer++) {
			int grass = CustomSky.mix(new int[] {0x5D8F4F, 0x57A043, 0x62B548}[layer], haze, 0.45f - layer * 0.2f);
			int soil = CustomSky.mix(new int[] {0x5B5048, 0x6B4F3A, 0x7A583C}[layer], haze, 0.45f - layer * 0.2f);
			grass = CustomSky.mix(0x04060C, grass, light);
			soil = CustomSky.mix(0x04060C, soil, light);
			for (int cx = x; cx < x + w; ) {
				int i = (cx - x) / P, left = x + w - cx;
				int cw = cx - x < r || left <= r ? 1 : Math.min(P - (cx - x) % P, left - r); // an den runden Ecken fein
				double n = Math.sin(i * 0.31 + layer * 2.1) + 0.6 * Math.sin(i * 0.13 + layer * 4.4) + 0.3 * Math.sin(i * 0.9 + layer);
				int top = y + h - (int) Math.round((h * (0.34 - layer * 0.1) + n * h * 0.045) / P) * P;
				int end = y + h - corner(Math.min(cx - x, x + w - cx - cw), r);
				if (top < end) {
					g.fill(cx, top, cx + cw, Math.min(end, top + P), 0xFF000000 | grass);
				}
				if (top + P < end) {
					g.fill(cx, top + P, cx + cw, end, 0xFF000000 | soil);
				}
				cx += cw;
			}
		}
	}

	/** Wie hoch die runde Ecke an dieser Stelle ist. */
	private static int corner(int d, int r) {
		return d >= r ? 0 : (int) Math.ceil(r - Math.sqrt(r * r - (double) (r - d) * (r - d)));
	}

	/** Tageszeit wie in Minecraft (0 = morgens, 6000 = Mittag, 18000 = Mitternacht). custom = Farben von Custom Sky. */
	private static void day(GuiGraphicsExtractor g, int x, int y, int w, int h, long t, boolean custom) {
		double a = t / 24000.0 * Math.PI * 2;
		float light = (float) Math.max(0, Math.min(1, Math.sin(a) * 2 + 0.5));
		float glow = (float) Math.max(0, 1 - Math.abs(Math.sin(a)) * 3.2);
		int sky = CustomSky.mix(0, 0x78A7FF, light), fog = CustomSky.mix(0x0B0C16, 0xC0D8FF, light), sunset = 0xFFFF9A4C;
		if (custom) {
			int[] c = CustomSky.preview(sky, fog, sunset);
			sky = c[0];
			fog = c[1];
			sunset = c[2];
		}
		fog = CustomSky.mix(fog, sunset & 0xFFFFFF, glow * 0.8f);
		Ui.gradient(g, x, y, w, h, 14, 0xFF000000 | sky, 0xFF000000 | fog);
		float night = 1 - light;
		if (night > 0.1f) {
			for (int i = 0; i < 46; i++) {
				int sx = x + 6 + (int) (Cosmetics.rnd(i * 7 + 1) * (w - 12)), sy = y + 5 + (int) (Cosmetics.rnd(i * 5 + 3) * h * 0.55f);
				g.fill(sx, sy, sx + 1, sy + 1, (int) (night * (90 + 160 * Cosmetics.rnd(i + 99))) << 24 | 0xFFFFFF);
			}
		}
		if (!custom || Settings.SKY_SUN.bool()) {
			disc(g, x, y, w, h, a, 0xFFFFF3B0, 0x50FFE27A);
		}
		if (!custom || Settings.SKY_MOON.bool()) {
			disc(g, x, y, w, h, a + Math.PI, 0xFFE8ECF5, 0x30C8D4F0);
		}
		hills(g, x, y, w, h, fog, 0.18f + 0.82f * light);
	}

	private static void disc(GuiGraphicsExtractor g, int x, int y, int w, int h, double a, int color, int halo) {
		int s = 10, cx = x + w / 2 - (int) (Math.cos(a) * w * 0.38), cy = y + (int) (h * 0.68 - Math.sin(a) * h * 0.5);
		if (cy > y + h * 0.75) {
			return;
		}
		Ui.glow(g, cx, cy, 22, halo);
		g.fill(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2, color);
	}

	private static void customSky(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, long now) {
		SkyScenes.Scene sc = CustomSky.scene();
		long t = now * 2 % 24000;
		boolean night = t > 12500 && t < 23500;
		if (sc == null || Settings.SKY_WHEN.get() == 1 && !night) {
			day(g, x, y, w, h, t, true);
			label(g, font, night ? "Night" : t > 10800 || t > 23000 ? "Sunset" : "Day", x, y, w);
			return;
		}
		if (small) {
			Identifier pic = thumb(Settings.SKY_SCENE.get());
			if (pic != null) {
				Gfx.blit(g, pic, x, y, w, h);
			} else {
				Ui.gradient(g, x, y, w, h, 14, 0xFF000000 | sc.zenith(), 0xFF000000 | sc.horizon());
			}
		} else if (picture(Settings.SKY_SCENE.get(), Settings.SKY_TURN.get(), Settings.SKY_BOX_BRIGHTNESS.get())) {
			Gfx.blit(g, tex(), x, y, w, h);
		} else {
			Ui.gradient(g, x, y, w, h, 14, 0xFF000000 | sc.zenith(), 0xFF000000 | sc.horizon());
		}
		hills(g, x, y, w, h, sc.horizon(), sc.day() ? 0.75f : 0.3f);
		label(g, font, sc.name(), x, y, w);
	}

	private static final int TW = 192, TH = 144;
	private static Identifier tex;
	private static DynamicTexture texture;
	private static String wanted = "", shown = "";
	private static CompletableFuture<int[]> job;

	private static Identifier tex() {
		if (tex == null) {
			tex = Identifier.fromNamespaceAndPath("jenoxxclient", "dynamic/sky_preview");
		}
		return tex;
	}

	private static final java.util.Map<Integer, CompletableFuture<int[]>> THUMB_JOBS = new java.util.HashMap<>();
	private static final java.util.Map<Integer, Identifier> THUMBS = new java.util.HashMap<>();
	private static final java.util.concurrent.ExecutorService ONE = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "JenoXx-SkyThumbs");
		t.setDaemon(true);
		return t;
	});

	/** Kleines Bild eines Himmels fuer die Auswahl; null = wird noch berechnet. */
	private static Identifier thumb(int scene) {
		Identifier done = THUMBS.get(scene);
		if (done != null) {
			return done;
		}
		var j = THUMB_JOBS.computeIfAbsent(scene, s -> CompletableFuture.supplyAsync(() -> SkyScenes.preview(s, 128, 72, 0, 1f), ONE));
		if (!j.isDone() || j.isCompletedExceptionally()) {
			return null;
		}
		int[] px = j.join();
		DynamicTexture t = Gfx.texture(128, 72);
		for (int i = 0; i < px.length; i++) {
			Gfx.pixel(t.getPixels(), i % 128, i / 128, px[i]);
		}
		t.upload();
		done = Identifier.fromNamespaceAndPath("jenoxxclient", "dynamic/sky_thumb_" + scene);
		Minecraft.getInstance().getTextureManager().register(done, t);
		THUMBS.put(scene, done);
		return done;
	}

	/** Bild der Himmel-Welt; wird nebenbei berechnet. false = noch keins da. */
	private static boolean picture(int scene, int turn, int bright) {
		String key = scene + "|" + turn + "|" + bright;
		if (!key.equals(wanted) && (job == null || job.isDone())) {
			wanted = key;
			job = CompletableFuture.supplyAsync(() -> SkyScenes.preview(scene, TW, TH, turn, bright / 100f));
		}
		if (job != null && job.isDone() && !shown.equals(wanted) && !job.isCompletedExceptionally()) {
			int[] px = job.join();
			if (texture == null) {
				texture = Gfx.texture(TW, TH);
				Minecraft.getInstance().getTextureManager().register(tex(), texture);
			}
			NativeImage img = texture.getPixels();
			if (img != null) {
				for (int i = 0; i < px.length; i++) {
					Gfx.pixel(img, i % TW, i / TW, px[i]);
				}
				texture.upload();
			}
			shown = wanted;
		}
		return texture != null && !shown.isEmpty();
	}

	private static void weather(GuiGraphicsExtractor g, int x, int y, int w, int h, long now) {
		int type = Settings.WEATHER_TYPE.get();
		float dark = type == 0 ? 0 : type == 1 ? 0.35f : 0.35f + 0.4f * Settings.WEATHER_THUNDER.get() / 100f;
		boolean flash = type == 2 && now % 4200 < 120;
		if (flash) {
			dark *= 0.3f;
		}
		land(g, x, y, w, h, CustomSky.mix(0x78A7FF, 0x1D222C, dark * 1.2f), CustomSky.mix(0xC0D8FF, 0x3A414E, dark * 1.2f), 1 - dark * 0.8f);
		if (type > 0) {
			int n = Settings.WEATHER_INTENSITY.get() * 90 / 100;
			for (int i = 0; i < n; i++) {
				int rx = x + 3 + (int) (Cosmetics.rnd(i * 3) * (w - 6));
				int ry = y + 4 + (int) ((Cosmetics.rnd(i * 11) * h + now * 0.22) % (h - 18));
				g.fill(rx, ry, rx + 1, ry + 8, 0x707FA8E8);
			}
		}
	}

	// ---- Figur ----

	private static void figure(GuiGraphicsExtractor g, int cx, int feet, int scale, long now) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			int half = scale * 2;
			float turn = (float) Math.sin(now / 1400.0) * 46;
			Gfx.figure(g, cx - half, feet - Math.round(scale * 2.2f), cx + half, feet + Math.round(scale * 0.28f), scale, turn, mc.player);
		}
	}

	private static void nametag(GuiGraphicsExtractor g, Font font, int cx, int y) {
		String name = Minecraft.getInstance().getUser().getName();
		boolean icon = Settings.NAME_ICON.get() > 0;
		float s = 1.3f * Settings.NAME_SIZE.get() / 100f;
		int w = font.width(name) + (icon ? 11 : 0);
		Gfx.push(g);
		Gfx.translate(g, cx - w * s / 2, y);
		Gfx.scale(g, s);
		g.fill(-1, -1, w + 1, 9, Math.round(Settings.NAME_BG.get() * 2.55f) << 24);
		if (icon) {
			ModIcons.draw(g, "logo", 0, 0, 8, 0xFFFFFFFF);
		}
		Gfx.text(g, font, name, icon ? 11 : 0, 0, 0xFFFFFFFF, false);
		Gfx.pop(g);
	}

	// ---- Linien ----

	private static void line(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, int color) {
		float dx = x1 - x0, dy = y1 - y0;
		Gfx.push(g);
		Gfx.translate(g, x0, y0);
		Gfx.rotate(g, (float) Math.toDegrees(Math.atan2(dy, dx)));
		Gfx.scale(g, 0.5f);
		g.fill(0, -1, Math.round((float) Math.sqrt(dx * dx + dy * dy) * 2), 1, color);
		Gfx.pop(g);
	}

	private static void hitbox(GuiGraphicsExtractor g, int cx, int feet, int s) {
		int rgb = Settings.HB_COLOR_MODE.get() == 1 ? Settings.HB_COLOR.argb() : Settings.HB_PLAYER_COLOR.argb();
		if (Settings.HB_TARGET.bool() && System.currentTimeMillis() / 1600 % 2 == 1) {
			rgb = Settings.HB_TARGET_COLOR.argb();
		}
		int c = Math.round(Settings.HB_ALPHA.get() * 2.55f) << 24 | rgb & 0xFFFFFF;
		float w = s * 0.34f, h = s * 1.86f, ox = s * 0.16f, oy = -s * 0.1f;
		if (Settings.HB_STYLE.get() != 0) {
			g.fill(Math.round(cx - w), Math.round(feet - h), Math.round(cx + w), feet, Math.round(Settings.HB_FILL_ALPHA.get() * 2.55f) << 24 | rgb & 0xFFFFFF);
		}
		if (Settings.HB_STYLE.get() != 1) {
			float[] xs = {-w, w, w, -w}, ys = {0, 0, -h, -h};
			for (int i = 0; i < 4; i++) {
				int j = (i + 1) % 4;
				line(g, cx + xs[i], feet + ys[i], cx + xs[j], feet + ys[j], c);
				line(g, cx + xs[i] + ox, feet + ys[i] + oy, cx + xs[j] + ox, feet + ys[j] + oy, c);
				line(g, cx + xs[i], feet + ys[i], cx + xs[i] + ox, feet + ys[i] + oy, c);
			}
		}
		if (Settings.HB_EYE.bool()) {
			line(g, cx - w, feet - h * 0.88f, cx + w, feet - h * 0.88f, 0xFFFF4040);
		}
	}

	/** Grasblock mit Umriss und Farbe wie in Block Overlay eingestellt. */
	private static void block(GuiGraphicsExtractor g, int cx, int cy, long now) {
		float s = 4.2f;
		item(g, new ItemStack(Items.GRASS_BLOCK), cx, cy, s);
		Gfx.push(g);
		Gfx.raise(g);
		// Eckpunkte des Blocks, wie Minecraft ihn im Inventar zeichnet
		float l = -7.07f * s, r = 7.07f * s, t = -7.87f * s, m = -4.33f * s, c = -0.8f * s, d = 8.66f * s;
		if (Settings.BO_FILL.bool()) {
			float k = Settings.BO_PULSE.bool() ? 0.6f + 0.4f * (float) Math.sin(now / 250.0) : 1;
			int col = Math.round(Settings.BO_FILL_ALPHA.get() * 2.55f * k) << 24 | Settings.BO_FILL_COLOR.argb() & 0xFFFFFF;
			boolean face = Settings.BO_FACE.bool();
			for (int px = face ? 0 : (int) l; px < r; px++) {
				float q = Math.abs(px + 0.5f) / r;
				float top = face ? c + (m - c) * q : t + (m - t) * q, end = c + d + (m - c) * q;
				g.fill(cx + px, Math.round(cy + top), cx + px + 1, Math.round(cy + end), col);
			}
		}
		if (Settings.BO_OUTLINE.bool()) {
			int col = Math.round(Settings.BO_OUTLINE_ALPHA.get() * 2.55f) << 24 | Settings.BO_OUTLINE_COLOR.argb() & 0xFFFFFF;
			float[][] e = {{0, t, r, m}, {r, m, 0, c}, {0, c, l, m}, {l, m, 0, t}, {l, m, l, m + d}, {0, c, 0, c + d}, {r, m, r, m + d}, {l, m + d, 0, c + d}, {0, c + d, r, m + d}};
			for (int i = 0; i < Math.max(1, Settings.BO_WIDTH.get() / 2); i++) {
				for (float[] q : e) {
					line(g, cx + q[0], cy + q[1] + i * 0.5f, cx + q[2], cy + q[3] + i * 0.5f, col);
				}
			}
		}
		Gfx.pop(g);
	}

	private static void item(GuiGraphicsExtractor g, ItemStack st, int cx, int cy, float s) {
		Gfx.push(g);
		Gfx.translate(g, cx - 8 * s, cy - 8 * s);
		Gfx.scale(g, s);
		Gfx.item(g, st, 0, 0);
		Gfx.pop(g);
	}

	private static void fire(GuiGraphicsExtractor g, int x, int y, int w, int h, float k, long now) {
		int r = Look.r(14);
		for (int i = 0; i * P < w && k > 0; i++) {
			int cx = x + i * P, cw = Math.min(P, x + w - cx), end = y + h - corner(Math.min(cx - x, x + w - cx - cw), r);
			float n = Cosmetics.noise(i * 0.55f, now / 160f) * 0.7f + Cosmetics.noise(i * 1.7f + 40, now / 90f) * 0.3f;
			int fh = Math.round(h * k * (0.45f + 0.5f * n) / P) * P;
			for (int j = 0; j < fh; j += P) {
				float q = j / (float) Math.max(1, fh);
				int c = q < 0.35f ? 0xFFE27A : q < 0.7f ? 0xFF9A2E : 0xE2521A;
				int top = y + h - j - P;
				if (top < end) {
					g.fill(cx, top, cx + cw, Math.min(end, top + P), Math.round(210 - 120 * q) << 24 | c);
				}
			}
		}
	}

	// ---- FPS ----

	private static void fps(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h) {
		Ui.fill(g, x, y, w, h, 14, Ui.FIELD);
		int[] v = HudOverlay.fpsHistory();
		int max = 60;
		for (int n : v) {
			max = Math.max(max, n);
		}
		Ui.textScaled(g, font, v.length == 0 ? "-" : String.valueOf(v[v.length - 1]), Ui.BOLD, x + 12, y + 10, Ui.TEXT, 2f);
		Ui.textScaled(g, font, "FPS right now", Ui.REG, x + 12, y + 31, Ui.MUTE, 0.8f);
		int gw = w - 24, gh = h - 56, step = Math.max(2, gw / 30);
		for (int i = 0; i < v.length; i++) {
			int bar = Math.max(2, Math.round(gh * v[i] / (float) max)), bxx = x + w - 12 - (v.length - i) * step;
			if (bxx >= x + 10) {
				Ui.fill(g, bxx, y + h - 10 - bar, step - 1, bar, 2, i == v.length - 1 ? Ui.BLUE : Ui.TRACK);
			}
		}
	}
}
