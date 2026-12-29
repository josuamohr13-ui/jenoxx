package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ClearFluids;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Clear Lava: durchsichtige Lava muss wie Wasser gezeichnet werden. */
@Mixin(ItemBlockRenderTypes.class)
public abstract class FluidLayerMixin {
	@Inject(method = "getRenderLayer(Lnet/minecraft/world/level/material/FluidState;)Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;",
			at = @At("HEAD"), cancellable = true, require = 0)
	private static void jenoxx$clearLava(FluidState state, CallbackInfoReturnable<ChunkSectionLayer> cir) {
		if (ClearFluids.lavaClear() && (state.getType() == Fluids.LAVA || state.getType() == Fluids.FLOWING_LAVA)) {
			cir.setReturnValue(ChunkSectionLayer.TRANSLUCENT);
		}
	}
}
