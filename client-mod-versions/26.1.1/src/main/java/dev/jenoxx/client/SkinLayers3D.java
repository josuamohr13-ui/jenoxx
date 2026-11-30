package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.resources.Identifier;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 3D Skin Layers: jeder Pixel der aeusseren Skin-Schicht (Hut, Jacke, Aermel, Hosenbeine) wird ein kleiner Wuerfel.
 * Die Vanilla-Aussenschicht wird dafuer ausgeblendet (PlayerModel-Mixin), aber nur in der eingestellten Reichweite.
 */
public final class SkinLayers3D extends RenderLayer<AvatarRenderState, PlayerModel> {
	public static final int HEAD = 0, BODY = 1, RIGHT_ARM = 2, LEFT_ARM = 3, RIGHT_LEG = 4, LEFT_LEG = 5;

	/** Fertige Wuerfel je Skin: pro Teil eine Liste von Seiten {8 Ecken-Floats..., u, v, seite}. */
	private static final Map<String, List<float[]>[]> MESHES = new HashMap<>();
	/** Skins, die (noch) nicht gelesen werden konnten: naechster Versuch erst nach ein paar Sekunden. */
	private static final Map<String, Long> FAILED = new HashMap<>();

	public SkinLayers3D(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	/** Gilt fuer diesen Spieler gerade 3D (dann blendet der Mixin die flache Schicht aus)? */
	public static boolean active(AvatarRenderState st) {
		if (!Settings.SKIN_LAYERS.enabled || st == null || st.isInvisible || st.skin == null) {
			return false;
		}
		double r = Settings.SL_RANGE.get();
		return st.distanceToCameraSq <= r * r;
	}

	/** Vom PlayerModel-Mixin (Ende von setupAnim). */
	public static void hideFlat(PlayerModel model, AvatarRenderState st) {
		Hooks.skinLayers = true;
		if (!active(st)) {
			return;
		}
		if (Settings.SL_HEAD.bool()) {
			model.hat.visible = false;
		}
		if (Settings.SL_BODY.bool()) {
			model.jacket.visible = false;
		}
		if (Settings.SL_ARMS.bool()) {
			model.leftSleeve.visible = false;
			model.rightSleeve.visible = false;
		}
		if (Settings.SL_LEGS.bool()) {
			model.leftPants.visible = false;
			model.rightPants.visible = false;
		}
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState st, float yRot, float xRot) {
		if (!active(st)) {
			return;
		}
		Identifier tex = st.skin.body().texturePath();
		boolean slim = st.skin.model() == net.minecraft.world.entity.player.PlayerModelType.SLIM;
		List<float[]>[] mesh = mesh(tex, slim);
		if (mesh == null) {
			return;
		}
		PlayerModel m = getParentModel();
		RenderType type = RenderTypes.entityTranslucent(tex);
		int overlay = LivingEntityRenderer.getOverlayCoords(st, 0f);
		ModelPart root = m.root();
		pose.pushPose();
		root.translateAndRotate(pose);
		if (Settings.SL_HEAD.bool() && st.showHat && m.head.visible) {
			part(pose, collector, type, m.head, mesh[HEAD], light, overlay);
		}
		if (Settings.SL_BODY.bool() && st.showJacket && m.body.visible) {
			part(pose, collector, type, m.body, mesh[BODY], light, overlay);
		}
		if (Settings.SL_ARMS.bool()) {
			if (st.showRightSleeve && m.rightArm.visible) {
				part(pose, collector, type, m.rightArm, mesh[RIGHT_ARM], light, overlay);
			}
			if (st.showLeftSleeve && m.leftArm.visible) {
				part(pose, collector, type, m.leftArm, mesh[LEFT_ARM], light, overlay);
			}
		}
		if (Settings.SL_LEGS.bool()) {
			if (st.showRightPants && m.rightLeg.visible) {
				part(pose, collector, type, m.rightLeg, mesh[RIGHT_LEG], light, overlay);
			}
			if (st.showLeftPants && m.leftLeg.visible) {
				part(pose, collector, type, m.leftLeg, mesh[LEFT_LEG], light, overlay);
			}
		}
		pose.popPose();
	}

	/** Ab 1.21.9: Geometrie wird eingereicht und spaeter gezeichnet; die Matrix des Koerperteils gilt ab jetzt. */
	private static void part(PoseStack pose, SubmitNodeCollector collector, RenderType type, ModelPart parent, List<float[]> faces,
							 int light, int overlay) {
		if (faces.isEmpty()) {
			return;
		}
		pose.pushPose();
		parent.translateAndRotate(pose);
		collector.submitCustomGeometry(pose, type, (p, vc) -> drawFaces(p, vc, faces, light, overlay));
		pose.popPose();
	}

	private static void drawFaces(PoseStack.Pose p, VertexConsumer vc, List<float[]> faces, int light, int overlay) {
		for (float[] f : faces) {
			float[][] c = new float[8][];
			for (int i = 0; i < 8; i++) {
				c[i] = new float[]{f[i * 3], f[i * 3 + 1], f[i * 3 + 2]};
			}
			BoxMesh.flatFace(vc, p, c, (int) f[26], f[24], f[25], -1, light, overlay);
		}
	}

	// ---- Wuerfel bauen ----

	private static List<float[]>[] mesh(Identifier tex, boolean slim) {
		String key = tex + "|" + slim + "|" + Settings.SL_DEPTH.get();
		List<float[]>[] cached = MESHES.get(key);
		if (cached != null) {
			return cached;
		}
		Long failed = FAILED.get(key);
		if (failed != null && System.currentTimeMillis() - failed < 5000) {
			return null;
		}
		if (MESHES.size() > 64) {
			MESHES.clear();
		}
		NativeImage img = null;
		boolean owned = false;
		try {
			Minecraft mc = Minecraft.getInstance();
			AbstractTexture t = mc.getTextureManager().getTexture(tex);
			if (t instanceof DynamicTexture dt) {
				img = dt.getPixels();
			}
			if (img == null) {
				try (InputStream in = mc.getResourceManager().open(tex)) {
					img = NativeImage.read(in);
					owned = true;
				}
			}
		} catch (Exception e) {
			img = null;
		}
		if (img == null) {
			FAILED.put(key, System.currentTimeMillis());
			return null;
		}
		float d = Settings.SL_DEPTH.get() / 100f;
		int arm = slim ? 3 : 4;
		@SuppressWarnings("unchecked")
		List<float[]>[] out = new List[6];
		out[HEAD] = build(img, 32, 0, -4, -8, -4, 8, 8, 8, 1.0f * d);
		out[BODY] = build(img, 16, 32, -4, 0, -2, 8, 12, 4, 0.8f * d);
		out[RIGHT_ARM] = build(img, 40, 32, slim ? -2 : -3, -2, -2, arm, 12, 4, 0.8f * d);
		out[LEFT_ARM] = build(img, 48, 48, -1, -2, -2, arm, 12, 4, 0.8f * d);
		out[RIGHT_LEG] = build(img, 0, 32, -2, 0, -2, 4, 12, 4, 0.8f * d);
		out[LEFT_LEG] = build(img, 0, 48, -2, 0, -2, 4, 12, 4, 0.8f * d);
		if (owned) {
			img.close();
		}
		MESHES.put(key, out);
		return out;
	}

	/**
	 * Erzeugt fuer jedes nicht durchsichtige Texel der Aussenschicht (texOffs u,v) einen Wuerfel auf der Oberflaeche
	 * des inneren Quaders (bx,by,bz / dx,dy,dz), nach aussen um t Pixel dick.
	 */
	static List<float[]> build(NativeImage img, int u, int v, float bx, float by, float bz, float dx, float dy, float dz, float t) {
		return build(img.getWidth(), img.getHeight(), img::getPixel, u, v, bx, by, bz, dx, dy, dz, t);
	}

	/** Testbare Variante: argb(x, y) liefert den Pixel. */
	static List<float[]> build(int imgW, int imgH, java.util.function.IntBinaryOperator argb, int u, int v,
							   float bx, float by, float bz, float dx, float dy, float dz, float t) {
		List<float[]> faces = new ArrayList<>();
		if (imgH < v + dz + dy || imgW < 64) {
			return faces; // alter 64x32-Skin ohne diese Schicht
		}
		float[][] box = BoxMesh.corners(bx, by, bz, bx + dx, by + dy, bz + dz);
		float[][] uvs = BoxMesh.uvs(u, v, dx, dy, dz);
		int[][] faceCorners = {{5, 4, 0, 1}, {2, 3, 7, 6}, {0, 4, 7, 3}, {1, 0, 3, 2}, {5, 1, 2, 6}, {4, 5, 6, 7}};
		List<float[]> voxels = new ArrayList<>(); // {minX,minY,minZ,maxX,maxY,maxZ, u, v, side}
		Set<Long> centers = new HashSet<>();
		for (int side = 0; side < 6; side++) {
			float[] r = uvs[side];
			float u1 = r[0], v1 = r[1], u2 = r[2], v2 = r[3];
			float[] p0 = box[faceCorners[side][0]];
			float[] p1 = box[faceCorners[side][1]];
			float[] p2 = box[faceCorners[side][2]];
			float[] n = BoxMesh.NORMALS[side];
			int tw = Math.round(Math.abs(u2 - u1));
			int th = Math.round(Math.abs(v2 - v1));
			for (int i = 0; i < tw; i++) {
				for (int j = 0; j < th; j++) {
					int tu = (int) Math.min(u1, u2) + i;
					int tv = (int) Math.min(v1, v2) + j;
					if (tu < 0 || tv < 0 || tu >= imgW || tv >= imgH) {
						continue;
					}
					if ((argb.applyAsInt(tu, tv) >>> 24) < 8) {
						continue;
					}
					float a0 = (tu - u1) / (u2 - u1), a1 = (tu + 1 - u1) / (u2 - u1);
					float b0 = (tv - v1) / (v2 - v1), b1 = (tv + 1 - v1) / (v2 - v1);
					float[] q0 = new float[3];
					float[] q1 = new float[3];
					for (int k = 0; k < 3; k++) {
						q0[k] = p1[k] + a0 * (p0[k] - p1[k]) + b0 * (p2[k] - p1[k]);
						q1[k] = p1[k] + a1 * (p0[k] - p1[k]) + b1 * (p2[k] - p1[k]);
					}
					float[] vx = new float[9];
					for (int k = 0; k < 3; k++) {
						float lo = Math.min(q0[k], q1[k]);
						float hi = Math.max(q0[k], q1[k]);
						if (n[k] != 0) {
							float plane = q0[k];
							float off = 0.02f;
							lo = n[k] > 0 ? plane + off : plane - off - t;
							hi = n[k] > 0 ? plane + off + t : plane - off;
						}
						vx[k] = lo;
						vx[k + 3] = hi;
					}
					vx[6] = (tu + 0.5f) / imgW;
					vx[7] = (tv + 0.5f) / imgH;
					vx[8] = side;
					voxels.add(vx);
					centers.add(centerKey(vx));
				}
			}
		}
		for (float[] vx : voxels) {
			int out = (int) vx[8];
			float[][] c = BoxMesh.corners(vx[0], vx[1], vx[2], vx[3], vx[4], vx[5]);
			for (int s = 0; s < 6; s++) {
				float[] n = BoxMesh.NORMALS[s];
				float[] on = BoxMesh.NORMALS[out];
				if (n[0] == -on[0] && n[1] == -on[1] && n[2] == -on[2]) {
					continue; // Innenseite liegt auf dem Koerper
				}
				if (s != out) {
					// Nachbar auf derselben Flaeche vorhanden? Dann ist diese Seite verdeckt.
					float[] nb = vx.clone();
					for (int k = 0; k < 3; k++) {
						float size = vx[k + 3] - vx[k];
						nb[k] += n[k] * size;
						nb[k + 3] += n[k] * size;
					}
					if (centers.contains(centerKey(nb))) {
						continue;
					}
				}
				float[] f = new float[27];
				for (int i = 0; i < 8; i++) {
					f[i * 3] = c[i][0];
					f[i * 3 + 1] = c[i][1];
					f[i * 3 + 2] = c[i][2];
				}
				f[24] = vx[6];
				f[25] = vx[7];
				f[26] = s;
				faces.add(f);
			}
		}
		return faces;
	}

	private static long centerKey(float[] vx) {
		long x = Math.round((vx[0] + vx[3]) * 4);
		long y = Math.round((vx[1] + vx[4]) * 4);
		long z = Math.round((vx[2] + vx[5]) * 4);
		return ((x & 0xFFFFF) << 40) | ((y & 0xFFFFF) << 20) | (z & 0xFFFFF);
	}

	// ---- Erste Person (Hand) ----

	/** Soll der Aermel an der Hand in der ersten Person 3D sein - und ist das Modell dafuer schon fertig? */
	public static boolean firstPersonReady(Identifier tex) {
		if (!Settings.SKIN_LAYERS.enabled || !Settings.SL_ARMS.bool() || !Settings.SL_FIRST_PERSON.bool() || tex == null) {
			return false;
		}
		Hooks.skinLayers = true;
		return mesh(tex, slimSelf()) != null;
	}

	/** Zeichnet den 3D-Aermel an der Hand (nach dem Vanilla-Arm, gleiche Pose wie der Arm). */
	public static void firstPersonSleeve(PoseStack pose, SubmitNodeCollector collector, int light, Identifier tex,
										 ModelPart arm, boolean right) {
		List<float[]>[] mesh = mesh(tex, slimSelf());
		if (mesh == null || arm == null) {
			return;
		}
		part(pose, collector, RenderTypes.entityTranslucent(tex), arm, mesh[right ? RIGHT_ARM : LEFT_ARM], light,
				net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
	}

	/** Schmale Arme (Alex-Modell) beim eigenen Spieler? */
	private static boolean slimSelf() {
		var p = Minecraft.getInstance().player;
		return p != null && p.getSkin().model() == net.minecraft.world.entity.player.PlayerModelType.SLIM;
	}

	/** Nach Skin-Wechseln / Einstellungen neu bauen. */
	public static void clearCache() {
		MESHES.clear();
	}
}
