package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * Der Bildschirm von Watch Together in der Welt, bedient wie ein Fenster am PC: Leiste oben zum Verschieben, Raender und Ecken zum
 * Groesserziehen. Geht mit dem Fadenkreuz (Taste halten und umschauen) und mit der Maus.
 */
final class TvWindow {
	/** Bildschirm in der Welt: Mitte unten, Drehung in Grad, Ort. */
	record Place(double x, double y, double z, float yaw, Object level) {}

	/** Was gezogen wird: Stelle am Fenster, Abstand vom Auge, wie es vorher stand; key = null heisst mit der Maus. */
	private record Drag(int zone, double lx, double ly, float turn, Place from, float size, KeyMapping key) {}

	static final int NONE = 0, PAGE = 1, MOVE = 2, CLOSE = 3, MENU = 4, SIZE = 16;
	private static final int L = 1, R = 2, T = 4, B = 8;
	static final int MIN = 1, MAX = 40;

	static Place place;
	/** Breite waehrend des Ziehens, sonst -1 (dann gilt die Einstellung). */
	private static float live = -1;
	private static Drag drag;
	private static double far;
	/** Abstand vom Auge: Leiste und Griffe wachsen mit, damit man sie auch von weitem leicht trifft. */
	private static float away = 4;
	/** Was gerade unter dem Zeiger ist (fuer Leiste, Rand und Mauszeiger). */
	private static int hover;

	private TvWindow() {}

	static float size() {
		return live > 0 ? live : Settings.TV_SIZE.get() / 10f;
	}

	static float high() {
		return size() * 9 / 16;
	}

	static float edge() {
		return 0.05f + size() * 0.006f;
	}

	private static float bar() {
		return Math.min(size() * 0.24f, Math.max(0.24f, Math.max(size() * 0.1f, away * 0.075f)));
	}

	private static float reach() {
		return Math.min(size() * 0.16f, Math.max(0.15f, Math.max(size() * 0.045f, away * 0.04f)));
	}

	static boolean here(Minecraft mc) {
		return place != null && place.level == mc.level && mc.player != null && Settings.TV.enabled && Tv.running() && Settings.TV_WHERE.get() == 1;
	}

	static boolean dragging() {
		return drag != null;
	}

	// ---------- wo zeigt es hin ----------

	/** Bloecke bis zur naechsten Stelle vom Bild. */
	static double distance(Vec3 cam) {
		double a = Math.toRadians(place.yaw), x = cam.x - place.x, z = cam.z - place.z, side = x * Math.cos(a) + z * Math.sin(a), front = z * Math.cos(a) - x * Math.sin(a), up = cam.y - place.y;
		side = Math.max(0, Math.abs(side) - size() / 2);
		up = Math.max(0, Math.max(-up, up - high()));
		return Math.sqrt(side * side + front * front + up * up);
	}

	/** Stelle auf der Ebene des Fensters: Bloecke nach rechts und nach oben ab Mitte unten, Entfernung. null = daneben oder von hinten. */
	private static double[] local(Minecraft mc, Vec3 eye, Place p, double sx, double sy) {
		if (!mc.options.getCameraType().isFirstPerson()) {
			return null;
		}
		double a = Math.toRadians(p.yaw);
		Vec3 n = new Vec3(-Math.sin(a), 0, Math.cos(a)), o = new Vec3(p.x, p.y, p.z).add(n.scale(0.03));
		Vec3 q = eye.subtract(o).dot(n) <= 0 ? null : WorldLabels.hit(mc, eye, sx, sy, o, n);
		return q == null ? null : new double[]{(q.x - o.x) * Math.cos(a) + (q.z - o.z) * Math.sin(a), q.y - o.y, q.distanceTo(eye)};
	}

	/** sx, sy: 0..1 vom Bild. */
	static double[] local(Minecraft mc, double sx, double sy) {
		double[] l = here(mc) ? local(mc, mc.player.getEyePosition(1f), place, sx, sy) : null;
		return l == null || l[2] > 8 + size() * 2.5 ? null : l;
	}

	static int zone(double[] l) {
		if (l == null) {
			return NONE;
		}
		double w = size() / 2, h = high(), e = edge(), r = reach(), top = h + e + bar(), x = l[0], y = l[1];
		if (Math.abs(x) <= w && y >= 0 && y <= h) {
			return PAGE;
		}
		if (Math.abs(x) > w + e + r || y < -e - r || y > top + r) {
			return NONE;
		}
		int z = (x < -w ? L : x > w ? R : 0) | (y < 0 ? B : y > top - bar() * 0.06 ? T : 0);
		if (z == 0) {
			return y <= h + e ? MOVE : x > w - bar() ? CLOSE : x > w - bar() * 2 ? MENU : MOVE;
		}
		double c = Math.max(r * 2.2, size() * 0.14); // an den Ecken nicht so genau zielen muessen
		if ((z & (L | R)) == 0) {
			z |= x < -w + c ? L : x > w - c ? R : 0;
		}
		if ((z & (T | B)) == 0) {
			z |= y < c ? B : y > top - c ? T : 0;
		}
		return SIZE | z;
	}

