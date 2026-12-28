package dev.jenoxx.client.mixin;

import dev.jenoxx.client.FarCull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;

/** FPS Boost: Truhen, Koepfe, Banner und Schilder in der Ferne weglassen. */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityCullMixin {
	@Inject(method = "tryExtractRenderState", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$far(BlockEntity be, float partialTick, ModelFeatureRenderer.CrumblingOverlay crumbling, boolean glow, CallbackInfoReturnable<BlockEntityRenderState> cir) {
		if (be != null && FarCull.hideBlock(be.getBlockPos())) {
			cir.setReturnValue(null);
		}
	}
}
