package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

import java.util.List;
import java.util.function.Function;

/** Dreht ein Item so, wie es im Spiel aussieht: Ruestung am eigenen Spieler, Schild, Dreizack, Kiste, Block oder Bild mit Dicke. */
final class ItemFigure {
	private static SkinTools.Skin skin;
	private static boolean asked;

	private ItemFigure() {}

	/** Eigener Skin; bis er geladen ist (oder ohne Internet) Steve. */
	static SkinTools.Skin skin() {
		if (!asked) {
			asked = true;
			TexturePack.Tex t = TexturePack.original("minecraft:entity/player/wide/steve");
			if (t != null) {
				skin = new SkinTools.Skin("", "", false, t.w(), t.h(), t.argb());
			}
			SkinTools.lookup(Minecraft.getInstance().getUser().getName()).thenAccept(s -> skin = s);
		}
		return skin;
	}

	private static final java.util.Map<String, SkinTools.Skin> NAMED = new java.util.concurrent.ConcurrentHashMap<>();
	private static String wanted = "";
	private static long wantedAt;

	/** Skin eines Spielers (leer = eigener); erst laden, wenn der Name kurz steht. */
	static SkinTools.Skin skin(String name) {
		if (name.isEmpty()) {
			return skin();
		}
		long now = System.currentTimeMillis();
		if (!name.equals(wanted)) {
			wanted = name;
			wantedAt = now;
		} else if (wantedAt > 0 && now - wantedAt > 800) {
			wantedAt = 0;
			if (!NAMED.containsKey(name)) {
				SkinTools.lookup(name).thenAccept(s -> {
					if (s != null) {
						NAMED.put(name, s);
					}
				});
			}
		}
		return NAMED.getOrDefault(name, skin());
	}

	/** tex liefert das aktuelle Bild (auch ungespeichert) zu einer Textur-ID. angle in Grad. */
	static int[] paint(int w, int h, String itemId, List<WornLook.Part> parts, boolean cube, Function<String, TexturePack.Tex> tex, SkinTools.Skin skin, float angle) {
		Raster r = new Raster(w * 2, h * 2).clear(30);
		String item = itemId.substring(itemId.indexOf(':') + 1), kind = item.substring(item.lastIndexOf('_') + 1);
		WornLook.Part worn = parts.stream().filter(p -> !p.label().equals("Icon") && p.tex().matches(".*:(entity|models)/.*")).findFirst().orElse(null);
		TexturePack.Tex t = worn == null ? null : tex.apply(worn.tex());
		boolean armor = kind.equals("helmet") || kind.equals("chestplate") || kind.equals("leggings") || kind.equals("boots");
		if (t != null && (armor || kind.equals("elytra")) && skin != null) {
			float mid = switch (kind) {
				case "helmet" -> -2.5f;
				case "chestplate" -> 5;
				case "leggings" -> 14.5f;
				case "boots" -> 17.5f;
				default -> 9;
			};
			Matrix4f m = view(w, h, kind.equals("elytra") ? 27 : 18.5f, 18, mid, kind.equals("elytra") ? angle + 180 : angle, 8);
			body(r, m, skin);
			if (kind.equals("elytra")) {
				wings(r, m, t);
			} else {
				armor(r, m, kind, t, -1);
				for (WornLook.Part p : parts) {
					TexturePack.Tex o = p.label().equals("Body overlay") ? tex.apply(p.tex()) : null;
					if (o != null) {
						armor(r, m, kind, o, -1);
					}
				}
			}
		} else if (t != null && kind.equals("shield")) {
			shield(r, view(w, h, 26, 16, 0, angle, 6), t, -1);
		} else if (t != null && kind.equals("trident")) {
			trident(r, view(w, h, 34, 8, 11.5f, angle, 4).rotateZ(0.5f), t);
		} else if (t != null && kind.equals("chest") && t.w() == t.h()) {
			Matrix4f m = view(w, h, 22, 22, 0, angle + 180, 24).rotateZ((float) Math.PI);
			r.box(m, t, 0, 19, -7, -7, -7, 14, 10, 14, 0, false, 64, -1);
			r.box(m, t, 0, 0, -7, 2, -7, 14, 5, 14, 0, false, 64, -1);
			r.box(m, t, 0, 0, -1, 0, 7, 2, 4, 1, 0, false, 64, -1);
		} else if (t != null && kind.equals("box")) {
			Matrix4f m = view(w, h, 25, 25, 16, angle, 24);
			r.box(m, t, 0, 28, -8, 16, -8, 16, 8, 16, 0, false, 64, -1);
			r.box(m, t, 0, 0, -8, 8, -8, 16, 12, 16, 0, false, 64, -1);
		} else if (t != null && kind.equals("bed")) {
			Matrix4f m = view(w, h, 28, 38, 0, angle, 32).rotateX((float) Math.PI / 2);
			r.box(m, t, 0, 0, -8, -16, -3, 16, 16, 6, 0, false, 64, -1);
			r.box(m, t, 0, 22, -8, 0, -3, 16, 16, 6, 0, false, 64, -1);
		} else {
			TexturePack.Tex icon = parts.isEmpty() ? null : tex.apply(parts.get(0).tex());
			if (icon != null && cube) {
				block(r, view(w, h, 25, 25, 0, angle, 26), parts, tex, icon);
			} else if (icon != null) {
				Matrix4f m = view(w, h, 21, 17, 0, angle, 6).scale(1, -1, -1).translate(-0.5f, -0.5f, -0.5f);
				r.item(m, icon, 0);
			}
		}
		return r.half();
	}

