package dev.jenoxx.client.mixin;

import net.minecraft.client.Minecraft;
import dev.jenoxx.client.Clips;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clips: kurz bevor das fertige Bild angezeigt wird, nimmt der Clip-Puffer es mit. */
@Mixin(Minecraft.class)
public abstract class ClipFrameMixin {
	@Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/GpuSurface;present()V"), require = 0)
	private void jenoxx$clipFrame(CallbackInfo ci) {
		Clips.onFrameEnd();
	}
}
