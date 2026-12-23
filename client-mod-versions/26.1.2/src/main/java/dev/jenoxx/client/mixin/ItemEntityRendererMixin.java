package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jenoxx.client.ItemPhysics;
import dev.jenoxx.client.ItemPhysicsExt;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import org.joml.Quaternionfc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item Physics: Hoehe und Drehung des Item-Entitys beim Zeichnen. */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererMixin {
	private static final String RENDER =
			"submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
			at = @At("TAIL"), require = 0)
	private void jenoxx$extract(ItemEntity entity, ItemEntityRenderState state, float partial, CallbackInfo ci) {
		ItemPhysicsExt ext = (ItemPhysicsExt) state;
		ext.jenoxx$setOnGround(entity.onGround());
		ext.jenoxx$setInWater(entity.isInWater());
		ext.jenoxx$setScale(dev.jenoxx.client.ItemModel.groundScale(entity.getItem()));
	}

	@Inject(method = RENDER, at = @At("HEAD"), require = 0)
	private void jenoxx$begin(ItemEntityRenderState state, PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector buffers, net.minecraft.client.renderer.state.level.CameraRenderState camera, CallbackInfo ci) {
		ItemPhysics.current = state;
	}

	@Inject(method = RENDER, at = @At("RETURN"), require = 0)
	private void jenoxx$end(ItemEntityRenderState state, PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector buffers, net.minecraft.client.renderer.state.level.CameraRenderState camera, CallbackInfo ci) {
		ItemPhysics.current = null;
	}

	@Redirect(method = RENDER,
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", ordinal = 0), require = 0)
	private void jenoxx$translate(PoseStack pose, float x, float y, float z) {
		ItemPhysics.translate(pose, x, y, z);
	}

	@Redirect(method = RENDER,
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionfc;)V", ordinal = 0), require = 0)
	private void jenoxx$rotate(PoseStack pose, Quaternionfc spin) {
		ItemPhysics.rotate(pose, spin);
	}
}
