package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jenoxx.client.FarCull;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.AbstractSignRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.SignText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** FPS Boost: Schrift auf Schildern nur in der Naehe oder beim Hinschauen. */
@Mixin(AbstractSignRenderer.class)
public abstract class SignTextMixin {
	@Inject(method = "renderSignText", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$text(BlockPos pos, SignText text, PoseStack pose, MultiBufferSource buffers, int light, int lineHeight, int width, boolean front, CallbackInfo ci) {
		if (FarCull.hideSignText(pos)) {
			ci.cancel();
		}
	}
}
