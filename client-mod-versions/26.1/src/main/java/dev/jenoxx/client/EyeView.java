package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Live-Vorschau mit den Augen des Spielers: Landschaft, Boden aus echten Bloecken und die Haende genau so, wie Minecraft
 * sie in der Ich-Perspektive zeichnet. Fuer alles, was man nur im Spiel sieht (Schild, Zoom, Wackeln, Feuer ...).
 */
final class EyeView {
	static final Set<String> IDS = Set.of("low_shield", "shield_status", "low_fire", "item_model", "zoom", "fov_changer", "freelook", "motion_blur", "no_hurtcam",
			"skin_totem", "hide_armor", "wavy_capes", "item_physics", "light_overlay", "tnt_timer", "pings", "chest_search", "clear_background", "clear_water", "clear_lava");

	private static final LiveImage LIVE = new LiveImage();
	private static final Map<String, Optional<TexturePack.Tex>> TEX = new HashMap<>();
	private static long texAt;

	private EyeView() {}

	/** Textur aus dem Spiel (mit Texture Packs); alle 20 Sekunden neu gelesen. */
	private static TexturePack.Tex tex(String id) {
		long now = System.nanoTime();
		if (now - texAt > 20_000_000_000L) {
			TEX.clear();
			texAt = now;
		}
		return TEX.computeIfAbsent(id, k -> Optional.ofNullable(TexturePack.current("minecraft:" + k))).orElse(null);
	}

	private static TexturePack.Tex first(String... ids) {
		for (String id : ids) {
			if (TexturePack.exists("minecraft:" + id)) {
				return tex(id);
			}
		}
		return null;
	}

	// ---------- Haende ----------

	/** Lage der Hand wie in Minecraft (side: 1 rechts, -1 links; swing 0..1 = Schlag). */
	private static Matrix4f arm(float side, float swing) {
		float s = (float) Math.sqrt(swing), pi = (float) Math.PI;
		Matrix4f m = new Matrix4f().translate(side * -0.4f * (float) Math.sin(s * pi), 0.2f * (float) Math.sin(s * pi * 2), -0.2f * (float) Math.sin(swing * pi));
		m.translate(side * 0.56f, -0.52f, -0.72f);
		m.rotateY(rad(side * (45 + (float) Math.sin(swing * swing * pi) * -20)));
		float f = (float) Math.sin(s * pi);
		return m.rotateZ(rad(side * f * -20)).rotateX(rad(f * -80)).rotateY(rad(side * -45));
	}

	private static float rad(float deg) {
		return (float) Math.toRadians(deg);
	}

	/** "display" eines Item-Modells: Verschiebung in Pixeln, Drehung in Grad, Groesse. */
	private static Matrix4f show(Matrix4f m, float x, float y, float z, float rx, float ry, float rz, float s) {
		return m.translate(x / 16, y / 16, z / 16).rotateXYZ(rad(rx), rad(ry), rad(rz)).scale(s).translate(-0.5f, -0.5f, -0.5f);
	}

	/** Flaches Item in der Hand, mit der Mod "Item Model", wenn model an ist. */
	private static Matrix4f held(float side, float swing, boolean model) {
		Matrix4f m = arm(side, swing);
		if (model) {
			m.translate(side * Settings.IM_X.get() / 100f, Settings.IM_Y.get() / 100f, -Settings.IM_Z.get() / 100f);
			m.rotateY(rad(side * Settings.IM_RY.get())).rotateX(rad(Settings.IM_RX.get())).rotateZ(rad(side * Settings.IM_RZ.get()));
			m.scale(Settings.IM_SCALE.get() / 100f);
		}
		return show(m, side * 1.13f, 3.2f, 1.13f, 0, -90 * side, 25 * side, 0.68f);
	}

	private static Matrix4f shield(float side, boolean blocking, boolean mod) {
		Matrix4f m = arm(side, 0);
		if (mod) {
			m.translate(side * Settings.SHIELD_SIDE.get() / 100f, -Settings.SHIELD_LOWER.get() / 100f, 0).scale(Settings.SHIELD_SIZE.get() / 100f);
		}
		if (blocking) {
			show(m, side > 0 ? -15 : 5, 5, -11, 0, 180, side > 0 ? -5 : 5, 1.25f);
		} else {
			show(m, side > 0 ? -10 : 10, side > 0 ? 2 : 0, -10, 0, 180, side > 0 ? 5 : -5, 1.25f);
		}
		return m.scale(1, -1, -1);
	}

	// ---------- Landschaft ----------

	private static int[] back;
	private static int backW, backH;
	private static String backKey = "";
	private static int[] before;

	/** Blick in die Landschaft: fov in Grad, yaw/pitch/roll in Grad (pitch > 0 = nach unten). */
	private static int[] look(int w, int h, int scene, float bright, float fov, float yaw, float pitch, float roll) {
		int bh = Math.round(h * 1.75f), bw = Math.round(w * 1.7f);
		String key = scene + "|" + bright + "|" + bw + "x" + bh;
		if (!key.equals(backKey)) {
			back = SceneArt.paint(scene, bw, bh, bright);
			backW = bw;
			backH = bh;
			backKey = key;
		}
		float zoom = (float) (Math.tan(Math.toRadians(fov / 2)) / Math.tan(Math.toRadians(35)));
		float cx = bw * 0.5f + yaw / 70f * h * 1.15f, cy = bh * 0.55f + (float) Math.tan(rad(pitch)) / 1.4f * h;
		float cos = (float) Math.cos(rad(roll)) * zoom, sin = (float) Math.sin(rad(roll)) * zoom;
		int[] out = new int[w * h];
		for (int y = 0; y < h; y++) {
			float dy = y + 0.5f - h / 2f;
			for (int x = 0; x < w; x++) {
				float dx = x + 0.5f - w / 2f;
				float u = cx + dx * cos + dy * sin - 0.5f, v = Math.max(0, Math.min(bh - 1.001f, cy - dx * sin + dy * cos - 0.5f));
				float p = 2f * (bw - 1);
				u = u - p * (float) Math.floor(u / p); // am Rand gespiegelt weiter
				u = Math.min(bw - 1.001f, u > bw - 1 ? p - u : u);
				int x0 = (int) u, y0 = (int) v, o = y0 * bw + x0;
				float fx = u - x0, fy = v - y0;
				int a = back[o], b = back[o + 1], c = back[o + bw], d = back[o + bw + 1], rgb = 0xFF;
				for (int s = 16; s >= 0; s -= 8) {
					float t = (a >> s & 255) * (1 - fx) + (b >> s & 255) * fx, n = (c >> s & 255) * (1 - fx) + (d >> s & 255) * fx;
					rgb = rgb << 8 | (int) (t * (1 - fy) + n * fy + 0.5f);
				}
				out[y * w + x] = rgb;
			}
		}
		return out;
	}

