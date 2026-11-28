package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Settings;
import dev.jenoxx.client.ShulkerPreview;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Shulker Preview: die Text-Liste des Inhalts ausblenden, wenn das Raster angezeigt wird. */
@Mixin(ShulkerBoxBlock.class)
public abstract class ShulkerBoxBlockMixin {
	@Inject(method = "appendHoverText(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/Item$TooltipContext;Ljava/util/List;Lnet/minecraft/world/item/TooltipFlag;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$hideText(ItemStack stack, Item.TooltipContext ctx, List<Component> lines, TooltipFlag flag, CallbackInfo ci) {
		if (ShulkerPreview.hideVanillaList()) {
			ci.cancel();
		}
	}
}
