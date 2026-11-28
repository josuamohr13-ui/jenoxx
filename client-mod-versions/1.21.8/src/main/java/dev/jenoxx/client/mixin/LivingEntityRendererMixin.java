package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Settings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nametags: eigenes Namensschild in der 3rd-Person-Ansicht anzeigen. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	@Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z",
			at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$ownNametag(LivingEntity entity, double distanceSq, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValue() || !Settings.NAMETAGS.enabled || !Settings.NAME_OWN.bool()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (entity == mc.player && !mc.options.getCameraType().isFirstPerson() && Minecraft.renderNames()) {
			cir.setReturnValue(true);
		}
	}
}
