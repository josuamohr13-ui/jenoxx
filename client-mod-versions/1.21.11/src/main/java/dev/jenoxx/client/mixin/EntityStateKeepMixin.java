package dev.jenoxx.client.mixin;

import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** FPS Boost: den Zeichen-Zustand entfernter Wesen im Gedraenge ein paar Hundertstel lang behalten (MeshHold). */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityStateKeepMixin {
	@Inject(method = "extractEntity", at = @At("RETURN"), require = 0)
	private void jenoxx$tag(Entity e, float partialTick, CallbackInfoReturnable<net.minecraft.client.renderer.entity.state.EntityRenderState> cir) {
		if (cir.getReturnValue() != null) {
			dev.jenoxx.client.MeshHold.took(e, cir.getReturnValue());
		}
	}

	@Inject(method = "extractEntity", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$held(Entity e, float partialTick, CallbackInfoReturnable<net.minecraft.client.renderer.entity.state.EntityRenderState> cir) {
		var s = dev.jenoxx.client.MeshHold.state(e, partialTick);
		if (s != null) {
			cir.setReturnValue(s);
		}
	}
}
