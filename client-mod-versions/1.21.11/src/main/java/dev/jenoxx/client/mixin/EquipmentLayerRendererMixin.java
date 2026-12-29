package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jenoxx.client.ArmorContext;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Hide Armor: macht Ruestungsteile durchsichtig (translucenter RenderType + Alpha). Ab 1.21.9 ueber den Submit-Collector. */
@Mixin(EquipmentLayerRenderer.class)
public abstract class EquipmentLayerRendererMixin {
	private static final String RENDER = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
			+ "Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;"
			+ "Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;"
			+ "Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V";

	@Redirect(method = RENDER, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;armorCutoutNoCull(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/rendertype/RenderType;"),
			require = 0)
	private RenderType jenoxx$armorType(Identifier texture) {
		return ArmorContext.alpha < 1f ? RenderTypes.armorTranslucent(texture)
				: ArmorContext.hurt() ? RenderTypes.entityCutoutNoCullZOffset(texture) : RenderTypes.armorCutoutNoCull(texture);
	}

	/** Farbe mit Alpha; Glanz und Verzierungen (Trims) sind nicht durchsichtig machbar und entfallen bei Transparenz. */
	@SuppressWarnings({"rawtypes", "unchecked"})
	@Redirect(method = RENDER, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"),
			require = 0)
	private void jenoxx$submit(OrderedSubmitNodeCollector collector, Model model, Object state, PoseStack pose, RenderType type,
							   int light, int overlay, int color, TextureAtlasSprite sprite, int outline,
							   ModelFeatureRenderer.CrumblingOverlay crumbling) {
		float alpha = ArmorContext.alpha;
		if (alpha < 1f) {
			if (sprite != null || type == RenderTypes.armorEntityGlint()) {
				return;
			}
			color = (Math.max(8, (int) (alpha * 255f)) << 24) | (color & 0x00FFFFFF);
		} else if (sprite != null) { // Verzierung
			if (!ArmorContext.showTrim()) {
				return;
			}
			color = ArmorContext.trim(color);
		} else {
			overlay = ArmorContext.overlay(overlay);
		}
		collector.submitModel(model, state, pose, type, light, overlay, color, sprite, outline, crumbling);
	}
}
