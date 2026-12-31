package dev.jenoxx.client;

import net.minecraft.client.renderer.RenderPipelines;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Eigenes Fadenkreuz: alle Formen werden als Pixel-Raster gebaut und als kleine Textur gezeichnet.
 * Indicator: Farbe wechselt, wenn ein Spieler (optional auch Mobs) gerade getroffen werden kann.
 */
public final class CrosshairRenderer {
	public static final int CUSTOM = 15;   // Kantenlaenge des selbst gemalten Rasters
	private static final int N = 49;       // Kantenlaenge der Textur
	private static Identifier tex;

	private static Identifier tex() {
		if (tex == null) {
			tex = Identifier.fromNamespaceAndPath("jenoxxclient", "dynamic/crosshair");
		}
		return tex;
	}

	private static DynamicTexture texture;
	private static String builtFor = "";

	private CrosshairRenderer() {}

	/** Vom Gui-Mixin: true = Sprite wurde ersetzt bzw. soll entfallen. */
	public static boolean replace(GuiGraphicsExtractor g, Identifier sprite, int x, int y, int w, int h) {
		if (sprite.getPath().equals("hud/crosshair") ? Tv.pointer(g, x + w / 2, y + h / 2) : Tv.pointing()) {
			return true; // Fadenkreuz ist gerade die Maus fuer Watch Together
		}
		if (!Settings.CROSSHAIR.enabled) {
			return false;
		}
		String path = sprite.getPath();
		if (path.equals("hud/crosshair")) {
			draw(g);
			return true;
		}
		return path.startsWith("hud/crosshair_attack_indicator") && ownAttack();
	}

	/** Minecrafts eigene Schlag-Anzeige weglassen (ausgeschaltet oder durch unsere ersetzt)? */
	private static boolean ownAttack() {
		return !Settings.CH_ATTACK.bool() || Settings.CH_ATTACK_STYLE.get() > 0;
	}

	public static boolean hideAttackIndicator(Identifier sprite) {
		return Tv.pointing() || Settings.CROSSHAIR.enabled && ownAttack()
				&& sprite.getPath().startsWith("hud/crosshair_attack_indicator");
	}

	/**
	 * Angriffs-Anzeige (Schwert unter dem Fadenkreuz) in der eingestellten Groesse: skaliert um ihre Mitte.
	 * true = die Pose wurde verschoben, danach attackPop aufrufen.
	 */
	public static boolean attackPush(GuiGraphicsExtractor g, String path) {
		if (!Settings.CROSSHAIR.enabled || !path.startsWith("hud/crosshair_attack_indicator")) {
			return false;
		}
		float sc = Settings.CH_ATTACK_SIZE.get() / 100f;
		if (sc == 1f) {
			return false;
		}
		float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f + 11f;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.scale(sc, sc);
		pose.translate(-cx, -cy);
		return true;
	}

	public static void attackPop(GuiGraphicsExtractor g) {
		g.pose().popMatrix();
	}

	private static void draw(GuiGraphicsExtractor g) {
		CrosshairMarks.step(onTarget());
		draw(g, g.guiWidth() / 2f, g.guiHeight() / 2f, 1f, CrosshairMarks.invert(Settings.CH_INVERT.bool()));
		CrosshairMarks.draw(g, g.guiWidth() / 2f, g.guiHeight() / 2f, Settings.CH_SCALE.get() / 100f, reach, false);
	}