	// ---------- ziehen ----------

	/** Hier anfassen; whole = auch das Bild selbst verschiebt (HUD-Editor). true = erledigt. */
	static boolean grab(Minecraft mc, double sx, double sy, KeyMapping key, boolean whole) {
		double[] l = local(mc, sx, sy);
		int z = zone(l);
		if (z == PAGE && whole) {
			z = MOVE;
		}
		if (z == CLOSE) {
			Tv.close();
			if (mc.gui.screen() instanceof TvScreen) {
				mc.gui.setScreen(null);
			}
			return true;
		}
		if (z == MENU) {
			mc.gui.setScreen(new TvScreen(null));
			return true;
		}
		if (z == NONE || z == PAGE) {
			return false;
		}
		far = l[2];
		drag = new Drag(z, l[0], l[1], place.yaw - turn(WorldLabels.ray(mc, sx, sy)), place, size(), key);
		return true;
	}

	static boolean drop() {
		if (drag == null) {
			return false;
		}
		drag = null;
		if (live > 0) {
			Settings.TV_SIZE.set(Math.round(live * 10));
			live = -1;
			Settings.save();
		}
		return true;
	}

	/** Mausrad beim Verschieben: naeher heran oder weiter weg. */
	static boolean wheel(double dy) {
		if (drag == null) {
			return false;
		}
		far = Math.max(1.2, Math.min(MAX, far * (1 + 0.12 * Math.signum(dy))));
		return true;
	}

	private static float turn(Vec3 v) {
		return (float) Math.toDegrees(Math.atan2(-v.x, v.z));
	}

	private static double[] mouse(Minecraft mc) {
		return new double[]{mc.mouseHandler.xpos() / Math.max(1, mc.getWindow().getScreenWidth()), mc.mouseHandler.ypos() / Math.max(1, mc.getWindow().getScreenHeight())};
	}

	/** Vor jedem gezeichneten Bild: dem Zeiger folgen und merken, worauf er zeigt. */
	static void frame(Minecraft mc, Vec3 cam) {
		boolean editor = mc.gui.screen() instanceof HudEditorScreen, page = mc.gui.screen() instanceof TvScreen s && s.inWorld;
		double[] at = editor || page ? mouse(mc) : new double[]{0.5, 0.5};
		Drag d = drag;
		if (d != null && (d.key == null ? !editor && !page : mc.gui.screen() != null || !ClientModule.isDown(mc.getWindow().handle(), KeyMappingHelper.getBoundKeyOf(d.key)))) {
			drop();
			d = null;
		}
		if (d == null) {
			away = (float) Math.max(1, Math.min(30, distance(cam)));
			hover = editor || page ? zone(local(mc, at[0], at[1])) : mc.gui.screen() == null && Tv.aimed() ? zone(local(mc, 0.5, 0.5)) : NONE;
			if (editor && hover == PAGE) {
				hover = MOVE;
			}
		} else if (d.zone == MOVE) {
			move(mc, cam, d, WorldLabels.ray(mc, at[0], at[1]));
		} else {
			resize(mc, cam, d, at);
		}
		cursor(mc, editor || page ? hover : NONE);
	}

