package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Features;
import dev.jenoxx.client.Hooks;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Weather Changer: ueberschreibt nur auf dem Client, was die Anzeige als Wetter liest. */
@Mixin(Level.class)
public abstract class LevelMixin {
	@Inject(method = "getRainLevel(F)F", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$rain(float partialTick, CallbackInfoReturnable<Float> cir) {
		if (((Level) (Object) this).isClientSide()) {
			Hooks.rain = true;
			cir.setReturnValue(Features.visualRain(cir.getReturnValue()));
		}
	}

	@Inject(method = "getThunderLevel(F)F", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$thunder(float partialTick, CallbackInfoReturnable<Float> cir) {
		if (((Level) (Object) this).isClientSide()) {
			cir.setReturnValue(Features.visualThunder(cir.getReturnValue()));
		}
	}
}
