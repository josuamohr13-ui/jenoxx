package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jenoxx.client.ArmorContext;
import dev.jenoxx.client.Hooks;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hide Armor: merkt sich den gerade gezeichneten Spieler und blendet einzelne Teile aus. */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin {
	private static final String RENDER = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;"
			+ "Lnet/minecraft/client/renderer/SubmitNodeCollector;I"
			+ "Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V";
	private static final String PIECE = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;"
			+ "Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/world/item/ItemStack;"
			+ "Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V";

	@Inject(method = RENDER, at = @At("HEAD"), require = 0)
	private void jenoxx$beginEntity(PoseStack poseStack, SubmitNodeCollector buffer, int light,
									HumanoidRenderState state, float a, float b, CallbackInfo ci) {
		Hooks.armor = true;
		ArmorContext.beginEntity(state);
	}

	@Inject(method = RENDER, at = @At("RETURN"), require = 0)
	private void jenoxx$endEntity(PoseStack poseStack, SubmitNodeCollector buffer, int light,
								  HumanoidRenderState state, float a, float b, CallbackInfo ci) {
		ArmorContext.endEntity();
	}

	@Inject(method = PIECE, at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$beginPiece(PoseStack poseStack, SubmitNodeCollector buffer, ItemStack stack,
								   EquipmentSlot slot, int light, HumanoidRenderState model, CallbackInfo ci) {
		if (ArmorContext.beginPiece(slot)) {
			ci.cancel();
		}
	}

	@Inject(method = PIECE, at = @At("RETURN"), require = 0)
	private void jenoxx$endPiece(PoseStack poseStack, SubmitNodeCollector buffer, ItemStack stack,
								 EquipmentSlot slot, int light, HumanoidRenderState model, CallbackInfo ci) {
		ArmorContext.endPiece();
	}
}