	/** Vorschau in den Einstellungen. */
	static void preview(GuiGraphicsExtractor g, int x, int y, float zoom) {
		// Pixel fuer Pixel: so koennen auch mehrere Formen gleichzeitig zu sehen sein
		boolean target = CrosshairMarks.ownShape(true);
		int shape = target ? targetShape(Settings.CH_IND_SHAPE.get()) : shapeOf(Settings.CH_PRESET.get());
		boolean[][] p = pattern(shape, Settings.CH_SIZE.get(), Settings.CH_GAP.get(), Settings.CH_THICK.get(), dataFor(shape));
		boolean outline = Settings.CH_OUTLINE.bool() && !vanillaShape(shape);
		int color = CrosshairMarks.tint(Settings.CH_COLOR.argb(), true);
		Gfx.push(g);
		Gfx.translate(g, x, y);
		Gfx.scale(g, zoom * Settings.CH_SCALE.get() / 100f);
		for (int py = 0; py < N; py++) {
			for (int px = 0; px < N; px++) {
				int c = p[px][py] ? color : outline && neighbour(p, px, py) ? 0xA0000000 : 0;
				if (c != 0) {
					g.fill(px - N / 2, py - N / 2, px - N / 2 + 1, py - N / 2 + 1, c);
				}
			}
		}
		Gfx.pop(g);
		CrosshairMarks.draw(g, x, y, zoom * Settings.CH_SCALE.get() / 100f, reach(p), true);
	}

	/** So weit reicht das gezeichnete Fadenkreuz von der Mitte aus. */
	private static float reach;

	private static float reach(boolean[][] p) {
		int r = 0;
		for (int x = 0; x < N; x++) {
			for (int y = 0; y < N; y++) {
				if (p[x][y]) {
					r = Math.max(r, Math.max(Math.abs(x - N / 2), Math.abs(y - N / 2)));
				}
			}
		}
		return r;
	}

	private static void draw(GuiGraphicsExtractor g, float x, float y, float zoom, boolean invert) {
		ensureTexture();
		float sc = zoom * Settings.CH_SCALE.get() / 100f;
		int color = targetColor();
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(sc, sc);
		int off = -N / 2;
		if (invert) {
			g.blit(RenderPipelines.CROSSHAIR, tex(), off, off, 0f, 0f, N, N, N, N, N, N, color);
		} else {
			g.blit(RenderPipelines.GUI_TEXTURED, tex(), off, off, 0f, 0f, N, N, N, N, N, N, color);
		}
		pose.popMatrix();
	}

	/** Farbe je nach Ziel (Indicator). */
	private static int targetColor() {
		return CrosshairMarks.tint(Settings.CH_COLOR.argb(), false);
	}

	/** Kann gerade ein Spieler (oder, falls eingestellt, ein Mob) getroffen werden? */
	private static boolean onTarget() {
		if (!Settings.CH_IND.bool()) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		if (Settings.CH_IND_READY.bool() && mc.player != null && mc.player.getAttackStrengthScale(0) < 1) {
			return false;
		}
		HitResult hit = mc.hitResult;
		if (hit instanceof EntityHitResult ehr && hit.getType() == HitResult.Type.ENTITY) {
			Entity e = ehr.getEntity();
			boolean target = e instanceof Player p ? !p.isSpectator() && p.isAlive()
					: Settings.CH_IND_WHO.get() == 0 && e instanceof LivingEntity le && le.isAlive()
							&& !(e instanceof net.minecraft.world.entity.decoration.ArmorStand);
			return target && !e.isInvisible();
		}
		return false;
	}

	/** Zielform des Indicators (Auswahl -> Form-Nummer in pattern()). */
	private static final int[] TARGET_SHAPES = {9, 10, 3, 4, 6, 1, 12, 13};
	/** Vorlagen fuer den Zielform-Editor (ohne "selbst gemalt"). */
	public static final int TEMPLATES = 7;

	public static int targetShape(int i) {
		return TARGET_SHAPES[Math.floorMod(i, TARGET_SHAPES.length)];
	}

	/** Gemaltes Muster: 13 = selbst gemalte Zielform, sonst das normale. */
	private static String dataFor(int preset) {
		return preset == 13 ? Settings.CH_IND_DATA.getText() : Settings.CH_DATA.getText();
	}

	/** Auswahl "Style" -> Form-Nummer in pattern() (9 = Vanilla). */
	public static int shapeOf(int preset) {
		return preset == 9 ? 11 : preset;
	}

	/** Vanilla-Formen: ohne dunklen Rand (wie im Original). */
	private static boolean vanillaShape(int shape) {
		return shape == 11 || shape == 12;
	}

