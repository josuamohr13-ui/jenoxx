package dev.jenoxx.client.mixin;

import dev.jenoxx.client.HostWorld;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Welt-Hosting: Anzahl der Plaetze (2-15). Ab 1.21.9 fragt die Spielerliste den Server danach. */
@Mixin(IntegratedServer.class)
public abstract class IntegratedServerMixin {
	@Inject(method = "getMaxPlayers()I", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$slots(CallbackInfoReturnable<Integer> cir) {
		if (HostWorld.isActive()) {
			cir.setReturnValue(HostWorld.slots());
		}
	}
}
