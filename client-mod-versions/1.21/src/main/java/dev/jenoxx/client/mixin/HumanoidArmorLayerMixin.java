package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jenoxx.client.ArmorContext;
import dev.jenoxx.client.Hooks;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hide Armor: merkt sich den gerade gezeichneten Spieler, blendet Teile aus oder macht sie durchsichtig (1.21 / 1.21.1). */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin {
	private static final String RENDER = "render(Lcom/mojang/blaze3d/vertex/PoseStack;"
			+ "Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V";
	private static final String PIECE = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;"
			+ "Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;"
			+ "Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;)V";
	private static final String MODEL = "renderModel(Lcom/mojang/blaze3d/vertex/PoseStack;"
			+ "Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/HumanoidModel;"
			+ "ILnet/minecraft/resources/ResourceLocation;)V";
	private static final String GLINT = "renderGlint(Lcom/mojang/blaze3d/vertex/PoseStack;"
			+ "Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/HumanoidModel;)V";
	private static final String TRIM = "renderTrim";

	@Inject(method = RENDER, at = @At("HEAD"), require = 0)
	private void jenoxx$beginEntity(PoseStack poseStack, MultiBufferSource buffer, int light, LivingEntity entity,
									float a, float b, float c, float d, float e, float f, CallbackInfo ci) {
		Hooks.armor = true;
		ArmorContext.beginEntity(entity);
	}

	@Inject(method = RENDER, at = @At("RETURN"), require = 0)
	private void jenoxx$endEntity(PoseStack poseStack, MultiBufferSource buffer, int light, LivingEntity entity,
								  float a, float b, float c, float d, float e, float f, CallbackInfo ci) {
		ArmorContext.endEntity();
	}

	@Inject(method = PIECE, at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$beginPiece(PoseStack poseStack, MultiBufferSource buffer, LivingEntity entity,
								   EquipmentSlot slot, int light, HumanoidModel<?> model, CallbackInfo ci) {
		if (ArmorContext.beginPiece(slot)) {
			ci.cancel();
		}
	}

	@Inject(method = PIECE, at = @At("RETURN"), require = 0)
	private void jenoxx$endPiece(PoseStack poseStack, MultiBufferSource buffer, LivingEntity entity,
								 EquipmentSlot slot, int light, HumanoidModel<?> model, CallbackInfo ci) {
		ArmorContext.endPiece();
	}

	@Redirect(method = MODEL, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/RenderType;armorCutoutNoCull(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/RenderType;"),
			require = 0)
	private RenderType jenoxx$armorType(ResourceLocation texture) {
		return ArmorContext.alpha < 1f ? RenderType.entityTranslucent(texture)
				: ArmorContext.hurt() ? RenderType.entityCutoutNoCullZOffset(texture) : RenderType.armorCutoutNoCull(texture);
	}

	@ModifyArg(method = MODEL, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/model/HumanoidModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"),
			index = 4, require = 0)
	private int jenoxx$armorColor(int color) {
		float alpha = ArmorContext.alpha;
		if (alpha >= 1f) {
			return color;
		}
		return (Math.max(8, (int) (alpha * 255f)) << 24) | (color & 0x00FFFFFF);
	}

	/** Hit Colour: Die Ruestung leuchtet bei einem Treffer mit. */
	@ModifyArg(method = MODEL, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/model/HumanoidModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"),
			index = 3, require = 0)
	private int jenoxx$armorHurt(int overlay) {
		return ArmorContext.overlay(overlay);
	}

	/** Verzauberungs-Glanz ist nicht durchsichtig machbar: bei Transparenz weglassen. */
	@Inject(method = GLINT, at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$armorFoil(PoseStack poseStack, MultiBufferSource buffer, int light, HumanoidModel<?> model, CallbackInfo ci) {
		if (ArmorContext.alpha < 1f) {
			ci.cancel();
		}
	}

	/** Ruestungs-Verzierungen (Trims) sind nicht durchsichtig machbar: bei Transparenz weglassen. */
	@Redirect(method = TRIM, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/model/HumanoidModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"),
			require = 0)
	private void jenoxx$armorTrim(HumanoidModel<?> model, PoseStack poseStack, VertexConsumer consumer, int light, int overlay) {
		if (ArmorContext.showTrim()) {
			model.renderToBuffer(poseStack, consumer, light, overlay, ArmorContext.trim(-1));
		}
	}
}
