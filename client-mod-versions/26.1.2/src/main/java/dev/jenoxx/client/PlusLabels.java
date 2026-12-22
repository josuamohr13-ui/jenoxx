package dev.jenoxx.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * JenoXx+: das Lied, das jemand gerade hoert, als Schild ueber dem Namen. Gleiche Farbe und Form wie das
 * Namensschild (durchscheinend schwarz, eckig, weisse Schrift): links das Albumbild, daneben Titel und Saenger.
 */
public final class PlusLabels {
	/** Hoehe des Schilds in Schrift-Pixeln. */
	static final int H = 22;
	private static final int MAX_TEXT = 110;

	private PlusLabels() {}

	private static String cut(Font f, String s, int w) {
		if (f.width(s) <= w) {
			return s;
		}
		return f.plainSubstrByWidth(s, w - f.width("...")).trim() + "...";
	}

	/** Breite des Schilds fuer dieses Lied. */
	static int width(Font f, String title, String artist) {
		return H + 6 + Math.max(f.width(cut(f, title, MAX_TEXT)), f.width(cut(f, artist, MAX_TEXT)));
	}

	/** Schild mittig um x = 0, Oberkante y = 0. */
	static void sign(GuiGraphicsExtractor g, Font f, String title, String artist, float bg) {
		String t = cut(f, title, MAX_TEXT), a = cut(f, artist, MAX_TEXT);
		int w = width(f, title, artist), x = -w / 2;
		g.fill(x, 0, x + w, H, Math.round(Mth.clamp(bg, 0f, 1f) * 255) << 24);
		Identifier cover = Settings.PLUS_MUSIC_COVER.bool() ? Covers.get(title, artist) : null;
		if (cover != null) {
			Gfx.blit(g, cover, x + 2, 2, H - 4, H - 4);
		} else {
			g.fill(x + 2, 2, x + H - 2, H - 2, 0x30FFFFFF);
			// kleiner Klang-Balken statt Bild
			long now = System.currentTimeMillis();
			for (int i = 0; i < 4; i++) {
				int h = 4 + Math.round(4 * (1 + (float) Math.sin(now / 160.0 + i * 1.7)));
				g.fill(x + 5 + i * 3, H / 2 + 5 - h, x + 7 + i * 3, H / 2 + 5, 0xFFFFFFFF);
			}
		}
		boolean two = !a.isEmpty();
		g.text(f, t, x + H + 2, two ? 2 : 7, 0xFFFFFFFF, false);
		if (two) {
			g.text(f, a, x + H + 2, 12, 0xFFAAAAAA, false);
		}
	}

	static float background(Minecraft mc) {
		return Settings.NAMETAGS.enabled ? Settings.NAME_BG.get() / 100f : mc.options.getBackgroundOpacity(0.25f);
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc, Camera cam, float partialTick) {
		if (mc.level == null || mc.player == null || Plus.extras().isEmpty() && !Plus.active()) {
			return;
		}
		for (Player p : mc.level.players()) {
			boolean me = p == mc.player;
			if (me && (mc.options.getCameraType().isFirstPerson() || !Settings.PLUS_MUSIC_OWN.bool())) {
				continue;
			}
			if (p.isInvisible() || p.isSpectator() || p.isDiscrete()) {
				continue;
			}
			String title = "", artist = "";
			if (me) {
				if (Plus.active() && Settings.PLUS_MUSIC.bool()) {
					MediaBridge.Info i = MediaBridge.latest();
					if (i != null && i.playing() && i.title() != null) {
						title = i.title();
						artist = i.artist() == null ? "" : i.artist();
					}
				}
			} else {
				Plus.Extra ex = Plus.extra(p.getName().getString());
				if (ex != null && ex.plus() && Settings.PLUS_MUSIC_OTHERS.bool()) {
					title = ex.musicTitle();
					artist = ex.musicArtist();
				}
			}
			if (title.isBlank()) {
				continue;
			}
			Vec3 pos = p.getPosition(partialTick);
			float[] at = WorldLabels.project(mc, cam, pos.x, pos.y + p.getBbHeight() + 0.5, pos.z, g.guiWidth(), g.guiHeight());
			if (at == null || at[2] > 32) {
				continue;
			}
			// gleiche Groesse wie das Namensschild: 0,025 Bloecke pro Text-Pixel, perspektivisch verkleinert
			double fov = Math.toRadians(Features.currentFov(mc));
			float k = (float) ((g.guiHeight() / 2.0) / Math.tan(fov / 2.0) * 0.025 / Math.max(0.5, at[2]));
			if (Settings.NAMETAGS.enabled) {
				k *= Settings.NAME_SIZE.get() / 100f;
			}
			k = Math.min(k, 2.5f) * 0.85f;
			Gfx.push(g);
			Gfx.translate(g, at[0], at[1] - 5 * k / 0.85f - (H + 1) * k);
			Gfx.scale(g, k);
			sign(g, mc.font, title, artist, background(mc));
			Gfx.pop(g);
		}
	}
}
