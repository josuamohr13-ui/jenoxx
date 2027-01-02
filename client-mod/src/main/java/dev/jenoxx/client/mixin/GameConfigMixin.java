package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Hotwire;
import net.minecraft.client.Minecraft;
import net.minecraft.client.main.GameConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Merkt sich, womit Minecraft gestartet wurde (fuer Mods, die Hotwire spaeter dazuholt). */
@Mixin(Minecraft.class)
public class GameConfigMixin {
	@Inject(method = "<init>", at = @At("RETURN"), require = 0)
	private void jenoxx$config(GameConfig config, CallbackInfo ci) {
		Hotwire.config = config;
	}
}