	/** Form, die gerade gezeichnet wird: beim Zielen auf einen Spieler die Zielform (Indicator), sonst die normale. */
	private static int currentPreset() {
		if (CrosshairMarks.ownShape(false)) {
			return TARGET_SHAPES[Math.floorMod(Settings.CH_IND_SHAPE.get(), TARGET_SHAPES.length)];
		}
		return shapeOf(Settings.CH_PRESET.get());
	}

	private static String key(int preset) {
		return preset + "|" + Settings.CH_SIZE.get() + "|" + Settings.CH_GAP.get() + "|"
				+ Settings.CH_THICK.get() + "|" + Settings.CH_OUTLINE.bool() + "|" + dataFor(preset);
	}

	private static void ensureTexture() {
		int preset = currentPreset();
		String k = key(preset);
		if (texture != null && k.equals(builtFor)) {
			return;
		}
		builtFor = k;
		boolean[][] p = pattern(preset, Settings.CH_SIZE.get(), Settings.CH_GAP.get(),
				Settings.CH_THICK.get(), dataFor(preset));
		reach = reach(p);
		if (texture == null) {
			texture = new DynamicTexture("jenoxx_crosshair", N, N, false);
			Minecraft.getInstance().getTextureManager().register(tex(), texture);
		}
		NativeImage img = texture.getPixels();
		if (img == null) {
			return;
		}
		boolean outline = Settings.CH_OUTLINE.bool() && !vanillaShape(preset);
		for (int y = 0; y < N; y++) {
			for (int x = 0; x < N; x++) {
				int c = 0;
				if (p[x][y]) {
					c = 0xFFFFFFFF;
				} else if (outline && neighbour(p, x, y)) {
					c = 0xA0000000;
				}
				img.setPixel(x, y, c);
			}
		}
		texture.upload();
	}

