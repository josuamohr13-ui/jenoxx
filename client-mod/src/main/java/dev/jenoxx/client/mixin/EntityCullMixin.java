package dev.jenoxx.client.mixin;

import dev.jenoxx.client.FarCull;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** FPS Boost: weit entfernte Kleinigkeiten (Items, Rahmen, Ruestungsstaender) gar nicht erst zeichnen. */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityCullMixin {
	@Inject(method = "shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$far(Entity e, Frustum frustum, double camX, double camY, double camZ, CallbackInfoReturnable<Boolean> cir) {
		if (FarCull.hide(e, frustum, camX, camY, camZ)) {
			cir.setReturnValue(false);
		}
	}
}
