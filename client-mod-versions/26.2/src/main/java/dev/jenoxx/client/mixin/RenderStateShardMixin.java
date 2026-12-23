package dev.jenoxx.client.mixin;

import dev.jenoxx.client.GlintColorizer;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Glint Colorizer: Geschwindigkeit und Muster-Groesse des Verzauberungs-Glanzes. */
@Mixin(TextureTransform.class)
public abstract class RenderStateShardMixin {
	@Redirect(method = "setupGlintTexturing(F)Lorg/joml/Matrix4f;",
			at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/state/OptionsRenderState;glintSpeed:D"), require = 0)
	private static double jenoxx$glintSpeed(OptionsRenderState options) {
		return GlintColorizer.speed(options.glintSpeed);
	}

	@ModifyVariable(method = "setupGlintTexturing(F)Lorg/joml/Matrix4f;", at = @At("HEAD"), argsOnly = true, require = 0)
	private static float jenoxx$glintScale(float scale) {
		return GlintColorizer.scale(scale);
	}
}
