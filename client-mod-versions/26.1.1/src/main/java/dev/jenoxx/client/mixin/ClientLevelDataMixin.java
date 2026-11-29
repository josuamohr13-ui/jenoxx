package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Features;
import dev.jenoxx.client.Hooks;
import net.minecraft.client.ClientClockManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Time Changer: aendert nur die auf dem Client gelesene Tageszeit (Himmel, Licht, Sonne/Mond). Ab 26.1 ueber die Welt-Uhren. */
@Mixin(ClientClockManager.class)
public abstract class ClientLevelDataMixin {
	@Inject(method = "getTotalTicks(Lnet/minecraft/core/Holder;)J", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$dayTime(net.minecraft.core.Holder<?> clock, CallbackInfoReturnable<Long> cir) {
		Hooks.dayTime = true;
		cir.setReturnValue(Features.visualDayTime(cir.getReturnValue()));
	}
}
