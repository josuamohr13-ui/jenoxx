package dev.jenoxx.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.jenoxx.client.Features;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fullbright: markiert die Lichtberechnung, damit nur dort der hohe Helligkeitswert gilt (OptionInstanceMixin). */
@Mixin(LightmapRenderStateExtractor.class)
public abstract class LightTextureMixin {
	@Shadow
	private boolean needsUpdate;

	@Inject(method = "extract", at = @At("HEAD"), require = 0)
	private void jenoxx$lightStart(LightmapRenderState state, float partialTick, CallbackInfo ci) {
		if (Features.lightChanged) { // sofort hell: andere FPS-Mods rechnen das Licht sonst erst Sekunden spaeter neu
			Features.lightChanged = false;
			needsUpdate = true;
		}
		Features.inLightUpdate = true;
	}

	@Inject(method = "extract", at = @At("RETURN"), require = 0)
	private void jenoxx$lightEnd(LightmapRenderState state, float partialTick, CallbackInfo ci) {
		Features.inLightUpdate = false;
	}

	/** Fullbright gewinnt gegen Nachtsicht (Trank oder anderes Mod): sonst bliebe es nachts blau statt taghell. */
	@ModifyExpressionValue(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;getNightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F"), require = 0)
	private float jenoxx$noNightVision(float scale) {
		return Features.fullbrightGamma() != null ? 0f : scale;
	}
}