	private static Matrix4f camera(float yaw, float pitch, float roll, float x, float y, float z) {
		return new Matrix4f().rotateZ(rad(roll)).rotateX(rad(pitch)).rotateY(rad(yaw)).translate(-x, -y, -z);
	}

	private static String ground(int scene) {
		return switch (scene) {
			case SceneArt.SUNSET, SceneArt.DESERT -> "block/sand";
			case SceneArt.WINTER -> "block/snow";
			case SceneArt.CITY -> "block/gray_concrete";
			case SceneArt.NETHER -> "block/netherrack";
			case SceneArt.END -> "block/end_stone";
			default -> "block/grass_block_top";
		};
	}

	private static int groundTint(int scene) {
		int c = ground(scene).equals("block/grass_block_top") ? scene == SceneArt.LAKE ? 0x3E6A55 : 0x7FBE5C : scene == SceneArt.SUNSET ? 0xC08A8A : 0xFFFFFF;
		return c;
	}

	/** Boden bis zum Horizont, in der Ferne geht er in die Landschaft ueber. */
	private static void floor(Raster r, Matrix4f cam, TexturePack.Tex t, int tint, float ex, float ez) {
		int n = 15;
		for (int x = (int) Math.floor(ex) - n; x <= ex + n; x++) {
			for (int z = (int) Math.floor(ez) - n; z <= ez + n; z++) {
				float dx = x + 0.5f - ex, dz = z + 0.5f - ez, d = (float) Math.sqrt(dx * dx + dz * dz);
				int a = Math.round(255 * Math.max(0, Math.min(1, (n - d) / 6)));
				if (a > 12) {
					int k = Math.min(t.w(), t.h());
					r.quad(cam, new float[] {x, 0, z, x + 1, 0, z, x + 1, 0, z + 1, x, 0, z + 1}, new float[] {0, 0, k, 0, k, k, 0, k}, t, a << 24 | tint, false, 0);
				}
			}
		}
	}

	/** Boden mit einem zwei Bloecke tiefen Becken (x -3..3, z -7..-2). */
	private static void pool(Raster r, Matrix4f cam, TexturePack.Tex top, int tint, TexturePack.Tex under, TexturePack.Tex wall) {
		int n = 13;
		for (int x = -n; x <= n; x++) {
			for (int z = -n; z <= n; z++) {
				boolean in = x >= -3 && x < 3 && z >= -7 && z < -2;
				int a = Math.round(255 * Math.max(0, Math.min(1, (n - (float) Math.sqrt(x * x + z * z)) / 5))), y = in ? -2 : 0;
				if (a > 12) {
					TexturePack.Tex t = in ? under : top;
					int k = Math.min(t.w(), t.h());
					r.quad(cam, new float[] {x, y, z, x + 1, y, z, x + 1, y, z + 1, x, y, z + 1}, new float[] {0, 0, k, 0, k, k, 0, k}, t, in ? 0xFFD8D8D8 : a << 24 | tint, false, 0);
				}
			}
		}
		int k = Math.min(wall.w(), wall.h());
		float[] uv = {0, 0, k, 0, k, k, 0, k};
		for (int y = -1; y >= -2; y--) {
			for (int x = -3; x < 3; x++) {
				r.quad(cam, new float[] {x, y + 1, -7, x + 1, y + 1, -7, x + 1, y, -7, x, y, -7}, uv, wall, 0xFFC0C0C0, false, 0);
			}
			for (int z = -7; z < -2; z++) {
				r.quad(cam, new float[] {-3, y + 1, z, -3, y + 1, z + 1, -3, y, z + 1, -3, y, z}, uv, wall, 0xFFA0A0A0, false, 0);
				r.quad(cam, new float[] {3, y + 1, z, 3, y + 1, z + 1, 3, y, z + 1, 3, y, z}, uv, wall, 0xFFA0A0A0, false, 0);
			}
		}
	}

	/** Block mit Oberseite und Seiten, Ecke unten bei (x, y, z). */
	private static void cube(Raster r, Matrix4f cam, float x, float y, float z, float s, TexturePack.Tex top, TexturePack.Tex side, int topTint, int flash) {
		float X = x + s, Y = y + s, Z = z + s;
		float[][] q = {{x, Y, z, X, Y, z, X, Y, Z, x, Y, Z}, {x, Y, Z, X, Y, Z, X, y, Z, x, y, Z}, {X, Y, z, x, Y, z, x, y, z, X, y, z},
				{x, Y, z, x, Y, Z, x, y, Z, x, y, z}, {X, Y, Z, X, Y, z, X, y, z, X, y, Z}};
		for (int i = 0; i < q.length; i++) {
			TexturePack.Tex t = i == 0 ? top : side;
			int k = Math.min(t.w(), t.h());
			r.quad(cam, q[i], new float[] {0, 0, k, 0, k, k, 0, k}, t, i == 0 ? topTint : -1, true, 0);
			if (flash != 0) {
				float[] o = q[i].clone();
				for (int c = 0; c < 4; c++) { // knapp davor
					o[c * 3] += (o[c * 3] - (x + s / 2)) * 0.004f;
					o[c * 3 + 1] += (o[c * 3 + 1] - (y + s / 2)) * 0.004f;
					o[c * 3 + 2] += (o[c * 3 + 2] - (z + s / 2)) * 0.004f;
				}
				r.quad(cam, o, new float[8], null, flash, false, 0);
			}
		}
	}

