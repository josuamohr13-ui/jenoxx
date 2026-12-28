package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Locator Bar: eine schmale Leiste mit den Koepfen der anderen Spieler - und nur mit ihnen. Sie zeigt, in welcher
 * Richtung jeder ist. Wer weiter weg ist, hat einen kleineren und blasseren Kopf; wer ausserhalb des Sichtfelds ist,
 * klebt halb durchsichtig am Rand.
 */
public final class LocatorBar {
	private LocatorBar() {}

	private static final int BAR_Y = 8;
	private static final int H = 32;

	record Target(float angle, double dist, double dy, UUID face, String label) {}

	/** Liegt unsere Leiste gerade genau auf der von Minecraft? Dann zeichnet Minecraft dort keine Punkte. */
	public static boolean covers() {
		return Settings.LOCATOR.enabled && Settings.LB_STYLE.get() == 0 && Settings.LB_POS.get() == 0;
	}

	private static List<Target> targets(Minecraft mc) {
		List<Target> out = new ArrayList<>();
		Vec3 me = Gfx.camPos(mc);
		float yaw = Gfx.camYaw(mc);
		int range = Settings.LB_RANGE.get();
		for (AbstractClientPlayer p : mc.level.players()) {
			if (p == mc.player || p.isSpectator() || p.isInvisibleTo(mc.player)) {
				continue;
			}
			Vec3 pos = p.getEyePosition();
			double d = pos.distanceTo(me);
			if (d <= range) {
				out.add(new Target(angleTo(me, pos, yaw), d, pos.y - me.y, p.getUUID(), p.getName().getString()));
			}
		}
		FarPlayers.add(mc, out, range);
		// weit entfernte zuerst zeichnen, nahe liegen oben
		out.sort(Comparator.comparingDouble((Target t) -> -t.dist()));
		return out;
	}

	/** Winkel des Ziels relativ zur Blickrichtung (-180..180, negativ = links). */
	private static float angleTo(Vec3 from, Vec3 to, float yaw) {
		double dx = to.x - from.x;
		double dz = to.z - from.z;
		float targetYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
		return Mth.wrapDegrees(targetYaw - yaw);
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		if (mc.player == null || mc.level == null) {
			return;
		}
		List<Target> list = targets(mc);
		if (list.isEmpty()) {
			if (!HudEditorScreen.active) {
				return;
			}
			UUID id = mc.player.getUUID(); // Beispiel fuer Editor und Vorschau
			list = List.of(new Target(-38, 150, 0, id, "Steve"), new Target(30, 60, 20, id, "Alex"), new Target(3, 12, -8, id, mc.player.getName().getString()));
		}
		if (Settings.LB_STYLE.get() == 0) {
			onXpBar(g, list, Settings.LB_POS.get() == 1 || Preview.hud != null);
			return;
		}
		Font font = mc.font;
		int w = Settings.LB_WIDTH.get();
		HudSettings hud = Settings.LB_HUD;
		HudRenderer.begin(g, hud, w, H);
		HudRenderer.background(g, hud, w, H);
		// Leiste mit weichen Enden und Mittel-Markierung
		int half = w / 2;
		for (int i = 0; i < half; i += 2) {
			int a = (int) (0x58 * Math.min(1f, i / (half * 0.35f)));
			g.fill(i, BAR_Y, i + 2, BAR_Y + 2, (a << 24) | 0xFFFFFF);
			g.fill(w - i - 2, BAR_Y, w - i, BAR_Y + 2, (a << 24) | 0xFFFFFF);
		}
		g.fill(half - 1, BAR_Y - 2, half + 1, BAR_Y + 4, 0xC0FFFFFF);

		float fov = Settings.LB_FOV.get();
		Target center = null;
		for (Target t : list) {
			head(g, t, xOf(t, half), BAR_Y + 1);
			if (Math.abs(t.angle()) <= fov / 2f && (center == null || Math.abs(t.angle()) < Math.abs(center.angle()))) {
				center = t;
			}
		}
		int mode = Settings.LB_NAMES.get();
		if (mode != 2) {
			for (Target t : list) {
				boolean show = mode == 1 ? Math.abs(t.angle()) <= fov / 2f : t == center && Math.abs(t.angle()) < 10;
				if (!show || mode == 1 && list.size() > 6 && t != center) {
					continue;
				}
				String name = t.label();
				if (Settings.LB_DISTANCE.bool() && t.dist() < 100_000) {
					name += "  " + Math.round(t.dist()) + "m";
				}
				float s = 0.72f;
				int tw = Math.round(font.width(name) * s);
				int tx = Mth.clamp(xOf(t, half) - tw / 2, 0, Math.max(0, w - tw));
				Gfx.push(g);
				Gfx.translate(g, tx, BAR_Y + 10);
				Gfx.scale(g, s);
				Gfx.text(g, font, name, 0, 0, 0xFFFFFFFF, true);
				Gfx.pop(g);
			}
		}
		HudRenderer.end(g);
	}

