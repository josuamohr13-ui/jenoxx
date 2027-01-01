package dev.jenoxx.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.jenoxx.client.FirstEmote;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Eigenes Emote in der Ich-Ansicht: auch Kuerbis und Mob-Koepfe auf dem eigenen Kopf weglassen. */
@Mixin(CustomHeadLayer.class)
public abstract class OwnHeadMixin {
	@Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$noHead(CallbackInfo ci, @Local(argsOnly = true) net.minecraft.world.entity.LivingEntity who) {
		if (FirstEmote.hides(who.getId())) {
			ci.cancel();
		}
	}
}
