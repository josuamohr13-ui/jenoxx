package dev.jenoxx.client.mixin;

import dev.jenoxx.client.CustomSky;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Sky: Himmelsfarbe, Sonnenauf-/untergang und Sterne im Render-Zustand des Himmels. */
@Mixin(SkyRenderer.class)
public abstract class SkyStateMixin {
	/** Server-Welten ohne normalen Himmel: Minecraft soll trotzdem einen malen, sonst fehlt auch Custom Sky. */
	@Redirect(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/dimension/DimensionType;skybox()Lnet/minecraft/world/level/dimension/DimensionType$Skybox;"), require = 0)
	private DimensionType.Skybox jenoxx$skyEverywhere(DimensionType type) {
		return CustomSky.foreign() ? DimensionType.Skybox.OVERWORLD : type.skybox();
	}

	@Inject(method = "extractRenderState(Lnet/minecraft/client/multiplayer/ClientLevel;FLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/state/level/SkyRenderState;)V",
			at = @At("RETURN"), require = 0)
	private void jenoxx$sky(ClientLevel level, float partialTick, Camera camera, SkyRenderState state, CallbackInfo ci) {
		if (CustomSky.active()) {
			state.skyColor = (state.skyColor & 0xFF000000) | CustomSky.sky(state.skyColor);
			state.sunriseAndSunsetColor = CustomSky.sunset(state.sunriseAndSunsetColor);
			state.starBrightness = CustomSky.stars(state.starBrightness);
		}
	}
}
