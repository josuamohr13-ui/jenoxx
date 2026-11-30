package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mini Me: ein kleiner Spieler mit dem Skin eines beliebigen Namens - auf der Schulter, an der Hand oder auf dem Kopf.
 * Der Skin wird ueber Mojang geladen und Pixel fuer Pixel als farbige Flaechen gezeichnet (keine Textur noetig,
 * daher in jeder Minecraft-Version gleich).
 */
public final class MiniMe {
	private static final float PX = 1f / 16f;
	private static final float SCALE = 0.34f;

	/** Ecken-Indizes je Seite (wie BoxMesh / Vanilla). */
	private static final int[][] FACE = {{5, 4, 0, 1}, {2, 3, 7, 6}, {0, 4, 7, 3}, {1, 0, 3, 2}, {5, 1, 2, 6}, {4, 5, 6, 7}};

	/** Ein Koerperteil: Drehpunkt (Modell-Pixel) und Flaechen (je 12 Koordinaten), Farben, Seiten. */
	private static final class Part {
		final float px, py, pz;
		final List<float[]> quads = new ArrayList<>();
		final List<int[]> info = new ArrayList<>(); // {argb, seite}

		Part(float px, float py, float pz) {
			this.px = px;
			this.py = py;
			this.pz = pz;
		}
	}

	private static final class Model {
		Part head, body, rArm, lArm, rLeg, lLeg;
	}

	private static final Map<String, Model> MODELS = new ConcurrentHashMap<>();
	private static final Map<String, Long> LOADING = new ConcurrentHashMap<>();

	private MiniMe() {}

	public static String cleanName(String s) {
		String c = s == null ? "" : s.replaceAll("[^A-Za-z0-9_]", "");
		return c.length() > 16 ? c.substring(0, 16) : c;
	}

	/** Eigener Mini-Me-Name (leer = du selbst). */
	public static String localName() {
		String n = cleanName(Settings.CO_MINIME_NAME.getText());
		return n.isEmpty() ? cleanName(Minecraft.getInstance().getUser().getName()) : n;
	}

	public static void setLocalName(String name) {
		Settings.CO_MINIME_NAME.setText(cleanName(name));
		Settings.save();
	}

	/** An welchem Koerperteil haengt der Mini Me? */
	public static ModelPart part(String value, ModelPart head, ModelPart rightArm, ModelPart body) {
		String id = idOf(value);
		return switch (id) {
			case "minime_head" -> head;
			case "minime_hand" -> rightArm;
			default -> body;
		};
	}

	private static String idOf(String value) {
		int at = value.indexOf('@');
		return at > 0 ? value.substring(0, at) : value;
	}

	/** Wessen Skin: "id@Name", sonst beim eigenen Spieler die Einstellung, bei anderen deren eigener Name. */
	private static String nameFor(int entityId, String value) {
		int at = value.indexOf('@');
		if (at > 0) {
			return value.substring(at + 1);
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && mc.player.getId() == entityId) {
			return localName();
		}
		Entity e = mc.level == null ? null : mc.level.getEntity(entityId);
		return e == null ? "" : cleanName(e.getName().getString());
	}

	private static Model model(String name) {
		String key = name.toLowerCase(Locale.ROOT);
		Model m = MODELS.get(key);
		if (m != null) {
			return m;
		}
		Long since = LOADING.get(key);
		long now = System.currentTimeMillis();
		if (since == null || (since < 0 && now + since > 60_000)) { // Fehler: nach einer Minute erneut versuchen
			LOADING.put(key, now);
			SkinTools.lookup(name).whenComplete((skin, err) -> {
				if (skin != null) {
					MODELS.put(key, build(skin));
					LOADING.remove(key);
				} else {
					LOADING.put(key, -System.currentTimeMillis());
				}
			});
		}
		return null;
	}

	/** Wird beim Wechsel des Namens aufgerufen, damit sofort neu geladen wird. */
	public static void forget(String name) {
		LOADING.remove(name.toLowerCase(Locale.ROOT));
	}

	// ---------- Modell aus dem Skin bauen ----------

