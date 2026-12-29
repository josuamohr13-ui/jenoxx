package dev.jenoxx.client.mixin;

import dev.jenoxx.client.InventoryTools;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Inventory: Items in gesperrten Slots koennen nicht mit Q gedroppt werden. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
	@Inject(method = "getWaterVision()F", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$clearEyes(CallbackInfoReturnable<Float> cir) {
		if (dev.jenoxx.client.ClearFluids.eyes()) {
			cir.setReturnValue(1f);
		}
	}

	@Inject(method = "drop(Z)Z", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$lockedDrop(boolean all, CallbackInfoReturnable<Boolean> cir) {
		if (InventoryTools.blockDrop((LocalPlayer) (Object) this)) {
			cir.setReturnValue(false);
		}
	}
}
