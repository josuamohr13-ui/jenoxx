package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Hotwire;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mods, die Hotwire waehrend des Spiels startet, duerfen noch Tasten anmelden. */
@Pseudo
@Mixin(targets = "net.fabricmc.fabric.impl.client.keymapping.KeyMappingRegistryImpl", remap = false)
public class HotwireKeysMixin {
	@Inject(method = "registerKeyMapping", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
	private static void jenoxx$late(KeyMapping key, CallbackInfoReturnable<KeyMapping> cir) {
		if (Hotwire.key(key, HotwireKeysMixin.class)) {
			cir.setReturnValue(key);
		}
	}
}
