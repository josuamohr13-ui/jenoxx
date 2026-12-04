package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.jenoxx.client.CustomSky;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Sky: Horizont/Nebel passend zum Himmel (nicht unter Wasser oder in Lava). */
@Mixin(FogRenderer.class)
public abstract class SkyFogColorMixin {
	@Shadow private static float fogRed;
	@Shadow private static float fogGreen;
	@Shadow private static float fogBlue;

	@Inject(method = "setupColor(Lnet/minecraft/client/Camera;FLnet/minecraft/client/multiplayer/ClientLevel;IF)V", at = @At("TAIL"), require = 0)
	private static void jenoxx$fog(Camera camera, float partialTick, ClientLevel level, int renderDistance, float darken, CallbackInfo ci) {
		if (camera.getFluidInCamera() == FogType.NONE && CustomSky.active()) {
			int rgb = CustomSky.fog(((int) (Math.min(1, fogRed) * 255) << 16) | ((int) (Math.min(1, fogGreen) * 255) << 8) | (int) (Math.min(1, fogBlue) * 255));
			fogRed = ((rgb >> 16) & 255) / 255f;
			fogGreen = ((rgb >> 8) & 255) / 255f;
			fogBlue = (rgb & 255) / 255f;
			RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0.0F);
		}
	}
}
