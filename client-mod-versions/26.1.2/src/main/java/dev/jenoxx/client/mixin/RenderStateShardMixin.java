package dev.jenoxx.client.mixin;

import dev.jenoxx.client.GlintColorizer;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Glint Colorizer: Geschwindigkeit und Muster-Groesse des Verzauberungs-Glanzes. */
@Mixin(TextureTransform.class)
public abstract class RenderStateShardMixin {
	@Redirect(method = "setupGlintTexturing(F)Lorg/joml/Matrix4f;",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;"), require = 0)
	private static Object jenoxx$glintSpeed(OptionInstance<?> option) {
		Object v = option.get();
		if (v instanceof Double d) {
			return GlintColorizer.speed(d);
		}
		return v;
	}

	@ModifyVariable(method = "setupGlintTexturing(F)Lorg/joml/Matrix4f;", at = @At("HEAD"), argsOnly = true, require = 0)
	private static float jenoxx$glintScale(float scale) {
		return GlintColorizer.scale(scale);
	}
}
