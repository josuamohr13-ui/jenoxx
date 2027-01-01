package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jenoxx.client.ItemModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item Model: Item in der Hand verschieben, drehen, skalieren. */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
	/** Eigenes Emote in der Ich-Ansicht: dafuer sieht man die echten Arme. */
	@Inject(method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/player/LocalPlayer;I)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$noHands(CallbackInfo ci) {
		if (dev.jenoxx.client.FirstEmote.on()) {
			ci.cancel();
		}
	}

	private static final String ARM = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V";

	@Inject(method = ARM, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"),
			require = 0)
	private void jenoxx$itemModel(AbstractClientPlayer player, float partialTicks, float pitch, InteractionHand hand,
								  float swing, ItemStack stack, float equip, PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector buffers,
								  int light, CallbackInfo ci) {
		ItemModel.apply(player, hand, pose);
	}

	@ModifyVariable(method = ARM, at = @At("HEAD"), argsOnly = true, ordinal = 3, require = 0)
	private float jenoxx$noEquip(float equipProgress) {
		return ItemModel.equip(equipProgress);
	}
}