	/** Mitte des Kopfes auf einer Leiste mit dieser halben Breite. */
	private static int xOf(Target t, int half) {
		float f = Settings.LB_FOV.get() / 2f;
		return Math.round(half + Mth.clamp(t.angle(), -f, f) / f * (half - 6));
	}

	/** Kopf eines Spielers, mittig auf (cx, cy). */
	private static void head(GuiGraphicsExtractor g, Target t, int cx, int cy) {
		boolean outside = Math.abs(t.angle()) > Settings.LB_FOV.get() / 2f;
		float near = (float) Mth.clamp(1.0 - t.dist() / Math.max(1, Settings.LB_RANGE.get()), 0, 1);
		float alpha = outside ? 0.45f : 0.65f + 0.35f * near;
		int big = Settings.LB_HEAD.get(), size = Math.max(5, t.dist() < 48 ? big : t.dist() < 160 ? big - 1 : big - 2);
		int x = cx - size / 2, y = cy - size / 2;
		g.fill(x - 1, y - 1, x + size + 1, y + size + 1, Draw.withAlpha(0xFF0A0A0A, alpha));
		if (!Gfx.face(g, t.face(), x, y, size)) {
			g.fill(x, y, x + size, y + size, Draw.withAlpha(0xFF8A8F99, alpha)); // Skin noch unbekannt
		}
		if (alpha < 0.99f) {
			g.fill(x, y, x + size, y + size, (int) ((1 - alpha) * 200) << 24);
		}
		if (Settings.LB_ARROWS.bool() && Math.abs(t.dy()) > 4) {
			boolean up = t.dy() > 0;
			int ay = up ? y - 5 : y + size + 2;
			for (int i = 0; i < 3; i++) {
				int row = up ? ay + i : ay + 2 - i;
				g.fill(cx - i, row, cx + i + 1, row + 1, Draw.withAlpha(0xFFFFFFFF, alpha));
			}
		}
	}

	/** Stil "XP bar": liegt wie die Locator Bar von Minecraft genau auf der Erfahrungsleiste. */
	private static void onXpBar(GuiGraphicsExtractor g, List<Target> list, boolean custom) {
		int w = custom ? Settings.LB_WIDTH.get() : 182;
		int x0 = custom ? 0 : (g.guiWidth() - w) / 2;
		int y = custom ? 4 : g.guiHeight() - 29;
		if (custom) {
			// eigene Position: im HUD-Editor verschiebbar
			HudRenderer.begin(g, Settings.LB_HUD, w, 13);
		} else {
			Gfx.push(g);
			Gfx.raise(g); // bis 1.21.5 liegt die XP-Leiste sonst davor
			Gfx.translate(g, x0, 0);
		}
		g.fill(-1, y - 1, w + 1, y + 6, 0xFF050805);
		g.fill(0, y, w, y + 5, 0xFF1F2E22);
		g.fill(0, y, w, y + 1, 0xFF2D4232);
		g.fill(0, y + 4, w, y + 5, 0xFF16211A);
		for (Target t : list) {
			head(g, t, xOf(t, w / 2), y + 2);
		}
		if (custom) {
			HudRenderer.end(g);
		} else {
			Gfx.pop(g);
		}
	}
}
