package dev.jenoxx.client.mixin;

import dev.jenoxx.client.SkinLayers3D;
import net.minecraft.client.model.PlayerModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 3D Skin Layers: flache Aussenschicht ausblenden, wenn sie in 3D gezeichnet wird. */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"), require = 0)
	private void jenoxx$hideFlatLayers(net.minecraft.world.entity.LivingEntity state, float a, float b, float c, float d, float e, CallbackInfo ci) {
		SkinLayers3D.hideFlat((PlayerModel<?>) (Object) this, state);
	}
}
