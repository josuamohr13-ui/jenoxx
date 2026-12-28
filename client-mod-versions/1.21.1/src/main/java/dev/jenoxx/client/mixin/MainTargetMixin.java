package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.jenoxx.client.HudCanvas;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** FPS Boost: waehrend das HUD-Bild gemalt wird, landet alles darin statt auf dem Bildschirm. */
@Mixin(Minecraft.class)
public abstract class MainTargetMixin {
	@Inject(method = "getMainRenderTarget", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$hudPicture(CallbackInfoReturnable<RenderTarget> cir) {
		RenderTarget t = HudCanvas.redirect();
		if (t != null) {
			cir.setReturnValue(t);
		}
	}
}
