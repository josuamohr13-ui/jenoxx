package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;

/** Wavy Capes: normale Umhaenge (Minecraft, NoRisk, OptiFine) als echter Stoff mit Physik. */
public final class WavyCape {
	/** Vom CapeLayer-Mixin gesetzt: gerade gezeichneter Spieler und Lage der Figur, bevor Minecraft den Umhang dreht. */
	public static boolean active;
	public static int entityId;
	public static PoseStack.Pose base;

	private WavyCape() {}

	/** @return true = gezeichnet (Vanilla-Umhang entfaellt). */
	public static boolean render(PlayerModel<?> model, VertexConsumer vc, int light, int overlay) {
		Hooks.cape = true;
		if (!Settings.WAVY_CAPES.enabled || !active || base == null) {
			return false;
		}
		int gy = Mth.clamp(Settings.WC_PARTS.get(), 4, 16) * 2;
		float strength = Settings.WC_STRENGTH.get() / 100f;
		float[] s = CapeCloth.surface(Motion.of(entityId, light), null, model.body, model.rightLeg, model.leftLeg, 5, gy,
				strength, Settings.WC_WIND.bool() ? strength : 0.25f * strength, Settings.WC_SPEED.get() / 100f);
		PoseStack pose = new PoseStack();
		pose.last().pose().set(base.pose());
		pose.last().normal().set(base.normal());
		model.body.translateAndRotate(pose);
		CapeCloth.textured(pose.last(), vc, s, 5, gy, light, overlay);
		return true;
	}
}
