package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Features;
import dev.jenoxx.client.Hooks;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Freelook: Mausbewegung dreht nur die Kamera, der Spieler behaelt seine Blickrichtung. */
@Mixin(Entity.class)
public abstract class EntityMixin {
	@Inject(method = "turn(DD)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$freelookTurn(double yRot, double xRot, CallbackInfo ci) {
		Hooks.freelook = true;
		if (Features.freelookOn && (Object) this == Minecraft.getInstance().player) {
			Features.freelookTurn(yRot, xRot);
			ci.cancel();
		}
	}
}
