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
import java.util.Locale;
import java.util.UUID;

/**
 * Locator Bar: eine schmale Leiste, auf der man sieht, in welcher Richtung andere Spieler und die eigenen Waypoints
 * liegen. Nahe Spieler als Kopf, weit entfernte als Punkt (blasser, je weiter weg). Ausserhalb des Sichtfelds klebt
 * das Ziel halb durchsichtig am Rand. Pfeile zeigen, ob das Ziel ueber oder unter einem ist; in der Mitte (oder
 * immer) stehen Name und Entfernung darunter.
 */
public final class LocatorBar {
	private LocatorBar() {}

	private static final int BAR_Y = 7;
	private static final int H = 30;

	private record Target(float angle, double dist, double dy, int color, UUID face, String label, String abbr) {}

	/** Farbe eines Spielers: Team-Farbe, sonst aus dem Namen (immer gleich fuer denselben Spieler). */
	private static int playerColor(AbstractClientPlayer p) {
		var team = p.getTeam();
		if (team != null && team.getColor() != null && team.getColor().getColor() != null) {
			return team.getColor().getColor();
		}
		float hue = (p.getName().getString().hashCode() & 0xFFFF) / 65535f;
		return Draw.hslToRgb(hue, 0.65f, 0.62f);
	}

	private static List<Target> targets(Minecraft mc) {
		List<Target> out = new ArrayList<>();
		Vec3 me = Gfx.camPos(mc);
		float yaw = Gfx.camYaw(mc);
		int range = Settings.LB_RANGE.get();
		if (Settings.LB_PLAYERS.bool()) {
			for (AbstractClientPlayer p : mc.level.players()) {
				if (p == mc.player || p.isSpectator() || p.isInvisibleTo(mc.player)) {
					continue;
				}
				Vec3 pos = p.getEyePosition();
				double d = pos.distanceTo(me);
				if (d > range) {
					continue;
				}
				out.add(new Target(angleTo(me, pos, yaw), d, pos.y - me.y, playerColor(p), p.getUUID(),
						p.getName().getString(), null));
			}
		}
		if (Settings.LB_WAYPOINTS.bool() && Settings.WAYPOINTS.enabled) {
			for (Waypoints.Waypoint w : Waypoints.inDim(Waypoints.currentDim(mc))) {
				if (!w.visible) {
					continue;
				}
				Vec3 pos = new Vec3(w.x + 0.5, w.y + 1, w.z + 0.5);
				out.add(new Target(angleTo(me, pos, yaw), pos.distanceTo(me), pos.y - me.y, Waypoints.COLORS[Math.floorMod(w.color, Waypoints.COLORS.length)], null, w.name,
						Waypoints.abbrOf(w)));
			}
		}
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
		boolean preview = false;
		if (list.isEmpty()) {
			if (!HudEditorScreen.active) {
				return;
			}
			preview = true;
			list = List.of(new Target(-35, 40, 0, 0x5DE37A, null, "Steve", null),
					new Target(12, 180, 20, 0x55AAFF, null, "Base", "B"),
					new Target(3, 12, -8, 0xFFB347, mc.player.getUUID(), mc.player.getName().getString(), null));
		}
		if (Settings.LB_STYLE.get() == 0) {
			renderHotbar(g, mc, list);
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
		int range = Settings.LB_RANGE.get();
		Target center = null;
		for (Target t : list) {
			boolean outside = Math.abs(t.angle()) > fov / 2f;
			float a = Mth.clamp(t.angle(), -fov / 2f, fov / 2f);
			int x = Math.round(half + a / (fov / 2f) * (half - 6));
			float near = (float) Mth.clamp(1.0 - t.dist() / Math.max(1, range), 0, 1);
			float alpha = outside ? 0.35f : 0.5f + 0.5f * near;
			int size = t.dist() < 48 ? 9 : t.dist() < 160 ? 7 : 5;
			int iy = BAR_Y + 1 - size / 2;
			int col = 0xFF000000 | t.color();
			if (t.abbr() != null) {
				// Waypoint: Raute in seiner Farbe
				diamond(g, x, BAR_Y + 1, size / 2 + 1, Draw.withAlpha(col, alpha));
			} else if (Settings.LB_HEADS.bool() && t.dist() < 160 && t.face() != null) {
				g.fill(x - size / 2 - 1, iy - 1, x - size / 2 + size + 1, iy + size + 1, Draw.withAlpha(col, alpha));
				if (!Gfx.face(g, t.face(), x - size / 2, iy, size)) {
					g.fill(x - size / 2, iy, x - size / 2 + size, iy + size, Draw.withAlpha(col, alpha));
				}
				if (alpha < 0.99f) {
					g.fill(x - size / 2, iy, x - size / 2 + size, iy + size, ((int) ((1 - alpha) * 200) << 24));
				}
			} else {
				dot(g, x, BAR_Y + 1, size / 2 + 1, Draw.withAlpha(col, alpha));
			}
			if (Settings.LB_ARROWS.bool() && Math.abs(t.dy()) > 4) {
				int ay = t.dy() > 0 ? iy - 4 : iy + size + 2;
				arrow(g, x, ay, t.dy() > 0, Draw.withAlpha(0xFFFFFFFF, alpha));
			}
			if (!outside && (center == null || Math.abs(t.angle()) < Math.abs(center.angle()))) {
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
				float a = Mth.clamp(t.angle(), -fov / 2f, fov / 2f);
				int x = Math.round(half + a / (fov / 2f) * (half - 6));
				String name = t.label();
				if (Settings.LB_DISTANCE.bool()) {
					name += "  " + Math.round(t.dist()) + "m";
				}
				float s = 0.72f;
				int tw = Math.round(font.width(name) * s);
				int tx = Mth.clamp(x - tw / 2, 0, w - tw);
				Gfx.push(g);
				Gfx.translate(g, tx, BAR_Y + 9);
				Gfx.scale(g, s);
				Gfx.text(g, font, name, 0, 0, 0xFFFFFFFF, true);
				Gfx.pop(g);
			}
		}
		HudRenderer.end(g);
	}

	/**
	 * Stil "Hotbar": liegt wie die Locator Bar von Minecraft genau auf der Erfahrungsleiste (dunkelgruene Leiste,
	 * bunte Quadrate mit dunklem Rand). Die Levelzahl darueber bleibt sichtbar.
	 */
	private static void renderHotbar(GuiGraphicsExtractor g, Minecraft mc, List<Target> list) {
		int gw = g.guiWidth();
		int w = 182;
		int x0 = (gw - w) / 2;
		int y = g.guiHeight() - 29;
		g.fill(x0 - 1, y - 1, x0 + w + 1, y + 6, 0xFF050805);
		g.fill(x0, y, x0 + w, y + 5, 0xFF1F2E22);
		g.fill(x0, y, x0 + w, y + 1, 0xFF2D4232);
		g.fill(x0, y + 4, x0 + w, y + 5, 0xFF16211A);
		float fov = Settings.LB_FOV.get();
		int range = Settings.LB_RANGE.get();
		int half = w / 2;
		Target center = null;
		for (Target t : list) {
			boolean outside = Math.abs(t.angle()) > fov / 2f;
			float a = Mth.clamp(t.angle(), -fov / 2f, fov / 2f);
			int cx = x0 + Math.round(half + a / (fov / 2f) * (half - 5));
			float near = (float) Mth.clamp(1.0 - t.dist() / Math.max(1, range), 0, 1);
			float alpha = outside ? 0.45f : 0.6f + 0.4f * near;
			int size = t.dist() < 160 ? 7 : 5;
			int sx = cx - size / 2;
			int sy = y + 2 - size / 2;
			int col = 0xFF000000 | t.color();
			g.fill(sx - 1, sy - 1, sx + size + 1, sy + size + 1, Draw.withAlpha(0xFF0A0A0A, alpha));
			boolean head = t.abbr() == null && Settings.LB_HEADS.bool() && t.face() != null && t.dist() < 48;
			if (!head || !Gfx.face(g, t.face(), sx, sy, size)) {
				g.fill(sx, sy, sx + size, sy + size, Draw.withAlpha(col, alpha));
				// heller Rand oben links wie ein kleiner Block
				g.fill(sx, sy, sx + size, sy + 1, Draw.withAlpha(0xFFFFFFFF, alpha * 0.35f));
				g.fill(sx, sy, sx + 1, sy + size, Draw.withAlpha(0xFFFFFFFF, alpha * 0.2f));
				g.fill(sx, sy + size - 1, sx + size, sy + size, Draw.withAlpha(0xFF000000, alpha * 0.3f));
			}
			if (Settings.LB_ARROWS.bool() && Math.abs(t.dy()) > 4) {
				int ay = t.dy() > 0 ? sy - 5 : sy + size + 2;
				arrow(g, cx, ay, t.dy() > 0, Draw.withAlpha(0xFFFFFFFF, alpha));
			}
			if (!outside && (center == null || Math.abs(t.angle()) < Math.abs(center.angle()))) {
				center = t;
			}
		}
		int mode = Settings.LB_NAMES.get();
		if (mode != 2 && center != null && (mode == 1 || Math.abs(center.angle()) < 10)) {
			String name = center.label() + (Settings.LB_DISTANCE.bool() ? "  " + Math.round(center.dist()) + "m" : "");
			Font font = mc.font;
			float s = 0.75f;
			int tw = Math.round(font.width(name) * s);
			float a = Mth.clamp(center.angle(), -fov / 2f, fov / 2f);
			int cx = x0 + Math.round(half + a / (fov / 2f) * (half - 5));
			int tx = Mth.clamp(cx - tw / 2, x0, x0 + w - tw);
			int ty = y - 18; // ueber Herzen/Hunger nicht, sondern knapp ueber der Levelzahl
			if (mc.player != null && !mc.player.isCreative() && !mc.player.isSpectator()) {
				ty = y - 30;
			}
			Gfx.push(g);
			Gfx.translate(g, tx, ty);
			Gfx.scale(g, s);
			Gfx.text(g, font, name, 0, 0, 0xFFFFFFFF, true);
			Gfx.pop(g);
		}
	}

	private static void dot(GuiGraphicsExtractor g, int cx, int cy, int r, int argb) {
		for (int dy = -r; dy <= r; dy++) {
			int dx = (int) Math.round(Math.sqrt(r * r - dy * dy + 0.3));
			g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, argb);
		}
	}

	private static void diamond(GuiGraphicsExtractor g, int cx, int cy, int r, int argb) {
		for (int dy = -r; dy <= r; dy++) {
			int dx = r - Math.abs(dy);
			g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, argb);
		}
	}

	private static void arrow(GuiGraphicsExtractor g, int cx, int y, boolean up, int argb) {
		for (int i = 0; i < 3; i++) {
			int row = up ? y + i : y + 2 - i;
			g.fill(cx - i, row, cx + i + 1, row + 1, argb);
		}
	}

	static String fmt(double d) {
		return String.format(Locale.ROOT, "%.0f", d);
	}
}
