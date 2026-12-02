package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;

/** Wavy Capes: der Umhang besteht aus vielen Streifen, die sich wellenfoermig gegeneinander drehen. */
public final class WavyCape {
	private WavyCape() {}

	/**
	 * Ab 1.21.9 wird der Umhang eingereicht statt sofort gezeichnet. Die Lage des Umhangs wird jetzt berechnet,
	 * gezeichnet wird spaeter ueber submitCustomGeometry.
	 *
	 * @return true = eingereicht (Vanilla-Umhang entfaellt).
	 */
	@SuppressWarnings("unchecked")
	public static boolean submit(Model<?> model, AvatarRenderState st, PoseStack pose, SubmitNodeCollector collector,
								 RenderType type, int light, int overlay) {
		Hooks.cape = true;
		if (!Settings.WAVY_CAPES.enabled || st == null || !(model instanceof HumanoidModel<?> hm)) {
			return false;
		}
		ModelPart root = hm.root();
		if (!root.hasChild("body") || !root.getChild("body").hasChild("cape")) {
			return false;
		}
		((HumanoidModel<AvatarRenderState>) hm).setupAnim(st);
		ModelPart body = root.getChild("body");
		ModelPart cape = body.getChild("cape");
		int n = Mth.clamp(Settings.WC_PARTS.get(), 4, 16);
		float segH = 16f / n;
		float strength = Settings.WC_STRENGTH.get() / 100f;
		float speed = Settings.WC_SPEED.get() / 100f;
		// Federn: Aufwehen mit Traegheit, seitliches Nachschwingen beim Drehen, schnellere Wellen beim Rennen
		CapePhysics.State ph = CapePhysics.update(st.id, st.ageInTicks, Mth.clamp(st.capeLean / 60f, 0f, 1.2f), speed);
		float move = Mth.clamp(ph.lean, 0f, 1.3f);
		float base = (Settings.WC_WIND.bool() ? 0.35f : 0f) + move;
		float t = ph.phase;
		float sway = ph.sway * strength;

		pose.pushPose();
		root.translateAndRotate(pose);
		body.translateAndRotate(pose);
		cape.translateAndRotate(pose);
		collector.submitCustomGeometry(pose, type, (p, vc) -> {
			PoseStack ps = new PoseStack();
			ps.last().pose().set(p.pose());
			ps.last().normal().set(p.normal());
			strips(ps, vc, light, overlay, n, segH, strength, move, base, t, sway);
		});
		pose.popPose();
		return true;
	}

	private static void strips(PoseStack pose, VertexConsumer vc, int light, int overlay, int n, float segH, float strength,
							   float move, float base, float t, float sway) {
		float[][] uv = BoxMesh.uvs(0, 0, 10, 16, 1);
		float cum = 0f;
		for (int i = 0; i < n; i++) {
			float f = n == 1 ? 0 : i / (float) (n - 1);
			// Welle + leichtes Aufwehen beim Laufen; negativ = vom Koerper weg (lokale Achse ist gedreht)
			float wave = (float) Math.sin(t - i * 0.6f) * 7f * strength * base * (0.3f + f);
			float curl = move * 5f * strength * f;
			if (i > 0) {
				float d = (wave + curl) / n * 4f;
				if (cum + d < 0f) {
					d = -cum; // nie in den Koerper hinein knicken
				}
				cum += d;
				// lokale X-Achse ist durch die 180-Grad-Drehung des Umhangs gespiegelt: negativ = nach hinten
				pose.mulPose(Axis.XP.rotationDegrees(-d));
				// seitlich nachschwingen, unten mehr als oben
				pose.mulPose(Axis.ZP.rotationDegrees(sway / n * (0.6f + f)));
			}
			float[][] c = BoxMesh.corners(-5, 0, -1, 5, segH, 0);
			float v1 = 1 + i * segH;
			float v2 = 1 + (i + 1) * segH;
			PoseStack.Pose p = pose.last();
			if (i == 0) {
				BoxMesh.face(vc, p, c, BoxMesh.DOWN, uv[0][0], uv[0][1], uv[0][2], uv[0][3], 64, 32, -1, light, overlay);
			}
			if (i == n - 1) {
				BoxMesh.face(vc, p, c, BoxMesh.UP, uv[1][0], uv[1][1], uv[1][2], uv[1][3], 64, 32, -1, light, overlay);
			}
			for (int side = BoxMesh.WEST; side <= BoxMesh.SOUTH; side++) {
				float[] r = uv[side];
				BoxMesh.face(vc, p, c, side, r[0], v1, r[2], v2, 64, 32, -1, light, overlay);
			}
			pose.translate(0, segH / 16f, 0);
		}
	}
}
