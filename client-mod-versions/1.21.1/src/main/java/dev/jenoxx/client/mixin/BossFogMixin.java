package dev.jenoxx.client.mixin;

import dev.jenoxx.client.CustomSky;
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Manche Boss-Leisten (Enderdrache, Server) machen dichten Nebel - dann malt Minecraft gar keinen Himmel mehr. */
@Mixin(BossHealthOverlay.class)
public abstract class BossFogMixin {
	@Inject(method = "shouldCreateWorldFog", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$keepSky(CallbackInfoReturnable<Boolean> cir) {
		if (CustomSky.active()) {
			cir.setReturnValue(false);
		}
	}
}
