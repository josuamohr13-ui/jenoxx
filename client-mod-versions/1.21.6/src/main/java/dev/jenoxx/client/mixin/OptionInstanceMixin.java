package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Features;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fullbright: waehrend der Lichtberechnung liefert die Helligkeits-Option (Gamma) einen sehr hohen Wert.
 * Nur dort - Optionsmenue und options.txt sehen weiter den eingestellten Wert.
 */
@Mixin(value = OptionInstance.class, priority = 500) // vor anderen Helligkeits-Mods
public abstract class OptionInstanceMixin {
	@Inject(method = "get", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$fullbright(CallbackInfoReturnable<Object> cir) {
		if (!Features.inLightUpdate) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.options != null && (Object) this == mc.options.gamma()) {
			Double g = Features.fullbrightGamma();
			if (g != null) {
				cir.setReturnValue(g);
			}
		}
	}
}
