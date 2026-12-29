package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jenoxx.client.ArmorContext;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Hide Armor: macht Ruestungsteile durchsichtig (translucenter RenderType + Alpha). */
@Mixin(EquipmentLayerRenderer.class)
public abstract class EquipmentLayerRendererMixin {
	private static final String RENDER = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
			+ "Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;"
			+ "Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;"
			+ "Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/resources/ResourceLocation;)V";

	@Redirect(method = RENDER, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/RenderType;armorCutoutNoCull(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/RenderType;"),
			require = 0)
	private RenderType jenoxx$armorType(ResourceLocation texture) {
		return ArmorContext.alpha < 1f ? RenderType.armorTranslucent(texture)
				: ArmorContext.hurt() ? RenderType.entityCutoutNoCullZOffset(texture) : RenderType.armorCutoutNoCull(texture);
	}

	@ModifyArg(method = RENDER, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;getArmorFoilBuffer(Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/RenderType;Z)Lcom/mojang/blaze3d/vertex/VertexConsumer;"),
			index = 2, require = 0)
	private boolean jenoxx$armorFoil(boolean foil) {
		return foil && ArmorContext.alpha >= 1f;
	}

	@ModifyArg(method = RENDER, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"),
			index = 4, require = 0)
	private int jenoxx$armorColor(int color) {
		float alpha = ArmorContext.alpha;
		if (alpha >= 1f) {
			return color;
		}
		return (Math.max(8, (int) (alpha * 255f)) << 24) | (color & 0x00FFFFFF);
	}

	/** Hit Colour: Die Ruestung leuchtet bei einem Treffer mit. */
	@ModifyArg(method = RENDER, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"),
			index = 3, require = 0)
	private int jenoxx$armorHurt(int overlay) {
		return ArmorContext.overlay(overlay);
	}

	/** Ruestungs-Verzierungen (Trims) sind nicht durchsichtig machbar: bei Transparenz weglassen. */
	@Redirect(method = RENDER, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"),
			require = 0)
	private void jenoxx$armorTrim(Model model, PoseStack poseStack, VertexConsumer consumer, int light, int overlay) {
		if (ArmorContext.showTrim()) {
			model.renderToBuffer(poseStack, consumer, light, overlay, ArmorContext.trim(-1));
		}
	}
}
