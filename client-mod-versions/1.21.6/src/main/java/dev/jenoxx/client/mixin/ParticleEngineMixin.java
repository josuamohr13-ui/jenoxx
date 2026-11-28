package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ParticleControl;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.ThreadLocalRandom;

/** Particles: Menge, An/Aus und Groesse jeder Partikel-Art. */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {
	@Shadow
	public abstract Particle createParticle(ParticleOptions options, double x, double y, double z, double vx, double vy, double vz);

	@Shadow
	public abstract void destroy(BlockPos pos, BlockState state);

	@Shadow
	public abstract void crack(BlockPos pos, Direction side);

	@Inject(method = "createParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)Lnet/minecraft/client/particle/Particle;",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$before(ParticleOptions options, double x, double y, double z, double vx, double vy, double vz,
							   CallbackInfoReturnable<Particle> cir) {
		int n = ParticleControl.before(options, x, y, z);
		if (n < 0 || n == 1) {
			return;
		}
		if (n == 0) {
			cir.setReturnValue(null);
			return;
		}
		ParticleControl.runInside(() -> {
			ThreadLocalRandom r = ThreadLocalRandom.current();
			for (int i = 1; i < n; i++) {
				createParticle(options, x + (r.nextDouble() - 0.5) * 0.3, y + (r.nextDouble() - 0.5) * 0.3,
						z + (r.nextDouble() - 0.5) * 0.3, vx, vy, vz); // Groesse setzt der RETURN-Hook
			}
		});
	}

	@Inject(method = "createParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)Lnet/minecraft/client/particle/Particle;",
			at = @At("RETURN"), require = 0)
	private void jenoxx$after(ParticleOptions options, double x, double y, double z, double vx, double vy, double vz,
							  CallbackInfoReturnable<Particle> cir) {
		Particle p = cir.getReturnValue();
		if (p != null) {
			float s = ParticleControl.size(options);
			if (s != 1f) {
				p.scale(s);
			}
		}
	}

	@Inject(method = "destroy(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$destroy(BlockPos pos, BlockState state, CallbackInfo ci) {
		int n = ParticleControl.blockCopies(true);
		if (n < 0 || n == 1) {
			return;
		}
		ci.cancel();
		ParticleControl.runInside(() -> {
			for (int i = 0; i < n; i++) {
				destroy(pos, state);
			}
		});
	}

	@Inject(method = "crack(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$crack(BlockPos pos, Direction side, CallbackInfo ci) {
		int n = ParticleControl.blockCopies(false);
		if (n < 0 || n == 1) {
			return;
		}
		ci.cancel();
		ParticleControl.runInside(() -> {
			for (int i = 0; i < n; i++) {
				crack(pos, side);
			}
		});
	}
}