	/** Kamera auf ein Modell (y nach unten): high/wide = wie viele Modell-Pixel ins Bild muessen, mid = Hoehe der Bildmitte. */
	private static Matrix4f view(int w, int h, float high, float wide, float mid, float angle, float tilt) {
		float d = Math.max(high, wide * h / w) / 32f / (float) Math.tan(Math.toRadians(15)) + 0.35f;
		return new Matrix4f().translate(0, 0, -d).rotateX((float) Math.toRadians(tilt)).rotateY((float) Math.toRadians(angle)).scale(1, -1, -1).translate(0, -mid / 16f, 0);
	}

	private static Matrix4f at(Matrix4f m, float x, float y, float z) {
		return new Matrix4f(m).translate(x / 16f, y / 16f, z / 16f);
	}

	private static final float ARM = 0.12f;

	/** Spieler mit beiden Skin-Schichten. */
	static void body(Raster r, Matrix4f m, SkinTools.Skin s) {
		TexturePack.Tex t = new TexturePack.Tex("", s.width(), s.height(), s.argb());
		boolean old = s.height() == 32;
		int aw = s.slim() ? 3 : 4;
		Matrix4f ra = at(m, -5, s.slim() ? 2.5f : 2, 0).rotateZ(ARM), la = at(m, 5, s.slim() ? 2.5f : 2, 0).rotateZ(-ARM), rl = at(m, -1.9f, 12, 0), ll = at(m, 1.9f, 12, 0);
		r.box(m, t, 0, 0, -4, -8, -4, 8, 8, 8, 0, false, 64, -1);
		r.box(m, t, 16, 16, -4, 0, -2, 8, 12, 4, 0, false, 64, -1);
		r.box(ra, t, 40, 16, s.slim() ? -2 : -3, -2, -2, aw, 12, 4, 0, false, 64, -1);
		r.box(rl, t, 0, 16, -2, 0, -2, 4, 12, 4, 0, false, 64, -1);
		if (old) {
			r.box(la, t, 40, 16, -1, -2, -2, 4, 12, 4, 0, true, 64, -1);
			r.box(ll, t, 0, 16, -2, 0, -2, 4, 12, 4, 0, true, 64, -1);
			return;
		}
		r.box(la, t, 32, 48, -1, -2, -2, aw, 12, 4, 0, false, 64, -1);
		r.box(ll, t, 16, 48, -2, 0, -2, 4, 12, 4, 0, false, 64, -1);
		r.box(m, t, 32, 0, -4, -8, -4, 8, 8, 8, 0.5f, false, 64, -1);
		r.box(m, t, 16, 32, -4, 0, -2, 8, 12, 4, 0.25f, false, 64, -1);
		r.box(ra, t, 40, 32, s.slim() ? -2 : -3, -2, -2, aw, 12, 4, 0.25f, false, 64, -1);
		r.box(la, t, 48, 48, -1, -2, -2, aw, 12, 4, 0.25f, false, 64, -1);
		r.box(rl, t, 0, 32, -2, 0, -2, 4, 12, 4, 0.25f, false, 64, -1);
		r.box(ll, t, 0, 48, -2, 0, -2, 4, 12, 4, 0.25f, false, 64, -1);
	}

