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
		PlayerModel m = (PlayerModel) (Object) this;
		dev.jenoxx.client.Emotes.apply(state.id, m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg);
		SkinLayers3D.hideFlat(m, state);
	}

	@Inject(method = "translateToHand(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("TAIL"), require = 0)
	private void jenoxx$emptyHands(AvatarRenderState state, net.minecraft.world.entity.HumanoidArm arm, com.mojang.blaze3d.vertex.PoseStack pose, CallbackInfo ci) {
		dev.jenoxx.client.Emotes.holdNothing(pose);
	}
}
