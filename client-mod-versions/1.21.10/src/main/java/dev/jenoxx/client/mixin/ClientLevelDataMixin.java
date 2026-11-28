package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Features;
import dev.jenoxx.client.Hooks;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Time Changer: aendert nur die auf dem Client gelesene Tageszeit (Himmel, Licht, Sonne/Mond). */
@Mixin(ClientLevel.ClientLevelData.class)
public abstract class ClientLevelDataMixin {
	@Inject(method = "getDayTime()J", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$dayTime(CallbackInfoReturnable<Long> cir) {
		Hooks.dayTime = true;
		cir.setReturnValue(Features.visualDayTime(cir.getReturnValue()));
	}
}
