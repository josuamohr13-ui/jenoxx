package dev.jenoxx.client.mixin;

import dev.jenoxx.client.FarCull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.AbstractSignRenderer;
import net.minecraft.client.renderer.blockentity.state.SignRenderState;
import net.minecraft.world.level.block.entity.SignText;

/** FPS Boost: Schrift auf Schildern nur in der Naehe oder beim Hinschauen. */
@Mixin(AbstractSignRenderer.class)
public abstract class SignTextMixin {
	@Inject(method = "submitSignText", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$text(SignRenderState state, PoseStack pose, SubmitNodeCollector out, SignText text, CallbackInfo ci) {
		if (FarCull.hideSignText(state.blockPos)) {
			ci.cancel();
		}
	}
}
