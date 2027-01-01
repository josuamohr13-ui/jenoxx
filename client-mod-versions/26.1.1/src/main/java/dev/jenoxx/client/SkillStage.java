package dev.jenoxx.client;

import org.joml.Matrix4f;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Die kleine Buehne vom Skill Trainer: Figuren, Bloecke und Gegenstaende, gemalt mit {@link Raster} (laeuft nebenbei). */
final class SkillStage {
	private static final Map<String, TexturePack.Tex> TEX = new ConcurrentHashMap<>();
	private static final TexturePack.Tex WHITE = new TexturePack.Tex("white", 64, 64, fill(0xFFFFFFFF));
	private static final String[] BLOCKS = {"block/grass_block_top", "block/grass_block_side", "block/stone", "block/oak_planks", "block/white_wool", "block/red_wool", "block/obsidian", "block/water_still", "block/smooth_stone", "block/dirt", "block/glass", "block/grass_block_side_overlay", "block/diamond_block", "block/oak_log", "block/oak_leaves"};
	private static final String[] ITEMS = {"diamond_sword", "diamond_axe", "mace", "iron_spear", "trident", "totem_of_undying", "wind_charge", "water_bucket", "bucket", "bow", "arrow", "white_wool", "fishing_rod", "fishing_rod_cast", "end_crystal", "ender_pearl"};

	private static final TexturePack.Tex SHADE = shade();

	private final Raster r;
	private Matrix4f cam = new Matrix4f();
	/** Blick aus den eigenen Augen: erst wird die Szene nur angesehen (r = null), dann von dort gemalt. */
	private boolean eyes, grounded;
	private Body self, other;
	private final java.util.List<double[]> tops = new java.util.ArrayList<>();
	private static volatile boolean slim;
	private static SkinTools.Skin mine;

	/** Eine Figur. Winkel in Grad; rArm / lArm: NaN = haengt normal. */
	static final class Body {
		double x, y, z;
		float yaw, pitch, walk, step, rArm = Float.NaN, lArm = Float.NaN, twist, hurt;
		boolean sneak, shield, thrust;
		String item, off;
		int look;

