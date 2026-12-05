package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.jenoxx.client.Clips;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clips: kurz bevor das fertige Bild angezeigt wird, nimmt der Clip-Puffer es mit. */
@Mixin(RenderSystem.class)
public abstract class ClipFrameMixin {
	@Inject(method = "flipFrame", at = @At("HEAD"), require = 0, remap = false)
	private static void jenoxx$clipFrame(CallbackInfo ci) {
		Clips.onFrameEnd();
	}
}