	private static Model build(SkinTools.Skin s) {
		boolean tall = s.height() >= 64;
		int arm = s.slim() ? 3 : 4;
		Model m = new Model();
		m.head = new Part(0, 0, 0);
		box(m.head, s, 0, 0, -4, -8, -4, 8, 8, 8, 0, false);
		box(m.head, s, 32, 0, -4, -8, -4, 8, 8, 8, 0.5f, true);
		m.body = new Part(0, 0, 0);
		box(m.body, s, 16, 16, -4, 0, -2, 8, 12, 4, 0, false);
		m.rArm = new Part(-5, s.slim() ? 2.5f : 2, 0);
		box(m.rArm, s, 40, 16, s.slim() ? -2 : -3, -2, -2, arm, 12, 4, 0, false);
		m.lArm = new Part(5, s.slim() ? 2.5f : 2, 0);
		box(m.lArm, s, tall ? 32 : 40, tall ? 48 : 16, -1, -2, -2, arm, 12, 4, 0, false);
		m.rLeg = new Part(-1.9f, 12, 0);
		box(m.rLeg, s, 0, 16, -2, 0, -2, 4, 12, 4, 0, false);
		m.lLeg = new Part(1.9f, 12, 0);
		box(m.lLeg, s, tall ? 16 : 0, tall ? 48 : 16, -2, 0, -2, 4, 12, 4, 0, false);
		if (tall) {
			box(m.body, s, 16, 32, -4, 0, -2, 8, 12, 4, 0.25f, true);
			box(m.rArm, s, 40, 32, s.slim() ? -2 : -3, -2, -2, arm, 12, 4, 0.25f, true);
			box(m.lArm, s, 48, 48, -1, -2, -2, arm, 12, 4, 0.25f, true);
			box(m.rLeg, s, 0, 32, -2, 0, -2, 4, 12, 4, 0.25f, true);
			box(m.lLeg, s, 0, 48, -2, 0, -2, 4, 12, 4, 0.25f, true);
		}
		return m;
	}

	/** Ein Quader wie ModelPart.addBox: jede Textur-Zelle wird eine eigene farbige Flaeche. */
	private static void box(Part p, SkinTools.Skin s, int u, int v, float x, float y, float z, int dx, int dy, int dz,
							float grow, boolean overlay) {
		float[][] c = BoxMesh.corners(x - grow, y - grow, z - grow, x + dx + grow, y + dy + grow, z + dz + grow);
		float[][] uvs = BoxMesh.uvs(u, v, dx, dy, dz);
		for (int side = 0; side < 6; side++) {
			float u1 = uvs[side][0], v1 = uvs[side][1], u2 = uvs[side][2], v2 = uvs[side][3];
			int nu = Math.round(Math.abs(u2 - u1)), nv = Math.round(Math.abs(v2 - v1));
			if (nu == 0 || nv == 0) {
				continue;
			}
			int[] f = FACE[side];
			float[] c0 = c[f[0]], c1 = c[f[1]], c2 = c[f[2]];
			for (int i = 0; i < nu; i++) {
				for (int j = 0; j < nv; j++) {
					int tu = (int) Math.floor(u1 + (u2 - u1) * (i + 0.5f) / nu);
					int tv = (int) Math.floor(v1 + (v2 - v1) * (j + 0.5f) / nv);
					int argb = s.pixel(tu, tv);
					if (overlay) {
						if ((argb >>> 24) < 26) {
							continue;
						}
					}
					argb |= 0xFF000000;
					float s0 = i / (float) nu, s1 = (i + 1) / (float) nu, t0 = j / (float) nv, t1 = (j + 1) / (float) nv;
					float[] q = new float[12];
					point(q, 0, c0, c1, c2, s1, t0);
					point(q, 3, c0, c1, c2, s0, t0);
					point(q, 6, c0, c1, c2, s0, t1);
					point(q, 9, c0, c1, c2, s1, t1);
					p.quads.add(q);
					p.info.add(new int[]{argb, side});
				}
			}
		}
	}

	/** Punkt auf der Seite: c1 = (u1,v1), c0 = (u2,v1), c2 = (u1,v2). */
	private static void point(float[] q, int o, float[] c0, float[] c1, float[] c2, float s, float t) {
		for (int k = 0; k < 3; k++) {
			q[o + k] = c1[k] + s * (c0[k] - c1[k]) + t * (c2[k] - c1[k]);
		}
	}

	// ---------- Zeichnen ----------

