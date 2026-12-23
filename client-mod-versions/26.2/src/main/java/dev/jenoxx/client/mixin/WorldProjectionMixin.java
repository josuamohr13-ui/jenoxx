package dev.jenoxx.client.mixin;

import dev.jenoxx.client.WorldLabels;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Merkt sich die echte Projektion des Bildes (mit Zoom jeder Mod und Lauf-Wackeln) fuer Schilder ueber Spielern. */
@Mixin(GameRenderer.class)
public abstract class WorldProjectionMixin {
	@ModifyArg(method = "renderLevel", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"),
			index = 0, require = 0)
	private Matrix4f jenoxx$projection(Matrix4f projection) {
		WorldLabels.projection(projection);
		return projection;
	}
}
