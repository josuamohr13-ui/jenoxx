package dev.jenoxx.client.mixin;

import dev.jenoxx.client.HotwireGui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mods, die Hotwire waehrend des Spiels startet (zum Beispiel Karten), duerfen noch eigene 3D-Bilder fuers HUD anmelden. */
@Pseudo
@Mixin(targets = {"net.fabricmc.fabric.impl.client.rendering.SpecialGuiElementRegistryImpl", "net.fabricmc.fabric.impl.client.rendering.PictureInPictureRendererRegistryImpl"}, remap = false)
public class HotwireGuiMixin {
	@Inject(method = "register", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
	private static void jenoxx$late(@Coerce Object factory, CallbackInfo ci) {
		if (HotwireGui.late(factory, HotwireGuiMixin.class)) {
			ci.cancel();
		}
	}
}
