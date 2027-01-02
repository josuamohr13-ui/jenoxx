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
		PlayerModel<?> m = (PlayerModel<?>) (Object) this;
		if (dev.jenoxx.client.Emotes.apply(state.getId(), m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg)) {
			// 1.21/1.21.1: die Aussenschicht ist ein eigenes Teil und muss der Emote-Pose folgen
			m.hat.copyFrom(m.head);
			m.jacket.copyFrom(m.body);
			m.leftSleeve.copyFrom(m.leftArm);
			m.rightSleeve.copyFrom(m.rightArm);
			m.leftPants.copyFrom(m.leftLeg);
			m.rightPants.copyFrom(m.rightLeg);
		}
		if (!m.head.visible) {
			m.hat.visible = false;
		}
		SkinLayers3D.hideFlat(m, state);
	}

	@Inject(method = "translateToHand(Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("TAIL"), require = 0)
	private void jenoxx$emptyHands(net.minecraft.world.entity.HumanoidArm arm, com.mojang.blaze3d.vertex.PoseStack pose, CallbackInfo ci) {
		dev.jenoxx.client.Emotes.holdNothing(pose);
	}
}