	/** Wo liegt dieser Punkt der Welt im Bild? (0..1); null = hinter der Kamera. */
	private static float[] spot(Matrix4f cam, float fov, float aspect, float x, float y, float z) {
		Vector4f v = new Matrix4f().perspective(rad(fov), aspect, 0.05f, 100).mul(cam).transform(new Vector4f(x, y, z, 1));
		return v.w < 0.05f ? null : new float[] {(v.x / v.w + 1) / 2, (1 - v.y / v.w) / 2};
	}

	private static int[] finish(int[] bg, Raster r, float radius) {
		int w = r.w / 2, h = r.h / 2;
		int[] top = r.half();
		for (int i = 0; i < bg.length; i++) {
			int c = top[i], a = c >>> 24;
			if (a > 0) {
				bg[i] = a > 250 ? c : 0xFF000000 | CustomSky.mix(bg[i], c, a / 255f);
			}
		}
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				if ((x < radius || x > w - radius - 1) && (y < radius || y > h - radius - 1)) {
					bg[y * w + x] = Math.round(255 * PreviewScene.cover(x + 0.5f, y + 0.5f, w, h, radius)) << 24 | bg[y * w + x] & 0xFFFFFF;
				}
			}
		}
		return bg;
	}

	/** Senkrechter Blickwinkel, bei dem links und rechts so viel zu sehen ist wie auf einem Bildschirm in 16:9. */
	private static float wide(float fov, float aspect) {
		return (float) Math.toDegrees(2 * Math.atan(Math.tan(rad(fov) / 2) * Math.max(1, 16 / 9f / aspect)));
	}

	private static float smooth(double t) {
		return Cosmetics.smooth((float) Math.max(0, Math.min(1, t)));
	}

	// ---------- Szenen ----------

	/** Was ueber dem Bild steht. */
	private static String label;

	/** @return Beschriftung oben rechts (oder null) */
	static String draw(GuiGraphicsExtractor g, Font font, ClientModule m, int x, int y, int w, int h) {
		int scene = PreviewScene.pick(m);
		float bright = Settings.LP_BRIGHT.get() / 100f, aspect = w / (float) h, radius = Look.r(14) * Preview.pixels(w, 520) / (float) w;
		double t = System.currentTimeMillis() % 86_400_000L / 1000.0;
		int side = Minecraft.getInstance().options.mainHand().get() == net.minecraft.world.entity.HumanoidArm.LEFT ? -1 : 1;
		TexturePack.Tex ground = tex(ground(scene)), sword = tex("item/diamond_sword");
		int tint = groundTint(scene);
		float eye = wide(70, aspect);
		label = null;
		if (ground == null || sword == null) {
			PreviewScene.chosen(g, x, y, w, h, m);
			return null;
		}
		LiveImage.Painter p;
		Runnable over = null;
		switch (m.id) {
			case "low_shield", "shield_status" -> {
				TexturePack.Tex sh = first("entity/shield_base_nopattern", "entity/shield/shield_base_nopattern");
				boolean status = m.id.equals("shield_status"), block = status || t % 5 > 3.4, off = status && t % 4 > 2;
				int color = !status ? -1 : 0xFF000000 | (off ? Settings.SS_DISABLED : Settings.SS_READY).argb(), only = status ? 0 : Settings.SHIELD_HAND.get(), hand = only == 2 ? side : -side;
				boolean mod = !status && !(block && Settings.SHIELD_BLOCK.bool());
				Matrix4f shield = shield(hand, block, mod), other = held(-hand, 0, false);
				label = status ? off ? "Disabled" : "Ready" : block ? "Blocking" : null;
				p = (pw, ph) -> {
					Raster r = new Raster(pw * 2, ph * 2).clear(eye);
					r.item(other, sword, 0);
					if (sh != null) {
						ItemFigure.shield(r, shield, sh, color);
					}
					return finish(look(pw, ph, scene, bright, eye, 0, 0, 0), r, radius);
				};
			}
			case "low_fire" -> {
				int pct = Settings.LOW_FIRE_HEIGHT.get();
				TexturePack.Tex f = tex("block/fire_1");
				Matrix4f hand = held(side, 0, false);
				int frame = f == null ? 0 : (int) (t * 20) % Math.max(1, f.h() / f.w());
				p = (pw, ph) -> {
					Raster r = new Raster(pw * 2, ph * 2).clear(eye);
					r.item(hand, sword, 0);
					for (int i = 0; i < 2 && f != null && pct > 0; i++) {
						float k = pct / 100f, at = -0.36f, n = f.w(), v = frame * n;
						Matrix4f o = new Matrix4f().scale(0.5f).translate(0, at, 0).scale(1, k, 1).translate(0, -at, 0).translate(-(i * 2 - 1) * 0.24f, -0.3f, 0).rotateY(rad((i * 2 - 1) * 10));
						// naeher als die Hand, damit es davor liegt
						r.quad(o, new float[] {-0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, -0.5f, -0.5f, -0.5f, -0.5f, -0.5f},
								new float[] {0, v + 0.01f, n, v + 0.01f, n, v + n - 0.01f, 0, v + n - 0.01f}, f, 0xE6FFFFFF, false, 0);
					}
					return finish(look(pw, ph, scene, bright, eye, 0, 0, 0), r, radius);
				};
			}
			case "item_model" -> {
				ItemStack st = Minecraft.getInstance().player.getMainHandItem();
				TexturePack.Tex item = sword;
				boolean mine = true;
				if (!st.isEmpty()) {
					var parts = WornLook.of(ItemModel.idOf(st.getItem()));
					if (!parts.isEmpty() && parts.get(0).label().equals("Icon") && TEX.size() < 200) {
						TexturePack.Tex own = TEX.computeIfAbsent("*" + parts.get(0).tex(), k -> Optional.ofNullable(TexturePack.current(parts.get(0).tex()))).orElse(null);
						if (own != null && own.w() <= 64) {
							item = own;
							mine = ItemModel.appliesTo(st.getItem());
						}
					}
				}
				double c = t % 3.6;
				Matrix4f hand = held(side, c < 0.32 ? (float) (c / 0.32) : 0, mine), off = held(-side, 0, Settings.IM_OFFHAND.bool());
				TexturePack.Tex it = item, apple = tex("item/golden_apple");
				p = (pw, ph) -> {
					Raster r = new Raster(pw * 2, ph * 2).clear(eye);
					r.item(hand, it, 0);
					if (apple != null) {
						r.item(off, apple, 0);
					}
					return finish(look(pw, ph, scene, bright, eye, 0, 0, 0), r, radius);
				};
			}
			case "zoom", "fov_changer", "motion_blur", "no_hurtcam", "freelook" -> {
				float fov = 70, yaw = 0, roll = 0;
				boolean zoom = m.id.equals("zoom"), blur = m.id.equals("motion_blur"), free = m.id.equals("freelook"), third = free && Settings.FREELOOK_THIRD.bool();
				if (zoom) {
					double c = t % 4.4, time = Settings.ZOOM_SMOOTH.bool() ? 1.1 / Settings.ZOOM_SPEED.get() : 0.01;
					float in = smooth((c - 1.2) / time) - smooth((c - 3.4) / time), f = Settings.ZOOM_FACTOR.get() / 10f;
					fov = (float) Math.toDegrees(2 * Math.atan(Math.tan(rad(35)) / Math.pow(f, in)));
					label = in > 0.5f ? Settings.ZOOM_FACTOR.display() : "1.0x";
				} else if (m.id.equals("fov_changer")) {
					float run = smooth((t % 5 - 3) * 4) - smooth((t % 5 - 4.7) * 4);
					fov = Math.min(140, Settings.FV_BASE.get() * (1 + 0.15f * run * Settings.FV_EFFECTS.get() / 100f));
					label = run > 0.5f ? "Sprinting" : Settings.FV_BASE.get() + "\u00b0";
				} else if (blur) {
					yaw = 34 * (float) Math.sin(t * 2.1);
				} else if (free) {
					yaw = 150 * (float) Math.sin(t * 0.7 * Settings.FREELOOK_SPEED.get() / 100.0) * (Settings.FREELOOK_INVERT_X.bool() ? -1 : 1);
				} else {
					double c = t % 2.2 / 0.5;
					float hit = c < 1 ? (float) Math.sin(Math.pow(1 - c, 4) * Math.PI) : 0;
					roll = hit * 14 * Settings.NH_STRENGTH.get() / 100f;
					label = c < 1.4 ? "Hit!" : null;
				}
				float ff = wide(fov, aspect), fy = yaw, fr = roll, strength = blur ? Settings.MB_STRENGTH.get() / 100f : 0, orbit = rad(yaw);
				TexturePack.Tex log = tex("block/oak_log"), logTop = tex("block/oak_log_top"), tnt = tex("block/tnt_side"), tntTop = tex("block/tnt_top"), pump = tex("block/carved_pumpkin"), pumpTop = tex("block/pumpkin_top");
				Matrix4f hand = new Matrix4f().rotateZ(rad(roll)).mul(held(side, 0, false));
				SkinTools.Skin skin = third ? ItemFigure.skin() : null;
				p = (pw, ph) -> {
					Raster r = new Raster(pw * 2, ph * 2).clear(ff);
					float dist = third ? 2.7f : 0, ex = -(float) Math.sin(orbit) * dist, ez = (float) Math.cos(orbit) * dist;
					if (!free) {
						ex = ez = 0;
					}
					Matrix4f cam = camera(fy, free ? 9 : 6, fr, ex, third ? 2 : 1.62f, ez);
					floor(r, cam, ground, tint, ex, ez);
					// ein kleiner Turm in der Ferne, damit man das Naeherkommen sieht
					if (log != null && logTop != null && tnt != null && tntTop != null && pump != null && pumpTop != null) {
						cube(r, cam, -0.5f, 0, -9, 1, logTop, log, -1, 0);
						cube(r, cam, -0.5f, 1, -9, 1, pumpTop, pump, -1, 0);
						cube(r, cam, 2.2f, 0, -8, 1, tntTop, tnt, -1, 0);
						cube(r, cam, -4.5f, 0, -7, 1, logTop, log, -1, 0);
						cube(r, cam, 4.5f, 0, 5, 1, tntTop, tnt, -1, 0);
						cube(r, cam, -3, 0, 6, 1, pumpTop, pump, -1, 0);
					}
					if (skin != null) {
						ItemFigure.body(r, new Matrix4f(cam).scale(0.9375f).translate(0, 1.5f, 0).scale(-1, -1, 1), skin);
					}
					int[] out = finish(look(pw, ph, scene, bright, ff, fy, free ? 9 : 6, fr), r, 0);
					if (!third) {
						Raster near = new Raster(pw * 2, ph * 2).clear(eye);
						near.item(hand, sword, 0);
						finish(out, near, 0);
					}
					if (strength > 0) {
						if (before != null && before.length == out.length) {
							for (int i = 0; i < out.length; i++) {
								out[i] = 0xFF000000 | CustomSky.mix(out[i], before[i], Math.min(0.92f, strength));
							}
						}
						before = out.clone();
					}
					return finish(out, new Raster(pw * 2, ph * 2), radius);
				};
			}
			case "skin_totem" -> {
				SkinTools.Skin skin = ItemFigure.skin(Settings.TT_NAME.getText().trim());
				int[] px = skin == null ? null : SkinTotem.figure(skin);
				float angle = (float) (t * 60 % 360);
				p = (pw, ph) -> {
					Raster r = new Raster(pw * 2, ph * 2).clear(40);
					if (px != null) {
						int n = (int) Math.round(Math.sqrt(px.length));
						r.item(new Matrix4f().translate(0, 0.02f * (float) Math.sin(t * 2), -1.75f).rotateX(rad(6)).rotateY(rad(angle)).translate(-0.5f, -0.5f, -0.5f), new TexturePack.Tex("", n, n, px), 0.35f);
					}
					return finish(look(pw, ph, scene, bright, eye, 0, 0, 0), r, radius);
				};
			}
			case "hide_armor" -> {
				boolean mod = t % 4.5 > 1.6;
				label = mod ? "Hide Armor" : "Normal";
				SkinTools.Skin skin = ItemFigure.skin();
				String[] kinds = {"helmet", "chestplate", "leggings", "boots"};
				Setting[] on = {Settings.ARMOR_HELMET, Settings.ARMOR_CHEST, Settings.ARMOR_LEGS, Settings.ARMOR_BOOTS};
				TexturePack.Tex[] worn = new TexturePack.Tex[4];
				int[] alpha = new int[4];
				for (int i = 0; i < 4; i++) {
					worn[i] = first("entity/equipment/humanoid" + (i == 2 ? "_leggings" : "") + "/diamond", "models/armor/diamond_layer_" + (i == 2 ? 2 : 1));
					alpha[i] = mod && on[i].bool() ? 255 - 255 * Settings.ARMOR_TRANSPARENCY.get() / 100 : 255;
				}
				p = (pw, ph) -> {
					Raster r = new Raster(pw * 2, ph * 2).clear(40);
					if (skin != null) {
						Matrix4f b = new Matrix4f().translate(0, 0.62f, -3.7f).rotateX(rad(5)).rotateY(rad(28 * (float) Math.sin(t * 0.8))).scale(1, -1, -1);
						ItemFigure.body(r, b, skin);
						for (int i : new int[] {2, 3, 1, 0}) {
							if (worn[i] != null && alpha[i] > 12) {
								ItemFigure.armor(r, b, kinds[i], worn[i], alpha[i] << 24 | 0xFFFFFF);
							}
						}
					}
					return finish(look(pw, ph, scene, bright, eye, 0, 0, 0), r, radius);
				};
			}
			case "wavy_capes" -> {
				boolean on = !(t % 7 < 2);
				label = on ? "Wavy Capes" : "Normal";
				SkinTools.Skin skin = ItemFigure.skin();
				float strength = on ? Settings.WC_STRENGTH.get() / 100f : 0, speed = Settings.WC_SPEED.get() / 100f;
				int parts = on ? Settings.WC_PARTS.get() : 1;
				p = (pw, ph) -> {
					Raster r = new Raster(pw * 2, ph * 2).clear(40);
					Matrix4f b = new Matrix4f().translate(0, 0.62f, -3.7f).rotateX(rad(5)).rotateY(rad(205 + 18 * (float) Math.sin(t * 0.7))).scale(1, -1, -1);
					if (skin != null) {
						ItemFigure.body(r, b, skin);
					}
					TexturePack.Tex art = new TexturePack.Tex("", 40, 64, capePicture((float) t * 20));
					float top = 0.02f, back = 0.135f, step = 1f / parts;
					for (int i = 0; i < parts; i++) { // vom Laufwind nach hinten gehoben, Wellen laufen nach unten
						float k = (i + 0.5f) / parts, a = rad(24 + 26 * strength * k * (0.55f + 0.45f * (float) Math.sin(t * 5.2 * speed - k * 5)));
						float y1 = top + step * (float) Math.cos(a), z1 = back + step * (float) Math.sin(a);
						for (int face = 0; face < 2; face++) {
							float o = face * -0.03f;
							r.quad(b, new float[] {-0.3125f, top, back + o, 0.3125f, top, back + o, 0.3125f, y1, z1 + o, -0.3125f, y1, z1 + o},
									new float[] {39.99f, 64f * i / parts, 0, 64f * i / parts, 0, 64f * (i + 1) / parts, 39.99f, 64f * (i + 1) / parts}, art, face == 0 ? -1 : 0xFF707070, true, 0);
						}
						top = y1;
						back = z1;
					}
					return finish(look(pw, ph, scene, bright, eye, 0, 0, 0), r, radius);
				};
			}
			case "clear_background" -> {
				boolean mod = t % 5 > 2;
				int dim = mod ? Settings.CB_DIM.get() * 255 / 100 : 0xC8, col = mod ? Settings.CB_COLOR.argb() & 0xFFFFFF : 0x101010;
				label = mod ? "Clear Background" : "Normal";
				p = (pw, ph) -> {
					int[] out = look(pw, ph, scene, bright, eye, 0, 0, 0);
					for (int i = 0; i < out.length; i++) {
						out[i] = 0xFF000000 | CustomSky.mix(out[i], col, dim / 255f);
					}
					return finish(out, new Raster(pw * 2, ph * 2), radius);
				};
				over = () -> inventory(g, x + w / 2, y + h / 2 + 4, Math.min(1, Math.min((w - 16) / 176f, (h - 30) / 92f)), null);
			}
			case "clear_water", "clear_lava" -> {
				boolean lava = m.id.equals("clear_lava"), mod = t % 5 > 2;
				boolean above = (lava ? Settings.CL_ABOVE : Settings.CW_ABOVE).bool(), inside = (lava ? Settings.CL_INSIDE : Settings.CW_INSIDE).bool();
				label = above ? mod ? m.name : "Normal" : mod && inside ? "When you are in it" : "From above";
				TexturePack.Tex still = tex(lava ? "block/lava_still" : "block/water_still"), under = tex(lava ? "block/magma" : "block/sand"), wall = tex(lava ? "block/netherrack" : "block/dirt");
				TexturePack.Tex ore = tex("block/diamond_ore"), gold = tex("block/gold_block"), log = tex("block/oak_log"), logTop = tex("block/oak_log_top");
				int own = ClearFluids.previewColor(), rgb = lava ? 0xFFFFFF : mod && own >= 0 ? own : 0x3F76E4;
				int alpha = 255 * (!mod ? 100 : above ? (lava ? Settings.CL_SURFACE : Settings.CW_SURFACE).get() : inside ? 0 : 100) / 100;
				int frames = still == null ? 1 : Math.max(1, still.h() / still.w()), frame = (int) (t * (lava ? 6 : 10)) % frames;
				p = (pw, ph) -> {
					Raster r = new Raster(pw * 2, ph * 2).clear(62);
					Matrix4f cam = camera(12 * (float) Math.sin(t * 0.4), 30, 0, 0, 2.4f, 0.4f);
					pool(r, cam, ground, tint, under == null ? ground : under, wall == null ? ground : wall);
					if (ore != null && gold != null && log != null && logTop != null) {
						cube(r, cam, -2, -2, -5, 1, ore, ore, -1, 0);
						cube(r, cam, 1, -2, -4, 1, gold, gold, -1, 0);
						cube(r, cam, 0, -2, -6, 1, logTop, log, -1, 0);
					}
					for (int bx = -3; bx < 3 && still != null; bx++) {
						for (int bz = -7; bz < -2; bz++) {
							float n = still.w(), v = frame * n;
							r.quad(cam, new float[] {bx, -0.12f, bz, bx + 1, -0.12f, bz, bx + 1, -0.12f, bz + 1, bx, -0.12f, bz + 1}, new float[] {0, v + 0.01f, n, v + 0.01f, n, v + n - 0.01f, 0, v + n - 0.01f}, still, alpha << 24 | rgb, false, 0);
						}
					}
					return finish(look(pw, ph, scene, bright, 62, 12 * (float) Math.sin(t * 0.4), 30, 0), r, radius);
				};
			}
			default -> {
				// etwas am Boden: Kamera schaut nach unten
				float pitch = m.id.equals("light_overlay") ? 30 : 17, fov = 62;
				Matrix4f cam = camera(m.id.equals("light_overlay") ? 24 : 0, pitch, 0, 0, m.id.equals("light_overlay") ? 2.6f : 1.62f, 0);
				TexturePack.Tex tnt = tex("block/tnt_side"), tntTop = tex("block/tnt_top"), chest = tex("entity/chest/normal"), lamp = tex("block/glowstone"), dia = tex("block/diamond_ore");
				java.util.List<float[]> marks = new java.util.ArrayList<>();
				switch (m.id) {
					case "light_overlay" -> {
						float a = Settings.LO_ALPHA.get() / 100f;
						for (int lx = -4; lx <= 5; lx++) {
							for (int lz = -9; lz <= -1; lz++) {
								if (lx == 1 && lz == -5) {
									continue; // dort steht die Lampe
								}
								double d = Math.abs(lx - 1) + Math.abs(lz + 5);
								marks.add(new float[] {lx, lz, d <= 3 ? 0 : d <= 5 && Settings.LO_NIGHT.bool() ? 2 : 1, a});
							}
						}
					}
					case "tnt_timer" -> {
						double fuse = 4 - t % 4;
						if (Settings.TNT_LAST.get() == 0 || fuse <= Settings.TNT_LAST.get()) {
							String text = (Settings.TNT_DECIMALS.bool() ? String.format(java.util.Locale.ROOT, "%.1fs", fuse) : (int) Math.ceil(fuse) + "s") + (Settings.TNT_DISTANCE.bool() ? "  3m" : "");
							int c = Settings.TNT_COLOR_MODE.get() == 1 ? 0xFF000000 | Settings.TNT_COLOR.argb() : fuse > 2.5 ? 0xFF55FF55 : fuse > 1.2 ? 0xFFFFFF55 : 0xFFFF5555;
							float[] s = spot(cam, fov, aspect, 0, 1.45f, -3.4f);
							over = () -> sign(g, font, text, x + s[0] * w, y + s[1] * h, 1.1f * Settings.TNT_SCALE.get() / 100f, c, Settings.TNT_BG.bool(), Settings.TNT_SHADOW.bool());
						}
					}
					case "pings" -> {
						float[] s = spot(cam, fov, aspect, 0, 0.6f, -4.5f);
						over = () -> Pings.preview(g, font, Math.round(x + s[0] * w), Math.round(y + s[1] * h));
					}
					case "chest_search" -> label = "Diamond";
					default -> { }
				}
				String id = m.id;
				int beam = Settings.CS_COLOR.argb() & 0xFFFFFF;
				TexturePack.Tex apple = tex("item/apple");
				boolean flat = Settings.IP_FLAT.bool(), sit = Settings.IP_BLOCKS.bool(), tumble = Settings.IP_TUMBLE.bool(), any = Settings.IP_RANDOM.bool();
				float turn = Settings.IP_TUMBLE_SPEED.get() / 100f;
				p = (pw, ph) -> {
					Raster r = new Raster(pw * 2, ph * 2).clear(fov);
					floor(r, cam, ground, tint, 0, 0);
					float spin = (float) (t * 57 % 360), hop = 0.1f * (float) Math.sin(t * 2) + 0.1f;
					switch (id) {
						case "tnt_timer" -> {
							if (tnt != null && tntTop != null) {
								cube(r, cam, -0.5f, 0, -3.9f, 1, tntTop, tnt, -1, (int) (t * 4) % 2 == 0 ? 0xB0FFFFFF : 0);
							}
						}
						case "pings" -> {
							if (dia != null) {
								cube(r, cam, -0.5f, 0, -5, 1, dia, dia, -1, 0);
								cube(r, cam, 0.5f, 0, -5, 1, dia, dia, -1, 0);
							}
						}
						case "light_overlay" -> {
							if (lamp != null) {
								cube(r, cam, 1, 0, -5, 1, lamp, lamp, -1, 0);
							}
							boolean alt = Settings.LO_COLORS.get() == 1;
							int style = Settings.LO_STYLE.get();
							for (float[] k : marks) {
								int c = k[2] == 1 ? alt ? 0xFF8C00 : 0xFF2E2E : k[2] == 2 ? 0xFFE033 : alt ? 0x408CFF : 0x33E659;
								if (style != 0) {
									flat(r, cam, k[0] + 0.08f, k[1] + 0.08f, k[0] + 0.92f, k[1] + 0.92f, 0.012f, Math.round(255 * k[3] * (style == 2 ? 0.3f : 0.55f)) << 24 | c);
								}
								if (style != 1) {
									int col = Math.round(255 * k[3]) << 24 | c;
									cross(r, cam, k[0] + 0.12f, k[1] + 0.12f, k[0] + 0.88f, k[1] + 0.88f, col);
									cross(r, cam, k[0] + 0.88f, k[1] + 0.12f, k[0] + 0.12f, k[1] + 0.88f, col);
								}
							}
						}
						case "chest_search" -> {
							if (chest != null && chest.w() == chest.h()) {
								for (int i = 0; i < 3; i++) {
									Matrix4f c = new Matrix4f(cam).translate(-1.7f + i * 1.7f, 0, -4.6f);
									r.box(c, chest, 0, 19, -7, 0, -7, 14, 10, 14, 0, false, 64, -1);
									r.box(c, chest, 0, 0, -7, 9, -7, 14, 5, 14, 0, false, 64, -1);
									r.box(c, chest, 0, 0, -1, 7, 7, 2, 4, 1, 0, false, 64, -1);
								}
							}
							for (int i = 0; i < 2; i++) { // Lichtstrahl
								float b = i == 0 ? 0.07f : 0.17f, z = -4.6f + (i == 0 ? 0.02f : 0);
								r.quad(cam, new float[] {-b, 12, z, b, 12, z, b, 0.9f, z, -b, 0.9f, z}, new float[8], null, (i == 0 ? 0x90 : 0x40) << 24 | beam, false, 0);
							}
							float e = 0.46f, y0 = 0.01f, y1 = 0.9f, zf = -4.1f, l = 0.24f, d = 0.035f;
							for (int s = 0; s < 4; s++) { // Klammern an den Ecken
								float sx = s % 2 == 0 ? -1 : 1, cy = s < 2 ? y0 : y1, sy = s < 2 ? 1 : -1;
								r.quad(cam, new float[] {sx * e, cy, zf, sx * (e - l), cy, zf, sx * (e - l), cy + sy * d, zf, sx * e, cy + sy * d, zf}, new float[8], null, 0xFF000000 | beam, false, 0);
								r.quad(cam, new float[] {sx * e, cy, zf, sx * (e - d), cy, zf, sx * (e - d), cy + sy * l, zf, sx * e, cy + sy * l, zf}, new float[8], null, 0xFF000000 | beam, false, 0);
							}
						}
						default -> { // item_physics
							lie(r, cam, sword, -0.85f, -2.7f, flat, any ? 35 : 0, spin, hop);
							if (apple != null) {
								lie(r, cam, apple, 0.15f, -3.3f, flat, any ? 110 : 0, spin, hop);
							}
							if (tnt != null && tntTop != null) {
								Matrix4f b = new Matrix4f(cam).translate(1.05f, sit ? 0 : 0.12f + hop, -2.7f).rotateY(rad(sit ? any ? 28 : 0 : spin));
								cube(r, b, -0.14f, 0, -0.14f, 0.28f, tntTop, tnt, -1, 0);
							}
							double c = t % 2.4;
							if (c < 0.9) { // eins faellt herunter
								Matrix4f f = new Matrix4f(cam).translate(-0.1f, 2.4f * (float) (1 - c * c / 0.81) + 0.1f, -2.4f);
								if (tumble) {
									f.rotateX(rad((float) c * 500 * turn)).rotateZ(rad((float) c * 330 * turn));
								} else {
									f.rotateY(rad(spin));
								}
								r.item(f.scale(0.5f).translate(-0.5f, -0.5f, -0.5f), sword, 0);
							} else {
								lie(r, cam, sword, -0.1f, -2.4f, flat, any ? 200 : 0, spin, hop);
							}
						}
					}
					return finish(look(pw, ph, scene, bright, fov, id.equals("light_overlay") ? 24 : 0, pitch, 0), r, radius);
				};
			}
		}
		if (!LIVE.draw(g, x, y, w, h, 520, p)) {
			PreviewScene.chosen(g, x, y, w, h, m);
		} else if (over != null) {
			over.run();
		}
		if (m.id.matches("low_shield|shield_status|low_fire|item_model|zoom|fov_changer|motion_blur|no_hurtcam")) {
			int cx = x + w / 2, cy = y + h / 2;
			g.fill(cx - 4, cy, cx + 5, cy + 1, 0xC8FFFFFF);
			g.fill(cx, cy - 4, cx + 1, cy, 0xC8FFFFFF);
			g.fill(cx, cy + 1, cx + 1, cy + 5, 0xC8FFFFFF);
		}
		return label;
	}

	private static void lie(Raster r, Matrix4f cam, TexturePack.Tex t, float x, float z, boolean flat, float angle, float spin, float hop) {
		Matrix4f m = new Matrix4f(cam);
		if (flat) {
			m.translate(x, 0.02f, z).rotateY(rad(angle)).rotateX(rad(-90));
		} else {
			m.translate(x, 0.32f + hop, z).rotateY(rad(spin));
		}
		r.item(m.scale(0.5f).translate(-0.5f, -0.5f, -0.5f), t, 0);
	}

	private static void flat(Raster r, Matrix4f cam, float x0, float z0, float x1, float z1, float y, int color) {
		r.quad(cam, new float[] {x0, y, z0, x1, y, z0, x1, y, z1, x0, y, z1}, new float[8], null, color, false, 0);
	}

	/** Linie auf dem Boden. */
	private static void cross(Raster r, Matrix4f cam, float x0, float z0, float x1, float z1, int color) {
		float dx = x1 - x0, dz = z1 - z0, l = (float) Math.sqrt(dx * dx + dz * dz), nx = -dz / l * 0.025f, nz = dx / l * 0.025f;
		r.quad(cam, new float[] {x0 + nx, 0.02f, z0 + nz, x1 + nx, 0.02f, z1 + nz, x1 - nx, 0.02f, z1 - nz, x0 - nx, 0.02f, z0 - nz}, new float[8], null, color, false, 0);
	}

	private static void sign(GuiGraphicsExtractor g, Font font, String text, float cx, float cy, float s, int color, boolean bg, boolean shadow) {
		int tw = font.width(text);
		Gfx.push(g);
		Gfx.translate(g, cx, cy);
		Gfx.scale(g, s);
		if (bg) {
			g.fill(-tw / 2 - 2, -2, tw / 2 + 2, 10, 0x70000000);
		}
		Gfx.text(g, font, text, -tw / 2, 0, color, shadow);
		Gfx.pop(g);
	}

	/** Kleines Inventar (drei Reihen und die Hotbar); theme = null: wie bei Minecraft. */
	static void inventory(GuiGraphicsExtractor g, int cx, int cy, float s, CustomInventory.Theme theme) {
		inventory(g, cx, cy, s, theme, 0, false);
	}

	/** dim: so stark werden alle anderen Items als die Goldaepfel abgedunkelt (0..1); locked: ein gesperrter Platz. */
	static void inventory(GuiGraphicsExtractor g, int cx, int cy, float s, CustomInventory.Theme theme, float dim, boolean locked) {
		CustomInventory.Theme t = theme != null ? theme : CustomInventory.MINECRAFT;
		int a = t.alpha() << 24;
		Gfx.push(g);
		Gfx.translate(g, cx, cy);
		Gfx.scale(g, s);
		g.fill(-87, -46, 87, 46, a | t.outline());
		g.fill(-88, -45, 88, 45, a | t.outline());
		g.fill(-87, -45, 87, 45, a | t.bg());
		g.fill(-87, -45, 86, -43, a | t.light());
		g.fill(-87, -45, -85, 44, a | t.light());
		g.fill(-86, 43, 87, 45, a | t.shadow());
		g.fill(85, -44, 87, 45, a | t.shadow());
		ItemStack[] it = items();
		for (int i = 0; i < 36; i++) {
			int x = -81 + i % 9 * 18, y = -38 + i / 9 * 18 + (i >= 27 ? 4 : 0);
			g.fill(x, y, x + 18, y + 18, a | t.light());
			g.fill(x, y, x + 17, y + 17, a | t.shadow());
			g.fill(x + 1, y + 1, x + 17, y + 17, a | t.slot());
			if (i == 12 && theme != null) {
				g.fill(x + 1, y + 1, x + 17, y + 17, 0x70000000 | t.accent());
			}
			ItemStack st = it[(i * 7 + i / 5) % it.length];
			if (!st.isEmpty()) {
				Gfx.item(g, st, x + 1, y + 1);
			}
			if (dim > 0) {
				over(g, () -> {
					if (st.is(net.minecraft.world.item.Items.GOLDEN_APPLE)) {
						Ui.ring(g, x, y, 18, 18, 2, 0xFFFFFFFF);
					} else {
						g.fill(x + 1, y + 1, x + 17, y + 17, Math.round(255 * dim) << 24);
					}
				});
			}
			if (locked && i == 27) {
				over(g, () -> Ui.icon(g, "lock", x + 9, y + 9, 8, 0xFFFF5A5A));
			}
		}
		Gfx.pop(g);
	}

	/** Bild eines Umhangs: Farbe plus Leuchten. */
	private static int[] capePicture(float t) {
		int[] base = new int[40 * 64], light = new int[40 * 64];
		CapeArt.paint("galaxy", t, 40, 64, base, light);
		for (int i = 0; i < base.length; i++) {
			int out = 0xFF000000;
			for (int sh = 0; sh <= 16; sh += 8) {
				out |= Math.min(255, (base[i] >> sh & 255) + (light[i] >> sh & 255) * (light[i] >>> 24) / 255) << sh;
			}
			base[i] = out;
		}
		return base;
	}

	/** Ueber Items zeichnen. */
	private static void over(GuiGraphicsExtractor g, Runnable r) {
		Gfx.push(g);
		Gfx.front(g);
		r.run();
		Gfx.pop(g);
	}

	private static ItemStack[] some;

	private static ItemStack[] items() {
		if (some == null) {
			some = new ItemStack[] {new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD), ItemStack.EMPTY, new ItemStack(net.minecraft.world.item.Items.GOLDEN_APPLE), ItemStack.EMPTY,
					new ItemStack(net.minecraft.world.item.Items.OAK_LOG), ItemStack.EMPTY, ItemStack.EMPTY, new ItemStack(net.minecraft.world.item.Items.ENDER_PEARL), ItemStack.EMPTY,
					new ItemStack(net.minecraft.world.item.Items.TORCH), new ItemStack(net.minecraft.world.item.Items.COOKED_BEEF), ItemStack.EMPTY, ItemStack.EMPTY};
		}
		return some;
	}
}
