package dev.jenoxx.client.mixin;

import dev.jenoxx.client.SoundMuffler;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Extreme Sound Muffler: Lautstaerke von Sounds in markierten Bereichen senken. */
@Mixin(AbstractSoundInstance.class)
public abstract class AbstractSoundInstanceMixin {
	@Inject(method = "getVolume()F", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$muffle(CallbackInfoReturnable<Float> cir) {
		SoundInstance self = (SoundInstance) (Object) this;
		if (self.isRelative()) {
			return;
		}
		float f = SoundMuffler.factor(String.valueOf(self.getIdentifier()), self.getX(), self.getY(), self.getZ());
		if (f < 1f) {
			cir.setReturnValue(cir.getReturnValue() * f);
		}
	}
}
