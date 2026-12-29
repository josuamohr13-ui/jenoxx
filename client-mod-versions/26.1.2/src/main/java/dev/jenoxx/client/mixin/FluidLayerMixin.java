package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ClearFluids;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Clear Lava: durchsichtige Lava muss wie Wasser gezeichnet werden. */
@Mixin(FluidStateModelSet.class)
public abstract class FluidLayerMixin {
	@Inject(method = "get", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$clearLava(FluidState state, CallbackInfoReturnable<FluidModel> cir) {
		FluidModel m = cir.getReturnValue();
		if (m != null && ClearFluids.lavaClear() && (state.getType() == Fluids.LAVA || state.getType() == Fluids.FLOWING_LAVA)) {
			cir.setReturnValue(new FluidModel(ChunkSectionLayer.TRANSLUCENT, m.stillMaterial(), m.flowingMaterial(), m.overlayMaterial(), m.tintSource()));
		}
	}
}