	private static boolean neighbour(boolean[][] p, int x, int y) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				int nx = x + dx;
				int ny = y + dy;
				if ((dx != 0 || dy != 0) && nx >= 0 && ny >= 0 && nx < N && ny < N && p[nx][ny]) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Baut das Raster einer Form (Mittelpunkt bei N/2). Wird auch vom Editor fuer "Preset uebernehmen" genutzt.
	 * @return p[x][y] = Pixel gesetzt
	 */
	public static boolean[][] pattern(int preset, int size, int gap, int thick, String data) {
		boolean[][] p = new boolean[N][N];
		int c = N / 2;
		int t0 = -(thick - 1) / 2;
		int t1 = thick / 2;
		switch (preset) {
			case 0, 1, 5 -> { // Kreuz, Kreuz + Punkt, T
				for (int d = gap + 1; d <= gap + size; d++) {
					for (int t = t0; t <= t1; t++) {
						set(p, c + d, c + t);
						set(p, c - d, c + t);
						set(p, c + t, c + d);
						if (preset != 5) {
							set(p, c + t, c - d);
						}
					}
				}
				if (gap == 0) {
					for (int a = t0; a <= t1; a++) {
						for (int b = t0; b <= t1; b++) {
							set(p, c + a, c + b);
						}
					}
				}
				if (preset == 1) {
					dot(p, c, Math.max(1, thick));
				}
			}
			case 2 -> dot(p, c, thick + 1);
			case 3, 4 -> {
				ring(p, c, size + 2, thick);
				if (preset == 4) {
					dot(p, c, Math.max(1, thick));
				}
			}
			case 6 -> {
				int r = size + 1;
				for (int a = -r; a <= r; a++) {
					for (int t = 0; t < thick; t++) {
						set(p, c + a, c - r + t);
						set(p, c + a, c + r - t);
						set(p, c - r + t, c + a);
						set(p, c + r - t, c + a);
					}
				}
			}
			case 7 -> { // Pfeil nach oben
				for (int d = 0; d <= size + 1; d++) {
					for (int t = 0; t < thick; t++) {
						set(p, c - d, c + d + t);
						set(p, c + d, c + d + t);
					}
				}
			}
			case 9 -> { // X (Indicator)
				int r = size + gap + 1;
				for (int d = gap + 1; d <= r; d++) {
					for (int t = 0; t < thick; t++) {
						set(p, c + d + t, c + d);
						set(p, c - d - t, c + d);
						set(p, c + d + t, c - d);
						set(p, c - d - t, c - d);
					}
				}
				dot(p, c, 1);
			}
			case 10 -> { // vier Ecken (Indicator)
				int r = size + gap + 2;
				int arm = Math.max(2, size / 2 + 1);
				for (int a = 0; a < arm; a++) {
					for (int t = 0; t < thick; t++) {
						for (int sx = -1; sx <= 1; sx += 2) {
							for (int sy = -1; sy <= 1; sy += 2) {
								set(p, c + sx * (r - a), c + sy * (r - t));
								set(p, c + sx * (r - t), c + sy * (r - a));
							}
						}
					}
				}
				dot(p, c, 1);
			}
			case 11, 12 -> { // Vanilla-Fadenkreuz (15x15-Sprite: Kreuz mit 4 px langen Armen), 12 = mit Ecken (Indicator)
				for (int d = -4; d <= 4; d++) {
					set(p, c + d, c);
					set(p, c, c + d);
				}
				if (preset == 12) {
					for (int sx = -1; sx <= 1; sx += 2) {
						for (int sy = -1; sy <= 1; sy += 2) {
							for (int a = 0; a < 3; a++) {
								set(p, c + sx * (4 - a), c + sy * 4);
								set(p, c + sx * 4, c + sy * (4 - a));
							}
						}
					}
				}
			}
			default -> { // selbst gemalt
				int half = CUSTOM / 2;
				for (int i = 0; i < Math.min(data.length(), CUSTOM * CUSTOM); i++) {
					if (data.charAt(i) == '1') {
						set(p, c - half + i % CUSTOM, c - half + i / CUSTOM);
					}
				}
				if (data.indexOf('1') < 0) {
					dot(p, c, 1); // leeres Muster: wenigstens ein Punkt
				}
			}
		}
		return p;
	}

	private static void set(boolean[][] p, int x, int y) {
		if (x >= 1 && y >= 1 && x < N - 1 && y < N - 1) {
			p[x][y] = true;
		}
	}

	private static void dot(boolean[][] p, int c, int size) {
		if (size <= 1) {
			set(p, c, c);
			return;
		}
		double r = size / 2.0 + 0.25;
		for (int x = -size; x <= size; x++) {
			for (int y = -size; y <= size; y++) {
				if (x * x + y * y <= r * r) {
					set(p, c + x, c + y);
				}
			}
		}
	}

	private static void ring(boolean[][] p, int c, int r, int thick) {
		for (int x = -r - 1; x <= r + 1; x++) {
			for (int y = -r - 1; y <= r + 1; y++) {
				double d = Math.sqrt(x * x + y * y);
				if (d <= r + 0.5 && d > r + 0.5 - thick) {
					set(p, c + x, c + y);
				}
			}
		}
	}

	/** Raster des Editors (CUSTOM x CUSTOM) aus einem Preset. */
	public static String presetToData(int preset) {
		return shapeToData(preset == 8 ? 0 : shapeOf(preset));
	}

	/** Raster des Editors aus einer Form-Nummer (z. B. einer Zielform als Vorlage). */
	public static String shapeToData(int shape) {
		boolean[][] p = pattern(shape, Math.min(6, Settings.CH_SIZE.get()), Math.min(3, Settings.CH_GAP.get()),
				Settings.CH_THICK.get(), "");
		StringBuilder sb = new StringBuilder();
		int c = N / 2;
		int half = CUSTOM / 2;
		for (int y = 0; y < CUSTOM; y++) {
			for (int x = 0; x < CUSTOM; x++) {
				sb.append(p[c - half + x][c - half + y] ? '1' : '0');
			}
		}
		return sb.toString();
	}
}
