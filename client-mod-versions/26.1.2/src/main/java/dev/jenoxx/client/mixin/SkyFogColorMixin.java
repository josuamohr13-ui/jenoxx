package dev.jenoxx.client.mixin;

import dev.jenoxx.client.CustomSky;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Custom Sky: Horizont/Nebel passend zum Himmel (nicht unter Wasser oder in Lava). */
@Mixin(FogRenderer.class)
public abstract class SkyFogColorMixin {
	@Inject(method = "setupFog(Lnet/minecraft/client/Camera;ILnet/minecraft/client/DeltaTracker;FLnet/minecraft/client/multiplayer/ClientLevel;)Lnet/minecraft/client/renderer/fog/FogData;", at = @At("RETURN"), require = 0)
	private void jenoxx$fog(Camera camera, int renderDistance, DeltaTracker delta, float darken, ClientLevel level, CallbackInfoReturnable<net.minecraft.client.renderer.fog.FogData> cir) {
		if (camera.getFluidInCamera() == FogType.NONE && CustomSky.active()) {
			Vector4f c = cir.getReturnValue().color;
			int rgb = CustomSky.fog(((int) (Math.min(1, c.x()) * 255) << 16) | ((int) (Math.min(1, c.y()) * 255) << 8) | (int) (Math.min(1, c.z()) * 255));
			c.set(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, c.w());
		}
	}
}