	static void armor(Raster r, Matrix4f m, String kind, TexturePack.Tex t, int tint) {
		Matrix4f ra = at(m, -5, 2, 0).rotateZ(ARM), la = at(m, 5, 2, 0).rotateZ(-ARM), rl = at(m, -1.9f, 12, 0), ll = at(m, 1.9f, 12, 0);
		switch (kind) {
			case "helmet" -> {
				r.box(m, t, 0, 0, -4, -8, -4, 8, 8, 8, 1, false, 64, tint);
				r.box(m, t, 32, 0, -4, -8, -4, 8, 8, 8, 1.5f, false, 64, tint);
			}
			case "chestplate" -> {
				r.box(m, t, 16, 16, -4, 0, -2, 8, 12, 4, 1, false, 64, tint);
				r.box(ra, t, 40, 16, -3, -2, -2, 4, 12, 4, 1, false, 64, tint);
				r.box(la, t, 40, 16, -1, -2, -2, 4, 12, 4, 1, true, 64, tint);
			}
			default -> {
				float g = kind.equals("boots") ? 1 : 0.5f;
				if (kind.equals("leggings")) {
					r.box(m, t, 16, 16, -4, 0, -2, 8, 12, 4, 0.52f, false, 64, tint);
				}
				r.box(rl, t, 0, 16, -2, 0, -2, 4, 12, 4, g - 0.02f, false, 64, tint);
				r.box(ll, t, 0, 16, -2, 0, -2, 4, 12, 4, g, true, 64, tint);
			}
		}
	}

	private static void wings(Raster r, Matrix4f m, TexturePack.Tex t) {
		r.box(at(m, 5, 0, 2.2f).rotateZ(-0.34f).rotateX(0.26f), t, 22, 0, -10, 0, 0, 10, 20, 2, 1, false, 64, -1);
		r.box(at(m, -5, 0, 2.2f).rotateZ(0.34f).rotateX(0.26f), t, 22, 0, 0, 0, 0, 10, 20, 2, 1, true, 64, -1);
	}

	/** Schild wie im Spiel: Platte und Griff (y nach unten, Vorderseite bei -z). */
	static void shield(Raster r, Matrix4f m, TexturePack.Tex t, int tint) {
		r.box(m, t, 0, 0, -6, -11, -2, 12, 22, 1, 0, false, 64, tint);
		r.box(m, t, 26, 0, -1, -3, -1, 2, 6, 6, 0, false, 64, tint);
	}

	private static void trident(Raster r, Matrix4f m, TexturePack.Tex t) {
		r.box(m, t, 0, 6, -0.5f, 2, -0.5f, 1, 25, 1, 0, false, 32, -1);
		r.box(m, t, 4, 0, -1.5f, 0, -0.5f, 3, 2, 1, 0, false, 32, -1);
		r.box(m, t, 4, 3, -2.5f, -3, -0.5f, 1, 4, 1, 0, false, 32, -1);
		r.box(m, t, 0, 0, -0.5f, -4, -0.5f, 1, 4, 1, 0, false, 32, -1);
		r.box(m, t, 4, 3, 1.5f, -3, -0.5f, 1, 4, 1, 0, true, 32, -1);
	}

	private static void block(Raster r, Matrix4f m, List<WornLook.Part> parts, Function<String, TexturePack.Tex> tex, TexturePack.Tex any) {
		TexturePack.Tex top = any, side = any, front = null, bottom = null;
		for (WornLook.Part p : parts) {
			String n = p.tex().substring(p.tex().lastIndexOf('_') + 1);
			TexturePack.Tex t = tex.apply(p.tex());
			if (t == null) {
				continue;
			}
			switch (n) {
				case "top", "end" -> top = t;
				case "side" -> side = t;
				case "front" -> front = t;
				case "bottom" -> bottom = t;
				default -> { }
			}
		}
		float a = -0.5f, b = 0.5f;
		face(r, m, top, a, a, a, b, a, a, b, a, b, a, a, b);
		face(r, m, bottom == null ? top : bottom, a, b, b, b, b, b, b, b, a, a, b, a);
		face(r, m, front == null ? side : front, b, a, a, a, a, a, a, b, a, b, b, a);
		face(r, m, side, a, a, b, b, a, b, b, b, b, a, b, b);
		face(r, m, side, a, a, a, a, a, b, a, b, b, a, b, a);
		face(r, m, side, b, a, b, b, a, a, b, b, a, b, b, b);
	}

	private static void face(Raster r, Matrix4f m, TexturePack.Tex t, float... xyz) {
		int n = t.w(), k = Math.min(t.w(), t.h());
		r.quad(m, xyz, new float[] {0, 0, n, 0, n, k, 0, k}, t, -1, true, 0);
	}
}