		Body(double x, double y, double z, float yaw) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.yaw = yaw;
		}
	}

	private SkillStage(Raster r) {
		this.r = r;
	}

	private static int[] fill(int c) {
		int[] a = new int[64 * 64];
		java.util.Arrays.fill(a, c);
		return a;
	}

	/** Weicher runder Schatten. */
	private static TexturePack.Tex shade() {
		int[] a = new int[64 * 64];
		for (int i = 0; i < a.length; i++) {
			double d = Math.hypot(i % 64 - 31.5, i / 64 - 31.5) / 32;
			a[i] = (int) (115 * Math.max(0, Math.min(1, (1 - d) * 1.9))) << 24;
		}
		return new TexturePack.Tex("shade", 64, 64, a);
	}

	/** Die eigene Figur traegt den eigenen Skin, sobald er geladen ist. */
	static void mine() {
		SkinTools.Skin s = ItemFigure.skin();
		if (s != null && s != mine && s.width() == 64 && s.height() == 64) {
			mine = s;
			slim = s.slim();
			TEX.put("me", new TexturePack.Tex("me", 64, 64, s.argb()));
		}
	}

	/** Bilder holen (im Spiel-Faden). */
	static void prepare() {
		TEX.clear();
		for (String b : BLOCKS) {
			load(b, b);
		}
		for (String i : ITEMS) {
			load("item/" + i, "item/" + i);
		}
		load("me", "entity/player/wide/steve");
		mine = null;
		slim = false;
		mine();
		load("other", "entity/player/wide/zuri");
	}

	private static void load(String key, String id) {
		if (TexturePack.exists("minecraft:" + id)) {
			TexturePack.Tex t = TexturePack.current("minecraft:" + id);
			if (t != null) {
				TEX.put(key, t);
			}
		}
	}

	// ---------- Vorschau im Mod-Menue ----------

	private static final LiveImage LIVE = new LiveImage();
	private static long loaded;

	/** Bewegtes Bild fuer Skill Trainer und Connected Textures; gibt die Beschriftung zurueck. */
	static String preview(net.minecraft.client.gui.GuiGraphicsExtractor g, String id, int x, int y, int w, int h) {
		long now = System.currentTimeMillis();
		if (now - loaded > 20_000) {
			prepare();
			loaded = now;
		}
		if (id.equals("skill_trainer")) {
			Skills.Lesson l = Skills.byId(new String[] {"crit", "speed", "stunslam", "windmace"}[(int) (now / 4600 % 4)]);
			mine();
			double t = Math.min(l.length(), now % 4600 / 1000.0);
			LIVE.draw(g, x, y, w, h, 480, (pw, ph) -> paint(l, t, pw, ph, 14f * pw / w));
			return l.title();
		}
		boolean on = now / 1800 % 2 == 0;
		LIVE.draw(g, x, y, w, h, 480, (pw, ph) -> wall(on, pw, ph, 14f * pw / w));
		return on ? "Connected Textures" : "Normal";
	}

	private static int[] wall(boolean on, int w, int h, float rad) {
		Raster r = new Raster(w * 2, h * 2).clear(38);
		SkillStage s = new SkillStage(r);
		s.view(-1.6, 3.2, 7.4, 0, 0.9, 0);
		boolean grass = on && Settings.CT_GRASS.get() > 0;
		for (int x = -5; x < 6; x++) {
			for (int z = -4; z < 4; z++) {
				int y = z < -1 ? 1 : z < 1 ? 0 : -1;
				s.top(x, y, z, "block/grass_block_top", 0xFF8CC06A);
				if (z == -2 || z == 0 || z == 3) {
					if (grass && z != 3) {
						s.side(x, y - 1, z + 1, x + 1, z + 1, "block/grass_block_top", 0xFF8CC06A);
					} else {
						s.side(x, y - 1, z + 1, x + 1, z + 1, "block/grass_block_side", -1);
						s.side(x, y - 1, z + 1.002, x + 1, z + 1.002, "block/grass_block_side_overlay", 0xFF8CC06A);
					}
				}
			}
		}
		for (int x = 0; x < 3; x++) {
			for (int y = 0; y < 2; y++) {
				s.pane(-2.4 + x, y, 0.4, "block/glass", on && Settings.CT_GLASS.bool(), x > 0, x < 2, y > 0, y < 1);
				s.pane(1.1 + x, y, 0.4, "block/diamond_block", on && Settings.CT_METAL.bool(), x > 0, x < 2, y > 0, y < 1);
			}
		}
		return finish(r.half(), w, h, rad);
	}

	/** Eine Blockseite; mit on fehlt der Rand, wo ein gleicher Block daneben ist. */
	private void pane(double x, double y, double z, String tex, boolean on, boolean left, boolean right, boolean below, boolean above) {
		TexturePack.Tex t = TEX.getOrDefault(tex, WHITE);
		float n = t.w(), e = 1 / 16f;
		float[] c = {0, e, 1 - e, 1};
		for (int i = 0; i < 3; i++) {
			for (int k = 0; k < 3; k++) { // k = 0 unten
				float mu = !on ? 0 : i == 0 && left ? e : i == 2 && right ? -e : 0, mv = !on ? 0 : k == 0 && below ? e : k == 2 && above ? -e : 0;
				float x0 = (float) x + c[i], x1 = (float) x + c[i + 1], y0 = (float) y + c[k], y1 = (float) y + c[k + 1];
				float u0 = (c[i] + mu) * n, u1 = (c[i + 1] + mu) * n, v0 = (1 - c[k + 1] - mv) * n, v1 = (1 - c[k] - mv) * n;
				r.quad(cam, new float[] {x0, y1, (float) z, x0, y0, (float) z, x1, y0, (float) z, x1, y1, (float) z}, new float[] {u0, v0, u0, v1, u1, v1, u1, v0}, t, -1, true, 0);
			}
		}
	}

	static boolean has(String item) {
		return TEX.containsKey("item/" + item);
	}

	static int[] paint(Skills.Lesson l, double t, int w, int h, float rad) {
		return paint(l, t, w, h, rad, false);
	}

	/** eyes: so, wie man es selbst im Spiel sieht. */
	static int[] paint(Skills.Lesson l, double t, int w, int h, float rad, boolean eyes) {
		Raster r = new Raster(w * 2, h * 2).clear(eyes ? 62 : 38);
		SkillStage s = new SkillStage(r);
		if (eyes) {
			SkillStage look = new SkillStage(null);
			l.scene().draw(look, t);
			s.eye(look, l.cat() == 0);
		}
		l.scene().draw(s, t);
		if (!s.grounded) {
			s.land(-22, 24, -24, eyes ? 20 : 6, -9);
		}
		for (int i = 0; i < 5; i++) {
			s.cloud(-26 + i * 13 + (i * 7 % 5), 13 + i % 3 * 2, -38 + i % 2 * 7, 7 + i % 3 * 2);
		}
		return finish(r.half(), w, h, rad);
	}

	private static int[] finish(int[] px, int w, int h, float rad) {
		// Himmel und runde Ecken
		for (int y = 0; y < h; y++) {
			float k = y / (float) h;
			int sky = 0xFF000000 | (int) (96 + 96 * k) << 16 | (int) (154 + 62 * k) << 8 | (int) (232 + 20 * k);
			for (int x = 0; x < w; x++) {
				int o = y * w + x, a = px[o] >>> 24;
				int c = a == 255 ? px[o] : 0xFF000000 | mix(px[o] >> 16, sky >> 16, a) << 16 | mix(px[o] >> 8, sky >> 8, a) << 8 | mix(px[o], sky, a);
				float cover = PreviewScene.cover(x + 0.5f, y + 0.5f, w, h, rad);
				px[o] = Math.round(255 * cover) << 24 | c & 0xFFFFFF;
			}
		}
		return px;
	}

	private static int mix(int a, int b, int k) {
		return ((a & 255) * k + (b & 255) * (255 - k)) / 255;
	}

	/** Kamera: von wo, wohin. */
	void view(double x, double y, double z, double tx, double ty, double tz) {
		if (eyes) {
			return;
		}
		cam = new Matrix4f().lookAt((float) x, (float) y, (float) z, (float) tx, (float) ty, (float) tz, 0, 1, 0);
	}

	/** Kamera in den Kopf der eigenen Figur; im Kampf schaut sie den anderen an. */
	private void eye(SkillStage seen, boolean aim) {
		Body b = seen.self;
		if (b == null) {
			return;
		}
		double x = b.x, y = b.y + (b.sneak ? 1.35 : 1.62) + Math.abs(Math.sin(b.walk / 2)) * 0.05 * b.step, z = b.z, yaw = Math.toRadians(b.yaw), pitch = Math.toRadians(Math.max(b.pitch, 12));
		double dx = -Math.sin(yaw) * Math.cos(pitch), dy = -Math.sin(pitch), dz = Math.cos(yaw) * Math.cos(pitch);
		if (aim && seen.other != null) {
			dx = seen.other.x - x;
			dy = seen.other.y + 1.2 - y;
			dz = seen.other.z - z;
			double flat = Math.hypot(dx, dz);
			if (flat < 1.1) { // fast darueber: nicht durch den Kopf schauen
				dx = dx / Math.max(0.01, flat) * 1.1;
				dz = dz / Math.max(0.01, flat) * 1.1;
			}
		}
		if (Math.hypot(dx, dz) < 0.02) {
			dx = -Math.sin(yaw) * 0.02;
			dz = Math.cos(yaw) * 0.02;
		}
		view(x, y, z, x + dx, y + dy, z + dz);
		eyes = true;
	}

	// ---------- Welt ----------

	void ground(int x0, int x1, int z0, int z1) {
		grounded = true;
		land(x0 - 12, x1 + 12, z0 - 14, eyes ? z1 + 12 : z1, 0);
	}

	/** Wiese mit Baeumen am Rand. */
	private void land(int x0, int x1, int z0, int z1, int y) {
		for (int x = x0; x < x1; x++) {
			for (int z = z0; z < z1; z++) {
				top(x, y, z, "block/grass_block_top", (x + z & 1) == 0 ? 0xFF8CC06A : 0xFF84B862);
				if (z == z1 - 1) {
					side(x, y - 1, z + 1, x + 1, z + 1, "block/grass_block_side", -1);
				}
			}
		}
		int[][] trees = {{-15, -12, 5}, {-9, -15, 6}, {-3, -18, 5}, {3, -14, 4}, {8, -17, 6}, {14, -12, 5}, {19, -16, 6}, {-20, -17, 6}, {17, -3, 5}, {20, 5, 5}, {-17, -2, 5}, {-19, 6, 5}, {-6, 13, 5}, {6, 14, 5}};
		for (int[] t : trees) {
			if (t[1] + 2 < z1 && t[1] - 2 >= z0 && t[0] - 2 >= x0 && t[0] + 2 < x1) {
				tree(t[0], y, t[1], t[2]);
			}
		}
	}

	private void tree(int x, int y, int z, int high) {
		for (int i = 0; i < high - 2; i++) {
			column(x, y + i, z, 1, "block/oak_log", -1);
		}
		column(x - 1, y + high - 3, z - 1, 3, "block/oak_leaves", 0xFF6FA84C);
		column(x - 1, y + high - 2, z - 1, 3, "block/oak_leaves", 0xFF78B354);
		for (int i = 0; i < 9; i++) {
			top(x - 1 + i % 3, y + high - 1, z - 1 + i / 3, "block/oak_leaves", 0xFF7FBB5A);
		}
		column(x, y + high - 1, z, 1, "block/oak_leaves", 0xFF7FBB5A);
		top(x, y + high, z, "block/oak_leaves", 0xFF86C260);
	}

	/** Die vier Seiten einer Lage, n Bloecke breit. */
	private void column(int x, int y, int z, int n, String tex, int tint) {
		for (int i = 0; i < n; i++) {
			side(x + i, y, z + n, x + i + 1, z + n, tex, tint);
			side(x + i + 1, y, z, x + i, z, tex, tint);
			side(x, y, z + i, x, z + i + 1, tex, tint);
			side(x + n, y, z + i + 1, x + n, z + i, tex, tint);
		}
	}

	private void cloud(double x, double y, double z, int n) {
		Matrix4f m = new Matrix4f(cam).translate((float) x, (float) y, (float) z);
		r.box(m, WHITE, 0, 0, 0, 0, 0, n * 16, 14, 48, 0, false, 64, 0xFFF4F8FF);
		r.box(m, WHITE, 0, 0, n * 4, 10, 8, n * 8, 12, 32, 0, false, 64, 0xFFFFFFFF);
	}

	private void top(double x, double y, double z, String tex, int tint) {
		if (r == null) {
			return;
		}
		if (!tex.endsWith("leaves") && Math.abs(x) < 9 && Math.abs(z) < 7) {
			tops.add(new double[] {x, y, z});
		}
		TexturePack.Tex t = TEX.getOrDefault(tex, WHITE);
		float n = t.w(), a = (float) x, b = (float) y, c = (float) z;
		r.quad(cam, new float[] {a, b, c, a, b, c + 1, a + 1, b, c + 1, a + 1, b, c}, new float[] {0, 0, 0, n, n, n, n, 0}, t, tint, true, 0);
	}

	private void side(double x0, double y, double z0, double x1, double z1, String tex, int tint) {
		if (r == null) {
			return;
		}
		TexturePack.Tex t = TEX.getOrDefault(tex, WHITE);
		float n = t.w();
		r.quad(cam, new float[] {(float) x0, (float) y + 1, (float) z0, (float) x0, (float) y, (float) z0, (float) x1, (float) y, (float) z1, (float) x1, (float) y + 1, (float) z1}, new float[] {0, 0, 0, n, n, n, n, 0}, t, tint, true, 0);
	}

	void block(double x, double y, double z, String tex) {
		if (r == null) {
			return;
		}
		String s = "block/" + tex;
		top(x, y + 1, z, s, -1);
		side(x, y, z + 1, x + 1, z + 1, s, -1);
		side(x + 1, y, z, x, z, s, -1);
		side(x, y, z, x, z + 1, s, -1);
		side(x + 1, y, z + 1, x + 1, z, s, -1);
		TexturePack.Tex t = TEX.getOrDefault(s, WHITE);
		float n = t.w(), a = (float) x, b = (float) y, c = (float) z;
		r.quad(cam, new float[] {a, b, c, a + 1, b, c, a + 1, b, c + 1, a, b, c + 1}, new float[] {0, 0, n, 0, n, n, 0, n}, t, -1, true, 0);
	}

	void water(double x, double y, double z) {
		top(x, y, z, "block/water_still", 0xC84A7BFF);
	}

	/** Kleiner Wuerfel (Funken, Staub). */
	void dot(double x, double y, double z, double size, int color) {
		if (r == null) {
			return;
		}
		Matrix4f m = new Matrix4f(cam).translate((float) x, (float) y, (float) z);
		float s = (float) size * 16;
		r.box(m, WHITE, 0, 0, -s / 2, -s / 2, -s / 2, s, s, s, 0, false, 64, color);
	}

	/** Funken, die auseinander fliegen (k 0..1). */
	void burst(double x, double y, double z, double k, int color) {
		if (k <= 0 || k >= 1) {
			return;
		}
		for (int i = 0; i < 14; i++) {
			double a = i * 2.4, up = (i % 5 - 1.5) * 0.35, d = 0.25 + 0.75 * k;
			dot(x + Math.cos(a) * d, y + up * d - k * k * 0.3, z + Math.sin(a) * d, 0.13 * (1 - k * 0.7), color);
		}
	}

	void item(String id, double x, double y, double z, float size, float spin) {
		TexturePack.Tex t = TEX.get("item/" + id);
		if (t != null && r != null) {
			r.item(new Matrix4f(cam).translate((float) x, (float) y, (float) z).rotateY(rad(spin)).scale(size).translate(-0.5f, -0.5f, -0.5f), t, 0.3f);
		}
	}

	/** Duenne Linie aus kleinen Wuerfeln, zum Beispiel die Angelschnur. */
	void line(double x0, double y0, double z0, double x1, double y1, double z1, double sag, int color) {
		for (int i = 0; i <= 22; i++) {
			double k = i / 22.0;
			dot(x0 + (x1 - x0) * k, y0 + (y1 - y0) * k - sag * 4 * k * (1 - k), z0 + (z1 - z0) * k, 0.035, color);
		}
	}

	// ---------- Figuren ----------

	static float rad(double deg) {
		return (float) Math.toRadians(deg);
	}

	/** Schatten auf dem hoechsten Block unter der Figur. */
	private void shadow(Body b) {
		double y = Double.NEGATIVE_INFINITY;
		for (double[] t : tops) {
			if (b.x >= t[0] && b.x < t[0] + 1 && b.z >= t[2] && b.z < t[2] + 1 && t[1] <= b.y + 0.2 && t[1] > y) {
				y = t[1];
			}
		}
		if (b.y - y > 8) {
			return;
		}
		float s = (float) (0.62 - 0.045 * (b.y - y)), a = (float) b.x, c = (float) b.z, h = (float) y + 0.012f;
		int dark = (int) (255 * Math.max(0.3, 1 - (b.y - y) * 0.16)) << 24 | 0xFFFFFF;
		r.quad(cam, new float[] {a - s, h, c - s, a - s, h, c + s, a + s, h, c + s, a + s, h, c - s}, new float[] {0, 0, 0, 64, 64, 64, 64, 0}, SHADE, dark, false, 0);
	}

	/** Gegenstand in der eigenen Hand, unten rechts im Bild. */
	private void hand(Body b) {
		TexturePack.Tex t = b.item == null ? null : TEX.get("item/" + b.item), skin = TEX.getOrDefault("me", WHITE);
		float k = Float.isNaN(b.rArm) ? 0 : Math.max(0, Math.min(1, (-18 - b.rArm) / 95)), bob = (float) Math.sin(b.walk) * b.step * 0.02f;
		TexturePack.Tex cube = b.item == null ? null : TEX.get("block/" + b.item);
		Matrix4f m = new Matrix4f().translate(0.52f - 0.3f * k + bob, -0.5f + 0.16f * k - Math.abs(bob), -0.95f - 0.14f * k);
		if (cube != null) {
			mini(m.translate(0.06f, -0.02f, 0).rotateX(rad(-30 * k)).rotateY(rad(40)).scale(0.38f), cube);
			return;
		}
		if (t == null) {
			r.box(new Matrix4f(m).rotateX(rad(-62 - 20 * k)).rotateZ(rad(14)).scale(0.8f), skin, 40, 16, -2, -2, -2, slim ? 3 : 4, 12, 4, 0, false, 64, -1);
			return;
		}
		boolean tool = b.item.matches(".*(sword|axe|mace|spear|trident).*");
		if (tool) {
			m.rotateY(rad(-72 + 14 * k)).rotateX(rad(-70 * k)).rotateZ(rad(b.thrust ? 120 : 22)).scale(b.item.endsWith("spear") ? 1f : 0.72f);
		} else {
			m.rotateX(rad(-30 * k)).rotateY(rad(-24)).scale(0.42f);
		}
		r.item(m.translate(-0.5f, -0.35f, -0.5f), t, 0.25f);
	}

	void body(Body b) {
		if (b.look == 0) {
			self = b;
		} else {
			other = b;
		}
		if (r == null) {
			return;
		}
		if (eyes && b.look == 0) {
			hand(b);
			return;
		}
		shadow(b);
		boolean thin = b.look == 0 && slim;
		TexturePack.Tex skin = TEX.get(b.look == 0 ? "me" : "other");
		if (skin == null) {
			skin = TEX.getOrDefault("me", WHITE);
		}
		int red = (int) (255 - 150 * Math.max(0, Math.min(1, b.hurt))), tint = 0xFF000000 | 255 << 16 | red << 8 | red;
		Matrix4f m = new Matrix4f(cam).translate((float) b.x, (float) b.y, (float) b.z).rotateY(rad(180 - b.yaw)).scale(-0.9375f, -0.9375f, 0.9375f).translate(0, -1.501f, 0);
		float lean = b.sneak ? 28 : 0, down = b.sneak ? 3.2f : 0;
		float leg = (float) Math.sin(b.walk) * b.step * 42;
		Matrix4f up = new Matrix4f(m).translate(0, down / 16f, b.sneak ? -0.02f : 0);
		// Beine bleiben hinten, wenn man sich duckt
		float back = b.sneak ? 4 / 16f : 0;
		r.box(new Matrix4f(m).translate(-1.9f / 16, 12 / 16f, back).rotateX(rad(leg)), skin, 0, 16, -2, 0, -2, 4, 12, 4, 0, false, 64, tint);
		r.box(new Matrix4f(m).translate(-1.9f / 16, 12 / 16f, back).rotateX(rad(leg)), skin, 0, 32, -2, 0, -2, 4, 12, 4, 0.25f, false, 64, tint);
		r.box(new Matrix4f(m).translate(1.9f / 16, 12 / 16f, back).rotateX(rad(-leg)), skin, 0, 48, -2, 0, -2, 4, 12, 4, 0.25f, false, 64, tint);
		r.box(new Matrix4f(m).translate(1.9f / 16, 12 / 16f, back).rotateX(rad(-leg)), skin, 16, 48, -2, 0, -2, 4, 12, 4, 0, false, 64, tint);
		Matrix4f chest = new Matrix4f(up).rotateX(rad(lean)).rotateY(rad(b.twist));
		r.box(chest, skin, 16, 16, -4, 0, -2, 8, 12, 4, 0, false, 64, tint);
		r.box(chest, skin, 16, 32, -4, 0, -2, 8, 12, 4, 0.25f, false, 64, tint);
		Matrix4f head = new Matrix4f(up).rotateX(rad(b.pitch));
		r.box(head, skin, 0, 0, -4, -8, -4, 8, 8, 8, 0, false, 64, tint);
		r.box(head, skin, 32, 0, -4, -8, -4, 8, 8, 8, 0.5f, false, 64, tint);
		float ra = Float.isNaN(b.rArm) ? -leg * 0.8f - (b.item != null ? 18 : 0) : b.rArm, la = Float.isNaN(b.lArm) ? b.shield ? -62 : leg * 0.8f - (b.off != null ? 18 : 0) : b.lArm;
		Matrix4f right = new Matrix4f(chest).translate(-5 / 16f, 2 / 16f, 0).rotateX(rad(ra)), left = new Matrix4f(chest).translate(5 / 16f, 2 / 16f, 0).rotateY(rad(b.shield ? 26 : 0)).rotateX(rad(la));
		int arm = thin ? 3 : 4;
		for (int i = 0; i < 2; i++) { // Arm und Aermel
			r.box(right, skin, 40, i == 0 ? 16 : 32, 1 - arm, -2, -2, arm, 12, 4, i * 0.25f, false, 64, tint);
			r.box(left, skin, i == 0 ? 32 : 48, 48, -1, -2, -2, arm, 12, 4, i * 0.25f, false, 64, tint);
		}
		if (b.item != null) {
			held(right, b.item, 1, b.thrust);
		}
		if (b.shield) {
			TexturePack.Tex wood = TEX.getOrDefault("block/oak_planks", WHITE);
			plate(new Matrix4f(left).translate(1 / 16f, 10.5f / 16, 0).rotateX(rad(62)), wood);
		} else if (b.off != null) {
			held(left, b.off, -1, false);
		}
	}

	/** Schild: Holzplatte mit Eisenrand, steht senkrecht vor dem Arm. */
	private void plate(Matrix4f m, TexturePack.Tex wood) {
		r.box(new Matrix4f(m).translate(0, 0, -0.1f), WHITE, 0, 0, -6, -10, -0.5f, 12, 20, 1, 0, false, 64, 0xFF8D9096);
		r.quad(new Matrix4f(m).translate(0, 0, -0.14f), new float[] {-0.31f, -0.56f, 0, -0.31f, 0.56f, 0, 0.31f, 0.56f, 0, 0.31f, -0.56f, 0}, new float[] {0, 0, 0, wood.w(), wood.w(), wood.w(), wood.w(), 0}, wood, -1, true, 0);
	}

	/** Kleiner Block, Mitte im Ursprung, Kante 1. */
	private void mini(Matrix4f m, TexturePack.Tex t) {
		float n = t.w(), h = 0.5f;
		float[] uv = {0, 0, 0, n, n, n, n, 0};
		for (int i = 0; i < 6; i++) {
			Matrix4f f = i < 4 ? new Matrix4f(m).rotateY(rad(i * 90)) : new Matrix4f(m).rotateX(rad(i == 4 ? -90 : 90));
			r.quad(f, new float[] {-h, h, h, -h, -h, h, h, -h, h, h, h, h}, uv, t, -1, true, 0);
		}
	}

	private void held(Matrix4f arm, String id, int side, boolean thrust) {
		TexturePack.Tex cube = TEX.get("block/" + id);
		if (cube != null) {
			mini(new Matrix4f(arm).translate(side * -1 / 16f, 11 / 16f, -3.5f / 16).rotateX(rad(20)).rotateY(rad(45)).scale(0.36f), cube);
			return;
		}
		TexturePack.Tex t = TEX.get("item/" + id);
		if (t == null) {
			return;
		}
		Matrix4f m = new Matrix4f(arm).rotateX(rad(-90)).rotateY(rad(180)).translate(side / 16f, 0.125f, -0.625f);
		boolean tool = id.matches(".*(sword|axe|mace|spear|trident).*");
		if (tool) {
			boolean spear = id.matches("iron_spear|trident");
			m.translate(0, 4 / 16f, 0.5f / 16).rotateY(rad(side * -90)).rotateZ(rad(side * (thrust ? 145 : spear ? 15 : 55))).scale(spear ? 1.25f : 0.9f);
		} else {
			m.translate(0, 3 / 16f, 1 / 16f).scale(0.6f);
		}
		r.item(m.translate(-0.5f, -0.5f, -0.5f), t, 0.15f);
	}
}
