package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.jenoxx.client.CustomSky;
import dev.jenoxx.client.SkyBox;
import dev.jenoxx.client.SkyBoxRender;
import net.minecraft.client.renderer.FogParameters;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Sky: statt der Vanilla-Sterne der Nachthimmel (Sterne, Milchstrasse, Wolken). */
@Mixin(SkyRenderer.class)
public abstract class SkyBoxMixin {
	/** Bei Regen laesst Minecraft die Sterne weg - der gewaehlte Himmel soll bleiben. */
	@ModifyVariable(method = "renderSunMoonAndStars", at = @At("HEAD"), argsOnly = true, ordinal = 2, require = 0)
	private float jenoxx$inRain(float stars) {
		return CustomSky.inRain(stars);
	}

	@Inject(method = "renderStars", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$skybox(FogParameters fog, float brightness, PoseStack pose, CallbackInfo ci) {
		if (SkyBox.active()) {
			SkyBoxRender.render(SkyBox.matrix(pose.last().pose()), brightness);
			RenderSystem.setShaderFog(fog);
			ci.cancel();
		}
	}
}
