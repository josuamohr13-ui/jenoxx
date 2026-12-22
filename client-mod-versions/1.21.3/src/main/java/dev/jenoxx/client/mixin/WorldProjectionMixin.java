package dev.jenoxx.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.jenoxx.client.WorldLabels;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Merkt sich die echte Projektion des Bildes (mit Zoom jeder Mod und Lauf-Wackeln) fuer Schilder ueber Spielern. */
@Mixin(LevelRenderer.class)
public abstract class WorldProjectionMixin {
	@Inject(method = "renderLevel", at = @At("HEAD"), require = 0)
	private void jenoxx$projection(CallbackInfo ci, @Local(argsOnly = true, ordinal = 1) Matrix4f projection) {
		WorldLabels.projection(projection);
	}
}
