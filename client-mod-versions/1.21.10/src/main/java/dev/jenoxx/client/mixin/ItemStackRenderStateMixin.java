package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ShieldStatus;
import dev.jenoxx.client.ShieldTintHolder;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shield Status: traegt die Schild-Farbe; waehrend des Einreichens ist sie fuer den Schild-Renderer sichtbar. */
@Mixin(ItemStackRenderState.class)
public abstract class ItemStackRenderStateMixin implements ShieldTintHolder {
	@Unique
	private int jx$tint;

	@Override
	public void jx$setTint(int argb) {
		jx$tint = argb;
	}

	@Override
	public int jx$getTint() {
		return jx$tint;
	}

	@Inject(method = "submit", at = @At("HEAD"))
	private void jx$tintStart(CallbackInfo ci) {
		ShieldStatus.renderTint = jx$tint;
	}

	@Inject(method = "submit", at = @At("RETURN"))
	private void jx$tintEnd(CallbackInfo ci) {
		ShieldStatus.renderTint = 0;
	}
}
