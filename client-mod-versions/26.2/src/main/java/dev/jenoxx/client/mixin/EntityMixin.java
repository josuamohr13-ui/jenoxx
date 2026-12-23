package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ChatPick;
import dev.jenoxx.client.Features;
import dev.jenoxx.client.Hooks;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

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

	/** Zoom: langsamere Maus. */
	@ModifyVariable(method = "turn(DD)V", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private double jenoxx$zoomTurnX(double v) {
		return (Object) this == Minecraft.getInstance().player ? v * Features.mouseFactor() : v;
	}

	@ModifyVariable(method = "turn(DD)V", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
	private double jenoxx$zoomTurnY(double v) {
		return (Object) this == Minecraft.getInstance().player ? v * Features.mouseFactor() : v;
	}

	/** Chat offen + Maus ueber einem Spieler: er leuchtet weiss (welcher Spieler gewaehlt wird). */
	@Inject(method = "isCurrentlyGlowing", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$chatPickGlow(CallbackInfoReturnable<Boolean> cir) {
		if (ChatPick.glowing((Entity) (Object) this)) {
			cir.setReturnValue(true);
		}
	}
}
