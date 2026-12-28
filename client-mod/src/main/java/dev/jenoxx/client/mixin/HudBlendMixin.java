package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.jenoxx.client.HudCanvas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** FPS Boost: im HUD-Bild zaehlt auch die Deckkraft. Minecraft ueberschreibt sie sonst, dann haetten weiche Raender Loecher. */
@Mixin(value = GlStateManager.class, remap = false)
public abstract class HudBlendMixin {
	@ModifyVariable(method = "_blendFuncSeparate", at = @At("HEAD"), argsOnly = true, ordinal = 3, require = 0)
	private static int jenoxx$keepAlpha(int dstAlpha, int src, int dst, int srcAlpha, int same) {
		return dstAlpha == 0 && srcAlpha == 1 && HudCanvas.redirect() != null ? dst == 1 ? 1 : 771 : dstAlpha; // 771 = 1 - Deckkraft
	}

	@Inject(method = "_blendFunc", at = @At("HEAD"), cancellable = true, require = 0)
	private static void jenoxx$alphaToo(int src, int dst, CallbackInfo ci) {
		if (src == 770 && dst == 771 && HudCanvas.redirect() != null) {
			GlStateManager._blendFuncSeparate(src, dst, 1, 771);
			ci.cancel();
		}
	}
}
