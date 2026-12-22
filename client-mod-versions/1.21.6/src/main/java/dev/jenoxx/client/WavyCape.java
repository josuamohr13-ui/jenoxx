package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.util.Mth;

/** Wavy Capes: normale Umhaenge (Minecraft, NoRisk, OptiFine) als echter Stoff mit Physik. */
public final class WavyCape {
	/** Zustand des gerade gezeichneten Spielers (vom CapeLayer-Mixin gesetzt). */
	public static PlayerRenderState state;

	private WavyCape() {}

	/** @return true = gezeichnet (Vanilla-Umhang entfaellt). */
	public static boolean render(HumanoidModel<?> model, PoseStack pose, VertexConsumer vc, int light, int overlay) {
		Hooks.cape = true;
		PlayerRenderState st = state;
		if (!Settings.WAVY_CAPES.enabled || st == null) {
			return false;
		}
		ModelPart root = model.root();
		if (!root.hasChild("body") || !root.getChild("body").hasChild("cape")) {
			return false;
		}
		ModelPart body = root.getChild("body");
		int gy = Mth.clamp(Settings.WC_PARTS.get(), 4, 16) * 2;
		float strength = Settings.WC_STRENGTH.get() / 100f;
		float[] s = CapeCloth.surface(Motion.of(st.id, light), root, body, root.getChild("right_leg"), root.getChild("left_leg"), 5, gy,
				strength, Settings.WC_WIND.bool() ? strength : 0.25f * strength, Settings.WC_SPEED.get() / 100f);
		pose.pushPose();
		root.translateAndRotate(pose);
		body.translateAndRotate(pose);
		CapeCloth.textured(pose.last(), vc, s, 5, gy, light, overlay);
		pose.popPose();
		return true;
	}
}
