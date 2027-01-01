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
	@Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;FF)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$noHead(CallbackInfo ci, @Local(argsOnly = true) net.minecraft.client.renderer.entity.state.LivingEntityRenderState who) {
		if (who instanceof net.minecraft.client.renderer.entity.state.AvatarRenderState p && FirstEmote.hides(p.id)) {
			ci.cancel();
		}
	}
}