	private static void move(Minecraft mc, Vec3 cam, Drag d, Vec3 ray) {
		Vec3 q = cam.add(ray.scale(far));
		float yaw = turn(ray) + d.turn;
		BlockHitResult b = mc.level.clip(new ClipContext(cam, cam.add(ray.scale(far + 1.5)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
		if (b.getType() == HitResult.Type.BLOCK) {
			var f = b.getDirection();
			Vec3 to = b.getLocation().add(f.getStepX() * 0.09, f.getStepY() * 0.09, f.getStepZ() * 0.09);
			if (f.getAxis().isHorizontal()) { // an die Wand haengen
				q = to;
				yaw = f.toYRot();
			} else if (to.distanceTo(cam) < far) {
				q = to;
			}
		}
		double a = Math.toRadians(yaw);
		place = new Place(q.x - Math.cos(a) * d.lx, q.y - d.ly, q.z - Math.sin(a) * d.lx, yaw, mc.level);
	}

	/** Die Form bleibt 16:9, die gegenueberliegende Seite bleibt stehen. */
	private static void resize(Minecraft mc, Vec3 cam, Drag d, double[] at) {
		double[] l = local(mc, cam, d.from, at[0], at[1]);
		if (l == null) {
			return;
		}
		double dx = l[0] - d.lx, dy = l[1] - d.ly, s = d.size, h = s * 9 / 16, to = 0;
		if ((d.zone & R) != 0) {
			to = Math.max(to, s + dx);
		}
		if ((d.zone & L) != 0) {
			to = Math.max(to, s - dx);
		}
		if ((d.zone & T) != 0) {
			to = Math.max(to, (h + dy) * 16 / 9);
		}
		if ((d.zone & B) != 0) {
			to = Math.max(to, (h - dy) * 16 / 9);
		}
		to = Math.max(MIN, Math.min(MAX, to));
		live = (float) to;
		double x = (d.zone & R) != 0 ? (to - s) / 2 : (d.zone & L) != 0 ? (s - to) / 2 : 0, y = (d.zone & B) != 0 ? h - to * 9 / 16 : 0, a = Math.toRadians(d.from.yaw);
		place = new Place(d.from.x + Math.cos(a) * x, d.from.y + y, d.from.z + Math.sin(a) * x, d.from.yaw, d.from.level);
	}

	// ---------- zeichnen ----------

	/** Leiste, Knoepfe und heller Rand, sobald man auf das Fenster zeigt (Pose steht schon Mitte unten). */
	static void draw(PoseStack.Pose pose, VertexConsumer to) {
		if (hover == NONE && drag == null) {
			return;
		}
		int z = drag != null ? drag.zone : hover;
		Emit o = new Emit(to, pose);
		float w = size() / 2, h = high(), e = edge(), b = bar(), y = h + e, top = y + b, m = y + b / 2;
		quad(o, -w - e, y, w + e, top, -0.06f, 0.02f, 0xFF26262C);
		boolean hot = z == MOVE;
		float gw = Math.min(w * 0.34f, b * 2.2f), gh = b * (hot ? 0.13f : 0.1f);
		quad(o, -gw, m - gh, gw, m + gh, 0.02f, 0.032f, hot ? 0xFFFFFFFF : 0xFF85858F);
		// Schliessen
		if (z == CLOSE) {
			quad(o, w - b, y, w + e, top, 0.02f, 0.026f, 0xFFE5484D);
		}
		float cx = w - b / 2 + e / 2, k = b * 0.2f, t = b * 0.035f;
		int c = z == CLOSE ? 0xFFFFFFFF : 0xFFC8C8D0;
		stroke(o, cx - k, m - k, cx + k, m + k, t, c);
		stroke(o, cx - k, m + k, cx + k, m - k, t, c);
		// Menue: drei Punkte
		if (z == MENU) {
			quad(o, w - b * 2, y, w - b, top, 0.02f, 0.026f, 0xFF44444E);
		}
		for (int i = -1; i <= 1; i++) {
			float px = w - b * 1.5f + i * b * 0.2f, r = b * 0.05f;
			quad(o, px - r, m - r, px + r, m + r, 0.02f, 0.034f, z == MENU ? 0xFFFFFFFF : 0xFFC8C8D0);
		}
		// Griffe zum Groesserziehen: dicke Winkel an den Ecken, ein Balken in der Mitte jeder Seite
		float gr = Math.max(e * 1.1f, reach() * 0.42f), gl = Math.min(size() * 0.2f, Math.max(reach() * 2.2f, size() * 0.09f)), x = w + e;
		for (int i = 0; i < 4; i++) {
			int sx = i % 2 == 0 ? -1 : 1, sy = i < 2 ? -1 : 1, me = (sx < 0 ? L : R) | (sy < 0 ? B : T);
			int col = (z & SIZE) != 0 && (z & 15) == me ? 0xFFFFFFFF : 0xFFA6A6B0;
			float cy = sy < 0 ? -e : top, ox = x + gr;
			flat(o, sx * ox, cy + sy * gr, sx * (ox - gl), cy, col);
			flat(o, sx * ox, cy + sy * gr, sx * x, cy + sy * (gr - gl), col);
		}
		float mid = (top - e) / 2, half = gl * 0.7f;
		flat(o, -x - gr, mid - half, -x - gr * 0.25f, mid + half, z == (SIZE | L) ? 0xFFFFFFFF : 0xFFA6A6B0);
		flat(o, x + gr * 0.25f, mid - half, x + gr, mid + half, z == (SIZE | R) ? 0xFFFFFFFF : 0xFFA6A6B0);
		flat(o, -half, -e - gr, half, -e - gr * 0.25f, z == (SIZE | B) ? 0xFFFFFFFF : 0xFFA6A6B0);
		if ((z & SIZE) != 0) {
			float g = e * 0.8f;
			if ((z & L) != 0) {
				quad(o, -w - e, -e, -w - e + g, top, 0.02f, 0.04f, 0xFFFFFFFF);
			}
			if ((z & R) != 0) {
				quad(o, w + e - g, -e, w + e, top, 0.02f, 0.04f, 0xFFFFFFFF);
			}
			if ((z & T) != 0) {
				quad(o, -w - e, top - g, w + e, top, 0.02f, 0.04f, 0xFFFFFFFF);
			}
			if ((z & B) != 0) {
				quad(o, -w - e, -e, w + e, -e + g, 0.02f, 0.04f, 0xFFFFFFFF);
			}
		}
	}

	private static void quad(Emit o, float x0, float y0, float x1, float y1, float z0, float z1, int c) {
		Tv.box(o, x0, y0, z0, x1, y1, z1, c, 0xF000F0);
	}

	private static void flat(Emit o, float x0, float y0, float x1, float y1, int c) {
		quad(o, Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1), Math.max(y0, y1), -0.02f, 0.045f, c);
	}

	/** Schraeger Strich von a nach b, t = halbe Dicke. */
	private static void stroke(Emit o, float ax, float ay, float bx, float by, float t, int c) {
		float dx = bx - ax, dy = by - ay, l = (float) Math.sqrt(dx * dx + dy * dy), nx = -dy / l * t, ny = dx / l * t;
		float[][] p = {{ax + nx, ay + ny}, {ax - nx, ay - ny}, {bx - nx, by - ny}, {bx + nx, by + ny}};
		for (float[] q : p) {
			o.put(q[0], q[1], 0.034f, c, 0.5f, 0.5f, OverlayTexture.NO_OVERLAY, 0xF000F0, 0, 0, 1);
		}
	}

	// ---------- Mauszeiger ----------

	private static final long[] CURSORS = new long[8];
	private static int shape;

	/** Am PC-Mauszeiger sieht man, was man ziehen kann. */
	static void cursor(Minecraft mc, int z) {
		int s = z == MOVE ? 1 : z == CLOSE || z == MENU ? 2 : (z & SIZE) == 0 ? 0 : slant(z) == 0 ? (z & (L | R)) != 0 ? 3 : 4 : slant(z) > 0 ? 5 : 6;
		if (s == shape) {
			return;
		}
		shape = s;
		if (s > 0 && CURSORS[s] == 0) {
			CURSORS[s] = GLFW.glfwCreateStandardCursor(new int[]{0, GLFW.GLFW_RESIZE_ALL_CURSOR, GLFW.GLFW_POINTING_HAND_CURSOR, GLFW.GLFW_RESIZE_EW_CURSOR, GLFW.GLFW_RESIZE_NS_CURSOR,
					GLFW.GLFW_RESIZE_NESW_CURSOR, GLFW.GLFW_RESIZE_NWSE_CURSOR}[s]);
		}
		GLFW.glfwSetCursor(mc.getWindow().handle(), CURSORS[s]);
	}

	/** 1 = Ecke unten links oder oben rechts, -1 = die anderen, 0 = keine Ecke. */
	private static int slant(int z) {
		boolean side = (z & (L | R)) != 0, up = (z & (T | B)) != 0;
		return !side || !up ? 0 : (z & L) != 0 == ((z & B) != 0) ? 1 : -1;
	}

	/** Statt des Pfeils am Fadenkreuz: Doppelpfeil in die Richtung, in die man ziehen kann. false = normaler Pfeil. */
	static boolean arrows(GuiGraphicsExtractor g) {
		int z = drag != null ? drag.zone : hover;
		if (z != MOVE && (z & SIZE) == 0) {
			return false;
		}
		int s = slant(z);
		if (z == MOVE) {
			arrow(g, 0);
			arrow(g, 90);
		} else {
			arrow(g, s == 0 ? (z & (L | R)) != 0 ? 0 : 90 : s > 0 ? -45 : 45);
		}
		return true;
	}

	private static void arrow(GuiGraphicsExtractor g, float turn) {
		Gfx.push(g);
		Gfx.rotate(g, turn);
		for (int k = 0; k < 2; k++) {
			int o = 1 - k, c = k == 0 ? 0xFF101013 : 0xFFFFFFFF;
			g.fill(-7 - o, -o, 7 + o, 1 + o, c);
			for (int i = 0; i < 4; i++) {
				g.fill(-9 + i - o, -i - o, -8 + i + o, i + 1 + o, c);
				g.fill(8 - i - o, -i - o, 9 - i + o, i + 1 + o, c);
			}
		}
		Gfx.pop(g);
	}

	static String hint() {
		int z = drag != null ? drag.zone : hover;
		return z == MOVE ? "Hold and drag to move" : z == CLOSE ? "Close" : z == MENU ? "Open the menu" : (z & SIZE) != 0 ? "Hold and drag to resize" : "Click to use the mouse";
	}

	static int hover() {
		return hover;
	}
}
