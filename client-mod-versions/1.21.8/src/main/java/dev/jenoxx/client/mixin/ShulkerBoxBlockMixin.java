package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ShulkerPreview;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/**
 * Shulker Preview: die Text-Liste des Inhalts ausblenden, wenn das Raster angezeigt wird.
 * Ab 1.21.5 kommt die Liste aus der Container-Komponente statt aus ShulkerBoxBlock.
 */
@Mixin(ItemContainerContents.class)
public abstract class ShulkerBoxBlockMixin {
	@Inject(method = "addToTooltip(Lnet/minecraft/world/item/Item$TooltipContext;Ljava/util/function/Consumer;Lnet/minecraft/world/item/TooltipFlag;Lnet/minecraft/core/component/DataComponentGetter;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$hideText(Item.TooltipContext ctx, Consumer<Component> lines, TooltipFlag flag, DataComponentGetter components,
								 CallbackInfo ci) {
		if (ShulkerPreview.hideVanillaList()) {
			ci.cancel();
		}
	}
}
