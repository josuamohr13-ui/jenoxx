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
			"nametags", "tier_tagger", "glint", "skin_layers", "player_preview", "low_health", "no_fog", "no_clouds", "fullbright", "live_preview",
			"smooth_hotbar", "hit_color", "skill_trainer", "connected_textures");
	/** HUD, das gerade als Vorschau gezeichnet wird (alle anderen landen ausserhalb des Bildes). */
	static HudSettings hud;
	static int bx, by, bw, bh;
	/** Kleine Bilder in der Auswahl: ohne Beschriftung, jeder Himmel mit eigenem Bild. */
	static boolean small;
	/** Einstellung, deren Moeglichkeiten gerade gezeigt werden (oder null). */
	static Setting picking;

	private Preview() {}

	static boolean has(ClientModule m) {
		return (Settings.LIVE_PREVIEW.enabled || m == Settings.LIVE_PREVIEW) && (m.hud != null || OWN.contains(m.id) || EyeView.IDS.contains(m.id) || FlatPreview.IDS.contains(m.id));
	}

	static void draw(GuiGraphicsExtractor g, Font font, ClientModule m, int x, int y, int w, int h) {
		if (EyeView.IDS.contains(m.id)) {
			String s = EyeView.draw(g, font, m, x, y, w, h);
			if (s != null) {
				label(g, font, s, x, y, w);
			}
			return;
		}
		if (FlatPreview.IDS.contains(m.id)) {
			PreviewScene.chosen(g, x, y, w, h, m);
			FlatPreview.draw(g, font, m, x, y, w, h);
			return;
		}
		long now = System.currentTimeMillis();
		int sky = 0x78A7FF, fog = 0xC0D8FF;
		switch (m.id) {
			case "skill_trainer", "connected_textures" -> {
				label(g, font, SkillStage.preview(g, m.id, x, y, w, h), x, y, w);
				return;
			}
			case "custom_sky" -> {
				customSky(g, font, x, y, w, h, now);
				return;
			}
			case "time_changer" -> {
				long t = Settings.TIME_PRESET.get() == 0 ? Settings.TIME_VALUE.get() : new int[] {0, 23000, 1000, 6000, 12000, 13000, 18000}[Settings.TIME_PRESET.get()];
				if (!Settings.TIME_FREEZE.bool()) {
					t = (t + now * Settings.TIME_SPEED.get() / 100) % 24000;
				}
				day(g, x, y, w, h, t);
				label(g, font, Settings.formatDayTime((int) t), x, y, w);
				return;
			}
			case "weather_changer" -> {
				weather(g, x, y, w, h, now);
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
			case "no_clouds" -> {
				boolean clear = now / 1500 % 2 == 0;
				land(g, x, y, w, h, sky, fog, 1);
				if (!clear) {
					clip(g, x, y, w, h, () -> clouds(g, x, y, w, h, now));
				}
				label(g, font, clear ? "No Clouds" : "Normal", x, y, w);
				return;
			}
			default -> PreviewScene.chosen(g, x, y, w, h, m);
		}
		int cx = x + w / 2, cy = y + h / 2;
		switch (m.id) {
			case "crosshair" -> CrosshairRenderer.preview(g, cx, cy, small ? 1.6f : 2.2f);
			case "smooth_hotbar" -> SmoothHotbar.preview(g, cx, cy, w);
			case "hit_color" -> {
				var p = Minecraft.getInstance().player;
				if (p != null) {
					int hurt = p.hurtTime;
					p.hurtTime = now % 1500 < 550 ? 10 : 0; // so sieht ein Treffer aus
					try {
						figure(g, cx, y + h - 6, Math.round(h * 0.4f), now);
					} finally {
						p.hurtTime = hurt;
					}
				}
			}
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
			case "skin_layers" -> figure(g, cx, y + h - 6, Math.round(h * 0.4f), now);
			case "block_overlay" -> block(g, cx, cy, now);
			case "glint" -> {
				float s = Math.min(2.6f, h / 40f);
				item(g, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), cx - w / 5, cy, s);
				item(g, new ItemStack(Items.NETHER_STAR), cx + w / 5, cy, s);
			}
			case "low_health" -> {
				int a = (int) (90 + 50 * Math.sin(now / 200.0));
				Ui.gradient(g, x, y, w, h, 14, a << 24 | 0xD01818, 0x08D01818);
				Ui.gradient(g, x, y, w, h, 14, 0x08D01818, a << 24 | 0xD01818);
			}
			case "player_preview" -> {
				int s = Math.round(h * 0.4f * Settings.PP_SIZE.get() / 46f), half = s * 2, feet = cy + Math.min(h / 2 - 6, Math.round(s * 1.05f));
				var p = Minecraft.getInstance().player;
				if (p != null) {
					clip(g, x, y, w, h, () -> Gfx.figure(g, cx - half, feet - Math.round(s * 2.2f), cx + half, feet + Math.round(s * 0.28f), s, Settings.PP_TURN.get() * 1.6f, p));
				}
			}
			case "live_preview" -> {
				if (!small) {
					int bw = Math.round(Ui.width(font, "240 FPS") + 14); // so steht ein HUD davor
					g.fill(cx - bw / 2, cy - 9, cx + bw / 2, cy + 8, 0x70000000);
					Ui.center(g, font, "240 FPS", cx, cy - 4, 0xFFFFFFFF);
					label(g, font, Settings.LP_SCENE.display(), x, y, w);
				}
			}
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

	/** Landschaft mit diesem Himmel. */
	private static void land(GuiGraphicsExtractor g, int x, int y, int w, int h, int top, int bottom, float light) {
		PreviewScene.draw(g, x, y, w, h, new PreviewScene.Look(top, bottom, light, true));
	}

	/** Nur Berge und See, der Himmel dahinter ist schon gemalt. */
	static void hills(GuiGraphicsExtractor g, int x, int y, int w, int h, int haze, float light) {
		PreviewScene.draw(g, x, y, w, h, new PreviewScene.Look(CustomSky.mix(0x0A0F1E, haze, 0.5f), haze, light, false));
	}

	/** Wie hoch die runde Ecke an dieser Stelle ist. */
	private static int corner(int d, int r) {
		return d >= r ? 0 : (int) Math.ceil(r - Math.sqrt(r * r - (double) (r - d) * (r - d)));
	}

	/** Tageszeit wie in Minecraft (0 = morgens, 6000 = Mittag, 18000 = Mitternacht). */
	private static void day(GuiGraphicsExtractor g, int x, int y, int w, int h, long t) {
		double a = t / 24000.0 * Math.PI * 2;
		float light = (float) Math.max(0, Math.min(1, Math.sin(a) * 2 + 0.5));
		float glow = (float) Math.max(0, 1 - Math.abs(Math.sin(a)) * 3.2);
		int sky = CustomSky.mix(0, 0x78A7FF, light), fog = CustomSky.mix(0x0B0C16, 0xC0D8FF, light), sunset = 0xFFFF9A4C;
		fog = CustomSky.mix(fog, sunset & 0xFFFFFF, glow * 0.8f);
		Ui.gradient(g, x, y, w, h, 14, 0xFF000000 | sky, 0xFF000000 | fog);
		float night = 1 - light;
		if (night > 0.1f) {
			for (int i = 0; i < 46; i++) {
				int sx = x + 6 + (int) (Cosmetics.rnd(i * 7 + 1) * (w - 12)), sy = y + 5 + (int) (Cosmetics.rnd(i * 5 + 3) * h * 0.55f);
				g.fill(sx, sy, sx + 1, sy + 1, (int) (night * (90 + 160 * Cosmetics.rnd(i + 99))) << 24 | 0xFFFFFF);
			}
		}
		disc(g, x, y, w, h, a, 0xFFFFF3B0, 0x50FFE27A);
		disc(g, x, y, w, h, a + Math.PI, 0xFFE8ECF5, 0x30C8D4F0);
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

	/** Custom Sky: genau der Himmel aus dem Spiel, ueber einer Landschaft aus echten Bloecken. */
	private static void customSky(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, long now) {
		int index = Settings.SKY_SCENE.get();
		SkyScenes.Scene sc = CustomSky.scene();
		long t = now * 2 % 24000;
		boolean night = t > 12500 && t < 23500;
		float bright = Settings.SKY_BOX_BRIGHTNESS.get() / 100f;
		if (sc == null || Settings.SKY_WHEN.get() == 1 && !night) {
			// ein ganzer Tag in ein paar Sekunden
			double a = t / 24000.0 * Math.PI * 2;
			float light = (float) Math.max(0, Math.min(1, Math.sin(a) * 2 + 0.5));
			float glow = (float) Math.max(0, 1 - Math.abs(Math.sin(a)) * 3.2);
			int[] c = CustomSky.preview(CustomSky.mix(0, 0x78A7FF, light), CustomSky.mix(0x0B0C16, 0xC0D8FF, light), 0xFFFF9A4C);
			int fog = CustomSky.mix(c[1], c[2] & 0xFFFFFF, glow * 0.8f);
			boolean box = Settings.SKY_BOX.bool() || sc != null;
			SkyScenes.Mood mood = new SkyScenes.Mood(c[0], fog, box ? bright * Math.max(0, 1 - light * 1.4f) : 0, CustomSky.nightTint(), 0.1f + 0.9f * light);
			sky(g, x, y, w, h, 0, 0, SkyScenes.Edit.NONE, mood);
			if (!box && light < 0.9f) {
				for (int i = 0; i < 46; i++) {
					int sx = x + 6 + (int) (Cosmetics.rnd(i * 7 + 1) * (w - 12)), sy = y + 5 + (int) (Cosmetics.rnd(i * 5 + 3) * h * 0.55f);
					g.fill(sx, sy, sx + 1, sy + 1, (int) ((1 - light) * (90 + 160 * Cosmetics.rnd(i + 99))) << 24 | 0xFFFFFF);
				}
			}
			if (Settings.SKY_SUN.bool()) {
				disc(g, x, y, w, h, a, 0xFFFFF3B0, 0x50FFE27A);
			}
			if (Settings.SKY_MOON.bool()) {
				disc(g, x, y, w, h, a + Math.PI, 0xFFE8ECF5, 0x30C8D4F0);
			}
			label(g, font, night ? "Night" : t > 10800 || t > 23000 ? "Sunset" : "Day", x, y, w);
			return;
		}
		if (small) {
			Identifier pic = thumb(index);
			if (pic != null) {
				Gfx.blit(g, pic, x, y, w, h);
			} else {
				Ui.gradient(g, x, y, w, h, 14, 0xFF000000 | sc.zenith(), 0xFF000000 | sc.horizon());
			}
		} else {
			MySkies.Sky sky = MySkies.at(index);
			sky(g, x, y, w, h, sky.base(), Settings.SKY_TURN.get(), sky.edit(), SkyScenes.mood(sky.base(), sky.edit(), bright, CustomSky.groundLight()));
		}
		label(g, font, sc.name(), x, y, w);
	}

	// ---- Bild des Himmels, Punkt fuer Punkt so scharf wie der Bildschirm ----

	private static Identifier tex;
	private static DynamicTexture texture;
	private static int texW, texH;
	private static SkyScenes.Raw raw;
	private static String rawKey = "", rawWanted = "";
	private static CompletableFuture<SkyScenes.Raw> rawJob;
	private static String wanted = "", shown = "";
	private static CompletableFuture<int[]> job;
	private static long composedAt;

	/** Breite eines Bildes in echten Bildpunkten (Menue-Massstab eingerechnet). */
	static int pixels(int w, int most) {
		return (int) Math.max(16, Math.min(most, Math.round(w * Minecraft.getInstance().getWindow().getGuiScale() * MenuFrame.scale())));
	}

	private static void sky(GuiGraphicsExtractor g, int x, int y, int w, int h, int scene, int turn, SkyScenes.Edit edit, SkyScenes.Mood mood) {
		int tw = pixels(w, 900), th = Math.max(8, Math.round(h * tw / (float) w));
		SkyGround.prepare();
		String need = scene + "|" + turn + "|" + tw + "x" + th;
		if (!need.equals(rawWanted) && (rawJob == null || rawJob.isDone())) {
			rawWanted = need;
			rawJob = CompletableFuture.supplyAsync(() -> SkyScenes.raw(scene, tw, th, turn, 0));
		}
		if (rawJob != null && rawJob.isDone() && !rawJob.isCompletedExceptionally() && !rawKey.equals(rawWanted)) {
			raw = rawJob.join();
			rawKey = rawWanted;
		}
		// Farben mischen: hoechstens 15 mal je Sekunde, nebenbei
		long now = System.currentTimeMillis();
		if (rawKey.equals(need) && raw != null && (job == null || job.isDone() && shown.equals(wanted)) && now - composedAt > 66) {
			String look = need + edit + mood;
			if (!look.equals(wanted)) {
				wanted = look;
				composedAt = now;
				SkyScenes.Raw r = raw;
				float corner = Look.r(14) * tw / (float) w;
				job = CompletableFuture.supplyAsync(() -> SkyScenes.compose(r, edit, mood, corner));
			}
		}
		if (job != null && job.isDone() && !shown.equals(wanted)) {
			if (!job.isCompletedExceptionally() && raw != null && job.join().length == raw.w() * raw.h()) {
				if (texture == null || texW != raw.w() || texH != raw.h()) {
					texW = raw.w();
					texH = raw.h();
					texture = Gfx.texture(texW, texH);
					if (tex == null) {
						tex = Identifier.fromNamespaceAndPath("jenoxxclient", "dynamic/sky_preview");
					}
					Minecraft.getInstance().getTextureManager().register(tex, texture);
				}
				upload(texture, job.join(), texW);
			}
			shown = wanted;
		}
		if (texture != null && shown.startsWith(scene + "|")) {
			Gfx.blit(g, tex, x, y, w, h);
		} else {
			Ui.gradient(g, x, y, w, h, 14, 0xFF000000 | mood.zenith(), 0xFF000000 | mood.horizon());
		}
	}

	static void upload(DynamicTexture t, int[] px, int w) {
		NativeImage img = t.getPixels();
		if (img != null) {
			for (int i = 0; i < px.length; i++) {
				Gfx.pixel(img, i % w, i / w, px[i]);
			}
			t.upload();
		}
	}

	private static final int SW = 384, SH = 216;
	private static final java.util.Map<Integer, CompletableFuture<int[]>> THUMB_JOBS = new java.util.HashMap<>();
	private static final java.util.Map<Integer, Identifier> THUMBS = new java.util.HashMap<>();
	private static final java.util.concurrent.ExecutorService ONE = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "JenoXx-SkyThumbs");
		t.setDaemon(true);
		return t;
	});

	/** Kleines Bild eines Himmels fuer die Auswahl; null = wird noch berechnet. */
	static Identifier thumb(int index) {
		MySkies.Sky sky = MySkies.at(index);
		int scene = MySkies.key(index);
		Identifier done = THUMBS.get(scene);
		if (done != null) {
			return done;
		}
		SkyGround.prepare();
		var j = THUMB_JOBS.computeIfAbsent(scene, s -> CompletableFuture.supplyAsync(() -> SkyScenes.compose(SkyScenes.raw(sky.base(), SW, SH, 0, 0),
				sky.edit(), SkyScenes.mood(sky.base(), sky.edit(), 1f, 1f), Look.r(14) * 2.6f), ONE));
		if (!j.isDone() || j.isCompletedExceptionally()) {
			return null;
		}
		DynamicTexture t = Gfx.texture(SW, SH);
		upload(t, j.join(), SW);
		THUMB_JOBS.remove(scene);
		done = Identifier.fromNamespaceAndPath("jenoxxclient", "dynamic/sky_thumb_" + scene);
		Minecraft.getInstance().getTextureManager().register(done, t);
		THUMBS.put(scene, done);
		return done;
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

	/** Eckige Wolken wie im Spiel, sie ziehen langsam vorbei. */
	private static void clouds(GuiGraphicsExtractor g, int x, int y, int w, int h, long now) {
		int c = 8, move = (int) (now / 90 % (c * 24));
		for (int j = 0; j < 4; j++) {
			for (int i = -1; i * c < w + c * 24; i++) {
				if (Cosmetics.noise((i % 24) * 0.33f + 3, j * 0.6f) > 0.5f) {
					int cx = x + i * c - move, cy = y + 10 + j * 6;
					g.fill(cx, cy, cx + c, cy + 6, 0xD8FFFFFF);
					if (j == 3 || Cosmetics.noise((i % 24) * 0.33f + 3, (j + 1) * 0.6f) <= 0.5f) {
						g.fill(cx, cy + 6, cx + c, cy + 9, 0xD0C4D2EA);
					}
				}
			}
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

}
