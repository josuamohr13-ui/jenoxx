package dev.jenoxx.client.mixin;

import com.mojang.math.Axis;
import dev.jenoxx.client.SkyBox;
import dev.jenoxx.client.SkyBoxRender;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Sky: statt der Vanilla-Sterne der Nachthimmel (Sterne, Milchstrasse, Wolken). */
@Mixin(LevelRenderer.class)
public abstract class SkyBoxMixin {
	@Unique
	private Matrix4f jenoxx$frustum;
	@Unique
	private Runnable jenoxx$fog;

	@Inject(method = "renderSky", at = @At("HEAD"), require = 0)
	private void jenoxx$skyHead(Matrix4f frustum, Matrix4f projection, float partialTick, Camera camera, boolean foggy, Runnable fog, CallbackInfo ci) {
		jenoxx$frustum = frustum;
		jenoxx$fog = fog;
	}

	/** Nach der Himmelsscheibe, vor Abendrot, Sonne und Mond. */
	@Inject(method = "renderSky", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/DimensionSpecialEffects;getSunriseColor(FF)[F"), require = 0)
	private void jenoxx$horizon(Matrix4f frustum, Matrix4f projection, float partialTick, Camera camera, boolean foggy, Runnable fog, CallbackInfo ci) {
		dev.jenoxx.client.SkyHorizon.render(frustum);
	}

	@Redirect(method = "renderSky", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getStarBrightness(F)F"), require = 0)
	private float jenoxx$skybox(ClientLevel level, float partialTick) {
		float b = level.getStarBrightness(partialTick);
		if (!SkyBox.active() || jenoxx$frustum == null) {
			return b;
		}
		Matrix4f m = new Matrix4f(jenoxx$frustum)
				.rotate(Axis.YP.rotationDegrees(-90f))
				.rotate(Axis.XP.rotationDegrees(level.getTimeOfDay(partialTick) * 360f));
		if (dev.jenoxx.client.Settings.SKY_SCENE.get() > 0) {
			m = new Matrix4f(jenoxx$frustum).rotateY(SkyBox.turn());
		}
		SkyBoxRender.render(m, dev.jenoxx.client.CustomSky.inRain(b * (1f - level.getRainLevel(partialTick))));
		if (jenoxx$fog != null) {
			jenoxx$fog.run();
		}
		return 0f; // Vanilla-Sterne auslassen
	}
}
