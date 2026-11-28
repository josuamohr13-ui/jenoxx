package dev.jenoxx.client.mixin;

import dev.jenoxx.client.SkinLayers3D;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 3D Skin Layers: flache Aussenschicht ausblenden, wenn sie in 3D gezeichnet wird. */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"), require = 0)
	private void jenoxx$hideFlatLayers(AvatarRenderState state, CallbackInfo ci) {
		SkinLayers3D.hideFlat((PlayerModel) (Object) this, state);
	}
}
