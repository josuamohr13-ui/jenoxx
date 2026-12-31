package dev.jenoxx.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.jenoxx.client.Clips;
import dev.jenoxx.client.FpsCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clips: kurz bevor das fertige Bild angezeigt wird, nimmt der Clip-Puffer es mit. */
@Mixin(RenderSystem.class)
public abstract class ClipFrameMixin {
	@Inject(method = "flipFrame", at = @At("HEAD"), require = 0, remap = false)
	private static void jenoxx$clipFrame(CallbackInfo ci) {
		if (!FpsCheck.still()) {
			Clips.onFrameEnd();
		}
	}

	/** Live Preview: Bilder, die nur zum Messen da sind, nicht anzeigen. */
	@WrapWithCondition(method = "flipFrame", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwSwapBuffers(J)V", remap = false), require = 0, remap = false)
	private static boolean jenoxx$show(long window) {
		return FpsCheck.present();
	}
}
