package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ParticleControl;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Partikel: Abbau- und Kratz-Partikel vervielfachen (ab 1.21.9 in ClientLevel statt ParticleEngine). */
@Mixin(ClientLevel.class)
public abstract class ClientLevelParticlesMixin {
	@Shadow
	public abstract void addDestroyBlockEffect(BlockPos pos, BlockState state);

	@Shadow
	public abstract void addBreakingBlockEffect(BlockPos pos, Direction side);

	@Inject(method = "addDestroyBlockEffect(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$destroy(BlockPos pos, BlockState state, CallbackInfo ci) {
		int n = ParticleControl.blockCopies(true);
		if (n < 0 || n == 1) {
			return;
		}
		ci.cancel();
		ParticleControl.runInside(() -> {
			for (int i = 0; i < n; i++) {
				addDestroyBlockEffect(pos, state);
			}
		});
	}

	@Inject(method = "addBreakingBlockEffect(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$crack(BlockPos pos, Direction side, CallbackInfo ci) {
		int n = ParticleControl.blockCopies(false);
		if (n < 0 || n == 1) {
			return;
		}
		ci.cancel();
		ParticleControl.runInside(() -> {
			for (int i = 0; i < n; i++) {
				addBreakingBlockEffect(pos, side);
			}
		});
	}
}