	/** Aufruf aus Cosmetics.render (Pose steht schon am passenden Koerperteil). */
	public static void render(int entityId, String value, PoseStack pose, Cosmetics.Sink sink, float t, float walk, int light) {
		String name = nameFor(entityId, value);
		if (name.isEmpty()) {
			return;
		}
		Model m = model(name);
		if (m == null) {
			return;
		}
		String id = idOf(value);
		pose.pushPose();
		float sway = (float) Math.sin(t * 0.08f);
		switch (id) {
			case "minime_head" -> {
				pose.translate(0, -8.6f * PX, 0.5f * PX);
				pose.scale(SCALE, SCALE, SCALE);
				pose.translate(0, -12 * PX, 0); // Huefte auf den Kopf
				pose.mulPose(Axis.YP.rotationDegrees(sway * 8));
				draw(m, pose, sink, light, t, true, false);
			}
			case "minime_hand" -> {
				// haengt an deiner Hand: linker Arm nach oben gestreckt, pendelt beim Laufen
				pose.translate(-1 * PX, 10.5f * PX, 0);
				pose.mulPose(Axis.ZP.rotationDegrees(sway * 6 + walk * 10));
				pose.mulPose(Axis.YP.rotationDegrees(-25));
				pose.scale(SCALE, SCALE, SCALE);
				pose.translate(-6 * PX, 8 * PX, 0); // Hand des Mini Me an deine Hand
				draw(m, pose, sink, light, t, false, true);
			}
			default -> {
				pose.translate(-5.6f * PX, -0.3f * PX, 0.4f * PX); // rechte Schulter
				pose.scale(SCALE, SCALE, SCALE);
				pose.translate(0, -12 * PX, 0);
				pose.mulPose(Axis.YP.rotationDegrees(sway * 10));
				draw(m, pose, sink, light, t, true, false);
			}
		}
		pose.popPose();
	}

	private static void draw(Model m, PoseStack pose, Cosmetics.Sink sink, int light, float t, boolean sitting, boolean hanging) {
		float swing = (float) Math.sin(t * 0.12f);
		float look = (float) Math.sin(t * 0.03f) * 25;
		part(m.body, pose, sink, light, 0, 0, 0);
		part(m.head, pose, sink, light, (float) Math.sin(t * 0.05f) * 6, look, 0);
		if (sitting) {
			part(m.rArm, pose, sink, light, -20 + swing * 8, 0, 6);
			part(m.lArm, pose, sink, light, -20 - swing * 8, 0, -6);
			part(m.rLeg, pose, sink, light, -80 + swing * 10, 8, 0);
			part(m.lLeg, pose, sink, light, -80 - swing * 10, -8, 0);
		} else if (hanging) {
			part(m.lArm, pose, sink, light, 180, 0, 0);
			part(m.rArm, pose, sink, light, swing * 20, 0, 10 + Math.abs(swing) * 15);
			part(m.rLeg, pose, sink, light, swing * 15, 0, 0);
			part(m.lLeg, pose, sink, light, -swing * 15, 0, 0);
		}
	}

	private static void part(Part p, PoseStack pose, Cosmetics.Sink sink, int light, float xRot, float yRot, float zRot) {
		pose.pushPose();
		pose.translate(p.px * PX, p.py * PX, p.pz * PX);
		if (zRot != 0) {
			pose.mulPose(Axis.ZP.rotationDegrees(zRot));
		}
		if (yRot != 0) {
			pose.mulPose(Axis.YP.rotationDegrees(yRot));
		}
		if (xRot != 0) {
			pose.mulPose(Axis.XP.rotationDegrees(xRot));
		}
		List<float[]> quads = p.quads;
		List<int[]> info = p.info;
		sink.submit(pose, (ps, vc) -> {
			for (int i = 0; i < quads.size(); i++) {
				float[] q = quads.get(i);
				int[] in = info.get(i);
				float[] n = BoxMesh.NORMALS[in[1]];
				for (int k = 0; k < 4; k++) {
					vc.addVertex(ps, q[k * 3] / 16f, q[k * 3 + 1] / 16f, q[k * 3 + 2] / 16f)
							.setColor(in[0])
							.setUv(0.5f, 0.5f)
							.setOverlay(OverlayTexture.NO_OVERLAY)
							.setLight(light)
							.setNormal(ps, n[0], n[1], n[2]);
				}
			}
		});
		pose.popPose();
	}
}
