package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.platform.Window;
import dev.jenoxx.client.Borderless;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Borderless Fullscreen: F11 schaltet Borderless statt echtem Vollbild (wenn gewuenscht). */
@Mixin(Window.class)
public abstract class WindowMixin {
	@Inject(method = "toggleFullScreen()V", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$f11(CallbackInfo ci) {
		if (Borderless.handleF11()) {
			ci.cancel();
		}
	}
}
