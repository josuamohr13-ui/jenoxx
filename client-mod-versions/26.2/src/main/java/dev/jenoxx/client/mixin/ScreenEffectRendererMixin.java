package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jenoxx.client.Hooks;
import dev.jenoxx.client.Settings;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Low Fire: staucht das Feuer-Overlay in der Ego-Ansicht von unten her zusammen
 * (statt es nur zu verschieben - dann waeren nur die duennen Flammenspitzen zu sehen).
 * 0 % = Feuer komplett ausgeblendet, 100 % = Vanilla.
 */
@Mixin(ScreenEffectRenderer.class)
public class ScreenEffectRendererMixin {
	private static final String FIRE = "submitFire(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V";
	/** Unterkante des sichtbaren Bildes auf der Feuer-Ebene (Hand-FOV 70 Grad, z = -0.5), mit kleiner Reserve. */
	private static final float SCREEN_BOTTOM = -0.36F;

	private static boolean jenoxx$pushed = false;

	@Inject(method = "submitWater(Lnet/minecraft/client/Minecraft;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V", at = @At("HEAD"), cancellable = true, require = 0)
	private static void jenoxx$noWater(net.minecraft.client.Minecraft mc, PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector buffers, CallbackInfo ci) {
		if (dev.jenoxx.client.ClearFluids.noOverlay()) {
			ci.cancel();
		}
	}

	@Inject(method = FIRE, at = @At("HEAD"), cancellable = true, require = 0)
	private static void jenoxx$fireStart(PoseStack pose, SubmitNodeCollector buffers, net.minecraft.client.renderer.texture.TextureAtlasSprite sprite, CallbackInfo ci) {
		Hooks.fire = true;
		jenoxx$pushed = false;
		if (dev.jenoxx.client.ClearFluids.noFire()) {
			ci.cancel();
			return;
		}
		if (!Settings.LOW_FIRE.enabled) {
			return;
		}
		var p = net.minecraft.client.Minecraft.getInstance().player;
		int percent = p != null && (Settings.LOW_FIRE_RESIST.bool() && p.hasEffect(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE)
				|| Settings.LOW_FIRE_CREATIVE.bool() && p.isCreative()) ? 0 : Settings.LOW_FIRE_HEIGHT.get();
		if (percent <= 0) {
			ci.cancel(); // gar kein Feuer
			return;
		}
		if (percent >= 100) {
			return;
		}
		float f = percent / 100F;
		pose.pushPose();
		jenoxx$pushed = true;
		pose.translate(0.0F, SCREEN_BOTTOM, 0.0F);
		pose.scale(1.0F, f, 1.0F);
		pose.translate(0.0F, -SCREEN_BOTTOM, 0.0F);
	}

	@Inject(method = FIRE, at = @At("RETURN"), require = 0)
	private static void jenoxx$fireEnd(PoseStack pose, SubmitNodeCollector buffers, net.minecraft.client.renderer.texture.TextureAtlasSprite sprite, CallbackInfo ci) {
		if (jenoxx$pushed) {
			pose.popPose();
			jenoxx$pushed = false;
		}
	}
}
