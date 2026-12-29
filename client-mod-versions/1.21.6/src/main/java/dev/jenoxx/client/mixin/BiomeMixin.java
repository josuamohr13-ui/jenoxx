package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ClearFluids;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Clear Water: eigene Wasserfarbe statt der vom Biom. */
@Mixin(Biome.class)
public abstract class BiomeMixin {
	@Inject(method = "getWaterColor()I", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$waterColor(CallbackInfoReturnable<Integer> cir) {
		int c = ClearFluids.waterColor();
		if (c >= 0) {
			cir.setReturnValue(c);
		}
	}
}
