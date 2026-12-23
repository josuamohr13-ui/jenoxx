package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;

/** Wavy Capes: normale Umhaenge (Minecraft, NoRisk, OptiFine) als echter Stoff mit Physik. */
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
		int gy = Mth.clamp(Settings.WC_PARTS.get(), 4, 16) * 2;
		float strength = Settings.WC_STRENGTH.get() / 100f;
		// Stoff jetzt berechnen, gezeichnet wird er spaeter vom Collector
		float[] s = CapeCloth.surface(Motion.of(st.id, light), root, body, root.getChild("right_leg"), root.getChild("left_leg"), 5, gy,
				strength, Settings.WC_WIND.bool() ? strength : 0.25f * strength, Settings.WC_SPEED.get() / 100f);

		pose.pushPose();
		root.translateAndRotate(pose);
		body.translateAndRotate(pose);
		collector.submitCustomGeometry(pose, type, (p, vc) -> CapeCloth.textured(p, vc, s, 5, gy, light, overlay));
		pose.popPose();
		return true;
	}
}
