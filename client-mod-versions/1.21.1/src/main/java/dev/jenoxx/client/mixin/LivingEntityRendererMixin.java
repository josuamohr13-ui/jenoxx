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
	@Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;)Z",
			at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$ownNametag(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
		if (!Settings.NAMETAGS.enabled) {
			if (!cir.getReturnValue() && jenoxx$ownStar(entity)) {
				cir.setReturnValue(true);
			}
			return;
		}
		double distanceSq = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(entity.position());
		int hide = Settings.NAME_HIDE.get(), range = Settings.NAME_RANGE.get();
		boolean player = entity instanceof net.minecraft.world.entity.player.Player;
		if (hide == 3 || hide == 1 && !player || hide == 2 && player || range > 0 && distanceSq > (double) range * range) {
			if (cir.getReturnValue()) {
				cir.setReturnValue(false);
			}
			return;
		}
		if (cir.getReturnValue()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (jenoxx$ownStar(entity) || Settings.NAME_OWN.bool() && entity == mc.player && !mc.options.getCameraType().isFirstPerson() && Minecraft.renderNames()) {
			cir.setReturnValue(true);
		}
	}

	/** Wer einen besonderen Stern hat, sieht den eigenen Namen von aussen auch selbst. */
	private static boolean jenoxx$ownStar(LivingEntity entity) {
		Minecraft mc = Minecraft.getInstance();
		return entity == mc.player && Settings.CL_OWN_STAR.bool() && Settings.CL_SHOW_ICON.bool() && dev.jenoxx.client.Plus.specialStar()
				&& !mc.options.getCameraType().isFirstPerson() && mc.screen == null && Minecraft.renderNames() && !entity.isInvisible();
	}
}
