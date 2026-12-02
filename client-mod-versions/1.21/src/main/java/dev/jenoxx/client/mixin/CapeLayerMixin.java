package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jenoxx.client.WavyCape;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Wavy Capes: eigener, wehender Umhang statt des starren Vanilla-Modells (1.21 / 1.21.1). */
@Mixin(CapeLayer.class)
public abstract class CapeLayerMixin {
	private static final String RENDER = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I"
			+ "Lnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V";

	@Inject(method = RENDER, at = @At("HEAD"), require = 0)
	private void jenoxx$state(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
							  float a, float b, float partialTick, float d, float e, float f, CallbackInfo ci) {
		WavyCape.active = true;
		WavyCape.entityId = player.getId();
		WavyCape.lean = 0f;
		WavyCape.age = player.tickCount + partialTick;
	}

	@Inject(method = RENDER, at = @At("RETURN"), require = 0)
	private void jenoxx$end(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
							float a, float b, float partialTick, float d, float e, float f, CallbackInfo ci) {
		WavyCape.active = false;
	}

	/** Das zweite Mth.clamp ist das Vorlehnen (0..150). */
	@Redirect(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(FFF)F", ordinal = 1), require = 0)
	private float jenoxx$lean(float value, float min, float max) {
		float v = Mth.clamp(value, min, max);
		WavyCape.lean = v;
		return v;
	}

	@Redirect(method = RENDER, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/model/PlayerModel;renderCloak(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"),
			require = 0)
	private void jenoxx$render(PlayerModel<?> model, PoseStack pose, VertexConsumer vc, int light, int overlay) {
		if (!WavyCape.render(((PlayerModelCloakAccessor) model).jenoxx$cloak(), pose, vc, light, overlay)) {
			model.renderCloak(pose, vc, light, overlay);
		}
	}

	/** JenoXx-Umhang (Cosmetics) ersetzt den normalen Umhang. */
	@org.spongepowered.asm.mixin.injection.Inject(method = RENDER, at = @org.spongepowered.asm.mixin.injection.At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$customCape(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers,
			int light, net.minecraft.client.player.AbstractClientPlayer player, float a, float b, float c, float d, float e, float g, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (dev.jenoxx.client.Cosmetics.hidesVanillaCape(player.getId())) {
			ci.cancel();
		}
	}
}
