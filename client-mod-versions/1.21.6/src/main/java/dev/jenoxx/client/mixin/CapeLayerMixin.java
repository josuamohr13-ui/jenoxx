package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jenoxx.client.WavyCape;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Wavy Capes: eigener, wehender Umhang statt des starren Vanilla-Modells. */
@Mixin(CapeLayer.class)
public abstract class CapeLayerMixin {
	private static final String RENDER = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/renderer/entity/state/PlayerRenderState;FF)V";

	@Inject(method = RENDER, at = @At("HEAD"), require = 0)
	private void jenoxx$state(PoseStack pose, MultiBufferSource buffers, int light, PlayerRenderState state,
							  float yRot, float xRot, CallbackInfo ci) {
		WavyCape.state = state;
	}

	@Redirect(method = RENDER, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/model/HumanoidModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"),
			require = 0)
	private void jenoxx$render(HumanoidModel<?> model, PoseStack pose, VertexConsumer vc, int light, int overlay) {
		if (!WavyCape.render(model, pose, vc, light, overlay)) {
			model.renderToBuffer(pose, vc, light, overlay);
		}
	}

	/** JenoXx-Umhang (Cosmetics) ersetzt den normalen Umhang. */
	@org.spongepowered.asm.mixin.injection.Inject(method = RENDER, at = @org.spongepowered.asm.mixin.injection.At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$customCape(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers,
			int light, net.minecraft.client.renderer.entity.state.PlayerRenderState state, float yRot, float xRot, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (dev.jenoxx.client.Cosmetics.hidesVanillaCape(state.id)) {
			ci.cancel();
		}
	}
}
