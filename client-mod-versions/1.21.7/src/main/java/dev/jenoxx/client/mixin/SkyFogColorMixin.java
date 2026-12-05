package dev.jenoxx.client.mixin;

import dev.jenoxx.client.CustomSky;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Custom Sky: Horizont/Nebel passend zum Himmel (nicht unter Wasser oder in Lava). Die Farbe wird direkt nach
 * computeFogColor geaendert - setupFog schreibt sie danach in den Nebel-Puffer der Grafikkarte.
 */
@Mixin(FogRenderer.class)
public abstract class SkyFogColorMixin {
	@Inject(method = "computeFogColor(Lnet/minecraft/client/Camera;FLnet/minecraft/client/multiplayer/ClientLevel;IFZ)Lorg/joml/Vector4f;", at = @At("RETURN"), require = 0)
	private void jenoxx$fog(Camera camera, float partialTick, ClientLevel level, int renderDistance, float darken, boolean thick, CallbackInfoReturnable<Vector4f> cir) {
		recolor(camera, cir.getReturnValue());
	}

	private static void recolor(Camera camera, Vector4f c) {
		if (c != null && camera.getFluidInCamera() == FogType.NONE && CustomSky.active()) {
			int rgb = CustomSky.fog(((int) (Math.min(1, c.x()) * 255) << 16) | ((int) (Math.min(1, c.y()) * 255) << 8) | (int) (Math.min(1, c.z()) * 255));
			c.set(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, c.w());
		}
	}
}
