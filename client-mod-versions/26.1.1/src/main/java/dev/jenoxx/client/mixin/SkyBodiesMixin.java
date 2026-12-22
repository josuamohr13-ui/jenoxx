package dev.jenoxx.client.mixin;

import dev.jenoxx.client.CustomSky;
import dev.jenoxx.client.Settings;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Sky: Sonne und Mond auf Wunsch weglassen. */
@Mixin(SkyRenderer.class)
public abstract class SkyBodiesMixin {
	@Inject(method = "renderSun", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$sun(CallbackInfo ci) {
		if (!Settings.SKY_SUN.bool() && CustomSky.active()) {
			ci.cancel();
		}
	}

	@Inject(method = "renderMoon", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$moon(CallbackInfo ci) {
		if (!Settings.SKY_MOON.bool() && CustomSky.active()) {
			ci.cancel();
		}
	}
}
